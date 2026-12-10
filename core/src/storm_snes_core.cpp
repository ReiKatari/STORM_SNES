#include "storm_snes_core.h"
#include "storm_internal.hpp"

#include "snes9x.h"
#include "memmap.h"
#include "apu/apu.h"
#include "apu/bapu/snes/snes.hpp"
#include "gfx.h"
#include "ppu.h"
#include "cpuexec.h"
#include "snapshot.h"
#include "controls.h"
#include "cheats.h"
#include "display.h"
#include "conffile.h"
#include "msu1.h"
#include "bsx.h"

#ifdef snprintf
#undef snprintf
#endif

extern "C" {
#include "rc_hash.h"
#include "rc_consoles.h"
}

#include <algorithm>
#include <atomic>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#endif

namespace {

static std::mutex g_snes_singleton_mu;
static StormSnesContext* g_active_snes_ctx = nullptr;
static std::string g_snes_rom_dir = ".";
static std::string g_snes_bios_dir = ".";

static FILE* storm_fopen_utf8(const char* path, const char* mode) {
    if (!path || !path[0] || !mode) return nullptr;
#ifdef _WIN32
    int wlen = MultiByteToWideChar(CP_UTF8, 0, path, -1, nullptr, 0);
    int mlen = MultiByteToWideChar(CP_UTF8, 0, mode, -1, nullptr, 0);
    if (wlen > 0 && mlen > 0) {
        std::wstring wpath(static_cast<size_t>(wlen), L'\0');
        std::wstring wmode(static_cast<size_t>(mlen), L'\0');
        MultiByteToWideChar(CP_UTF8, 0, path, -1, &wpath[0], wlen);
        MultiByteToWideChar(CP_UTF8, 0, mode, -1, &wmode[0], mlen);
        FILE* f = _wfopen(wpath.c_str(), wmode.c_str());
        if (f) return f;
    }
#endif
    return std::fopen(path, mode);
}

static std::string to_lower_ext(const char* path) {
    if (!path) return {};
    std::string s(path);
    auto dot = s.rfind('.');
    if (dot == std::string::npos) return {};
    std::string ext = s.substr(dot);
    for (char& c : ext) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return ext;
}

static std::string extract_dir(const char* path) {
    if (!path || !path[0]) return ".";
    std::string s(path);
    auto pos = s.find_last_of("/\\");
    if (pos == std::string::npos) return ".";
    if (pos == 0) return s.substr(0, 1);
    return s.substr(0, pos);
}

static std::string replace_ext(const std::string& path, const char* new_ext) {
    auto dot = path.rfind('.');
    auto slash = path.find_last_of("/\\");
    if (dot != std::string::npos && (slash == std::string::npos || dot > slash)) {
        return path.substr(0, dot) + new_ext;
    }
    return path + new_ext;
}

static bool file_exists_utf8(const char* path) {
    FILE* f = storm_fopen_utf8(path, "rb");
    if (!f) return false;
    std::fclose(f);
    return true;
}

static bool read_file_bytes(const char* path, std::vector<uint8_t>& out) {
    if (!path || !path[0]) return false;
    FILE* f = storm_fopen_utf8(path, "rb");
    if (!f) return false;
    std::fseek(f, 0, SEEK_END);
    long sz = std::ftell(f);
    if (sz <= 0) {
        std::fclose(f);
        return false;
    }
    std::fseek(f, 0, SEEK_SET);
    out.resize(static_cast<size_t>(sz));
    size_t got = std::fread(out.data(), 1, out.size(), f);
    std::fclose(f);
    out.resize(got);
    return got > 0;
}

static bool write_file_bytes(const char* path, const void* data, size_t size) {
    if (!path || !path[0] || !data) return false;
    FILE* f = storm_fopen_utf8(path, "wb");
    if (!f) return false;
    size_t wrote = std::fwrite(data, 1, size, f);
    std::fclose(f);
    return wrote == size;
}

// Self-contained RFC 1321 MD5
static void calc_md5(const uint8_t* data, size_t len, uint8_t out_digest[16]) {
    static const uint32_t k[64] = {
        0xd76aa478,0xe8c7b756,0x242070db,0xc1bdceee,0xf57c0faf,0x4787c62a,0xa8304613,0xfd469501,
        0x698098d8,0x8b44f7af,0xffff5bb1,0x895cd7be,0x6b901122,0xfd987193,0xa679438e,0x49b40821,
        0xf61e2562,0xc040b340,0x265e5a51,0xe9b6c7aa,0xd62f105d,0x02441453,0xd8a1e681,0xe7d3fbc8,
        0x21e1cde6,0xc33707d6,0xf4d50d87,0x455a14ed,0xa9e3e905,0xfcefa3f8,0x676f02d9,0x8d2a4c8a,
        0xfffa3942,0x8771f681,0x6d9d6122,0xfde5380c,0xa4beea44,0x4bdecfa9,0xf6bb4b60,0xbebfbc70,
        0x289b7ec6,0xeaa127fa,0xd4ef3085,0x04881d05,0xd9d4d039,0xe6db99e5,0x1fa27cf8,0xc4ac5665,
        0xf4292244,0x432aff97,0xab9423a7,0xfc93a039,0x655b59c3,0x8f0ccc92,0xffeff47d,0x85845dd1,
        0x6fa87e4f,0xfe2ce6e0,0xa3014314,0x4e0811a1,0xf7537e82,0xbd3af235,0x2ad7d2bb,0xeb86d391
    };
    static const uint32_t r[64] = {
        7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
        5, 9,14,20,5, 9,14,20,5, 9,14,20,5, 9,14,20,
        4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
        6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21
    };
    auto rotl = [](uint32_t x, uint32_t c) -> uint32_t { return (x << c) | (x >> (32u - c)); };

    uint32_t h0 = 0x67452301u, h1 = 0xefcdab89u, h2 = 0x98badcfeu, h3 = 0x10325476u;
    size_t new_len = len + 1;
    while ((new_len % 64u) != 56u) ++new_len;
    std::vector<uint8_t> msg(new_len + 8u, 0);
    if (len > 0 && data) std::memcpy(msg.data(), data, len);
    msg[len] = 0x80u;
    uint64_t bit_len = static_cast<uint64_t>(len) * 8u;
    std::memcpy(msg.data() + new_len, &bit_len, 8);

    for (size_t off = 0; off < msg.size(); off += 64u) {
        uint32_t w[16];
        std::memcpy(w, msg.data() + off, 64);
        uint32_t a = h0, b = h1, c = h2, d = h3;
        for (uint32_t i = 0; i < 64u; ++i) {
            uint32_t f = 0, g = 0;
            if (i < 16u) { f = (b & c) | ((~b) & d); g = i; }
            else if (i < 32u) { f = (d & b) | ((~d) & c); g = (5u * i + 1u) % 16u; }
            else if (i < 48u) { f = b ^ c ^ d; g = (3u * i + 5u) % 16u; }
            else { f = c ^ (b | (~d)); g = (7u * i) % 16u; }
            uint32_t temp = d;
            d = c;
            c = b;
            b = b + rotl(a + f + k[i] + w[g], r[i]);
            a = temp;
        }
        h0 += a; h1 += b; h2 += c; h3 += d;
    }
    std::memcpy(out_digest + 0, &h0, 4);
    std::memcpy(out_digest + 4, &h1, 4);
    std::memcpy(out_digest + 8, &h2, 4);
    std::memcpy(out_digest + 12, &h3, 4);
}

// Fast 65536-entry RGB565 -> RGBA8888 LUT
static const uint32_t* get_rgb565_to_rgba_lut() {
    static uint32_t lut[65536];
    static bool inited = false;
    if (!inited) {
        for (uint32_t p = 0; p < 65536u; ++p) {
            uint32_t r5 = (p >> 11) & 0x1Fu;
            uint32_t g6 = (p >> 5) & 0x3Fu;
            uint32_t b5 = p & 0x1Fu;
            uint32_t r8 = (r5 << 3) | (r5 >> 2);
            uint32_t g8 = (g6 << 2) | (g6 >> 4);
            uint32_t b8 = (b5 << 3) | (b5 >> 2);
            lut[p] = 0xFF000000u | (b8 << 16) | (g8 << 8) | r8;
        }
        inited = true;
    }
    return lut;
}

static bool is_sufami_turbo_cart(const uint8_t* data, size_t size) {
    if (!data || size < 0x40000) return false;
    return std::memcmp(data, "BANDAI SFC-ADX", 14) == 0 &&
           (size < 0x20 || std::memcmp(data + 0x10, "SFC-ADX BACKUP", 14) != 0);
}

static bool valid_bsx_bank(uint8_t b) {
    return b == 32 || b == 33 || b == 48 || b == 49;
}

static bool is_bsx_header_at(const uint8_t* p, size_t avail) {
    if (!p || avail < 32) return false;
    if ((p[26] == 0x33 || p[26] == 0xFF) && (!p[21] || (p[21] & 131) == 128) && valid_bsx_bank(p[24])) {
        uint8_t m = p[22];
        if (!m && !p[23]) return false;
        if ((m == 0xFF && p[23] == 0xFF) || (!(m & 0xF) && ((m >> 4) - 1 < 12))) return true;
    }
    return false;
}

static int score_snes_header(const uint8_t* h, size_t total_len, size_t offset) {
    if (!h || offset + 0x40 > total_len) return -1000;
    int score = 0;
    uint16_t comp = static_cast<uint16_t>(h[0x1C] | (h[0x1D] << 8));
    uint16_t chk  = static_cast<uint16_t>(h[0x1E] | (h[0x1F] << 8));
    if ((static_cast<uint16_t>(comp ^ chk)) == 0xFFFFu) score += 8;
    uint8_t map_mode = h[0x15] & 0x0Fu;
    if (offset == 0x7FC0u && (map_mode == 0x00 || map_mode == 0x02 || map_mode == 0x03)) score += 4;
    if (offset == 0xFFC0u && (map_mode == 0x01 || map_mode == 0x05)) score += 4;
    if (offset == 0x40FFC0u && map_mode == 0x05) score += 6;
    if (h[0x17] >= 0x05 && h[0x17] <= 0x0D) score += 2;
    if (h[0x18] <= 0x08) score += 1;
    uint16_t reset_vec = static_cast<uint16_t>(h[0x3C] | (h[0x3D] << 8));
    if (reset_vec >= 0x8000u) score += 3;
    return score;
}

static size_t find_snes_header_offset(const uint8_t* data, size_t size, bool* out_hirom) {
    const size_t cand[3] = { 0x7FC0u, 0xFFC0u, 0x40FFC0u };
    int best_score = -1000;
    size_t best_off = 0x7FC0u;
    for (size_t off : cand) {
        if (off + 0x40 <= size) {
            int s = score_snes_header(data + off, size, off);
            if (s > best_score) {
                best_score = s;
                best_off = off;
            }
        }
    }
    if (out_hirom) *out_hirom = (best_off != 0x7FC0u);
    return best_off;
}

static uint32_t detect_snes_hw_flags(uint8_t rom_type, bool hirom, uint8_t country) {
    uint32_t flags = 0;
    if (hirom) flags |= STORM_HW_HIROM;
    if ((country >= 0x02 && country <= 0x0C) || country == 0x11) flags |= STORM_HW_PAL;

    if (rom_type >= 0x13 && rom_type <= 0x1A) flags |= STORM_HW_SUPERFX;
    else if (rom_type >= 0x32 && rom_type <= 0x35) flags |= STORM_HW_SA1;
    else if (rom_type == 0xF3) flags |= STORM_HW_CX4;
    else if (rom_type == 0x43 || rom_type == 0x45) flags |= STORM_HW_SDD1;
    else if (rom_type == 0xF5 || rom_type == 0xF9) flags |= STORM_HW_SPC7110 | STORM_HW_RTC;
    else if (rom_type >= 0x03 && rom_type <= 0x05) flags |= STORM_HW_DSP;
    else if (rom_type == 0x25) flags |= STORM_HW_OBC1;
    else if (rom_type == 0x55) flags |= STORM_HW_RTC;
    return flags;
}

static void fill_rom_info_from_buffer(const uint8_t* raw_data, size_t raw_size, const char* name_hint,
                                        const char* core_name, StormSnesRomInfo* out) {
    std::memset(out, 0, sizeof(*out));
    if (!raw_data || raw_size == 0) return;

    const size_t skip_copier = ((raw_size % 0x2000u) == 512u) ? 512u : 0u;
    const uint8_t* data = raw_data + skip_copier;
    const size_t size = raw_size - skip_copier;
    if (size < 0x8000u && to_lower_ext(name_hint) != ".msu") {
        // Still allow small test or valid images >= 32KB; reject tiny junk < 512B
        if (size < 512u) return;
    }

    out->rom_size = static_cast<uint32_t>(raw_size);
    out->crc32 = storm::calc_crc32(data, size);
    uint8_t md5_raw[16] = {};
    calc_md5(data, size, md5_raw);
    for (int i = 0; i < 16; ++i) {
        std::snprintf(out->md5 + i * 2, 3, "%02x", md5_raw[i]);
    }
    out->md5[32] = '\0';
    if (core_name) {
        std::snprintf(out->active_core, sizeof(out->active_core), "%s", core_name);
    }

    std::string ext = to_lower_ext(name_hint);
    std::string hint = name_hint ? name_hint : "";
    std::string lower_hint = hint;
    for (char& c : lower_hint) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));

    if (ext == ".st" || is_sufami_turbo_cart(data, size)) {
        out->platform = STORM_PLATFORM_SUFAMI_TURBO;
        out->hw_flags |= STORM_HW_SUFAMI;
        std::snprintf(out->region, sizeof(out->region), "JPN");
        if (size >= 0x30) {
            std::string t;
            for (int i = 0; i < 14; ++i) {
                char ch = static_cast<char>(data[0x10 + i]);
                if (ch >= 0x20 && ch < 0x7F) t.push_back(ch);
            }
            if (t.empty()) t = "Sufami Turbo";
            std::snprintf(out->title, sizeof(out->title), "%s", t.c_str());
        }
        return;
    }

    bool hirom = false;
    size_t hdr_off = find_snes_header_offset(data, size, &hirom);
    if (hdr_off + 0x40 <= size) {
        const uint8_t* h = data + hdr_off;
        int end = 21;
        while (end > 0 && (h[end - 1] == ' ' || h[end - 1] == 0)) --end;
        for (int i = 0; i < end && i < 21; ++i) {
            char ch = static_cast<char>(h[i]);
            out->title[i] = (ch >= 0x20 && ch < 0x7F) ? ch : ' ';
        }
        out->title[end] = '\0';

        uint8_t rom_type = h[0x16];
        uint8_t country = h[0x19];
        out->hw_flags = detect_snes_hw_flags(rom_type, hirom, country);

        if (country == 0x00) std::snprintf(out->region, sizeof(out->region), "JPN");
        else if (country == 0x01) std::snprintf(out->region, sizeof(out->region), "USA");
        else if ((country >= 0x02 && country <= 0x0C) || country == 0x11) std::snprintf(out->region, sizeof(out->region), "EUR");
        else std::snprintf(out->region, sizeof(out->region), "WW");

        if (h[0x1A] == 0x33 && hdr_off >= 0x10) {
            for (int i = 0; i < 4; ++i) {
                char gc = static_cast<char>(data[hdr_off - 14 + i]);
                if (std::isalnum(static_cast<unsigned char>(gc))) out->game_code[i] = gc;
            }
        }

        bool is_bsx = (ext == ".bs") ||
                      (size >= 0x8000u && is_bsx_header_at(data + 0x7FC0u, size - 0x7FC0u)) ||
                      (size >= 0x10000u && is_bsx_header_at(data + 0xFFC0u, size - 0xFFC0u));
        bool is_msu1 = (ext == ".msu") ||
                       (lower_hint.find("msu-1") != std::string::npos) ||
                       (lower_hint.find("msu1") != std::string::npos) ||
                       (!hint.empty() && file_exists_utf8(replace_ext(hint, ".msu").c_str()));
        bool is_nss = (ext == ".nss") ||
                      (lower_hint.find("nss") != std::string::npos) ||
                      (lower_hint.find("nintendo super system") != std::string::npos);

        if (is_msu1) {
            out->platform = STORM_PLATFORM_MSU1;
            out->hw_flags |= STORM_HW_MSU1;
        } else if (is_bsx) {
            out->platform = STORM_PLATFORM_SATELLAVIEW;
            out->hw_flags |= STORM_HW_BSX;
        } else if (is_nss) {
            out->platform = STORM_PLATFORM_NSS;
        } else if (country == 0x00) {
            out->platform = STORM_PLATFORM_SFC;
        } else {
            out->platform = STORM_PLATFORM_SNES;
        }
    } else if (ext == ".sfc" || ext == ".smc" || ext == ".swc" || ext == ".fig" || ext == ".mgd") {
        out->platform = STORM_PLATFORM_SNES;
        std::snprintf(out->region, sizeof(out->region), "WW");
    } else if (ext == ".bs") {
        out->platform = STORM_PLATFORM_SATELLAVIEW;
        out->hw_flags |= STORM_HW_BSX;
        std::snprintf(out->region, sizeof(out->region), "JPN");
    } else if (ext == ".msu") {
        out->platform = STORM_PLATFORM_MSU1;
        out->hw_flags |= STORM_HW_MSU1;
        std::snprintf(out->region, sizeof(out->region), "WW");
    }
}

struct CheatEntry {
    std::string name;
    std::string raw_code;
    int enabled = 1;
    std::vector<storm::NormalizedCheatLine> lines;
};

static constexpr uint16_t kPadBits[12] = {
    0, // STORM_KEY_B (bit 0) -> pad index 0
    1, // STORM_KEY_Y (bit 1)
    2, // STORM_KEY_SELECT
    3, // STORM_KEY_START
    4, // STORM_KEY_UP
    5, // STORM_KEY_DOWN
    6, // STORM_KEY_LEFT
    7, // STORM_KEY_RIGHT
    8, // STORM_KEY_A
    9, // STORM_KEY_X
    10,// STORM_KEY_L
    11,// STORM_KEY_R
};

static const char* kPadNames[12] = {
    "Joypad1 B", "Joypad1 Y", "Joypad1 Select", "Joypad1 Start",
    "Joypad1 Up", "Joypad1 Down", "Joypad1 Left", "Joypad1 Right",
    "Joypad1 A", "Joypad1 X", "Joypad1 L", "Joypad1 R"
};

static const char* kPad2Names[12] = {
    "Joypad2 B", "Joypad2 Y", "Joypad2 Select", "Joypad2 Start",
    "Joypad2 Up", "Joypad2 Down", "Joypad2 Left", "Joypad2 Right",
    "Joypad2 A", "Joypad2 X", "Joypad2 L", "Joypad2 R"
};

static int map_interp_to_snes9x(int mode) {
    switch (mode) {
        case STORM_AUDIO_INTERP_NEAREST:  return DSP_INTERPOLATION_NONE;
        case STORM_AUDIO_INTERP_LINEAR:   return DSP_INTERPOLATION_LINEAR;
        case STORM_AUDIO_INTERP_GAUSSIAN: return DSP_INTERPOLATION_GAUSSIAN;
        case STORM_AUDIO_INTERP_CUBIC:    return DSP_INTERPOLATION_CUBIC;
        case STORM_AUDIO_INTERP_SINC:     return DSP_INTERPOLATION_SINC;
        case STORM_AUDIO_INTERP_HERMITE:
        default:                          return DSP_INTERPOLATION_GAUSSIAN;
    }
}

} // namespace

struct StormSnesContext {
    mutable std::recursive_mutex core_mu;

    StormSnesConfig cfg{};
    StormSnesAudioConfig cached_audio_cfg{};
    StormSnesRomInfo rom_info{};

    std::vector<uint8_t> rom_data;
    std::string rom_virtual_name;

    bool rom_loaded = false;
    bool snes9x_initialized = false;

    std::vector<uint32_t> raw_rgba_fb;
    int video_w = 256;
    int video_h = 224;
    float video_fps = 60.098814f;
    std::vector<uint8_t> last_sram;

    std::atomic<uint32_t> key_mask_p1{0};
    std::atomic<uint32_t> key_mask_p2{0};
    std::atomic<float> fast_forward{1.0f};

    storm::VideoPostProcessor video_pp;
    storm::AudioDsp audio_dsp;
    storm::RewindRingBuffer rewind;
    storm::MemSearchSession mem_search;
    std::vector<CheatEntry> cheats;
    std::vector<uint8_t> runahead_state;
    std::vector<uint32_t> runahead_fb;
    int runahead_fb_w = 0;
    int runahead_fb_h = 0;
    bool has_runahead_fb = false;
    std::vector<uint8_t> scratch_state;
    std::vector<int16_t> scratch_audio;
    int upscale_scale = 1;
    int upscale_mode = STORM_UPSCALE_NONE;
    std::vector<uint32_t> pp_rgba_buf;
    std::vector<uint32_t> upscaled_rgba_buf;
    int cpu_overclock_pct = 100;
    int frame_skip = 0;
    int optimization_profile = STORM_OPT_BALANCED;
    bool user_rewind_custom = false;
    storm::StormCompiler compiler;
    uint32_t compiler_perf_sample_ctr = 0;
    bool hardcore_mode = false;
    storm::StormRaState* ra_state = nullptr;
    storm::StormNetplayTransport netplay{};
    storm::StormTripleBuffer<std::vector<uint32_t>> b2_triple_buf{};
};

// -----------------------------------------------------------------------------
// Snes9x Port Callbacks
// -----------------------------------------------------------------------------

bool8 S9xInitUpdate(void) {
    return TRUE;
}

bool8 S9xDeinitUpdate(int width, int height) {
    StormSnesContext* ctx = g_active_snes_ctx;
    if (!ctx || !GFX.Screen || width <= 0 || height <= 0) return TRUE;

    int overscan_offset = 0;
    if (ctx->cfg.overscan_crop != 0) {
        if (height > SNES_HEIGHT * 2) {
            overscan_offset = 14;
            height = SNES_HEIGHT * 2;
        } else if (height > SNES_HEIGHT && height != SNES_HEIGHT * 2) {
            overscan_offset = 7;
            height = SNES_HEIGHT;
        }
    } else {
        if (height > SNES_HEIGHT_EXTENDED) {
            if (height < SNES_HEIGHT_EXTENDED * 2) {
                overscan_offset = -16;
            }
            height = SNES_HEIGHT_EXTENDED * 2;
        } else {
            if (height < SNES_HEIGHT_EXTENDED) {
                overscan_offset = -8;
            }
            height = SNES_HEIGHT_EXTENDED;
        }
    }

    const int hires_blend = ctx->cfg.hires_blend;
    int out_w = width;
    const int stride16 = static_cast<int>(GFX.Pitch >> 1);
    const uint16_t* base = GFX.Screen + stride16 * overscan_offset;
    if (overscan_offset < 0) base = GFX.Screen;

    const uint32_t* lut = get_rgb565_to_rgba_lut();

    if (width == MAX_SNES_WIDTH && hires_blend == STORM_HIRES_BLEND_MERGE) {
        out_w = width >> 1;
        ctx->raw_rgba_fb.resize(static_cast<size_t>(out_w) * static_cast<size_t>(height));
        for (int y = 0; y < height; ++y) {
            const uint16_t* srow = base + static_cast<size_t>(y) * stride16;
            uint32_t* drow = ctx->raw_rgba_fb.data() + static_cast<size_t>(y) * out_w;
            for (int x = 0; x < out_w; ++x) {
                uint16_t p0 = srow[x * 2 + 0];
                uint16_t p1 = srow[x * 2 + 1];
                uint16_t avg = static_cast<uint16_t>(((p0 & p1) + (((p0 ^ p1) & 0xF7DEu) >> 1)));
                drow[x] = lut[avg];
            }
        }
    } else if (width == MAX_SNES_WIDTH && hires_blend == STORM_HIRES_BLEND_BLUR) {
        ctx->raw_rgba_fb.resize(static_cast<size_t>(width) * static_cast<size_t>(height));
        for (int y = 0; y < height; ++y) {
            const uint16_t* srow = base + static_cast<size_t>(y) * stride16;
            uint32_t* drow = ctx->raw_rgba_fb.data() + static_cast<size_t>(y) * width;
            uint16_t prev = 0;
            for (int x = 0; x < width; ++x) {
                uint16_t cur = srow[x];
                uint16_t avg = static_cast<uint16_t>(((prev & cur) + (((prev ^ cur) & 0xF7DEu) >> 1)));
                drow[x] = lut[avg];
                prev = cur;
            }
        }
    } else {
        ctx->raw_rgba_fb.resize(static_cast<size_t>(width) * static_cast<size_t>(height));
        for (int y = 0; y < height; ++y) {
            const uint16_t* srow = base + static_cast<size_t>(y) * stride16;
            uint32_t* drow = ctx->raw_rgba_fb.data() + static_cast<size_t>(y) * width;
            for (int x = 0; x < width; ++x) {
                drow[x] = lut[srow[x]];
            }
        }
    }

    ctx->video_w = out_w;
    ctx->video_h = height;
    ctx->video_fps = Settings.PAL ? static_cast<float>(PAL_PROGRESSIVE_FRAME_RATE) : static_cast<float>(NTSC_PROGRESSIVE_FRAME_RATE);
    return TRUE;
}

bool8 S9xContinueUpdate(int width, int height) {
    return S9xDeinitUpdate(width, height);
}

void S9xSyncSpeed(void) {
    StormSnesContext* ctx = g_active_snes_ctx;
    if (!ctx) {
        S9xClearSamples();
        return;
    }
    const int avail_samples = S9xGetSampleCount();
    if (avail_samples <= 0) return;

    ctx->scratch_audio.resize(static_cast<size_t>(avail_samples));
    S9xMixSamples(reinterpret_cast<uint8_t*>(ctx->scratch_audio.data()), avail_samples);
    const int frames = avail_samples >> 1;
    if (frames > 0 && IPPU.RenderThisFrame) {
        const double rate = Settings.SoundPlaybackRate > 0 ? static_cast<double>(Settings.SoundPlaybackRate) : 32040.0;
        ctx->audio_dsp.push_source_frames(ctx->scratch_audio.data(), frames, rate, ctx->cached_audio_cfg);
    }
}

void S9xParsePortConfig(ConfigFile&, int) {}
const char* S9xStringInput(const char* in) { return in; }

std::string S9xGetDirectory(enum s9x_getdirtype type) {
    switch (type) {
        case BIOS_DIR:
            return g_snes_bios_dir;
        default:
            return g_snes_rom_dir;
    }
}

void S9xInitInputDevices(void) {}
void S9xHandlePortCommand(s9xcommand_t, int16, int16) {}
bool S9xPollButton(uint32, bool*) { return false; }
bool S9xPollPointer(uint32, int16*, int16*) { return false; }
bool S9xPollAxis(uint32, int16*) { return false; }
void S9xToggleSoundChannel(int) {}
std::string S9xGetFilenameInc(std::string, enum s9x_getdirtype) { return ""; }
void S9xExtraUsage(void) {}
bool8 S9xOpenSoundDevice(void) { return TRUE; }
void S9xParseArg(char**, int&, int) {}
void S9xExit(void) {}
void S9xMessage(int, int, const char*) {}
void S9xAutoSaveSRAM(void) {}

bool8 S9xOpenSnapshotFile(const char* filepath, bool8 read_only, STREAM* file) {
    *file = OPEN_STREAM(filepath, read_only ? "rb" : "wb");
    return (*file != 0) ? TRUE : FALSE;
}

void S9xCloseSnapshotFile(STREAM file) {
    CLOSE_STREAM(file);
}

namespace {

static StormSnesAudioConfig make_audio_cfg(const StormSnesConfig& c) {
    StormSnesAudioConfig ac{};
    ac.highpass_mode = c.audio_highpass_mode;
    ac.interp_mode = c.audio_interp_mode;
    for (int i = 0; i < 8; ++i) ac.channel_volumes[i] = c.channel_volumes[i];
    ac.master_volume = c.master_volume;
    ac.msu1_volume = c.msu1_volume;
    ac.dynamic_rate_control = c.dynamic_rate_control;
    ac.drc_max_skew = c.drc_max_skew;
    ac.target_sample_rate = 48000;
    return ac;
}

static void apply_compiler_and_settings(StormSnesContext* ctx) {
    if (!ctx->snes9x_initialized) return;

    const int mode = ctx->compiler.enabled() ? ctx->compiler.mode() : STORM_COMPILER_COMPATIBILITY;

    // Region override
    if (ctx->cfg.region_override == STORM_REGION_NTSC) {
        Settings.ForceNTSC = TRUE;
        Settings.ForcePAL = FALSE;
    } else if (ctx->cfg.region_override == STORM_REGION_PAL) {
        Settings.ForceNTSC = FALSE;
        Settings.ForcePAL = TRUE;
    } else {
        Settings.ForceNTSC = FALSE;
        Settings.ForcePAL = FALSE;
    }

    // 5-profile STORM COMPILER tuning + user overrides
    int sfx_pct = ctx->cfg.superfx_overclock_pct;
    bool reduce_slowdown = (ctx->cfg.reduce_slowdown != 0);
    int interp = ctx->cfg.audio_interp_mode;

    if (mode == STORM_COMPILER_COMPATIBILITY) {
        sfx_pct = 100;
        reduce_slowdown = false;
        if (interp == STORM_AUDIO_INTERP_SINC) interp = STORM_AUDIO_INTERP_GAUSSIAN;
    } else if (mode == STORM_COMPILER_PERFORMANCE) {
        if (sfx_pct <= 100) sfx_pct = 150;
        reduce_slowdown = true;
    } else if (mode == STORM_COMPILER_ULTRA) {
        if (sfx_pct <= 100) sfx_pct = 200;
        reduce_slowdown = true;
    }

    if (ctx->hardcore_mode) {
        sfx_pct = 100;
        reduce_slowdown = false;
    }

    Settings.SuperFXClockMultiplier = static_cast<uint32>(std::clamp(sfx_pct, 50, 400));
    if (reduce_slowdown) {
        Settings.OneClockCycle = 4;
        Settings.OneSlowClockCycle = 5;
        Settings.TwoClockCycles = 6;
        Settings.MaxSpriteTilesPerLine = 128;
    } else {
        Settings.OneClockCycle = 6;
        Settings.OneSlowClockCycle = 8;
        Settings.TwoClockCycles = 12;
        Settings.MaxSpriteTilesPerLine = 34;
    }

    Settings.InterpolationMethod = map_interp_to_snes9x(interp);
    Settings.Mute = (ctx->cfg.master_volume <= 0.001f) ? TRUE : FALSE;

    uint8_t voice_mask = 0;
    for (int ch = 0; ch < 8; ++ch) {
        if (ctx->cfg.channel_volumes[ch] > 0.01f) {
            voice_mask |= static_cast<uint8_t>(1u << ch);
        }
    }
    S9xSetSoundControl(voice_mask);
}

static void rebind_fastmem(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->compiler.fastmem().invalidate();
    if (!ctx->rom_loaded) return;
    ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_0, Memory.RAM, sizeof(Memory.RAM));
    const size_t sram_sz = Memory.SRAMSize ? std::min<size_t>((1u << (Memory.SRAMSize + 3)) * 128u, 0x80000u) : 0u;
    if (sram_sz > 0 && Memory.SRAM) {
        ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_1, Memory.SRAM, sram_sz);
    }
    ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_2, Memory.VRAM, sizeof(Memory.VRAM));
    if (Memory.FillRAM && Settings.SA1) {
        ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_3, Memory.FillRAM + 0x3000, 0x800);
    }
    if (Memory.ROM && Memory.CalculatedSize > 0) {
        ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_4, Memory.ROM, Memory.CalculatedSize);
    }
}

static void rebuild_cheats_on_core(StormSnesContext* ctx) {
    if (!ctx->rom_loaded) return;
    S9xDeleteCheats();
    for (const auto& c : ctx->cheats) {
        if (!c.enabled) continue;
        for (const auto& ln : c.lines) {
            int idx = S9xAddCheatGroup(c.name, ln.code);
            if (idx >= 0) {
                S9xEnableCheatGroup(static_cast<uint32>(idx));
            }
        }
    }
    S9xCheatsEnable();
}

static void map_snes_controls() {
    S9xUnmapAllControls();
    for (int i = 0; i < 12; ++i) {
        S9xMapButton((1u << 4) | kPadBits[i], S9xGetCommandT(kPadNames[i]), false);
        S9xMapButton((2u << 4) | kPadBits[i], S9xGetCommandT(kPad2Names[i]), false);
    }
}

static void unload_active_core(StormSnesContext* ctx) {
    ctx->compiler.fastmem().invalidate();
    if (ctx->snes9x_initialized) {
        std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
        if (g_active_snes_ctx == ctx) {
            S9xDeinitAPU();
            Memory.Deinit();
            S9xGraphicsDeinit();
            S9xUnmapAllControls();
            g_active_snes_ctx = nullptr;
        }
        ctx->snes9x_initialized = false;
    }
    ctx->rom_loaded = false;
    ctx->video_pp.reset();
    ctx->audio_dsp.reset();
    ctx->rewind.reset();
    ctx->last_sram.clear();
    ctx->raw_rgba_fb.clear();
}

static int init_core_with_loaded_rom(StormSnesContext* ctx) {
    if (ctx->rom_data.empty()) return -1;

    fill_rom_info_from_buffer(ctx->rom_data.data(), ctx->rom_data.size(),
                              ctx->rom_virtual_name.c_str(), STORM_CORE_BRAND_NAME, &ctx->rom_info);
    if (ctx->rom_info.platform == STORM_PLATFORM_NONE) return -1;

    std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
    g_active_snes_ctx = ctx;

    if (!ctx->rom_virtual_name.empty()) {
        g_snes_rom_dir = extract_dir(ctx->rom_virtual_name.c_str());
    } else {
        g_snes_rom_dir = ".";
    }
    if (ctx->cfg.bsx_bios_path[0]) {
        g_snes_bios_dir = extract_dir(ctx->cfg.bsx_bios_path);
    } else if (ctx->cfg.sufami_bios_path[0]) {
        g_snes_bios_dir = extract_dir(ctx->cfg.sufami_bios_path);
    } else {
        g_snes_bios_dir = g_snes_rom_dir;
    }

    std::memset(&Settings, 0, sizeof(Settings));
    Settings.MouseMaster = TRUE;
    Settings.SuperScopeMaster = TRUE;
    Settings.JustifierMaster = TRUE;
    Settings.MultiPlayer5Master = TRUE;
    Settings.MacsRifleMaster = TRUE;
    Settings.FrameTimePAL = 20000;
    Settings.FrameTimeNTSC = 16667;
    Settings.SixteenBitSound = TRUE;
    Settings.Stereo = TRUE;
    Settings.SoundPlaybackRate = 32040;
    Settings.SoundInputRate = 32040;
    Settings.Transparency = TRUE;
    Settings.AutoDisplayMessages = FALSE;
    Settings.InitialInfoStringTimeout = 0;
    Settings.HDMATimingHack = 100;
    Settings.BlockInvalidVRAMAccessMaster = TRUE;
    Settings.SeparateEchoBuffer = FALSE;
    Settings.AutoSaveDelay = 1;
    Settings.DontSaveOopsSnapshot = TRUE;
    Settings.ApplyCheats = TRUE;
    Settings.InterpolationMethod = map_interp_to_snes9x(ctx->cfg.audio_interp_mode);
    Settings.SuperFXClockMultiplier = 100;
    Settings.OneClockCycle = 6;
    Settings.OneSlowClockCycle = 8;
    Settings.TwoClockCycles = 12;
    Settings.MaxSpriteTilesPerLine = 34;

    CPU.Flags = 0;

    if (!Memory.Init() || !S9xInitAPU()) {
        Memory.Deinit();
        S9xDeinitAPU();
        g_active_snes_ctx = nullptr;
        return -1;
    }

    S9xInitSound(32);
    S9xSetSoundMute(FALSE);
    S9xSetSamplesAvailableCallback(nullptr, nullptr);
    S9xGraphicsInit();
    S9xInitInputDevices();
    S9xSetController(0, CTL_JOYPAD, 0, 0, 0, 0);
    S9xSetController(1, CTL_JOYPAD, 1, 0, 0, 0);
    map_snes_controls();

    bool loaded = false;
    const uint8_t* ptr = ctx->rom_data.data();
    size_t sz = ctx->rom_data.size();
    const size_t skip = ((sz % 0x2000u) == 512u) ? 512u : 0u;

    if (ctx->rom_info.platform == STORM_PLATFORM_SUFAMI_TURBO) {
        std::vector<uint8_t> bios;
        std::string st_path = ctx->cfg.sufami_bios_path[0] ? std::string(ctx->cfg.sufami_bios_path) : (g_snes_bios_dir + "/STBIOS.bin");
        if (read_file_bytes(st_path.c_str(), bios) && bios.size() >= 0x40000u) {
            std::vector<uint8_t> slot_b;
            if (ctx->cfg.sufami_slot_b_path[0]) {
                read_file_bytes(ctx->cfg.sufami_slot_b_path, slot_b);
            }
            loaded = Memory.LoadMultiCartMem(ptr + skip, static_cast<uint32>(sz - skip),
                                             slot_b.empty() ? nullptr : slot_b.data(),
                                             static_cast<uint32>(slot_b.size()),
                                             bios.data(), 0x40000u) != FALSE;
        }
    } else if (ctx->rom_info.platform == STORM_PLATFORM_SATELLAVIEW) {
        std::vector<uint8_t> bios;
        std::string bsx_path = ctx->cfg.bsx_bios_path[0] ? std::string(ctx->cfg.bsx_bios_path) : (g_snes_bios_dir + "/BS-X.bin");
        if (read_file_bytes(bsx_path.c_str(), bios) && bios.size() >= 0x100000u) {
            loaded = Memory.LoadMultiCartMem(bios.data(), 0x100000u,
                                             ptr + skip, static_cast<uint32>(sz - skip),
                                             nullptr, 0) != FALSE;
        }
    }

    if (!loaded) {
        const char* hint = ctx->rom_virtual_name.empty() ? nullptr : ctx->rom_virtual_name.c_str();
        loaded = Memory.LoadROMMem(ptr, static_cast<uint32>(sz), hint) != FALSE;
    }

    if (!loaded) {
        S9xDeinitAPU();
        Memory.Deinit();
        S9xGraphicsDeinit();
        g_active_snes_ctx = nullptr;
        return -1;
    }

    Memory.ClearSRAM();
    ctx->snes9x_initialized = true;
    ctx->rom_loaded = true;
    ctx->video_w = SNES_WIDTH;
    ctx->video_h = ctx->cfg.overscan_crop ? SNES_HEIGHT : SNES_HEIGHT_EXTENDED;
    ctx->video_fps = Settings.PAL ? static_cast<float>(PAL_PROGRESSIVE_FRAME_RATE) : static_cast<float>(NTSC_PROGRESSIVE_FRAME_RATE);
    ctx->raw_rgba_fb.assign(static_cast<size_t>(ctx->video_w) * static_cast<size_t>(ctx->video_h), 0xFF000000u);

    if (Settings.MSU1) ctx->rom_info.hw_flags |= STORM_HW_MSU1;
    if (Settings.SuperFX) ctx->rom_info.hw_flags |= STORM_HW_SUPERFX;
    if (Settings.SA1) ctx->rom_info.hw_flags |= STORM_HW_SA1;
    if (Settings.C4) ctx->rom_info.hw_flags |= STORM_HW_CX4;
    if (Settings.SDD1) ctx->rom_info.hw_flags |= STORM_HW_SDD1;
    if (Settings.SPC7110) ctx->rom_info.hw_flags |= STORM_HW_SPC7110;
    if (Settings.DSP) ctx->rom_info.hw_flags |= STORM_HW_DSP;
    if (Settings.OBC1) ctx->rom_info.hw_flags |= STORM_HW_OBC1;
    if (Settings.BS) ctx->rom_info.hw_flags |= STORM_HW_BSX;

    apply_compiler_and_settings(ctx);
    ctx->compiler.reset_session_stats();
    rebind_fastmem(ctx);
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode,
                          ctx->cfg.rewind_buffer_mb,
                          ctx->cfg.rewind_interval);
    ctx->rewind.reset();
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
    rebuild_cheats_on_core(ctx);
    return 0;
}

static bool save_raw_state(StormSnesContext* ctx, std::vector<uint8_t>& out) {
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return false;
    uint32 sz = S9xFreezeSize();
    if (sz == 0) return false;
    out.resize(sz);
    return S9xFreezeGameMem(out.data(), sz) != FALSE;
}

static bool load_raw_state(StormSnesContext* ctx, const uint8_t* data, size_t size) {
    if (!ctx->rom_loaded || !ctx->snes9x_initialized || !data || size == 0) return false;
    return S9xUnfreezeGameMem(data, static_cast<uint32>(size)) == SUCCESS;
}

static void report_snes_buttons(StormSnesContext* ctx) {
    uint32_t m1 = ctx->key_mask_p1.load(std::memory_order_acquire);
    uint32_t m2 = ctx->key_mask_p2.load(std::memory_order_acquire);
    for (int i = 0; i < 12; ++i) {
        S9xReportButton((1u << 4) | kPadBits[i], (m1 & (1u << i)) != 0);
        S9xReportButton((2u << 4) | kPadBits[i], (m2 & (1u << i)) != 0);
    }
}

static void run_single_core_frame(StormSnesContext* ctx, bool render_video) {
    if (!ctx->snes9x_initialized) return;
    std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
    g_active_snes_ctx = ctx;
    IPPU.RenderThisFrame = render_video ? TRUE : FALSE;
    report_snes_buttons(ctx);
    S9xMainLoop();
}

static size_t get_sram_byte_size() {
    if (!Memory.SRAMSize) return 0;
    size_t sz = static_cast<size_t>((1u << (Memory.SRAMSize + 3)) * 128u);
    return std::min<size_t>(sz, 0x80000u);
}

} // namespace

extern "C" {

STORM_SNES_API const char* storm_snes_version(void) {
    return STORM_SNES_VERSION_STRING;
}

STORM_SNES_API void storm_snes_get_default_config(StormSnesConfig* out_cfg) {
    if (!out_cfg) return;
    std::memset(out_cfg, 0, sizeof(*out_cfg));
    out_cfg->region_override = STORM_REGION_AUTO;
    out_cfg->overscan_crop = 1;
    out_cfg->hires_blend = STORM_HIRES_BLEND_OFF;
    out_cfg->superfx_overclock_pct = 100;
    out_cfg->reduce_slowdown = 0;
    out_cfg->color_correction_mode = STORM_COLOR_CORRECTION_DISABLED;
    out_cfg->video_filter = STORM_VIDEO_FILTER_NEAREST;
    out_cfg->audio_highpass_mode = STORM_AUDIO_HIGHPASS_ACCURATE;
    out_cfg->audio_interp_mode = STORM_AUDIO_INTERP_GAUSSIAN;
    for (int i = 0; i < 8; ++i) out_cfg->channel_volumes[i] = 1.0f;
    out_cfg->master_volume = 1.0f;
    out_cfg->msu1_volume = 1.0f;
    out_cfg->run_ahead_frames = 0;
    out_cfg->rewind_enabled = 1;
    out_cfg->rewind_buffer_mb = 16;
    out_cfg->rewind_interval = 1;
    out_cfg->dynamic_rate_control = 1;
    out_cfg->drc_max_skew = 0.005f;
}

STORM_SNES_API StormSnesContext* storm_snes_create(void) {
    auto* ctx = new StormSnesContext();
    storm_snes_get_default_config(&ctx->cfg);
    ctx->cached_audio_cfg = make_audio_cfg(ctx->cfg);
    ctx->scratch_audio.reserve(4096 * 2);
    ctx->ra_state = storm::ra_create();
    return ctx;
}

STORM_SNES_API void storm_snes_destroy(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->netplay.stop();
    {
        std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
        unload_active_core(ctx);
        storm::ra_destroy(ctx->ra_state);
        ctx->ra_state = nullptr;
    }
    delete ctx;
}

STORM_SNES_API void storm_snes_reset(StormSnesContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return;
    ctx->has_runahead_fb = false;
    {
        std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
        g_active_snes_ctx = ctx;
        S9xSoftReset();
    }
    rebind_fastmem(ctx);
    ctx->rewind.reset();
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
    storm_snes_ra_reset(ctx);
}

STORM_SNES_API int storm_snes_set_config(StormSnesContext* ctx, const StormSnesConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg = *cfg;
    ctx->cached_audio_cfg = make_audio_cfg(ctx->cfg);
    ctx->audio_dsp.set_muted(ctx->cfg.master_volume <= 0.001f);
    ctx->cfg.run_ahead_frames = std::clamp(ctx->cfg.run_ahead_frames, 0, 2);
    ctx->user_rewind_custom = (cfg->rewind_buffer_mb != 16 || cfg->rewind_interval != 1);
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode,
                          ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
    return 0;
}

STORM_SNES_API int storm_snes_set_audio_config(StormSnesContext* ctx, const StormSnesAudioConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg.audio_highpass_mode = cfg->highpass_mode;
    ctx->cfg.audio_interp_mode = cfg->interp_mode;
    for (int i = 0; i < 8; ++i) ctx->cfg.channel_volumes[i] = cfg->channel_volumes[i];
    ctx->cfg.master_volume = cfg->master_volume;
    ctx->cfg.msu1_volume = cfg->msu1_volume;
    ctx->cfg.dynamic_rate_control = cfg->dynamic_rate_control;
    ctx->cfg.drc_max_skew = cfg->drc_max_skew;
    ctx->cached_audio_cfg = make_audio_cfg(ctx->cfg);
    ctx->audio_dsp.set_muted(ctx->cfg.master_volume <= 0.001f);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
    return 0;
}

STORM_SNES_API int storm_snes_load_rom_file(StormSnesContext* ctx, const char* rom_path) {
    if (!ctx || !rom_path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::vector<uint8_t> bytes;
    if (!read_file_bytes(rom_path, bytes)) return -1;
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    ctx->rom_data = std::move(bytes);
    ctx->rom_virtual_name = rom_path;
    return init_core_with_loaded_rom(ctx);
}

STORM_SNES_API int storm_snes_load_rom_buffer(StormSnesContext* ctx, const void* data, size_t size, const char* virtual_name) {
    if (!ctx || !data || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    const uint8_t* ptr = static_cast<const uint8_t*>(data);
    ctx->rom_data.assign(ptr, ptr + size);
    ctx->rom_virtual_name = virtual_name ? virtual_name : "";
    return init_core_with_loaded_rom(ctx);
}

STORM_SNES_API void storm_snes_unload_rom(StormSnesContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    storm_snes_ra_clear_all(ctx);
    ctx->rom_data.clear();
    ctx->rom_virtual_name.clear();
    std::memset(&ctx->rom_info, 0, sizeof(ctx->rom_info));
}

STORM_SNES_API int storm_snes_inspect_rom_file(const char* rom_path, StormSnesRomInfo* out_info) {
    if (!rom_path || !out_info) return -1;
    std::vector<uint8_t> bytes;
    if (!read_file_bytes(rom_path, bytes)) return -1;
    fill_rom_info_from_buffer(bytes.data(), bytes.size(), rom_path, STORM_CORE_BRAND_NAME, out_info);
    return out_info->platform == STORM_PLATFORM_NONE ? -1 : 0;
}

STORM_SNES_API int storm_snes_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormSnesRomInfo* out_info) {
    if (!data || size == 0 || !out_info) return -1;
    fill_rom_info_from_buffer(static_cast<const uint8_t*>(data), size, virtual_name, STORM_CORE_BRAND_NAME, out_info);
    return out_info->platform == STORM_PLATFORM_NONE ? -1 : 0;
}

STORM_SNES_API int storm_snes_get_rom_info(const StormSnesContext* ctx, StormSnesRomInfo* out_info) {
    if (!ctx || !out_info) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    *out_info = ctx->rom_info;
    return 0;
}

STORM_SNES_API int storm_snes_apply_patch_file(StormSnesContext* ctx, const char* patch_path) {
    if (!ctx || !patch_path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> patch;
    if (!read_file_bytes(patch_path, patch)) return -1;
    std::vector<uint8_t> patched;
    if (!storm::apply_soft_patch(ctx->rom_data.data(), ctx->rom_data.size(),
                                 patch.data(), patch.size(), patched)) {
        return -1;
    }
    std::string vname = ctx->rom_virtual_name;
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    ctx->rom_data = std::move(patched);
    ctx->rom_virtual_name = std::move(vname);
    return init_core_with_loaded_rom(ctx);
}

STORM_SNES_API int storm_snes_apply_patch_buffer(const void* rom_data, size_t rom_size,
                                                 const void* patch_data, size_t patch_size,
                                                 uint8_t** out_patched, size_t* out_size) {
    if (!rom_data || !patch_data || !out_patched || !out_size) return -1;
    std::vector<uint8_t> patched;
    if (!storm::apply_soft_patch(static_cast<const uint8_t*>(rom_data), rom_size,
                                 static_cast<const uint8_t*>(patch_data), patch_size, patched)) {
        return -1;
    }
    uint8_t* buf = static_cast<uint8_t*>(std::malloc(patched.size()));
    if (!buf) return -1;
    std::memcpy(buf, patched.data(), patched.size());
    *out_patched = buf;
    *out_size = patched.size();
    return 0;
}

STORM_SNES_API void storm_snes_free_buffer(void* ptr) {
    std::free(ptr);
}

STORM_SNES_API void storm_snes_set_keys(StormSnesContext* ctx, uint32_t mask) {
    if (!ctx) return;
    ctx->key_mask_p1.store(mask, std::memory_order_release);
}

STORM_SNES_API void storm_snes_set_port_keys(StormSnesContext* ctx, int port, uint32_t mask) {
    if (!ctx) return;
    if (port == 1) ctx->key_mask_p2.store(mask, std::memory_order_release);
    else ctx->key_mask_p1.store(mask, std::memory_order_release);
}

STORM_SNES_API int storm_snes_run_frame(StormSnesContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;

    ctx->audio_dsp.set_rewind_active(false);
    const bool sample_timing = ((ctx->compiler_perf_sample_ctr++ & 3u) == 0u);
    const auto t0 = sample_timing ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};

    ctx->has_runahead_fb = false;
    bool captured_runahead_state = false;
    const float ff = ctx->fast_forward.load(std::memory_order_acquire);
    const int ahead = (ff > 1.05f) ? 0 : std::clamp(ctx->cfg.run_ahead_frames, 0, 2);

    if (ahead == 0) {
        run_single_core_frame(ctx, true);
    } else {
        run_single_core_frame(ctx, true);
        if (save_raw_state(ctx, ctx->runahead_state)) {
            captured_runahead_state = true;
            for (int i = 0; i < ahead; ++i) {
                run_single_core_frame(ctx, i == ahead - 1);
            }
            if (!ctx->raw_rgba_fb.empty() && ctx->video_w > 0 && ctx->video_h > 0) {
                ctx->runahead_fb = ctx->raw_rgba_fb;
                ctx->runahead_fb_w = ctx->video_w;
                ctx->runahead_fb_h = ctx->video_h;
                ctx->has_runahead_fb = true;
            }
            load_raw_state(ctx, ctx->runahead_state.data(), ctx->runahead_state.size());
        }
    }

    if (!ctx->hardcore_mode && ctx->rewind.should_capture_frame()) {
        const bool use_simd = ctx->compiler.simd_active();
        uint64_t scanned_blocks = 0;
        if (captured_runahead_state) {
            ctx->rewind.push_state(ctx->runahead_state.data(), ctx->runahead_state.size(), use_simd, &scanned_blocks);
        } else if (save_raw_state(ctx, ctx->scratch_state)) {
            ctx->rewind.push_state(ctx->scratch_state.data(), ctx->scratch_state.size(), use_simd, &scanned_blocks);
        }
        if (scanned_blocks > 0) {
            ctx->compiler.record_rewind_blocks(scanned_blocks);
        }
    }

    storm::ra_do_frame(ctx->ra_state, ctx);

    if (sample_timing) {
        const auto dt = std::chrono::duration<double, std::micro>(std::chrono::steady_clock::now() - t0).count();
        ctx->compiler.record_frame_time_us(dt);
    }
    return 0;
}

STORM_SNES_API void storm_snes_set_fast_forward(StormSnesContext* ctx, float mult) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!std::isfinite(mult)) mult = 1.0f;
    if (ctx->hardcore_mode && mult < 1.0f) mult = 1.0f;
    const float clamped = std::clamp(mult, 0.25f, 16.0f);
    ctx->fast_forward.store(clamped, std::memory_order_release);
    ctx->audio_dsp.set_fast_forward_mult(clamped);
}

STORM_SNES_API int storm_snes_get_video_info(const StormSnesContext* ctx, int* out_w, int* out_h, float* out_fps) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    if (out_w) *out_w = (ctx->has_runahead_fb && ctx->runahead_fb_w > 0) ? ctx->runahead_fb_w : ctx->video_w;
    if (out_h) *out_h = (ctx->has_runahead_fb && ctx->runahead_fb_h > 0) ? ctx->runahead_fb_h : ctx->video_h;
    if (out_fps) *out_fps = ctx->video_fps;
    return 0;
}

STORM_SNES_API int storm_snes_get_raw_frame_rgba(const StormSnesContext* ctx, const uint32_t** out_ptr, int* out_w, int* out_h) {
    if (!ctx || !out_ptr) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    if (ctx->has_runahead_fb && !ctx->runahead_fb.empty()) {
        if (out_w) *out_w = ctx->runahead_fb_w;
        if (out_h) *out_h = ctx->runahead_fb_h;
        *out_ptr = ctx->runahead_fb.data();
        return 0;
    }
    if (ctx->raw_rgba_fb.empty()) return -1;
    if (out_w) *out_w = ctx->video_w;
    if (out_h) *out_h = ctx->video_h;
    *out_ptr = ctx->raw_rgba_fb.data();
    return 0;
}

STORM_SNES_API int storm_snes_copy_frame(StormSnesContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format) {
    if (!ctx || !dst) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    const uint32_t* raw = nullptr;
    int w = 0, h = 0;
    if (storm_snes_get_raw_frame_rgba(ctx, &raw, &w, &h) != 0 || !raw) return -1;
    const bool use_simd = ctx->compiler.simd_active();
    ctx->video_pp.process_frame(raw, w, h, ctx->cfg.color_correction_mode,
                                ctx->cfg.video_filter, dst, dst_stride_px, pixel_format, use_simd);
    if (use_simd) ctx->compiler.record_simd_frame();
    return 0;
}

STORM_SNES_API int storm_snes_read_audio(StormSnesContext* ctx, int16_t* dst_interleaved, int max_frames) {
    if (!ctx || !dst_interleaved || max_frames <= 0) return 0;
    return ctx->audio_dsp.read_frames(dst_interleaved, max_frames);
}

STORM_SNES_API void storm_snes_set_audio_buffer_level(StormSnesContext* ctx, float fill_ratio) {
    if (!ctx) return;
    ctx->audio_dsp.set_external_fill_ratio(fill_ratio);
}

STORM_SNES_API void storm_snes_set_rewind_active(StormSnesContext* ctx, int active) {
    if (!ctx) return;
    ctx->audio_dsp.set_rewind_active(active != 0);
    if (active != 0) ctx->audio_dsp.flush_rewind_audio();
}

STORM_SNES_API void storm_snes_flush_rewind_audio(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->audio_dsp.flush_rewind_audio();
}

STORM_SNES_API int storm_snes_save_state_buffer(StormSnesContext* ctx, void* dst, size_t capacity, size_t* out_size) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> tmp;
    if (!save_raw_state(ctx, tmp)) return -1;
    if (out_size) *out_size = tmp.size();
    if (!dst) return 0;
    if (capacity < tmp.size()) return -1;
    std::memcpy(dst, tmp.data(), tmp.size());
    return 0;
}

STORM_SNES_API int storm_snes_load_state_buffer(StormSnesContext* ctx, const void* src, size_t size) {
    if (!ctx || !src || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    ctx->has_runahead_fb = false;
    bool ok = load_raw_state(ctx, static_cast<const uint8_t*>(src), size);
    if (ok) {
        rebind_fastmem(ctx);
        ctx->audio_dsp.clear_ring();
    }
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_save_state_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> tmp;
    if (!save_raw_state(ctx, tmp)) return -1;
    return write_file_bytes(path, tmp.data(), tmp.size()) ? 0 : -1;
}

STORM_SNES_API int storm_snes_load_state_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> tmp;
    if (!read_file_bytes(path, tmp)) return -1;
    ctx->has_runahead_fb = false;
    bool ok = load_raw_state(ctx, tmp.data(), tmp.size());
    if (ok) {
        rebind_fastmem(ctx);
        ctx->audio_dsp.clear_ring();
    }
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_save_sram_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;
    size_t sz = get_sram_byte_size();
    if (sz == 0 || !Memory.SRAM) return 0;
    bool ok = write_file_bytes(path, Memory.SRAM, sz);
    if (ok) {
        ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + sz);
    }
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_load_sram_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;
    size_t sz = get_sram_byte_size();
    if (sz == 0 || !Memory.SRAM) return 0;
    std::vector<uint8_t> sram;
    if (!read_file_bytes(path, sram)) return -1;
    size_t n = std::min(sz, sram.size());
    std::memcpy(Memory.SRAM, sram.data(), n);
    ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + sz);
    rebind_fastmem(ctx);
    return 0;
}

STORM_SNES_API int storm_snes_is_sram_dirty(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return 0;
    size_t sz = get_sram_byte_size();
    if (sz == 0 || !Memory.SRAM) return 0;
    if (ctx->last_sram.empty()) {
        for (size_t i = 0; i < sz; ++i) {
            if (Memory.SRAM[i] != 0x00 && Memory.SRAM[i] != 0xFF) return 1;
        }
        return 0;
    }
    if (ctx->last_sram.size() != sz) return 1;
    return std::memcmp(ctx->last_sram.data(), Memory.SRAM, sz) != 0 ? 1 : 0;
}

STORM_SNES_API int storm_snes_rewind_step(StormSnesContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    ctx->audio_dsp.set_rewind_active(true);
    ctx->audio_dsp.flush_rewind_audio();
    if (!ctx->rewind.pop_state(ctx->scratch_state, ctx->compiler.simd_active())) return -1;
    ctx->has_runahead_fb = false;
    bool ok = load_raw_state(ctx, ctx->scratch_state.data(), ctx->scratch_state.size());
    if (ok) rebind_fastmem(ctx);
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_rewind_available_frames(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    return ctx->rewind.available_frames();
}

STORM_SNES_API void storm_snes_cheats_clear(StormSnesContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cheats.clear();
    rebuild_cheats_on_core(ctx);
}

STORM_SNES_API int storm_snes_cheat_add(StormSnesContext* ctx, const char* name, const char* code, int enabled) {
    if (!ctx || !code) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    CheatEntry entry;
    entry.name = name ? name : "Cheat";
    entry.raw_code = code;
    entry.enabled = enabled ? 1 : 0;
    entry.lines = storm::parse_and_normalize_cheat_lines(code);
    if (entry.lines.empty()) return -1;
    ctx->cheats.push_back(std::move(entry));
    rebuild_cheats_on_core(ctx);
    return 0;
}

STORM_SNES_API size_t storm_snes_read_memory(const StormSnesContext* ctx, int region, uint32_t addr, uint8_t* dst, size_t len) {
    if (!ctx || !dst || len == 0) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return 0;

    const uint8_t* base = nullptr;
    size_t blk_size = 0;
    int fast_slot = -1;

    switch (region) {
        case STORM_MEM_WRAM:
            base = Memory.RAM;
            blk_size = sizeof(Memory.RAM);
            fast_slot = storm::FASTMEM_SLOT_0;
            break;
        case STORM_MEM_CART_RAM:
            base = Memory.SRAM;
            blk_size = get_sram_byte_size();
            fast_slot = storm::FASTMEM_SLOT_1;
            break;
        case STORM_MEM_VRAM:
            base = Memory.VRAM;
            blk_size = sizeof(Memory.VRAM);
            fast_slot = storm::FASTMEM_SLOT_2;
            break;
        case STORM_MEM_IRAM:
            if (Memory.FillRAM && Settings.SA1) {
                base = Memory.FillRAM + 0x3000;
                blk_size = 0x800;
                fast_slot = storm::FASTMEM_SLOT_3;
            }
            break;
        case STORM_MEM_CART_ROM:
            base = Memory.ROM;
            blk_size = Memory.CalculatedSize;
            fast_slot = storm::FASTMEM_SLOT_4;
            break;
        case STORM_MEM_OAM:
            base = PPU.OAMData;
            blk_size = sizeof(PPU.OAMData);
            break;
        case STORM_MEM_CGRAM:
            base = reinterpret_cast<const uint8_t*>(PPU.CGDATA);
            blk_size = sizeof(PPU.CGDATA);
            break;
        case STORM_MEM_APU_RAM:
            base = SNES::smp.apuram;
            blk_size = 65536;
            break;
        case STORM_MEM_SYSTEM_BUS:
        default:
            base = Memory.RAM;
            blk_size = sizeof(Memory.RAM);
            break;
    }

    if (ctx->compiler.enabled() && fast_slot >= 0) {
        size_t copied = 0;
        if (ctx->compiler.fastmem().try_read(fast_slot, addr, dst, len, &copied)) {
            return copied;
        }
    }

    if (!base || addr >= blk_size) return 0;
    size_t to_copy = std::min(len, blk_size - addr);
    std::memcpy(dst, base + addr, to_copy);
    return to_copy;
}

STORM_SNES_API int storm_snes_write_memory(StormSnesContext* ctx, int region, uint32_t addr, const uint8_t* src, size_t len) {
    if (!ctx || !src || len == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;

    uint8_t* base = nullptr;
    size_t blk_size = 0;

    switch (region) {
        case STORM_MEM_WRAM:     base = Memory.RAM; blk_size = sizeof(Memory.RAM); break;
        case STORM_MEM_CART_RAM: base = Memory.SRAM; blk_size = get_sram_byte_size(); break;
        case STORM_MEM_VRAM:     base = Memory.VRAM; blk_size = sizeof(Memory.VRAM); break;
        case STORM_MEM_IRAM:     if (Memory.FillRAM && Settings.SA1) { base = Memory.FillRAM + 0x3000; blk_size = 0x800; } break;
        case STORM_MEM_OAM:      base = PPU.OAMData; blk_size = sizeof(PPU.OAMData); break;
        case STORM_MEM_APU_RAM:  base = SNES::smp.apuram; blk_size = 65536; break;
        default:                 base = Memory.RAM; blk_size = sizeof(Memory.RAM); break;
    }

    if (!base || addr >= blk_size) return -1;
    size_t to_copy = std::min(len, blk_size - addr);
    std::memcpy(base + addr, src, to_copy);
    return 0;
}

STORM_SNES_API int storm_snes_compute_ra_hash(const char* rom_path, int platform, char* out_hash_33) {
    (void)platform;
    if (!rom_path || !out_hash_33) return -1;
    std::vector<uint8_t> bytes;
    if (!read_file_bytes(rom_path, bytes)) return -1;
    return storm_snes_compute_ra_hash_buffer(bytes.data(), bytes.size(), platform, out_hash_33);
}

STORM_SNES_API int storm_snes_compute_ra_hash_buffer(const void* data, size_t size, int platform, char* out_hash_33) {
    (void)platform;
    if (!data || size == 0 || !out_hash_33) return -1;
    return rc_hash_generate_from_buffer(out_hash_33, RC_CONSOLE_SUPER_NINTENDO,
                                        static_cast<const uint8_t*>(data), size) ? 0 : -1;
}

STORM_SNES_API int storm_snes_get_loaded_ra_hash(const StormSnesContext* ctx, char* out_hash_33) {
    if (!ctx || !out_hash_33) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || ctx->rom_data.empty()) return -1;
    return storm_snes_compute_ra_hash_buffer(ctx->rom_data.data(), ctx->rom_data.size(),
                                             ctx->rom_info.platform, out_hash_33);
}

STORM_SNES_API void storm_snes_set_upscale(StormSnesContext* ctx, int scale_1_to_4, int upscale_mode) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->upscale_scale = std::clamp<int>(scale_1_to_4, 1, 4);
    ctx->upscale_mode = std::clamp<int>(upscale_mode, STORM_UPSCALE_NONE, STORM_UPSCALE_CRT_HD);
}

STORM_SNES_API int storm_snes_get_upscaled_size(const StormSnesContext* ctx, int* out_w, int* out_h) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    int w = 0, h = 0;
    if (storm_snes_get_video_info(ctx, &w, &h, nullptr) != 0) return -1;
    int s = std::clamp(ctx->upscale_scale, 1, 4);
    if (out_w) *out_w = w * s;
    if (out_h) *out_h = h * s;
    return 0;
}

STORM_SNES_API int storm_snes_copy_upscaled_frame(StormSnesContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format, int* out_w, int* out_h) {
    if (!ctx || !dst) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    const uint32_t* raw = nullptr;
    int w = 0, h = 0;
    if (storm_snes_get_raw_frame_rgba(ctx, &raw, &w, &h) != 0 || !raw || w <= 0 || h <= 0) return -1;
    const int scale = std::clamp(ctx->upscale_scale, 1, 4);
    const bool use_simd = ctx->compiler.simd_active();

    if (scale <= 1) {
        if (out_w) *out_w = w;
        if (out_h) *out_h = h;
        ctx->video_pp.process_frame(raw, w, h, ctx->cfg.color_correction_mode,
                                    ctx->cfg.video_filter, dst, dst_stride_px, pixel_format, use_simd);
        if (use_simd) ctx->compiler.record_simd_frame();
        return 0;
    }

    const int uw = w * scale;
    const int uh = h * scale;
    if (out_w) *out_w = uw;
    if (out_h) *out_h = uh;

    const uint32_t* upscale_src = raw;
    if (ctx->cfg.color_correction_mode != STORM_COLOR_CORRECTION_DISABLED) {
        ctx->pp_rgba_buf.resize(static_cast<size_t>(w) * static_cast<size_t>(h));
        ctx->video_pp.process_frame(raw, w, h, ctx->cfg.color_correction_mode,
                                    STORM_VIDEO_FILTER_NEAREST,
                                    ctx->pp_rgba_buf.data(), w, STORM_PIXEL_FORMAT_RGBA8888, use_simd);
        upscale_src = ctx->pp_rgba_buf.data();
    } else if (ctx->compiler.enabled() && ctx->compiler.mode() >= STORM_COMPILER_ULTRA) {
        ctx->compiler.record_zero_copy_frame();
    }

    storm::upscale_rgba_frame_to(upscale_src, w, h, scale, ctx->upscale_mode,
                                 dst, dst_stride_px, pixel_format, use_simd, ctx->upscaled_rgba_buf);
    if (use_simd) ctx->compiler.record_simd_frame();
    return 0;
}

STORM_SNES_API void storm_snes_set_performance(StormSnesContext* ctx, int cpu_overclock_pct, int frame_skip) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) cpu_overclock_pct = 100;
    ctx->cpu_overclock_pct = std::clamp(cpu_overclock_pct, 50, 400);
    ctx->cfg.superfx_overclock_pct = ctx->cpu_overclock_pct;
    ctx->frame_skip = std::clamp(frame_skip, 0, 4);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
}

static size_t read_region_snapshot(const StormSnesContext* ctx, int region, std::vector<uint8_t>& buf) {
    size_t expected = 0x20000; // 128 KiB WRAM
    if (region == STORM_MEM_CART_RAM) expected = 0x80000;
    else if (region == STORM_MEM_VRAM) expected = 0x10000;
    else if (region == STORM_MEM_IRAM) expected = 0x800;
    buf.assign(expected, 0);
    size_t got = storm_snes_read_memory(ctx, region, 0, buf.data(), buf.size());
    buf.resize(got);
    return got;
}

STORM_SNES_API int storm_snes_mem_search_reset(StormSnesContext* ctx, int region, int value_size_bytes) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> snap;
    size_t got = read_region_snapshot(ctx, region, snap);
    if (got == 0) return 0;
    ctx->mem_search.reset(region, value_size_bytes, snap.data(), snap.size());
    return ctx->mem_search.count();
}

STORM_SNES_API int storm_snes_mem_search_filter(StormSnesContext* ctx, int cmp_op, uint32_t target_value) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded || !ctx->mem_search.initialized()) return -1;
    std::vector<uint8_t> snap;
    size_t got = read_region_snapshot(ctx, ctx->mem_search.region(), snap);
    if (got == 0) return 0;
    return ctx->mem_search.filter(cmp_op, target_value, snap.data(), snap.size());
}

STORM_SNES_API int storm_snes_mem_search_get_results(const StormSnesContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count) {
    if (!ctx || !out_addrs || !out_vals || max_count <= 0) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->mem_search.initialized()) return 0;
    std::vector<uint8_t> snap;
    read_region_snapshot(ctx, ctx->mem_search.region(), snap);
    return ctx->mem_search.get_results(out_addrs, out_vals, max_count, snap.data(), snap.size());
}

STORM_SNES_API void storm_snes_set_optimization_profile(StormSnesContext* ctx, int profile) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->optimization_profile = std::clamp<int>(profile, STORM_OPT_LITE, STORM_OPT_HIGH_ACCURACY);
    int rw_mb = ctx->cfg.rewind_buffer_mb;
    int rw_interval = ctx->cfg.rewind_interval;
    switch (ctx->optimization_profile) {
        case STORM_OPT_LITE:
            ctx->cfg.drc_max_skew = 0.008f;
            if (!ctx->user_rewind_custom) { rw_mb = std::min(rw_mb, 4); rw_interval = std::max(rw_interval, 2); }
            break;
        case STORM_OPT_BALANCED:
            ctx->cfg.drc_max_skew = 0.005f;
            if (!ctx->user_rewind_custom) { if (rw_mb < 8) rw_mb = 12; rw_interval = 1; }
            break;
        case STORM_OPT_PERFORMANCE:
            ctx->cfg.drc_max_skew = 0.006f;
            if (!ctx->user_rewind_custom) { if (rw_mb < 16) rw_mb = 16; rw_interval = 1; }
            break;
        case STORM_OPT_HIGH_ACCURACY:
            ctx->cfg.drc_max_skew = 0.003f;
            if (!ctx->user_rewind_custom) { if (rw_mb < 24) rw_mb = 24; rw_interval = 1; }
            break;
    }
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode, rw_mb, rw_interval);
}

STORM_SNES_API void storm_snes_set_compiler_config(StormSnesContext* ctx, int enabled, int mode) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->compiler.configure(enabled != 0, mode);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
        rebind_fastmem(ctx);
    }
}

STORM_SNES_API int storm_snes_resolve_compiler_mode(int mode) {
    if (mode == STORM_COMPILER_AUTO) {
        bool hw_simd = false;
        storm::StormCompiler::detect_simd_backend(&hw_simd);
        return hw_simd ? STORM_COMPILER_ULTRA : STORM_COMPILER_BALANCED;
    }
    return std::clamp<int>(mode, STORM_COMPILER_COMPATIBILITY, STORM_COMPILER_ULTRA);
}

STORM_SNES_API int storm_snes_get_compiler_stats(const StormSnesContext* ctx, StormSnesCompilerStats* out_stats) {
    if (!out_stats) return -1;
    if (!ctx) {
        storm::StormCompiler::fill_static_capabilities(out_stats);
        return 0;
    }
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->compiler.fill_stats(out_stats, ctx->compiler.enabled());
    return 0;
}

STORM_SNES_API int storm_snes_set_hardcore_mode(StormSnesContext* ctx, int enabled) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    bool want = (enabled != 0);
    bool was = ctx->hardcore_mode;
    ctx->hardcore_mode = want;
    if (want) {
        storm_snes_cheats_clear(ctx);
        ctx->rewind.configure(false, ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
        ctx->rewind.reset();
        float ff = ctx->fast_forward.load(std::memory_order_acquire);
        if (!std::isfinite(ff) || ff < 1.0f) {
            ctx->fast_forward.store(1.0f, std::memory_order_release);
        }
        ctx->cpu_overclock_pct = 100;
        ctx->cfg.superfx_overclock_pct = 100;
        ctx->cfg.reduce_slowdown = 0;
        ctx->mem_search = storm::MemSearchSession{};
        if (!was && ctx->rom_loaded) {
            ctx->has_runahead_fb = false;
            ctx->runahead_state.clear();
            std::vector<uint8_t> rom_copy = ctx->rom_data;
            std::string name_copy = ctx->rom_virtual_name;
            unload_active_core(ctx);
            ctx->rom_data = std::move(rom_copy);
            ctx->rom_virtual_name = std::move(name_copy);
            if (init_core_with_loaded_rom(ctx) != 0) return -1;
            storm_snes_ra_reset(ctx);
            return 1;
        }
    } else {
        ctx->rewind.configure(ctx->cfg.rewind_enabled != 0, ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
        if (ctx->rom_loaded) apply_compiler_and_settings(ctx);
    }
    return 0;
}

STORM_SNES_API int storm_snes_get_hardcore_mode(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    return ctx->hardcore_mode ? 1 : 0;
}


/* ==================== Step B2 Netplay & SIMD C API ==================== */

STORM_SNES_API int storm_snes_netplay_start_local(StormSnesContext* ctx, const char* game_title) {
    if (!ctx) return -1;
    return ctx->netplay.start_local_loopback("STORM SNES", game_title ? game_title : "") ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_lan_host(StormSnesContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port) {
    if (!ctx) return -1;
    const uint16_t port = (tcp_port == 0) ? 54325 : tcp_port;
    return ctx->netplay.start_lan_host("STORM SNES", game_title ? game_title : "", room_name ? room_name : "", port) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_lan_client(StormSnesContext* ctx, const char* host_ip, uint16_t tcp_port) {
    if (!ctx) return -1;
    const uint16_t port = (tcp_port == 0) ? 54325 : tcp_port;
    return ctx->netplay.start_lan_client(host_ip ? host_ip : "127.0.0.1", port) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_internet(StormSnesContext* ctx, int mode, const char* room_code, int player_slot,
                                        const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data) {
    if (!ctx) return -1;
    storm::StormNetplayTransport::RelaySendFn fn = nullptr;
    if (relay_cb) {
        fn = [relay_cb, user_data](const std::string& code, const storm::StormMpPacket& pkt) -> bool {
            const uint8_t* ptr = pkt.payload.empty() ? nullptr : pkt.payload.data();
            const uint16_t len = static_cast<uint16_t>(std::min<size_t>(pkt.payload.size(), 60000u));
            return relay_cb(code.c_str(), pkt.frame, pkt.channel, pkt.player_slot, pkt.flags, ptr, len, user_data) != 0;
        };
    }
    return ctx->netplay.start_internet_room(mode, room_code ? room_code : "", player_slot,
                                            "STORM SNES", game_title ? game_title : "", std::move(fn)) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms) {
    if (!out_rooms || max_rooms <= 0) return 0;
    auto rooms = storm::StormNetplayTransport::discover_lan_rooms(timeout_ms);
    const int n = static_cast<int>(std::min<size_t>(rooms.size(), static_cast<size_t>(max_rooms)));
    for (int i = 0; i < n; ++i) {
        std::memset(&out_rooms[i], 0, sizeof(StormNetplayLanRoom));
        std::snprintf(out_rooms[i].host_ip, sizeof(out_rooms[i].host_ip), "%s", rooms[i].host_ip.c_str());
        out_rooms[i].port = rooms[i].port;
        std::snprintf(out_rooms[i].room_name, sizeof(out_rooms[i].room_name), "%s", rooms[i].room_name.c_str());
        std::snprintf(out_rooms[i].emulator, sizeof(out_rooms[i].emulator), "%s", rooms[i].emulator.c_str());
        std::snprintf(out_rooms[i].game_title, sizeof(out_rooms[i].game_title), "%s", rooms[i].game_title.c_str());
        out_rooms[i].player_count = rooms[i].player_count;
    }
    return n;
}

STORM_SNES_API int storm_snes_netplay_push_relay_packet(StormSnesContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot,
                                           uint8_t flags, const uint8_t* payload, uint16_t payload_len) {
    if (!ctx) return -1;
    storm::StormMpPacket pkt{};
    pkt.frame = frame;
    pkt.channel = channel;
    pkt.player_slot = player_slot;
    pkt.flags = flags;
    if (payload && payload_len > 0) {
        pkt.payload.assign(payload, payload + payload_len);
    }
    ctx->netplay.push_incoming_relay_packet(pkt);
    return 0;
}

STORM_SNES_API int storm_snes_netplay_get_status(const StormSnesContext* ctx, StormNetplayStatus* out_status) {
    if (!ctx || !out_status) return -1;
    storm::StormMpStatus st = ctx->netplay.get_status();
    std::memset(out_status, 0, sizeof(StormNetplayStatus));
    out_status->mode = st.mode;
    out_status->active = st.active ? 1 : 0;
    out_status->connected = st.connected ? 1 : 0;
    out_status->player_slot = st.player_slot;
    out_status->player_count = st.player_count;
    out_status->ping_ms = st.ping_ms;
    out_status->tx_packets = st.tx_packets;
    out_status->rx_packets = st.rx_packets;
    std::snprintf(out_status->room_code, sizeof(out_status->room_code), "%s", st.room_code.c_str());
    std::snprintf(out_status->status_text, sizeof(out_status->status_text), "%s", st.status_text.c_str());
    return 0;
}

STORM_SNES_API void storm_snes_netplay_stop(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->netplay.stop();
}

STORM_SNES_API int storm_snes_netplay_send_input(StormSnesContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask) {
    if (!ctx) return -1;
    return ctx->netplay.send_input_state(frame, player_slot, pad_mask) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_poll_input(StormSnesContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask) {
    if (!ctx) return 0;
    uint32_t f = 0;
    uint8_t s = 0;
    uint32_t m = 0;
    if (!ctx->netplay.poll_remote_input(f, s, m)) return 0;
    if (out_frame) *out_frame = f;
    if (out_player_slot) *out_player_slot = s;
    if (out_pad_mask) *out_pad_mask = m;
    return 1;
}

STORM_SNES_API int storm_snes_netplay_set_relay_info(StormSnesContext* ctx, int player_count, int ping_ms) {
    if (!ctx) return -1;
    ctx->netplay.set_relay_player_count(player_count, ping_ms);
    return 0;
}

STORM_SNES_API const char* storm_snes_b2_detect_simd(int* out_hw_simd) {
    bool hw = false;
    const char* name = storm::StormCompiler::detect_simd_backend(&hw);
    if (out_hw_simd) *out_hw_simd = hw ? 1 : 0;
    return name;
}

STORM_SNES_API void storm_snes_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int use_simd) {
    storm::StormCompiler::swizzle_rgba_to_bgra(src, dst, count, use_simd != 0);
}

STORM_SNES_API void storm_snes_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale, uint32_t* dst, int dst_stride_px, int use_simd) {
    std::vector<uint32_t> scratch;
    storm::upscale_rgba_frame_to(src, sw, sh, scale, STORM_UPSCALE_NONE, dst, dst_stride_px,
                                 STORM_PIXEL_FORMAT_RGBA8888, use_simd != 0, scratch);
}

} // extern "C"

namespace storm {

StormRaState* ra_state_from_ctx(const StormSnesContext* ctx) {
    return ctx ? ctx->ra_state : nullptr;
}

std::recursive_mutex& core_mutex_from_ctx(const StormSnesContext* ctx) {
    return ctx->core_mu;
}

bool is_hardcore_from_ctx(const StormSnesContext* ctx) {
    return ctx ? ctx->hardcore_mode : false;
}

uint32_t ra_peek_core_memory(const StormSnesContext* ctx, uint32_t address, uint8_t* buffer, uint32_t num_bytes) {
    if (!ctx || !ctx->rom_loaded || !ctx->snes9x_initialized || !buffer || num_bytes == 0) return 0;
    std::memset(buffer, 0, num_bytes);

    const uint8_t* wram = Memory.RAM;
    const uint8_t* sram = Memory.SRAM;
    const size_t sram_sz = get_sram_byte_size();
    const uint8_t* iram = (Memory.FillRAM && Settings.SA1) ? (Memory.FillRAM + 0x3000) : nullptr;

    for (uint32_t i = 0; i < num_bytes; ++i) {
        uint32_t addr = address + i;
        if (addr <= 0x01FFFFu) {
            buffer[i] = wram[addr];
        } else if (addr >= 0x020000u && addr <= 0x09FFFFu) {
            uint32_t off = addr - 0x020000u;
            if (sram && off < sram_sz) buffer[i] = sram[off];
        } else if (addr >= 0x0A0000u && addr <= 0x0A07FFu) {
            uint32_t off = addr - 0x0A0000u;
            if (iram) buffer[i] = iram[off];
        }
    }
    return num_bytes;
}

} // namespace storm

#ifdef _WIN32
void SetInfoDlgColor(unsigned char, unsigned char, unsigned char) {}
#endif
