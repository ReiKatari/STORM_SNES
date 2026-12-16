#include "storm_snes_core_internal.hpp"

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <io.h>
#include <windows.h>
#else
#include <unistd.h>
#endif

#if defined(ANDROID) || defined(STORM_HAS_ZLIB)
#include <zlib.h>
#endif

namespace storm_core {

namespace {

#ifdef _WIN32
static std::wstring utf8_to_wide_path(const char* s) {
    if (!s) return {};
    int wlen = MultiByteToWideChar(CP_UTF8, 0, s, -1, nullptr, 0);
    if (wlen <= 0) return {};
    std::wstring w(static_cast<size_t>(wlen), L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s, -1, &w[0], wlen);
    return w;
}
#endif

FILE* storm_fopen_utf8(const char* path, const char* mode) {
    if (!path || !path[0] || !mode) return nullptr;
#ifdef _WIN32
    std::wstring wpath = utf8_to_wide_path(path);
    std::wstring wmode = utf8_to_wide_path(mode);
    if (!wpath.empty() && !wmode.empty()) {
        if (FILE* f = _wfopen(wpath.c_str(), wmode.c_str())) return f;
    }
#endif
    return std::fopen(path, mode);
}

void calc_md5(const uint8_t* data, size_t len, uint8_t out_digest[16]) {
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

bool is_sufami_turbo_cart(const uint8_t* data, size_t size) {
    if (!data || size < 0x40000) return false;
    return std::memcmp(data, "BANDAI SFC-ADX", 14) == 0 &&
           (size < 0x20 || std::memcmp(data + 0x10, "SFC-ADX BACKUP", 14) != 0);
}

bool valid_bsx_bank(uint8_t b) {
    return b == 32 || b == 33 || b == 48 || b == 49;
}

bool is_bsx_header_at(const uint8_t* p, size_t avail) {
    if (!p || avail < 32) return false;
    if ((p[26] == 0x33 || p[26] == 0xFF) && (!p[21] || (p[21] & 131) == 128) && valid_bsx_bank(p[24])) {
        uint8_t m = p[22];
        if (!m && !p[23]) return false;
        if ((m == 0xFF && p[23] == 0xFF) || (!(m & 0xF) && ((m >> 4) - 1 < 12))) return true;
    }
    return false;
}

int score_snes_header(const uint8_t* h, size_t total_len, size_t offset) {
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

size_t find_snes_header_offset(const uint8_t* data, size_t size, bool* out_hirom) {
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

uint32_t detect_snes_hw_flags(uint8_t rom_type, bool hirom, uint8_t country) {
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

bool is_snes_rom_ext(const std::string& ext) {
    return ext == ".sfc" || ext == ".smc" || ext == ".swc" || ext == ".fig" || ext == ".mgd" || ext == ".bs" || ext == ".st";
}

bool is_nss_chunk_name(const std::string& lower_name) {
    if (lower_name.find(".prom") != std::string::npos || lower_name.find("rp5h01") != std::string::npos ||
        lower_name.find("nss-c") != std::string::npos || lower_name.find("m50458") != std::string::npos ||
        lower_name.find("spc700") != std::string::npos) {
        return false;
    }
    return lower_name.find(".ic") != std::string::npos ||
           lower_name.find("prg") != std::string::npos ||
           lower_name.find(".bin") != std::string::npos ||
           lower_name.find(".rom") != std::string::npos ||
           lower_name.find(".u") != std::string::npos;
}

} // namespace

bool file_exists_utf8(const char* path) {
    FILE* f = storm_fopen_utf8(path, "rb");
    if (!f) return false;
    std::fclose(f);
    return true;
}

bool read_file_bytes(const char* path, std::vector<uint8_t>& out) {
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

bool write_file_bytes(const char* path, const void* data, size_t size) {
    if (!path || !path[0] || !data) return false;
    const std::string tmp_path = std::string(path) + ".tmp";
    FILE* f = storm_fopen_utf8(tmp_path.c_str(), "wb");
    if (!f) return false;
    size_t wrote = std::fwrite(data, 1, size, f);
    bool flushed = (wrote == size) && (std::fflush(f) == 0);
#ifdef _WIN32
    if (flushed) _commit(_fileno(f));
#else
    if (flushed) fsync(fileno(f));
#endif
    std::fclose(f);
    if (!flushed) {
        std::remove(tmp_path.c_str());
        return false;
    }
#ifdef _WIN32
    std::wstring wtmp = utf8_to_wide_path(tmp_path.c_str());
    std::wstring wdst = utf8_to_wide_path(path);
    if (!wtmp.empty() && !wdst.empty() &&
        MoveFileExW(wtmp.c_str(), wdst.c_str(), MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH)) {
        return true;
    }
#endif
    if (std::rename(tmp_path.c_str(), path) == 0) return true;
    std::remove(path);
    if (std::rename(tmp_path.c_str(), path) == 0) return true;
    std::remove(tmp_path.c_str());
    return false;
}

std::string to_lower_ext(const char* path) {
    if (!path) return {};
    std::string s(path);
    auto dot = s.rfind('.');
    if (dot == std::string::npos) return {};
    std::string ext = s.substr(dot);
    for (char& c : ext) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return ext;
}

std::string extract_dir(const char* path) {
    if (!path || !path[0]) return ".";
    std::string s(path);
    auto pos = s.find_last_of("/\\");
    if (pos == std::string::npos) return ".";
    if (pos == 0) return s.substr(0, 1);
    return s.substr(0, pos);
}

std::string replace_ext(const std::string& path, const char* new_ext) {
    auto dot = path.rfind('.');
    auto slash = path.find_last_of("/\\");
    if (dot != std::string::npos && (slash == std::string::npos || dot > slash)) {
        return path.substr(0, dot) + new_ext;
    }
    return path + new_ext;
}

bool compress_state_bytes(const std::vector<uint8_t>& raw, std::vector<uint8_t>& out) {
    if (raw.empty()) return false;
    const uint32_t raw_sz = static_cast<uint32_t>(raw.size());
#if defined(STORM_HAS_ZLIB)
    uLongf dst_cap = compressBound(static_cast<uLong>(raw_sz));
    out.resize(8u + static_cast<size_t>(dst_cap));
    out[0] = 'S'; out[1] = 'T'; out[2] = 'Z'; out[3] = '1';
    out[4] = static_cast<uint8_t>(raw_sz & 0xFFu);
    out[5] = static_cast<uint8_t>((raw_sz >> 8) & 0xFFu);
    out[6] = static_cast<uint8_t>((raw_sz >> 16) & 0xFFu);
    out[7] = static_cast<uint8_t>((raw_sz >> 24) & 0xFFu);
    if (compress2(out.data() + 8, &dst_cap, raw.data(), static_cast<uLong>(raw_sz), 1) == Z_OK) {
        out.resize(8u + static_cast<size_t>(dst_cap));
        return true;
    }
#endif
    // Fast portable RLE fallback for desktops without zlib
    out.clear();
    out.reserve(raw.size() / 2u + 64u);
    out.push_back('S'); out.push_back('T'); out.push_back('R'); out.push_back('1');
    out.push_back(static_cast<uint8_t>(raw_sz & 0xFFu));
    out.push_back(static_cast<uint8_t>((raw_sz >> 8) & 0xFFu));
    out.push_back(static_cast<uint8_t>((raw_sz >> 16) & 0xFFu));
    out.push_back(static_cast<uint8_t>((raw_sz >> 24) & 0xFFu));
    size_t i = 0;
    while (i < raw.size()) {
        size_t run = 1;
        while (i + run < raw.size() && raw[i + run] == raw[i] && run < 127u) ++run;
        if (run >= 3u) {
            out.push_back(static_cast<uint8_t>(0x80u | run));
            out.push_back(raw[i]);
            i += run;
        } else {
            size_t lit_start = i;
            size_t lit = 0;
            while (i < raw.size() && lit < 127u) {
                size_t same = 1;
                while (i + same < raw.size() && raw[i + same] == raw[i] && same < 3u) ++same;
                if (same >= 3u && lit > 0) break;
                ++i;
                ++lit;
            }
            out.push_back(static_cast<uint8_t>(lit));
            out.insert(out.end(), raw.begin() + lit_start, raw.begin() + lit_start + lit);
        }
    }
    return true;
}

bool decompress_state_bytes(const uint8_t* data, size_t size, std::vector<uint8_t>& out) {
    if (!data || size == 0) return false;
    if (size >= 8 && std::memcmp(data, "STZ1", 4) == 0) {
        const uint32_t raw_sz = static_cast<uint32_t>(data[4]) |
                                (static_cast<uint32_t>(data[5]) << 8) |
                                (static_cast<uint32_t>(data[6]) << 16) |
                                (static_cast<uint32_t>(data[7]) << 24);
        if (raw_sz == 0 || raw_sz > 16u * 1024u * 1024u) return false;
#if defined(STORM_HAS_ZLIB)
        out.resize(raw_sz);
        uLongf dst_len = static_cast<uLongf>(raw_sz);
        return uncompress(out.data(), &dst_len, data + 8, static_cast<uLong>(size - 8)) == Z_OK && dst_len == raw_sz;
#else
        return false;
#endif
    }
    if (size >= 8 && std::memcmp(data, "STR1", 4) == 0) {
        const uint32_t raw_sz = static_cast<uint32_t>(data[4]) |
                                (static_cast<uint32_t>(data[5]) << 8) |
                                (static_cast<uint32_t>(data[6]) << 16) |
                                (static_cast<uint32_t>(data[7]) << 24);
        if (raw_sz == 0 || raw_sz > 16u * 1024u * 1024u) return false;
        out.clear();
        out.reserve(raw_sz);
        size_t pos = 8;
        while (pos < size && out.size() < raw_sz) {
            uint8_t hdr = data[pos++];
            if (hdr & 0x80u) {
                size_t run = hdr & 0x7Fu;
                if (pos >= size || out.size() + run > raw_sz) return false;
                out.insert(out.end(), run, data[pos++]);
            } else {
                size_t lit = hdr & 0x7Fu;
                if (lit == 0 || pos + lit > size || out.size() + lit > raw_sz) return false;
                out.insert(out.end(), data + pos, data + pos + lit);
                pos += lit;
            }
        }
        return out.size() == raw_sz;
    }
    out.assign(data, data + size);
    return true;
}

bool unwrap_rom_zip_if_needed(const uint8_t* data, size_t size, const char* virtual_name,
                              std::vector<uint8_t>& out_rom, std::string& out_vname, bool& out_is_nss_split) {
    out_is_nss_split = false;
    if (!data || size < 30) return false;
    const bool looks_zip = (data[0] == 0x50 && data[1] == 0x4B && data[2] == 0x03 && data[3] == 0x04) ||
                           (to_lower_ext(virtual_name) == ".zip");
    if (!looks_zip) return false;

    struct ZipEntry {
        std::string name;
        std::vector<uint8_t> bytes;
    };
    auto rd16 = [](const uint8_t* d) -> uint16_t {
        return static_cast<uint16_t>(d[0]) | (static_cast<uint16_t>(d[1]) << 8);
    };
    auto rd32 = [](const uint8_t* d) -> uint32_t {
        return static_cast<uint32_t>(d[0]) | (static_cast<uint32_t>(d[1]) << 8) |
               (static_cast<uint32_t>(d[2]) << 16) | (static_cast<uint32_t>(d[3]) << 24);
    };
    auto decompress_entry = [&](uint16_t method, uint32_t comp_sz, uint32_t uncomp_sz,
                                const uint8_t* src, std::vector<uint8_t>& dst) -> bool {
        if (uncomp_sz == 0 || uncomp_sz > 32u * 1024u * 1024u) return false;
        if (src < data || static_cast<size_t>(src - data) + comp_sz > size) return false;
        if (method == 0) {
            dst.assign(src, src + comp_sz);
            return !dst.empty();
        }
#if defined(STORM_HAS_ZLIB)
        if (method == 8) {
            z_stream zs{};
            if (inflateInit2(&zs, -MAX_WBITS) != Z_OK) return false;
            dst.resize(uncomp_sz);
            zs.next_in = const_cast<Bytef*>(src);
            zs.avail_in = static_cast<uInt>(comp_sz);
            zs.next_out = dst.data();
            zs.avail_out = static_cast<uInt>(uncomp_sz);
            int rc = inflate(&zs, Z_FINISH);
            inflateEnd(&zs);
            if (rc == Z_STREAM_END || zs.total_out == uncomp_sz) {
                dst.resize(zs.total_out);
                return !dst.empty();
            }
        }
#endif
        return false;
    };

    std::vector<ZipEntry> entries;
    bool parsed_cd = false;
    if (size >= 22) {
        const size_t min_eocd = (size > 65557u) ? (size - 65557u) : 0u;
        size_t eocd_off = size;
        for (size_t pos = size - 22;; --pos) {
            if (data[pos] == 0x50 && data[pos + 1] == 0x4B && data[pos + 2] == 0x05 && data[pos + 3] == 0x06) {
                uint16_t comment_len = rd16(data + pos + 20);
                if (pos + 22 + comment_len <= size) { eocd_off = pos; break; }
            }
            if (pos == min_eocd) break;
        }
        if (eocd_off < size) {
            uint16_t cd_entries = rd16(data + eocd_off + 10);
            uint32_t cd_size = rd32(data + eocd_off + 12);
            uint32_t cd_off = rd32(data + eocd_off + 16);
            if (static_cast<size_t>(cd_off) <= size && static_cast<size_t>(cd_off) + cd_size <= size) {
                parsed_cd = true;
                size_t cur = cd_off;
                for (uint16_t idx = 0; idx < cd_entries && cur + 46 <= size; ++idx) {
                    if (data[cur] != 0x50 || data[cur + 1] != 0x4B || data[cur + 2] != 0x01 || data[cur + 3] != 0x02) break;
                    uint16_t method = rd16(data + cur + 10);
                    uint32_t comp_sz = rd32(data + cur + 20);
                    uint32_t uncomp_sz = rd32(data + cur + 24);
                    uint16_t name_len = rd16(data + cur + 28);
                    uint16_t extra_len = rd16(data + cur + 30);
                    uint16_t comm_len = rd16(data + cur + 32);
                    uint32_t lfh_off = rd32(data + cur + 42);
                    if (cur + 46 + name_len + extra_len + comm_len > size) break;
                    std::string ename(reinterpret_cast<const char*>(data + cur + 46), name_len);
                    if (static_cast<size_t>(lfh_off) + 30 <= size &&
                        data[lfh_off] == 0x50 && data[lfh_off + 1] == 0x4B && data[lfh_off + 2] == 0x03 && data[lfh_off + 3] == 0x04) {
                        uint16_t l_name = rd16(data + lfh_off + 26);
                        uint16_t l_extra = rd16(data + lfh_off + 28);
                        size_t data_off = static_cast<size_t>(lfh_off) + 30u + l_name + l_extra;
                        ZipEntry e;
                        e.name = ename;
                        if (data_off <= size && decompress_entry(method, comp_sz, uncomp_sz, data + data_off, e.bytes)) {
                            entries.push_back(std::move(e));
                        }
                    }
                    cur += 46u + name_len + extra_len + comm_len;
                }
            }
        }
    }
    if (!parsed_cd) {
        size_t off = 0;
        while (off + 30 <= size) {
            if (data[off] != 0x50 || data[off + 1] != 0x4B || data[off + 2] != 0x03 || data[off + 3] != 0x04) break;
            uint16_t flags = rd16(data + off + 6);
            uint16_t method = rd16(data + off + 8);
            uint32_t comp_sz = rd32(data + off + 18);
            uint32_t uncomp_sz = rd32(data + off + 22);
            uint16_t name_len = rd16(data + off + 26);
            uint16_t extra_len = rd16(data + off + 28);
            size_t hdr_end = off + 30u + name_len + extra_len;
            if ((flags & 0x08u) != 0 || hdr_end > size || hdr_end + comp_sz > size) break;
            std::string ename(reinterpret_cast<const char*>(data + off + 30), name_len);
            ZipEntry e;
            e.name = ename;
            if (decompress_entry(method, comp_sz, uncomp_sz, data + hdr_end, e.bytes)) {
                entries.push_back(std::move(e));
            }
            off = hdr_end + comp_sz;
        }
    }
    if (entries.empty()) return false;

    for (auto& e : entries) {
        if (is_snes_rom_ext(to_lower_ext(e.name.c_str()))) {
            out_rom = std::move(e.bytes);
            out_vname = virtual_name ? virtual_name : e.name;
            return true;
        }
    }

    // MAME NSS split ROM fallback: sort PRG ROM chunks >= 32 KiB and concatenate
    std::vector<ZipEntry*> chunks;
    for (auto& e : entries) {
        std::string lower = e.name;
        for (char& c : lower) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
        if (e.bytes.size() >= 0x8000u && is_nss_chunk_name(lower)) {
            chunks.push_back(&e);
        }
    }
    if (!chunks.empty()) {
        std::sort(chunks.begin(), chunks.end(), [](const ZipEntry* a, const ZipEntry* b) {
            return a->name < b->name;
        });
        out_rom.clear();
        for (const ZipEntry* c : chunks) {
            out_rom.insert(out_rom.end(), c->bytes.begin(), c->bytes.end());
        }
        out_is_nss_split = true;
        out_vname = virtual_name ? virtual_name : chunks[0]->name;
        return !out_rom.empty();
    }
    return false;
}

void fill_rom_info_from_buffer(const uint8_t* raw_data, size_t raw_size, const char* name_hint,
                               const char* core_name, StormSnesRomInfo* out, bool is_nss_split) {
    std::memset(out, 0, sizeof(*out));
    if (!raw_data || raw_size == 0) return;

    const size_t skip_copier = ((raw_size % 0x2000u) == 512u) ? 512u : 0u;
    const uint8_t* data = raw_data + skip_copier;
    const size_t size = raw_size - skip_copier;
    if (size < 0x8000u && to_lower_ext(name_hint) != ".msu") {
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
        bool is_nss = is_nss_split || (ext == ".nss") ||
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

} // namespace storm_core

using namespace storm_core;

extern "C" {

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

    // Preserve active SRAM across ROM re-initialization (SNES-017)
    std::vector<uint8_t> sram_backup;
    const size_t sram_sz = get_sram_byte_size();
    const bool had_dirty_sram = storm_snes_is_sram_dirty(ctx) != 0;
    if (sram_sz > 0 && Memory.SRAM) {
        sram_backup.assign(Memory.SRAM, Memory.SRAM + sram_sz);
    }

    std::string vname = ctx->rom_virtual_name;
    const bool was_nss = (ctx->rom_info.platform == STORM_PLATFORM_NSS);
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    ctx->rom_data = std::move(patched);
    ctx->rom_virtual_name = std::move(vname);
    int rc = init_core_with_loaded_rom(ctx, was_nss);
    if (rc == 0 && !sram_backup.empty() && Memory.SRAM) {
        const size_t new_sz = get_sram_byte_size();
        const size_t n = std::min(new_sz, sram_backup.size());
        if (n > 0) {
            std::memcpy(Memory.SRAM, sram_backup.data(), n);
            if (!had_dirty_sram) {
                ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + new_sz);
            }
            rebind_fastmem(ctx);
        }
    }
    return rc;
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

STORM_SNES_API int storm_snes_save_state_buffer(StormSnesContext* ctx, void* dst, size_t capacity, size_t* out_size) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> raw, comp;
    if (!save_raw_state(ctx, raw)) return -1;
    const std::vector<uint8_t>* payload = &raw;
    if (compress_state_bytes(raw, comp) && !comp.empty()) {
        payload = &comp;
    }
    if (out_size) *out_size = payload->size();
    if (!dst) return 0;
    if (capacity < payload->size()) return -1;
    std::memcpy(dst, payload->data(), payload->size());
    return 0;
}

STORM_SNES_API int storm_snes_load_state_buffer(StormSnesContext* ctx, const void* src, size_t size) {
    if (!ctx || !src || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    ctx->has_runahead_fb = false;
    std::vector<uint8_t> raw;
    if (!decompress_state_bytes(static_cast<const uint8_t*>(src), size, raw)) return -1;
    bool ok = load_raw_state(ctx, raw.data(), raw.size());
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
    std::vector<uint8_t> raw, comp;
    if (!save_raw_state(ctx, raw)) return -1;
    const std::vector<uint8_t>& payload =
        (compress_state_bytes(raw, comp) && !comp.empty()) ? comp : raw;
    const size_t n = payload.size();
    std::vector<uint8_t> framed(n + 12u);
    std::memcpy(framed.data(), payload.data(), n);
    const uint32_t meta[2] = {static_cast<uint32_t>(n), storm::calc_crc32(payload.data(), n)};
    std::memcpy(&framed[n], "STMC", 4u);
    std::memcpy(&framed[n + 4u], meta, 8u);
    return write_file_bytes(path, framed.data(), framed.size()) ? 0 : -1;
}

STORM_SNES_API int storm_snes_load_state_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> tmp, raw;
    if (!read_file_bytes(path, tmp)) return -1;
    size_t payload_sz = tmp.size();
    if (tmp.size() > 12u && std::memcmp(&tmp[tmp.size() - 12u], "STMC", 4u) == 0) {
        const size_t t = tmp.size() - 12u;
        uint32_t meta[2] = {};
        std::memcpy(meta, &tmp[t + 4u], 8u);
        if (static_cast<size_t>(meta[0]) != t || storm::calc_crc32(tmp.data(), t) != meta[1]) {
            return -1;
        }
        payload_sz = t;
    }
    if (!decompress_state_bytes(tmp.data(), payload_sz, raw)) return -1;
    ctx->has_runahead_fb = false;
    bool ok = load_raw_state(ctx, raw.data(), raw.size());
    if (ok) {
        rebind_fastmem(ctx);
        ctx->audio_dsp.clear_ring();
    }
    return ok ? 0 : -1;
}

} // extern "C"
