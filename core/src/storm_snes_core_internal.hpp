#ifndef STORM_SNES_CORE_INTERNAL_HPP
#define STORM_SNES_CORE_INTERNAL_HPP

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

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <deque>
#include <map>
#include <mutex>
#include <string>
#include <vector>

struct CheatEntry {
    std::string name;
    std::string raw_code;
    int enabled = 1;
    std::vector<storm::NormalizedCheatLine> lines;
};

struct NetplayFrameSnapshot {
    uint32_t frame = 0;
    uint32_t p0_mask = 0;
    uint32_t p1_mask = 0;
    std::vector<uint8_t> state;
};

struct StormSnesContext {
    mutable std::recursive_mutex core_mu;
    mutable std::mutex frame_mu;

    StormSnesConfig cfg{};
    StormSnesAudioConfig cached_audio_cfg{};
    StormSnesRomInfo rom_info{};

    std::vector<uint8_t> rom_data;
    std::string rom_virtual_name;

    bool rom_loaded = false;
    bool snes9x_initialized = false;
    bool suppress_audio_push = false;

    std::vector<uint32_t> raw_rgba_fb;
    std::vector<uint32_t> raw_rgba_front;
    int video_w = 256;
    int video_h = 224;
    int front_w = 256;
    int front_h = 224;
    float video_fps = 60.098814f;
    std::vector<uint8_t> last_sram;
    std::vector<uint8_t> last_sram_b;
    std::vector<uint8_t> last_mpak;

    std::atomic<uint32_t> key_masks[5]{{0}, {0}, {0}, {0}, {0}};
    std::atomic<int> peripheral_device{STORM_EXP_DEVICE_PAD};
    std::atomic<float> pointer_x{0.5f};
    std::atomic<float> pointer_y{0.5f};
    std::atomic<int> pointer_buttons{0};
    std::atomic<bool> pointer_offscreen{false};
    std::atomic<uint16_t> rumble_strong[5]{{0}, {0}, {0}, {0}, {0}};
    std::atomic<uint16_t> rumble_weak[5]{{0}, {0}, {0}, {0}, {0}};
    mutable std::mutex rumble_mu;
    StormSnesRumbleCallback rumble_cb = nullptr;
    void* rumble_ud = nullptr;

    // Nintendo Super System (NSS) cabinet microcontroller state (SNES-061)
    int32_t nss_credits = 0;
    int32_t nss_timer_seconds = 0;
    int32_t nss_timer_frames = 0;
    int32_t nss_dip_mask = 0x03; // default: 3 min / credit
    bool nss_service_mode = false;
    bool nss_inst_active = false;
    uint32_t prev_nss_keys = 0;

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
    int frame_skip_counter = 0;
    int optimization_profile = STORM_OPT_BALANCED;
    bool user_rewind_custom = false;
    storm::StormCompiler compiler;
    uint32_t compiler_perf_sample_ctr = 0;
    bool hardcore_mode = false;
    storm::StormRaState* ra_state = nullptr;

    storm::StormNetplayTransport netplay{};
    uint32_t netplay_frame = 0;
    bool netplay_state_synced = false;
    std::vector<uint8_t> netplay_rx_state_buf;
    uint32_t netplay_rx_total = 0;
    uint32_t netplay_rx_got = 0;
    std::map<uint32_t, uint32_t> netplay_remote_inputs;
    std::deque<NetplayFrameSnapshot> netplay_snapshots;

    storm::StormTripleBuffer<std::vector<uint32_t>> b2_triple_buf{};
};

namespace storm_core {

extern std::mutex g_snes_singleton_mu;
extern StormSnesContext* g_active_snes_ctx;
extern std::string g_snes_rom_dir;
extern std::string g_snes_bios_dir;

// Archive, file & ROM inspection helpers (storm_snes_archive.cpp)
bool file_exists_utf8(const char* path);
bool read_file_bytes(const char* path, std::vector<uint8_t>& out);
bool write_file_bytes(const char* path, const void* data, size_t size);
std::string to_lower_ext(const char* path);
std::string extract_dir(const char* path);
std::string replace_ext(const std::string& path, const char* new_ext);
bool compress_state_bytes(const std::vector<uint8_t>& raw, std::vector<uint8_t>& out);
bool decompress_state_bytes(const uint8_t* data, size_t size, std::vector<uint8_t>& out);
bool unwrap_rom_zip_if_needed(const uint8_t* data, size_t size, const char* virtual_name,
                              std::vector<uint8_t>& out_rom, std::string& out_vname, bool& out_is_nss_split);
void fill_rom_info_from_buffer(const uint8_t* raw_data, size_t raw_size, const char* name_hint,
                               const char* core_name, StormSnesRomInfo* out, bool is_nss_split = false);

// Input, peripherals, NSS & Netplay (storm_snes_input.cpp)
void apply_peripheral_controllers(StormSnesContext* ctx);
void map_snes_controls(StormSnesContext* ctx);
void report_snes_inputs_and_nss(StormSnesContext* ctx);
void netplay_pre_frame(StormSnesContext* ctx);
int netplay_sync_state_impl(StormSnesContext* ctx);

// Video, audio, LUT, settings & preview (storm_snes_video_audio.cpp)
const uint32_t* get_rgb565_to_rgba_lut();
void publish_front_frame(StormSnesContext* ctx);
StormSnesAudioConfig make_audio_cfg(const StormSnesConfig& c, int dst_rate = 48000);
void apply_compiler_and_settings(StormSnesContext* ctx);

// Core lifecycle & state helpers (storm_snes_core.cpp)
size_t get_sram_byte_size();
void rebind_fastmem(StormSnesContext* ctx);
void rebuild_cheats_on_core(StormSnesContext* ctx);
void unload_active_core(StormSnesContext* ctx);
int init_core_with_loaded_rom(StormSnesContext* ctx, bool force_nss_split = false);
bool save_raw_state(StormSnesContext* ctx, std::vector<uint8_t>& out);
bool load_raw_state(StormSnesContext* ctx, const uint8_t* data, size_t size);
void run_single_core_frame(StormSnesContext* ctx, bool render_video);

} // namespace storm_core

#endif // STORM_SNES_CORE_INTERNAL_HPP
