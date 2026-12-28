#include "storm_snes_core_internal.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <mutex>

namespace storm_core {

namespace {

int map_interp_to_snes9x(int mode) {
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

uint32_t apply_cc_to_pixel(uint32_t argb, const storm::ColorCorrectionProfile& prof, float strength) {
    if (strength <= 0.001f) return argb;
    const float r0 = static_cast<float>((argb >> 16) & 0xFFu) / 255.0f;
    const float g0 = static_cast<float>((argb >> 8) & 0xFFu) / 255.0f;
    const float b0 = static_cast<float>(argb & 0xFFu) / 255.0f;
    const float lr = std::pow(r0, prof.gamma);
    const float lg = std::pow(g0, prof.gamma);
    const float lb = std::pow(b0, prof.gamma);
    auto clamp01 = [](float v) -> float { return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v); };
    const float mr = clamp01(prof.matrix[0] * lr + prof.matrix[1] * lg + prof.matrix[2] * lb);
    const float mg = clamp01(prof.matrix[3] * lr + prof.matrix[4] * lg + prof.matrix[5] * lb);
    const float mb = clamp01(prof.matrix[6] * lr + prof.matrix[7] * lg + prof.matrix[8] * lb);
    const float inv_g = 1.0f / 2.2f;
    const float cr = clamp01(std::pow(mr, inv_g) * prof.contrast + prof.brightness);
    const float cg = clamp01(std::pow(mg, inv_g) * prof.contrast + prof.brightness);
    const float cb = clamp01(std::pow(mb, inv_g) * prof.contrast + prof.brightness);
    const float fr = r0 + (cr - r0) * strength;
    const float fg = g0 + (cg - g0) * strength;
    const float fb = b0 + (cb - b0) * strength;
    const uint32_t ur = static_cast<uint32_t>(std::clamp(static_cast<int>(fr * 255.0f + 0.5f), 0, 255));
    const uint32_t ug = static_cast<uint32_t>(std::clamp(static_cast<int>(fg * 255.0f + 0.5f), 0, 255));
    const uint32_t ub = static_cast<uint32_t>(std::clamp(static_cast<int>(fb * 255.0f + 0.5f), 0, 255));
    return 0xFF000000u | (ur << 16) | (ug << 8) | ub;
}

} // namespace

const uint32_t* get_rgb565_to_rgba_lut() {
    static uint32_t lut[65536];
    static std::once_flag once;
    std::call_once(once, []() {
        for (uint32_t p = 0; p < 65536u; ++p) {
            const uint32_t r5 = (p >> 11) & 0x1Fu;
            const uint32_t g6 = (p >> 5) & 0x3Fu;
            const uint32_t b5 = p & 0x1Fu;
            const uint32_t r8 = (r5 << 3) | (r5 >> 2);
            const uint32_t g8 = (g6 << 2) | (g6 >> 4);
            const uint32_t b8 = (b5 << 3) | (b5 >> 2);
            lut[p] = 0xFF000000u | (b8 << 16) | (g8 << 8) | r8;
        }
    });
    return lut;
}

void publish_front_frame(StormSnesContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::mutex> flk(ctx->frame_mu);
    if (ctx->has_runahead_fb && !ctx->runahead_fb.empty()) {
        ctx->raw_rgba_front = ctx->runahead_fb;
        ctx->front_w = ctx->runahead_fb_w;
        ctx->front_h = ctx->runahead_fb_h;
    } else {
        ctx->raw_rgba_front = ctx->raw_rgba_fb;
        ctx->front_w = ctx->video_w;
        ctx->front_h = ctx->video_h;
    }
}

StormSnesAudioConfig make_audio_cfg(const StormSnesConfig& c, int dst_rate) {
    StormSnesAudioConfig ac{};
    ac.highpass_mode = c.audio_highpass_mode;
    ac.interp_mode = c.audio_interp_mode;
    for (int i = 0; i < 8; ++i) ac.channel_volumes[i] = c.channel_volumes[i];
    ac.master_volume = c.master_volume;
    ac.msu1_volume = c.msu1_volume;
    ac.dynamic_rate_control = c.dynamic_rate_control;
    ac.drc_max_skew = c.drc_max_skew;
    ac.target_sample_rate = (dst_rate > 0) ? dst_rate : 48000;
    return ac;
}

void apply_compiler_and_settings(StormSnesContext* ctx) {
    if (!ctx || !ctx->snes9x_initialized) return;

    int mode = ctx->compiler.enabled() ? ctx->compiler.mode() : STORM_COMPILER_COMPATIBILITY;
    if (ctx->hardcore_mode) {
        mode = STORM_COMPILER_COMPATIBILITY;
    }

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

    int sfx_pct = ctx->cfg.superfx_overclock_pct;
    int cpu_pct = ctx->cpu_overclock_pct;
    bool reduce_slowdown = (ctx->cfg.reduce_slowdown != 0);
    int interp = ctx->cfg.audio_interp_mode;

    if (mode == STORM_COMPILER_COMPATIBILITY) {
        sfx_pct = 100;
        cpu_pct = 100;
        reduce_slowdown = false;
        if (interp == STORM_AUDIO_INTERP_SINC) interp = STORM_AUDIO_INTERP_GAUSSIAN;
    }

    if (ctx->hardcore_mode) {
        sfx_pct = 100;
        cpu_pct = 100;
        reduce_slowdown = false;
    }

    // Independent SuperFX and Main 65c816 CPU overclocking (SNES-020)
    Settings.SuperFXClockMultiplier = static_cast<uint32>(std::clamp(sfx_pct, 50, 800));
    if (cpu_pct > 100) {
        Settings.OverclockMode = 4;
        const int base_lines = Settings.PAL ? 312 : 262;
        Settings.OverclockExtraScanlines = static_cast<uint32>(std::clamp(((cpu_pct - 100) * base_lines) / 100, 1, 768));
    } else {
        Settings.OverclockMode = 0;
        Settings.OverclockExtraScanlines = 0;
    }

    const bool hi_sprites = reduce_slowdown || (ctx->optimization_profile >= STORM_OPT_BALANCED && mode >= STORM_COMPILER_PERFORMANCE);
    if (reduce_slowdown) {
        Settings.OneClockCycle = 4;
        Settings.OneSlowClockCycle = 5;
        Settings.TwoClockCycles = 6;
    } else {
        Settings.OneClockCycle = 6;
        Settings.OneSlowClockCycle = 8;
        Settings.TwoClockCycles = 12;
    }
    Settings.MaxSpriteTilesPerLine = hi_sprites ? 128 : 34;

    Settings.InterpolationMethod = map_interp_to_snes9x(interp);
    Settings.Mute = (ctx->cfg.master_volume <= 0.001f) ? TRUE : FALSE;

    // Proportional 8-channel S-DSP gain + binary switch & separate MSU-1 volume (SNES-012, SNES-026)
    uint8_t voice_mask = 0;
    for (int ch = 0; ch < 8; ++ch) {
        if (ctx->cfg.channel_volumes[ch] > 0.01f) {
            voice_mask |= static_cast<uint8_t>(1u << ch);
        }
    }
    S9xSetSoundControl(voice_mask);
    S9xSetSoundVoiceVolumes(ctx->cfg.channel_volumes);
    S9xSetMSU1Volume(ctx->cfg.msu1_volume);
}

} // namespace storm_core

using namespace storm_core;

bool8 S9xInitUpdate(void) {
    return TRUE;
}

bool8 S9xDeinitUpdate(int width, int height) {
    StormSnesContext* ctx = g_active_snes_ctx;
    if (!ctx || !GFX.Screen || width <= 0 || height <= 0) return TRUE;

    const int src_h = height;
    int src_offset = 0;
    int target_h = height;
    int top_pad = 0;

    if (ctx->cfg.overscan_crop != 0) {
        if (src_h > SNES_HEIGHT * 2) {
            src_offset = 14;
            target_h = SNES_HEIGHT * 2;
        } else if (src_h > SNES_HEIGHT && src_h != SNES_HEIGHT * 2) {
            src_offset = 7;
            target_h = SNES_HEIGHT;
        }
    } else {
        if (src_h > SNES_HEIGHT_EXTENDED) {
            target_h = SNES_HEIGHT_EXTENDED * 2;
            if (src_h < target_h) {
                top_pad = (target_h - src_h) / 2;
            }
        } else {
            target_h = SNES_HEIGHT_EXTENDED;
            if (src_h < target_h) {
                top_pad = (target_h - src_h) / 2;
            }
        }
    }

    const int hires_blend = ctx->cfg.hires_blend;
    int out_w = width;
    const int stride16 = static_cast<int>(GFX.Pitch >> 1);
    const uint32_t* lut = get_rgb565_to_rgba_lut();
    const bool use_simd = ctx->compiler.simd_active();

    if (width == MAX_SNES_WIDTH && hires_blend == STORM_HIRES_BLEND_MERGE) {
        out_w = width >> 1;
    }

    ctx->raw_rgba_fb.resize(static_cast<size_t>(out_w) * static_cast<size_t>(target_h));
    for (int dst_y = 0; dst_y < target_h; ++dst_y) {
        const int sy = dst_y - top_pad + src_offset;
        uint32_t* drow = ctx->raw_rgba_fb.data() + static_cast<size_t>(dst_y) * out_w;
        if (sy < 0 || sy >= src_h) {
            std::fill_n(drow, out_w, 0xFF000000u);
            continue;
        }
        const uint16_t* srow = GFX.Screen + static_cast<size_t>(sy) * stride16;
        if (width == MAX_SNES_WIDTH && hires_blend == STORM_HIRES_BLEND_MERGE) {
            for (int x = 0; x < out_w; ++x) {
                const uint16_t p0 = srow[x * 2 + 0];
                const uint16_t p1 = srow[x * 2 + 1];
                const uint16_t avg = static_cast<uint16_t>(((p0 & p1) + (((p0 ^ p1) & 0xF7DEu) >> 1)));
                drow[x] = lut[avg];
            }
        } else if (width == MAX_SNES_WIDTH && hires_blend == STORM_HIRES_BLEND_BLUR) {
            uint16_t prev = srow[0];
            for (int x = 0; x < width; ++x) {
                const uint16_t cur = srow[x];
                const uint16_t avg = static_cast<uint16_t>(((prev & cur) + (((prev ^ cur) & 0xF7DEu) >> 1)));
                drow[x] = lut[avg];
                prev = cur;
            }
        } else {
            storm::StormCompiler::rgb565_to_rgba_row(srow, drow, width, lut, use_simd);
        }
    }

    ctx->video_w = out_w;
    ctx->video_h = target_h;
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
    if (frames > 0 && !ctx->suppress_audio_push) {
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

extern "C" {

STORM_SNES_API int storm_snes_get_video_info(const StormSnesContext* ctx, int* out_w, int* out_h, float* out_fps) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    std::lock_guard<std::mutex> flk(ctx->frame_mu);
    if (out_w) *out_w = (ctx->front_w > 0) ? ctx->front_w : ctx->video_w;
    if (out_h) *out_h = (ctx->front_h > 0) ? ctx->front_h : ctx->video_h;
    if (out_fps) *out_fps = ctx->video_fps;
    return 0;
}

STORM_SNES_API int storm_snes_get_frame_dimensions(const StormSnesContext* ctx, int* out_w, int* out_h) {
    return storm_snes_get_video_info(ctx, out_w, out_h, nullptr);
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

STORM_SNES_API int storm_snes_copy_raw_frame_rgba(const StormSnesContext* ctx, uint32_t* dst, int dst_capacity_pixels, int* out_w, int* out_h) {
    if (!ctx || !dst || dst_capacity_pixels <= 0) return -1;
    std::lock_guard<std::mutex> flk(ctx->frame_mu);
    if (!ctx->rom_loaded || ctx->raw_rgba_front.empty() || ctx->front_w <= 0 || ctx->front_h <= 0) return -1;
    const size_t n = static_cast<size_t>(ctx->front_w) * static_cast<size_t>(ctx->front_h);
    if (static_cast<size_t>(dst_capacity_pixels) < n || ctx->raw_rgba_front.size() < n) return -1;
    std::memcpy(dst, ctx->raw_rgba_front.data(), n * sizeof(uint32_t));
    if (out_w) *out_w = ctx->front_w;
    if (out_h) *out_h = ctx->front_h;
    return 0;
}

STORM_SNES_API int storm_snes_get_color_correction_mode(const StormSnesContext* ctx) {
    if (!ctx) return STORM_COLOR_CORRECTION_DISABLED;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    return ctx->cfg.color_correction_mode;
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

STORM_SNES_API int storm_snes_render_postprocess_preview(const int32_t* src_argb, int src_w, int src_h,
                                                         int display_mode, int color_correction_mode, float cc_strength,
                                                         int fsr_mode, float rcas_sharpness, int fsr_quality,
                                                         int depth_3d_mode, float depth_3d_strength,
                                                         int32_t* dst_argb, int dst_w, int dst_h) {
    (void)fsr_mode;
    (void)rcas_sharpness;
    (void)fsr_quality;
    (void)depth_3d_strength;
    if (!src_argb || !dst_argb || src_w <= 0 || src_h <= 0 || dst_w <= 0 || dst_h <= 0) return -1;

    const storm::ColorCorrectionProfile& cc_prof = storm::get_color_correction_profile(color_correction_mode);
    const float eff_cc = (color_correction_mode == STORM_COLOR_CORRECTION_DISABLED) ? 0.0f : std::clamp(cc_strength, 0.0f, 1.0f);
    const bool use_linear = (display_mode == STORM_VIDEO_FILTER_BILINEAR || display_mode == STORM_VIDEO_FILTER_SHARP_BILINEAR ||
                             display_mode == STORM_VIDEO_FILTER_FSR1 || display_mode == STORM_VIDEO_FILTER_FSR3);

    for (int y = 0; y < dst_h; ++y) {
        const float fy = (static_cast<float>(y) + 0.5f) * static_cast<float>(src_h) / static_cast<float>(dst_h) - 0.5f;
        const int y0 = std::clamp(static_cast<int>(std::floor(fy)), 0, src_h - 1);
        const int y1 = std::min(y0 + 1, src_h - 1);
        const float wy = std::clamp(fy - static_cast<float>(y0), 0.0f, 1.0f);

        for (int x = 0; x < dst_w; ++x) {
            const float fx = (static_cast<float>(x) + 0.5f) * static_cast<float>(src_w) / static_cast<float>(dst_w) - 0.5f;
            uint32_t px;
            if (!use_linear) {
                const int sx = std::clamp(static_cast<int>(fx + 0.5f), 0, src_w - 1);
                const int sy = std::clamp(static_cast<int>(fy + 0.5f), 0, src_h - 1);
                px = static_cast<uint32_t>(src_argb[sy * src_w + sx]);
            } else {
                const int x0 = std::clamp(static_cast<int>(std::floor(fx)), 0, src_w - 1);
                const int x1 = std::min(x0 + 1, src_w - 1);
                const float wx = std::clamp(fx - static_cast<float>(x0), 0.0f, 1.0f);
                const uint32_t c00 = static_cast<uint32_t>(src_argb[y0 * src_w + x0]);
                const uint32_t c10 = static_cast<uint32_t>(src_argb[y0 * src_w + x1]);
                const uint32_t c01 = static_cast<uint32_t>(src_argb[y1 * src_w + x0]);
                const uint32_t c11 = static_cast<uint32_t>(src_argb[y1 * src_w + x1]);
                auto lerp_ch = [&](int shift) -> uint32_t {
                    const float p00 = static_cast<float>((c00 >> shift) & 0xFFu);
                    const float p10 = static_cast<float>((c10 >> shift) & 0xFFu);
                    const float p01 = static_cast<float>((c01 >> shift) & 0xFFu);
                    const float p11 = static_cast<float>((c11 >> shift) & 0xFFu);
                    const float top = p00 + (p10 - p00) * wx;
                    const float bot = p01 + (p11 - p01) * wx;
                    return static_cast<uint32_t>(std::clamp(static_cast<int>(top + (bot - top) * wy + 0.5f), 0, 255));
                };
                px = 0xFF000000u | (lerp_ch(16) << 16) | (lerp_ch(8) << 8) | lerp_ch(0);
            }
            if (eff_cc > 0.001f) {
                px = apply_cc_to_pixel(px, cc_prof, eff_cc);
            }
            if (display_mode == STORM_VIDEO_FILTER_CRT_SCANLINES && (y & 1) == 1) {
                const uint32_t r = (((px >> 16) & 0xFFu) * 185u) >> 8;
                const uint32_t g = (((px >> 8) & 0xFFu) * 185u) >> 8;
                const uint32_t b = ((px & 0xFFu) * 185u) >> 8;
                px = 0xFF000000u | (r << 16) | (g << 8) | b;
            } else if (depth_3d_mode == 2) {
                const uint32_t r = (px >> 16) & 0xFFu;
                const uint32_t g = (((px >> 8) & 0xFFu) * 210u) >> 8;
                const uint32_t b = (px & 0xFFu);
                px = 0xFF000000u | (r << 16) | (g << 8) | b;
            }
            dst_argb[y * dst_w + x] = static_cast<int32_t>(px);
        }
    }
    return 0;
}

STORM_SNES_API int storm_snes_read_audio(StormSnesContext* ctx, int16_t* dst_interleaved, int max_frames) {
    if (!ctx || !dst_interleaved || max_frames <= 0) return 0;
    return ctx->audio_dsp.read_frames(dst_interleaved, max_frames);
}

STORM_SNES_API void storm_snes_set_channel_volumes(StormSnesContext* ctx, const float* vols_8) {
    if (!ctx || !vols_8) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    for (int i = 0; i < 8; ++i) {
        ctx->cfg.channel_volumes[i] = std::clamp(vols_8[i], 0.0f, 2.0f);
        ctx->cached_audio_cfg.channel_volumes[i] = ctx->cfg.channel_volumes[i];
    }
    if (ctx->snes9x_initialized) {
        std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
        g_active_snes_ctx = ctx;
        apply_compiler_and_settings(ctx);
    }
}

STORM_SNES_API void storm_snes_set_msu1_volume(StormSnesContext* ctx, float volume) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg.msu1_volume = std::clamp(volume, 0.0f, 2.0f);
    ctx->cached_audio_cfg.msu1_volume = ctx->cfg.msu1_volume;
    if (ctx->snes9x_initialized) {
        std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
        g_active_snes_ctx = ctx;
        S9xSetMSU1Volume(ctx->cfg.msu1_volume);
    }
}

STORM_SNES_API int storm_snes_is_msu1_active(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return 0;
    return (Settings.MSU1 || (ctx->rom_info.hw_flags & STORM_HW_MSU1) != 0) ? 1 : 0;
}

STORM_SNES_API void storm_snes_set_output_sample_rate(StormSnesContext* ctx, int sample_rate) {
    if (!ctx || sample_rate <= 0) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cached_audio_cfg.target_sample_rate = std::clamp(sample_rate, 8000, 192000);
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


STORM_SNES_API void storm_snes_set_audio_latency_ms(StormSnesContext* ctx, int latency_ms) {
    (void)ctx;
    (void)latency_ms;
}


STORM_SNES_API void storm_snes_set_audio_stereo_panorama(StormSnesContext* ctx, int level_0_to_12) {
    if (ctx) ctx->audio_dsp.set_stereo_panorama(level_0_to_12);
}

STORM_SNES_API void storm_snes_flush_rewind_audio(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->audio_dsp.flush_rewind_audio();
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
    const int s = std::clamp(ctx->upscale_scale, 1, 4);
    if (out_w) *out_w = w * s;
    if (out_h) *out_h = h * s;
    return 0;
}

STORM_SNES_API int storm_snes_copy_upscaled_frame(StormSnesContext* ctx, uint32_t* dst, int dst_stride_px,
                                                  int pixel_format, int* out_w, int* out_h) {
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

STORM_SNES_API void storm_snes_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int use_simd) {
    storm::StormCompiler::swizzle_rgba_to_bgra(src, dst, count, use_simd != 0);
}

STORM_SNES_API void storm_snes_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale,
                                                  uint32_t* dst, int dst_stride_px, int use_simd) {
    static thread_local std::vector<uint32_t> scratch;
    storm::upscale_rgba_frame_to(src, sw, sh, scale, STORM_UPSCALE_NONE, dst, dst_stride_px,
                                 STORM_PIXEL_FORMAT_RGBA8888, use_simd != 0, scratch);
}

STORM_SNES_API int storm_snes_set_audio_config(StormSnesContext* ctx, const StormSnesAudioConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg.audio_highpass_mode = cfg->highpass_mode;
    ctx->cfg.audio_interp_mode = cfg->interp_mode;
    for (int i = 0; i < 8; ++i) ctx->cfg.channel_volumes[i] = std::clamp(cfg->channel_volumes[i], 0.0f, 2.0f);
    ctx->cfg.master_volume = std::clamp(cfg->master_volume, 0.0f, 2.0f);
    ctx->cfg.msu1_volume = std::clamp(cfg->msu1_volume, 0.0f, 2.0f);
    ctx->cfg.dynamic_rate_control = cfg->dynamic_rate_control;
    ctx->cfg.drc_max_skew = cfg->drc_max_skew;
    ctx->cached_audio_cfg = make_audio_cfg(ctx->cfg, cfg->target_sample_rate);
    ctx->audio_dsp.set_muted(ctx->cfg.master_volume <= 0.001f);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
    return 0;
}

STORM_SNES_API void storm_snes_set_fast_forward(StormSnesContext* ctx, float mult) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!std::isfinite(mult)) mult = 1.0f;
    if (mult <= 0.0f) mult = 16.0f;
    if (ctx->hardcore_mode && mult < 1.0f) mult = 1.0f;
    const float clamped = std::clamp(mult, 0.25f, 16.0f);
    ctx->fast_forward.store(clamped, std::memory_order_release);
    ctx->audio_dsp.set_fast_forward_mult(clamped);
}

STORM_SNES_API void storm_snes_set_performance(StormSnesContext* ctx, int cpu_overclock_pct, int frame_skip) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) cpu_overclock_pct = 100;
    ctx->cpu_overclock_pct = std::clamp(cpu_overclock_pct, 50, 400);
    ctx->frame_skip = std::clamp(frame_skip, 0, 4);
    if (ctx->rom_loaded) {
        apply_compiler_and_settings(ctx);
    }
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
    constexpr int kMaxRewindMb = (sizeof(void*) == 4) ? 16 : 128;
    rw_mb = std::clamp(rw_mb, 1, kMaxRewindMb);
    ctx->cached_audio_cfg.drc_max_skew = ctx->cfg.drc_max_skew;
    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode, rw_mb, rw_interval);
    if (ctx->rom_loaded) apply_compiler_and_settings(ctx);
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

STORM_SNES_API const char* storm_snes_b2_detect_simd(int* out_hw_simd) {
    bool hw = false;
    const char* name = storm::StormCompiler::detect_simd_backend(&hw);
    if (out_hw_simd) *out_hw_simd = hw ? 1 : 0;
    return name;
}

STORM_SNES_API int storm_snes_rewind_step(StormSnesContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;

    ctx->audio_dsp.flush_rewind_audio();
    if (!ctx->rewind.pop_state(ctx->scratch_state, ctx->compiler.simd_active())) {
        ctx->audio_dsp.set_rewind_active(false);
        return -1;
    }
    ctx->has_runahead_fb = false;
    bool ok = load_raw_state(ctx, ctx->scratch_state.data(), ctx->scratch_state.size());
    if (ok) {
        rebind_fastmem(ctx);
        // Advance 1 frame with audio suppressed so the rewound video frame renders cleanly (E242)
        ctx->suppress_audio_push = true;
        run_single_core_frame(ctx, true);
        ctx->suppress_audio_push = false;
        publish_front_frame(ctx);
    }
    ctx->audio_dsp.set_rewind_active(false);
    return ok ? 0 : -1;
}

STORM_SNES_API int storm_snes_rewind_available_frames(const StormSnesContext* ctx) {
    if (!ctx) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    return ctx->rewind.available_frames();
}

} // extern "C"
