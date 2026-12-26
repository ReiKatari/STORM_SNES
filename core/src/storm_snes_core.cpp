#include "storm_snes_core_internal.hpp"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>

namespace storm_core {

std::mutex g_snes_singleton_mu;
StormSnesContext* g_active_snes_ctx = nullptr;
std::string g_snes_rom_dir = ".";
std::string g_snes_bios_dir = ".";

size_t get_sram_byte_size() {
    if (!Memory.SRAMSize) return 0;
    size_t sz = static_cast<size_t>((1u << (Memory.SRAMSize + 3)) * 128u);
    return std::min<size_t>(sz, 0x80000u);
}

static size_t get_sufami_slot_b_sram_size() {
    if (Multi.cartType != 4 || Multi.cartSizeB == 0 || !Multi.sramB || !Multi.sramSizeB) {
        return 0;
    }
    size_t sz = static_cast<size_t>((1u << (Multi.sramSizeB + 3)) * 128u);
    return std::min<size_t>(sz, 0x10000u);
}

static uint8_t* get_bsx_mpak_ptr(size_t* out_size) {
    if (!Settings.BS || !Memory.ROM) return nullptr;
    if (Multi.cartOffsetB > 0 && Multi.cartSizeB >= 0x100000 &&
        static_cast<size_t>(Multi.cartOffsetB) + 0x100000u <= CMemory::MAX_ROM_SIZE) {
        if (out_size) *out_size = 0x100000u;
        return Memory.ROM + Multi.cartOffsetB;
    }
    if (Memory.CalculatedSize >= 0x100000u) {
        if (out_size) *out_size = 0x100000u;
        return Memory.ROM;
    }
    return nullptr;
}

void rebind_fastmem(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->compiler.fastmem().invalidate();
    if (!ctx->rom_loaded) return;
    ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_0, Memory.RAM, sizeof(Memory.RAM));
    const size_t sram_sz = get_sram_byte_size();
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

void rebuild_cheats_on_core(StormSnesContext* ctx) {
    if (!ctx || !ctx->rom_loaded) return;
    S9xDeleteCheats();
    if (ctx->hardcore_mode) return;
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

void unload_active_core(StormSnesContext* ctx) {
    if (!ctx) return;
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
    for (int p = 0; p < 5; ++p) {
        ctx->rumble_strong[p].store(0, std::memory_order_release);
        ctx->rumble_weak[p].store(0, std::memory_order_release);
    }
    ctx->video_pp.reset();
    ctx->audio_dsp.reset();
    ctx->rewind.reset();
    ctx->last_sram.clear();
    ctx->last_sram_b.clear();
    ctx->last_mpak.clear();
    ctx->raw_rgba_fb.clear();
    {
        std::lock_guard<std::mutex> flk(ctx->frame_mu);
        ctx->raw_rgba_front.clear();
    }
}

int init_core_with_loaded_rom(StormSnesContext* ctx, bool force_nss_split) {
    if (!ctx || ctx->rom_data.empty()) return -1;

    fill_rom_info_from_buffer(ctx->rom_data.data(), ctx->rom_data.size(),
                              ctx->rom_virtual_name.c_str(), STORM_CORE_BRAND_NAME,
                              &ctx->rom_info, force_nss_split);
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

    bool loaded = false;
    const uint8_t* ptr = ctx->rom_data.data();
    size_t sz = ctx->rom_data.size();
    const size_t skip = ((sz % 0x2000u) == 512u) ? 512u : 0u;
    const std::string preserved_rom_name = ctx->rom_virtual_name;

    if (!preserved_rom_name.empty()) {
        Memory.ROMFilename = preserved_rom_name;
    }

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
        const char* hint = preserved_rom_name.empty() ? nullptr : preserved_rom_name.c_str();
        loaded = Memory.LoadROMMem(ptr, static_cast<uint32>(sz), hint) != FALSE;
    }

    if (!loaded) {
        S9xDeinitAPU();
        Memory.Deinit();
        S9xGraphicsDeinit();
        g_active_snes_ctx = nullptr;
        return -1;
    }

    // Never leave ROMFilename clobbered to "MemCartA" / "MemCartB" after LoadMultiCartMem (SNES-062)
    if (!preserved_rom_name.empty()) {
        Memory.ROMFilename = preserved_rom_name;
    }

    Memory.ClearSRAM();
    if (Settings.MSU1) {
        S9xRefreshMSU1AudioRate();
        S9xMSU1Init();
    }
    ctx->snes9x_initialized = true;
    ctx->rom_loaded = true;
    map_snes_controls(ctx);

    // Capture initial SRAM (including 0x60 fill!) so untouched games never report false-dirty (SNES-065)
    const size_t sram_sz = get_sram_byte_size();
    if (sram_sz > 0 && Memory.SRAM) {
        ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + sram_sz);
    } else {
        ctx->last_sram.clear();
    }
    const size_t sram_b_sz = get_sufami_slot_b_sram_size();
    if (sram_b_sz > 0) {
        ctx->last_sram_b.assign(Multi.sramB, Multi.sramB + sram_b_sz);
    } else {
        ctx->last_sram_b.clear();
    }
    size_t mpak_sz = 0;
    if (uint8_t* mpak = get_bsx_mpak_ptr(&mpak_sz)) {
        ctx->last_mpak.assign(mpak, mpak + mpak_sz);
    } else {
        ctx->last_mpak.clear();
    }

    ctx->video_w = SNES_WIDTH;
    ctx->video_h = ctx->cfg.overscan_crop ? SNES_HEIGHT : SNES_HEIGHT_EXTENDED;
    ctx->video_fps = Settings.PAL ? static_cast<float>(PAL_PROGRESSIVE_FRAME_RATE) : static_cast<float>(NTSC_PROGRESSIVE_FRAME_RATE);
    ctx->raw_rgba_fb.assign(static_cast<size_t>(ctx->video_w) * static_cast<size_t>(ctx->video_h), 0xFF000000u);
    publish_front_frame(ctx);

    if (Settings.MSU1) ctx->rom_info.hw_flags |= STORM_HW_MSU1;
    if (Settings.SuperFX) ctx->rom_info.hw_flags |= STORM_HW_SUPERFX;
    if (Settings.SA1) ctx->rom_info.hw_flags |= STORM_HW_SA1;
    if (Settings.C4) ctx->rom_info.hw_flags |= STORM_HW_CX4;
    if (Settings.SDD1) ctx->rom_info.hw_flags |= STORM_HW_SDD1;
    if (Settings.SPC7110) ctx->rom_info.hw_flags |= STORM_HW_SPC7110;
    if (Settings.DSP) ctx->rom_info.hw_flags |= STORM_HW_DSP;
    if (Settings.OBC1) ctx->rom_info.hw_flags |= STORM_HW_OBC1;
    if (Settings.BS) ctx->rom_info.hw_flags |= STORM_HW_BSX;

    ctx->nss_credits = 0;
    ctx->nss_timer_seconds = 0;
    ctx->nss_timer_frames = 0;
    ctx->nss_service_mode = false;
    ctx->nss_inst_active = false;
    ctx->prev_nss_keys = 0;
    ctx->netplay_frame = 0;
    ctx->netplay_state_synced = false;
    ctx->netplay_snapshots.clear();
    ctx->netplay_remote_inputs.clear();

    apply_compiler_and_settings(ctx);
    ctx->compiler.reset_session_stats();
    rebind_fastmem(ctx);
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode,
                          ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
    ctx->rewind.reset();
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
    rebuild_cheats_on_core(ctx);
    return 0;
}

bool save_raw_state(StormSnesContext* ctx, std::vector<uint8_t>& out) {
    if (!ctx || !ctx->rom_loaded || !ctx->snes9x_initialized) return false;
    uint32 sz = S9xFreezeSize();
    if (sz == 0) return false;
    out.resize(sz);
    return S9xFreezeGameMem(out.data(), sz) != FALSE;
}

bool load_raw_state(StormSnesContext* ctx, const uint8_t* data, size_t size) {
    if (!ctx || !ctx->rom_loaded || !ctx->snes9x_initialized || !data || size == 0) return false;
    const bool was_msu1 = (Settings.MSU1 != FALSE) || ((ctx->rom_info.hw_flags & STORM_HW_MSU1) != 0);
    if (S9xUnfreezeGameMem(data, static_cast<uint32>(size)) != SUCCESS) return false;
    if (was_msu1) {
        Settings.MSU1 = TRUE;
        S9xRefreshMSU1AudioRate();
    }
    return true;
}

void run_single_core_frame(StormSnesContext* ctx, bool render_video) {
    if (!ctx || !ctx->snes9x_initialized) return;
    std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
    g_active_snes_ctx = ctx;
    IPPU.RenderThisFrame = render_video ? TRUE : FALSE;
    report_snes_inputs_and_nss(ctx);
    S9xMainLoop();
}

} // namespace storm_core

using namespace storm_core;

extern "C" {

STORM_SNES_API const char* storm_snes_version(void) {
    return STORM_SNES_VERSION_STRING;
}

STORM_SNES_API void storm_snes_get_default_config(StormSnesConfig* out_cfg) {
    if (!out_cfg) return;
    std::memset(out_cfg, 0, sizeof(*out_cfg));
    out_cfg->region_override = STORM_REGION_AUTO;
    out_cfg->overscan_crop = 1;
    out_cfg->hires_blend = STORM_HIRES_BLEND_MERGE;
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
        if (Settings.MSU1) {
            S9xRefreshMSU1AudioRate();
        }
    }
    rebind_fastmem(ctx);
    ctx->rewind.reset();
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
    for (int p = 0; p < 5; ++p) {
        storm_snes_set_rumble_state(ctx, p, STORM_RUMBLE_STRONG, 0);
        storm_snes_set_rumble_state(ctx, p, STORM_RUMBLE_WEAK, 0);
    }
    storm_snes_ra_reset(ctx);
}

STORM_SNES_API int storm_snes_set_config(StormSnesContext* ctx, const StormSnesConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    const int keep_rate = ctx->cached_audio_cfg.target_sample_rate;
    ctx->cfg = *cfg;
    ctx->cfg.superfx_overclock_pct = std::clamp(ctx->cfg.superfx_overclock_pct, 50, 800);
    ctx->cached_audio_cfg = make_audio_cfg(ctx->cfg, keep_rate);
    ctx->audio_dsp.set_muted(ctx->cfg.master_volume <= 0.001f);
    ctx->cfg.run_ahead_frames = std::clamp(ctx->cfg.run_ahead_frames, 0, 2);
    constexpr int kMaxRewindMb = (sizeof(void*) == 4) ? 16 : 128;
    ctx->cfg.rewind_buffer_mb = std::clamp(ctx->cfg.rewind_buffer_mb, 1, kMaxRewindMb);
    ctx->user_rewind_custom = (cfg->rewind_buffer_mb != 16 || cfg->rewind_interval != 1);
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode,
                          ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
    return 0;
}

STORM_SNES_API int storm_snes_set_sufami_slot_b(StormSnesContext* ctx, const char* slot_b_path) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::snprintf(ctx->cfg.sufami_slot_b_path, sizeof(ctx->cfg.sufami_slot_b_path), "%s",
                  slot_b_path ? slot_b_path : "");
    if (ctx->rom_loaded && ctx->rom_info.platform == STORM_PLATFORM_SUFAMI_TURBO && !ctx->rom_data.empty()) {
        std::vector<uint8_t> rom_copy = ctx->rom_data;
        std::string vname = ctx->rom_virtual_name;
        unload_active_core(ctx);
        ctx->rom_data = std::move(rom_copy);
        ctx->rom_virtual_name = std::move(vname);
        return init_core_with_loaded_rom(ctx, false);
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
    std::vector<uint8_t> unwrapped;
    std::string vname = rom_path;
    bool is_nss_split = false;
    if (unwrap_rom_zip_if_needed(bytes.data(), bytes.size(), rom_path, unwrapped, vname, is_nss_split)) {
        ctx->rom_data = std::move(unwrapped);
        ctx->rom_virtual_name = std::move(vname);
    } else {
        ctx->rom_data = std::move(bytes);
        ctx->rom_virtual_name = rom_path;
    }
    return init_core_with_loaded_rom(ctx, is_nss_split);
}

STORM_SNES_API int storm_snes_load_rom_buffer(StormSnesContext* ctx, const void* data, size_t size, const char* virtual_name) {
    if (!ctx || !data || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->has_runahead_fb = false;
    unload_active_core(ctx);
    const uint8_t* ptr = static_cast<const uint8_t*>(data);
    std::vector<uint8_t> unwrapped;
    std::string vname = virtual_name ? virtual_name : "";
    bool is_nss_split = false;
    if (unwrap_rom_zip_if_needed(ptr, size, virtual_name, unwrapped, vname, is_nss_split)) {
        ctx->rom_data = std::move(unwrapped);
        ctx->rom_virtual_name = std::move(vname);
    } else {
        ctx->rom_data.assign(ptr, ptr + size);
        ctx->rom_virtual_name = virtual_name ? virtual_name : "";
    }
    return init_core_with_loaded_rom(ctx, is_nss_split);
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
    std::vector<uint8_t> unwrapped;
    std::string vname = rom_path;
    bool is_nss_split = false;
    if (unwrap_rom_zip_if_needed(bytes.data(), bytes.size(), rom_path, unwrapped, vname, is_nss_split)) {
        fill_rom_info_from_buffer(unwrapped.data(), unwrapped.size(), vname.c_str(), STORM_CORE_BRAND_NAME, out_info, is_nss_split);
    } else {
        fill_rom_info_from_buffer(bytes.data(), bytes.size(), rom_path, STORM_CORE_BRAND_NAME, out_info, false);
    }
    return out_info->platform == STORM_PLATFORM_NONE ? -1 : 0;
}

STORM_SNES_API int storm_snes_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormSnesRomInfo* out_info) {
    if (!data || size == 0 || !out_info) return -1;
    std::vector<uint8_t> unwrapped;
    std::string vname = virtual_name ? virtual_name : "";
    bool is_nss_split = false;
    if (unwrap_rom_zip_if_needed(static_cast<const uint8_t*>(data), size, virtual_name, unwrapped, vname, is_nss_split)) {
        fill_rom_info_from_buffer(unwrapped.data(), unwrapped.size(), vname.c_str(), STORM_CORE_BRAND_NAME, out_info, is_nss_split);
    } else {
        fill_rom_info_from_buffer(static_cast<const uint8_t*>(data), size, virtual_name, STORM_CORE_BRAND_NAME, out_info, false);
    }
    return out_info->platform == STORM_PLATFORM_NONE ? -1 : 0;
}

STORM_SNES_API int storm_snes_get_rom_info(const StormSnesContext* ctx, StormSnesRomInfo* out_info) {
    if (!ctx || !out_info) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    *out_info = ctx->rom_info;
    return 0;
}

STORM_SNES_API int storm_snes_run_frame(StormSnesContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;

    ctx->audio_dsp.set_rewind_active(false);
    const bool sample_timing = ((ctx->compiler_perf_sample_ctr++ & 3u) == 0u);
    const auto t0 = sample_timing ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};

    netplay_pre_frame(ctx);

    bool render_video = true;
    if (ctx->frame_skip > 0 && (++ctx->frame_skip_counter <= ctx->frame_skip)) {
        render_video = false;
    } else {
        ctx->frame_skip_counter = 0;
    }

    ctx->has_runahead_fb = false;
    bool captured_runahead_state = false;
    const float ff = ctx->fast_forward.load(std::memory_order_acquire);
    const int ahead = (ctx->hardcore_mode || ff > 1.05f) ? 0 : std::clamp(ctx->cfg.run_ahead_frames, 0, 2);

    if (ahead == 0) {
        ctx->suppress_audio_push = false;
        run_single_core_frame(ctx, render_video);
    } else {
        // Base frame pushes 1x audio; speculative lookahead frames suppress audio (SNES-019)
        ctx->suppress_audio_push = false;
        run_single_core_frame(ctx, render_video);
        if (save_raw_state(ctx, ctx->runahead_state)) {
            captured_runahead_state = true;
            ctx->suppress_audio_push = true;
            for (int i = 0; i < ahead; ++i) {
                run_single_core_frame(ctx, render_video && (i == ahead - 1));
            }
            if (render_video && !ctx->raw_rgba_fb.empty() && ctx->video_w > 0 && ctx->video_h > 0) {
                ctx->runahead_fb = ctx->raw_rgba_fb;
                ctx->runahead_fb_w = ctx->video_w;
                ctx->runahead_fb_h = ctx->video_h;
                ctx->has_runahead_fb = true;
            }
            load_raw_state(ctx, ctx->runahead_state.data(), ctx->runahead_state.size());
            ctx->suppress_audio_push = false;
        }
    }

    if (render_video) {
        publish_front_frame(ctx);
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

STORM_SNES_API int storm_snes_save_sram_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;
    bool ok = true;
    const size_t sz = get_sram_byte_size();
    if (sz > 0 && Memory.SRAM) {
        ok = write_file_bytes(path, Memory.SRAM, sz);
        if (ok) ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + sz);
    }
    const size_t sz_b = get_sufami_slot_b_sram_size();
    if (sz_b > 0) {
        const std::string b_path = std::string(path) + ".slotb";
        if (write_file_bytes(b_path.c_str(), Multi.sramB, sz_b)) {
            ctx->last_sram_b.assign(Multi.sramB, Multi.sramB + sz_b);
        }
    }
    size_t mpak_sz = 0;
    if (uint8_t* mpak = get_bsx_mpak_ptr(&mpak_sz)) {
        const std::string m_path = std::string(path) + ".bsxmpak";
        if (write_file_bytes(m_path.c_str(), mpak, mpak_sz)) {
            ctx->last_mpak.assign(mpak, mpak + mpak_sz);
        }
    }
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_load_sram_file(StormSnesContext* ctx, const char* path) {
    if (!ctx || !path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;

    bool loaded_any = false;
    const size_t sz = get_sram_byte_size();
    if (sz > 0 && Memory.SRAM) {
        std::vector<uint8_t> sram;
        if (read_file_bytes(path, sram)) {
            const size_t n = std::min(sz, sram.size());
            std::memcpy(Memory.SRAM, sram.data(), n);
            ctx->last_sram.assign(Memory.SRAM, Memory.SRAM + sz);
            loaded_any = true;
        }
    }
    const size_t sz_b = get_sufami_slot_b_sram_size();
    if (sz_b > 0) {
        std::vector<uint8_t> sb;
        const std::string b_path = std::string(path) + ".slotb";
        if (read_file_bytes(b_path.c_str(), sb)) {
            const size_t n = std::min(sz_b, sb.size());
            std::memcpy(Multi.sramB, sb.data(), n);
            ctx->last_sram_b.assign(Multi.sramB, Multi.sramB + sz_b);
            loaded_any = true;
        }
    }
    size_t mpak_sz = 0;
    if (uint8_t* mpak = get_bsx_mpak_ptr(&mpak_sz)) {
        std::vector<uint8_t> mp;
        const std::string m_path = std::string(path) + ".bsxmpak";
        if (read_file_bytes(m_path.c_str(), mp)) {
            const size_t n = std::min(mpak_sz, mp.size());
            std::memcpy(mpak, mp.data(), n);
            ctx->last_mpak.assign(mpak, mpak + mpak_sz);
            loaded_any = true;
        }
    }
    if (!loaded_any && sz > 0) return -1;
    rebind_fastmem(ctx);
    return 0;
}

STORM_SNES_API int storm_snes_is_sram_dirty(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return 0;

    const size_t sz = get_sram_byte_size();
    if (sz > 0 && Memory.SRAM) {
        if (ctx->last_sram.empty()) {
            const uint8_t init_v = SNESGameFixes.SRAMInitialValue;
            for (size_t i = 0; i < sz; ++i) {
                if (Memory.SRAM[i] != 0x00 && Memory.SRAM[i] != 0xFF && Memory.SRAM[i] != init_v) return 1;
            }
        } else if (ctx->last_sram.size() != sz || std::memcmp(ctx->last_sram.data(), Memory.SRAM, sz) != 0) {
            return 1;
        }
    }
    const size_t sz_b = get_sufami_slot_b_sram_size();
    if (sz_b > 0 && !ctx->last_sram_b.empty()) {
        if (ctx->last_sram_b.size() != sz_b || std::memcmp(ctx->last_sram_b.data(), Multi.sramB, sz_b) != 0) {
            return 1;
        }
    }
    size_t mpak_sz = 0;
    if (uint8_t* mpak = get_bsx_mpak_ptr(&mpak_sz)) {
        if (!ctx->last_mpak.empty() &&
            (ctx->last_mpak.size() != mpak_sz || std::memcmp(ctx->last_mpak.data(), mpak, mpak_sz) != 0)) {
            return 1;
        }
    }
    return 0;
}

STORM_SNES_API int storm_snes_set_hardcore_mode(StormSnesContext* ctx, int enabled) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    const bool want = (enabled != 0);
    const bool was = ctx->hardcore_mode;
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
            const bool was_nss = (ctx->rom_info.platform == STORM_PLATFORM_NSS);
            unload_active_core(ctx);
            ctx->rom_data = std::move(rom_copy);
            ctx->rom_virtual_name = std::move(name_copy);
            if (init_core_with_loaded_rom(ctx, was_nss) != 0) return -1;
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

STORM_SNES_API void storm_snes_set_rumble_callback(StormSnesContext* ctx, StormSnesRumbleCallback cb, void* user_data) {
    if (!ctx) return;
    std::lock_guard<std::mutex> lock(ctx->rumble_mu);
    ctx->rumble_cb = cb;
    ctx->rumble_ud = user_data;
}

STORM_SNES_API uint32_t storm_snes_get_rumble_state(const StormSnesContext* ctx, int port) {
    if (!ctx || port < 0 || port >= 5) return 0u;
    const uint32_t strong = ctx->rumble_strong[port].load(std::memory_order_acquire);
    const uint32_t weak = ctx->rumble_weak[port].load(std::memory_order_acquire);
    return (strong << 16) | weak;
}

STORM_SNES_API int storm_snes_set_rumble_state(StormSnesContext* ctx, int port, int effect, uint16_t strength) {
    if (!ctx || port < 0 || port >= 5) return 0;
    if (effect == STORM_RUMBLE_STRONG) {
        ctx->rumble_strong[port].store(strength, std::memory_order_release);
    } else if (effect == STORM_RUMBLE_WEAK) {
        ctx->rumble_weak[port].store(strength, std::memory_order_release);
    } else {
        return 0;
    }
    StormSnesRumbleCallback cb = nullptr;
    void* ud = nullptr;
    {
        std::lock_guard<std::mutex> lock(ctx->rumble_mu);
        cb = ctx->rumble_cb;
        ud = ctx->rumble_ud;
    }
    if (cb) {
        return cb(port, effect, strength, ud);
    }
    return 1;
}

} // extern "C"

#ifdef _WIN32
void SetInfoDlgColor(unsigned char, unsigned char, unsigned char) {}
#endif
