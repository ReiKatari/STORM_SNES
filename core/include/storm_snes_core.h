#ifndef STORM_SNES_CORE_H
#define STORM_SNES_CORE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#if defined(_WIN32)
  #if defined(STORM_SNES_STATIC)
    #define STORM_SNES_API
  #elif defined(STORM_SNES_EXPORTS)
    #define STORM_SNES_API __declspec(dllexport)
  #else
    #define STORM_SNES_API __declspec(dllimport)
  #endif
#else
  #define STORM_SNES_API __attribute__((visibility("default")))
#endif

#define STORM_SNES_VERSION_STRING "1.4.22"

/* Key bitmask (SNES Joypad + Nintendo Super System Arcade buttons) */
enum {
    STORM_KEY_B       = 1u << 0,
    STORM_KEY_Y       = 1u << 1,
    STORM_KEY_SELECT  = 1u << 2,
    STORM_KEY_START   = 1u << 3,
    STORM_KEY_UP      = 1u << 4,
    STORM_KEY_DOWN    = 1u << 5,
    STORM_KEY_LEFT    = 1u << 6,
    STORM_KEY_RIGHT   = 1u << 7,
    STORM_KEY_A       = 1u << 8,
    STORM_KEY_X       = 1u << 9,
    STORM_KEY_L       = 1u << 10,
    STORM_KEY_R       = 1u << 11,
    STORM_KEY_COIN    = 1u << 12,
    STORM_KEY_1P      = 1u << 13,
    STORM_KEY_INST    = 1u << 14,
    STORM_KEY_2P      = 1u << 15,
    STORM_KEY_SERVICE = 1u << 16,
};

/* Expansion / Peripheral devices (SNES-064) */
enum {
    STORM_EXP_DEVICE_PAD        = 0,
    STORM_EXP_DEVICE_MOUSE      = 1,
    STORM_EXP_DEVICE_SUPERSCOPE = 2,
    STORM_EXP_DEVICE_JUSTIFIER  = 3,
    STORM_EXP_DEVICE_MULTITAP   = 4,
};

/* Rumble motor effect indices (matches libretro retro_rumble_effect) */
enum {
    STORM_RUMBLE_STRONG = 0,
    STORM_RUMBLE_WEAK   = 1,
};

typedef int (*StormSnesRumbleCallback)(int port, int effect, uint16_t strength, void* user_data);

/* Platform identifiers (6 SNES-family platforms) */
enum {
    STORM_PLATFORM_NONE         = 0,
    STORM_PLATFORM_SNES         = 1, /* Super Nintendo Entertainment System */
    STORM_PLATFORM_SFC          = 2, /* Nintendo Super Famicom */
    STORM_PLATFORM_SATELLAVIEW  = 3, /* Nintendo Satellaview */
    STORM_PLATFORM_SUFAMI_TURBO = 4, /* Bandai Sufami Turbo */
    STORM_PLATFORM_NSS          = 5, /* Nintendo Super System */
    STORM_PLATFORM_MSU1         = 6, /* Super Nintendo Entertainment System (MSU-1) */
};

/* Unified core routing */
enum {
    STORM_CORE_UNIFIED = 0,
};

/* Video region override */
enum {
    STORM_REGION_AUTO = 0,
    STORM_REGION_NTSC = 1,
    STORM_REGION_PAL  = 2,
};

/* Hi-Res 512px horizontal blend mode */
enum {
    STORM_HIRES_BLEND_OFF   = 0,
    STORM_HIRES_BLEND_BLUR  = 1,
    STORM_HIRES_BLEND_MERGE = 2,
};

/* Pixel output formats for storm_snes_copy_frame */
enum {
    STORM_PIXEL_FORMAT_RGBA8888 = 0,
    STORM_PIXEL_FORMAT_BGRA8888 = 1,
};

/* Color correction modes (SNES NTSC/CRT gamma & contrast curves) */
enum {
    STORM_COLOR_CORRECTION_DISABLED        = 0,
    STORM_COLOR_CORRECTION_CRT_GAMMA       = 1,
    STORM_COLOR_CORRECTION_MODERN_BALANCED = 2,
    STORM_COLOR_CORRECTION_MODERN_BOOST    = 3,
    STORM_COLOR_CORRECTION_REDUCE_CONTRAST = 4,
    STORM_COLOR_CORRECTION_LOW_CONTRAST    = 5,
    STORM_COLOR_CORRECTION_MODERN_ACCURATE = 6,
};

/* Video filter modes */
enum {
    STORM_VIDEO_FILTER_NEAREST        = 0,
    STORM_VIDEO_FILTER_BILINEAR       = 1,
    STORM_VIDEO_FILTER_CRT_MASK       = 2,
    STORM_VIDEO_FILTER_RGB_SUBPIXEL   = 3,
    STORM_VIDEO_FILTER_XBRZ_LITE      = 4,
    STORM_VIDEO_FILTER_CRT_SCANLINES  = 5,
    STORM_VIDEO_FILTER_SHARP_BILINEAR = 6,
    STORM_VIDEO_FILTER_FSR1           = 7,
    STORM_VIDEO_FILTER_FSR3           = 8,
};

/* FSR quality modes (0..5 aligned with STORM_FSR_QUALITY_*) */
enum {
    STORM_FSR_QUALITY_NATIVE            = 0,
    STORM_FSR_QUALITY_SUPER_QUALITY     = 1,
    STORM_FSR_QUALITY_ULTRA             = 1,
    STORM_FSR_QUALITY_QUALITY           = 2,
    STORM_FSR_QUALITY_BALANCED          = 3,
    STORM_FSR_QUALITY_PERFORMANCE       = 4,
    STORM_FSR_QUALITY_ULTRA_PERFORMANCE = 5,
};

/* Audio high-pass filter modes */
enum {
    STORM_AUDIO_HIGHPASS_OFF       = 0,
    STORM_AUDIO_HIGHPASS_ACCURATE  = 1,
    STORM_AUDIO_HIGHPASS_REMOVE_DC = 2,
};

/* Audio interpolation modes (DSP Gaussian/Hermite/Linear/Cubic/Sinc) */
enum {
    STORM_AUDIO_INTERP_NEAREST  = 0,
    STORM_AUDIO_INTERP_LINEAR   = 1,
    STORM_AUDIO_INTERP_GAUSSIAN = 2,
    STORM_AUDIO_INTERP_HERMITE  = 3,
    STORM_AUDIO_INTERP_CUBIC    = 4,
    STORM_AUDIO_INTERP_SINC     = 5,
};

/* Cartridge enhancement chip & hardware capability flags */
enum {
    STORM_HW_SUPERFX = 1u << 0,
    STORM_HW_SA1     = 1u << 1,
    STORM_HW_CX4     = 1u << 2,
    STORM_HW_SDD1    = 1u << 3,
    STORM_HW_SPC7110 = 1u << 4,
    STORM_HW_DSP     = 1u << 5,
    STORM_HW_OBC1    = 1u << 6,
    STORM_HW_BSX     = 1u << 7,
    STORM_HW_SUFAMI  = 1u << 8,
    STORM_HW_MSU1    = 1u << 9,
    STORM_HW_RTC     = 1u << 10,
    STORM_HW_HIROM   = 1u << 11,
    STORM_HW_PAL     = 1u << 12,
};

/* Memory regions for storm_snes_read_memory / write_memory */
enum {
    STORM_MEM_CART_ROM   = 0,
    STORM_MEM_CART_RAM   = 1,
    STORM_MEM_WRAM       = 2,
    STORM_MEM_VRAM       = 3,
    STORM_MEM_IRAM       = 4,
    STORM_MEM_OAM        = 5,
    STORM_MEM_CGRAM      = 6,
    STORM_MEM_APU_RAM    = 7,
    STORM_MEM_SYSTEM_BUS = 8,
};

/* Resolution upscale algorithms (1x..4x internal upscaling) */
enum {
    STORM_UPSCALE_NONE      = 0,
    STORM_UPSCALE_XBRZ      = 1,
    STORM_UPSCALE_SCALE_EPX = 2,
    STORM_UPSCALE_MMPX      = 3,
    STORM_UPSCALE_LCD_HD    = 4,
    STORM_UPSCALE_CRT_HD    = 5,
};

/* RAM Cheat Finder comparison operators */
enum {
    STORM_SEARCH_EQ        = 0,
    STORM_SEARCH_NEQ       = 1,
    STORM_SEARCH_GT        = 2,
    STORM_SEARCH_LT        = 3,
    STORM_SEARCH_CHANGED   = 4,
    STORM_SEARCH_UNCHANGED = 5,
    STORM_SEARCH_INCREASED = 6,
    STORM_SEARCH_DECREASED = 7,
};

#define STORM_CORE_BRAND_NAME     "STORM CORE"
#define STORM_COMPILER_BRAND_NAME "STORM COMPILER"

/* Device Optimization Profiles */
enum {
    STORM_OPT_LITE          = 0,
    STORM_OPT_BALANCED      = 1,
    STORM_OPT_PERFORMANCE   = 2,
    STORM_OPT_HIGH_ACCURACY = 3,
};

/* 5-Profile STORM COMPILER execution modes */
enum {
    STORM_COMPILER_COMPATIBILITY = 0, /* Compatibility: 100% stock SNES timing, Gaussian DSP, no overclock */
    STORM_COMPILER_BALANCED      = 1, /* Balanced: SIMD + FastMem + Gaussian DSP */
    STORM_COMPILER_PERFORMANCE   = 2, /* Performance: SIMD + FastMem + SuperFX 150% + Reduce Slowdown */
    STORM_COMPILER_ULTRA         = 3, /* Ultra: SIMD + FastMem + SuperFX 200% + Reduce Slowdown + Sinc/Hermite + Zero-Copy */
    STORM_COMPILER_AUTO          = 4, /* Auto: Adaptive device/SIMD profile selection */
};

/* RetroAchievements SNES Console ID */
#define STORM_RA_CONSOLE_SNES 3

typedef struct StormSnesContext StormSnesContext;

typedef struct StormSnesRomInfo {
    int      platform;
    char     title[64];
    char     game_code[16];
    char     maker[8];
    char     region[16];
    uint32_t crc32;
    char     md5[33];
    uint32_t rom_size;
    uint32_t hw_flags;
    char     active_core[16];
} StormSnesRomInfo;

typedef struct StormSnesAudioConfig {
    int   highpass_mode;
    int   interp_mode;
    float channel_volumes[8]; /* SPC700 channels 1..8 */
    float master_volume;
    float msu1_volume;
    int   dynamic_rate_control;
    float drc_max_skew;
    int   target_sample_rate; /* default 48000 */
} StormSnesAudioConfig;

typedef struct StormSnesConfig {
    int   region_override;       /* STORM_REGION_* */
    int   overscan_crop;         /* 1=224/448, 0=239/478 */
    int   hires_blend;           /* STORM_HIRES_BLEND_* */
    int   superfx_overclock_pct; /* 100..400 */
    int   reduce_slowdown;       /* 0 or 1 */
    int   color_correction_mode; /* STORM_COLOR_CORRECTION_* */
    int   video_filter;          /* STORM_VIDEO_FILTER_* */
    int   audio_highpass_mode;   /* STORM_AUDIO_HIGHPASS_* */
    int   audio_interp_mode;     /* STORM_AUDIO_INTERP_* */
    float channel_volumes[8];    /* SPC700 channels 1..8 */
    float master_volume;         /* 0.0..2.0 */
    float msu1_volume;           /* 0.0..2.0 */
    int   run_ahead_frames;      /* 0..2 */
    int   rewind_enabled;        /* 0 or 1 */
    int   rewind_buffer_mb;      /* e.g. 16 */
    int   rewind_interval;       /* frames between snapshots */
    int   dynamic_rate_control;  /* 0 or 1 */
    float drc_max_skew;          /* e.g. 0.005 */
    char  bsx_bios_path[512];    /* BS-X.bin */
    char  sufami_bios_path[512]; /* STBIOS.bin */
    char  sufami_slot_b_path[512];
} StormSnesConfig;

typedef struct StormSnesCompilerStats {
    int      enabled;
    int      mode;
    int      idle_opt_active;
    int      simd_enabled;
    uint64_t fastmem_hits;
    uint64_t fastmem_misses;
    uint64_t simd_frames_processed;
    uint64_t simd_rewind_blocks_scanned;
    uint64_t zero_copy_frames;
    double   avg_frame_time_us;
    char     compiler_name[32];
    char     core_name[32];
    char     simd_backend[32];
} StormSnesCompilerStats;

/* Lifecycle */
STORM_SNES_API const char* storm_snes_version(void);
STORM_SNES_API StormSnesContext* storm_snes_create(void);
STORM_SNES_API void storm_snes_destroy(StormSnesContext* ctx);
STORM_SNES_API void storm_snes_reset(StormSnesContext* ctx);

/* Configuration */
STORM_SNES_API void storm_snes_get_default_config(StormSnesConfig* out_cfg);
STORM_SNES_API int storm_snes_set_config(StormSnesContext* ctx, const StormSnesConfig* cfg);
STORM_SNES_API int storm_snes_set_audio_config(StormSnesContext* ctx, const StormSnesAudioConfig* cfg);

/* ROM loading & inspection */
STORM_SNES_API int storm_snes_load_rom_file(StormSnesContext* ctx, const char* rom_path);
STORM_SNES_API int storm_snes_load_rom_buffer(StormSnesContext* ctx, const void* data, size_t size, const char* virtual_name);
STORM_SNES_API void storm_snes_unload_rom(StormSnesContext* ctx);
STORM_SNES_API int storm_snes_inspect_rom_file(const char* rom_path, StormSnesRomInfo* out_info);
STORM_SNES_API int storm_snes_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormSnesRomInfo* out_info);
STORM_SNES_API int storm_snes_get_rom_info(const StormSnesContext* ctx, StormSnesRomInfo* out_info);

/* IPS/UPS/BPS soft patching */
STORM_SNES_API int storm_snes_apply_patch_file(StormSnesContext* ctx, const char* patch_path);
STORM_SNES_API int storm_snes_apply_patch_buffer(const void* rom_data, size_t rom_size,
                                                 const void* patch_data, size_t patch_size,
                                                 uint8_t** out_patched, size_t* out_size);
STORM_SNES_API void storm_snes_free_buffer(void* ptr);

/* Execution */
STORM_SNES_API void storm_snes_set_keys(StormSnesContext* ctx, uint32_t mask);
STORM_SNES_API void storm_snes_set_port_keys(StormSnesContext* ctx, int port, uint32_t mask);
STORM_SNES_API void storm_snes_set_player_keys(StormSnesContext* ctx, int player_0_to_4, uint32_t mask);
STORM_SNES_API void storm_snes_set_peripheral_device(StormSnesContext* ctx, int device);
STORM_SNES_API void storm_snes_set_pointer_input(StormSnesContext* ctx, float norm_x, float norm_y, int buttons_mask, int offscreen);
STORM_SNES_API void storm_snes_set_rumble_callback(StormSnesContext* ctx, StormSnesRumbleCallback cb, void* user_data);
STORM_SNES_API uint32_t storm_snes_get_rumble_state(const StormSnesContext* ctx, int port);
STORM_SNES_API int  storm_snes_set_rumble_state(StormSnesContext* ctx, int port, int effect, uint16_t strength);
STORM_SNES_API int  storm_snes_set_sufami_slot_b(StormSnesContext* ctx, const char* slot_b_path);
STORM_SNES_API int  storm_snes_nss_get_state(const StormSnesContext* ctx, int32_t* out_credits, int32_t* out_timer_seconds, int32_t* out_dip_mask, int32_t* out_flags);
STORM_SNES_API void storm_snes_nss_set_dip(StormSnesContext* ctx, int32_t dip_mask);
STORM_SNES_API int  storm_snes_run_frame(StormSnesContext* ctx);
STORM_SNES_API void storm_snes_set_fast_forward(StormSnesContext* ctx, float mult);

/* Video */
STORM_SNES_API int storm_snes_get_video_info(const StormSnesContext* ctx, int* out_w, int* out_h, float* out_fps);
STORM_SNES_API int storm_snes_get_frame_dimensions(const StormSnesContext* ctx, int* out_w, int* out_h);
STORM_SNES_API int storm_snes_copy_frame(StormSnesContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format);
STORM_SNES_API int storm_snes_copy_raw_frame_rgba(const StormSnesContext* ctx, uint32_t* dst, int dst_capacity_pixels, int* out_w, int* out_h);
STORM_SNES_API int storm_snes_get_raw_frame_rgba(const StormSnesContext* ctx, const uint32_t** out_ptr, int* out_w, int* out_h);
STORM_SNES_API int storm_snes_get_color_correction_mode(const StormSnesContext* ctx);
STORM_SNES_API int storm_snes_render_postprocess_preview(const int32_t* src_argb, int src_w, int src_h,
                                                         int display_mode, int color_correction_mode, float cc_strength,
                                                         int fsr_mode, float rcas_sharpness, int fsr_quality,
                                                         int depth_3d_mode, float depth_3d_strength,
                                                         int32_t* dst_argb, int dst_w, int dst_h);

/* Audio */
STORM_SNES_API int storm_snes_read_audio(StormSnesContext* ctx, int16_t* dst_interleaved, int max_frames);
STORM_SNES_API void storm_snes_set_channel_volumes(StormSnesContext* ctx, const float* vols_8);
STORM_SNES_API void storm_snes_set_msu1_volume(StormSnesContext* ctx, float volume);
STORM_SNES_API int  storm_snes_is_msu1_active(const StormSnesContext* ctx);
STORM_SNES_API void storm_snes_set_output_sample_rate(StormSnesContext* ctx, int sample_rate);
STORM_SNES_API void storm_snes_set_audio_buffer_level(StormSnesContext* ctx, float fill_ratio);
STORM_SNES_API void storm_snes_set_rewind_active(StormSnesContext* ctx, int active);
STORM_SNES_API void storm_snes_set_audio_latency_ms(StormSnesContext* ctx, int latency_ms);
STORM_SNES_API void storm_snes_set_audio_stereo_panorama(StormSnesContext* ctx, int level_0_to_12);
STORM_SNES_API void storm_snes_flush_rewind_audio(StormSnesContext* ctx);

/* Savestates & SRAM */
STORM_SNES_API int storm_snes_save_state_file(StormSnesContext* ctx, const char* path);
STORM_SNES_API int storm_snes_load_state_file(StormSnesContext* ctx, const char* path);
STORM_SNES_API int storm_snes_save_state_buffer(StormSnesContext* ctx, void* dst, size_t capacity, size_t* out_size);
STORM_SNES_API int storm_snes_load_state_buffer(StormSnesContext* ctx, const void* src, size_t size);
STORM_SNES_API int storm_snes_save_sram_file(StormSnesContext* ctx, const char* path);
STORM_SNES_API int storm_snes_load_sram_file(StormSnesContext* ctx, const char* path);
STORM_SNES_API int storm_snes_is_sram_dirty(const StormSnesContext* ctx);

/* Rewind */
STORM_SNES_API int storm_snes_rewind_step(StormSnesContext* ctx);
STORM_SNES_API int storm_snes_rewind_available_frames(const StormSnesContext* ctx);

/* Cheats (Pro Action Replay / Game Genie / Raw) */
STORM_SNES_API void storm_snes_cheats_clear(StormSnesContext* ctx);
STORM_SNES_API int storm_snes_cheat_add(StormSnesContext* ctx, const char* name, const char* code, int enabled);

/* Memory & RetroAchievements */
STORM_SNES_API size_t storm_snes_read_memory(const StormSnesContext* ctx, int region, uint32_t addr, uint8_t* dst, size_t len);
STORM_SNES_API int storm_snes_write_memory(StormSnesContext* ctx, int region, uint32_t addr, const uint8_t* src, size_t len);
STORM_SNES_API int storm_snes_compute_ra_hash(const char* rom_path, int platform, char* out_hash_33);
STORM_SNES_API int storm_snes_compute_ra_hash_buffer(const void* data, size_t size, int platform, char* out_hash_33);
STORM_SNES_API int storm_snes_get_loaded_ra_hash(const StormSnesContext* ctx, char* out_hash_33);

/* Resolution Upscaling & Performance */
STORM_SNES_API void storm_snes_set_upscale(StormSnesContext* ctx, int scale_1_to_4, int upscale_mode);
STORM_SNES_API int storm_snes_get_upscaled_size(const StormSnesContext* ctx, int* out_w, int* out_h);
STORM_SNES_API int storm_snes_copy_upscaled_frame(StormSnesContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format, int* out_w, int* out_h);
STORM_SNES_API void storm_snes_set_performance(StormSnesContext* ctx, int cpu_overclock_pct, int frame_skip);

/* RAM Cheat Finder */
STORM_SNES_API int storm_snes_mem_search_reset(StormSnesContext* ctx, int region, int value_size_bytes);
STORM_SNES_API int storm_snes_mem_search_filter(StormSnesContext* ctx, int cmp_op, uint32_t target_value);
STORM_SNES_API int storm_snes_mem_search_get_results(const StormSnesContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count);

/* Device Optimization & 5-Profile STORM COMPILER Telemetry */
STORM_SNES_API void storm_snes_set_optimization_profile(StormSnesContext* ctx, int profile);
STORM_SNES_API void storm_snes_set_compiler_config(StormSnesContext* ctx, int enabled, int mode);
STORM_SNES_API int storm_snes_get_compiler_stats(const StormSnesContext* ctx, StormSnesCompilerStats* out_stats);
STORM_SNES_API int storm_snes_resolve_compiler_mode(int mode);

/* RetroAchievements Hardcore Gatekeeper & Live Runtime (rcheevos 12.5.0) */
#define STORM_ERR_HARDCORE_BLOCKED (-10)

enum {
    STORM_RA_EVENT_NONE              = 0,
    STORM_RA_EVENT_ACH_TRIGGERED     = 1,
    STORM_RA_EVENT_ACH_PRIMED        = 2,
    STORM_RA_EVENT_ACH_UNPRIMED      = 3,
    STORM_RA_EVENT_ACH_MEASURED      = 4,
    STORM_RA_EVENT_LBOARD_STARTED    = 5,
    STORM_RA_EVENT_LBOARD_UPDATED    = 6,
    STORM_RA_EVENT_LBOARD_CANCELED   = 7,
    STORM_RA_EVENT_LBOARD_TRIGGERED  = 8,
    STORM_RA_EVENT_ACH_RESET         = 9,
};

typedef struct StormSnesRaEvent {
    int      type;
    uint32_t id;
    int32_t  value;
    int32_t  target;
    char     formatted[64];
} StormSnesRaEvent;

STORM_SNES_API int storm_snes_set_hardcore_mode(StormSnesContext* ctx, int enabled);
STORM_SNES_API int storm_snes_get_hardcore_mode(const StormSnesContext* ctx);

STORM_SNES_API void storm_snes_ra_reset(StormSnesContext* ctx);
STORM_SNES_API void storm_snes_ra_clear_all(StormSnesContext* ctx);
STORM_SNES_API int  storm_snes_ra_activate_achievement(StormSnesContext* ctx, uint32_t id, const char* memaddr);
STORM_SNES_API void storm_snes_ra_deactivate_achievement(StormSnesContext* ctx, uint32_t id);
STORM_SNES_API int  storm_snes_ra_activate_leaderboard(StormSnesContext* ctx, uint32_t id, const char* memaddr, const char* format);
STORM_SNES_API void storm_snes_ra_deactivate_leaderboard(StormSnesContext* ctx, uint32_t id);
STORM_SNES_API int  storm_snes_ra_activate_rich_presence(StormSnesContext* ctx, const char* script);
STORM_SNES_API int  storm_snes_ra_poll_event(StormSnesContext* ctx, StormSnesRaEvent* out_event);
STORM_SNES_API int  storm_snes_ra_get_rich_presence(StormSnesContext* ctx, char* out_buf, int buf_size);
STORM_SNES_API int  storm_snes_ra_get_achievement_measured(const StormSnesContext* ctx, uint32_t id, uint32_t* out_val, uint32_t* out_target);
STORM_SNES_API int  storm_snes_ra_get_achievement_state(const StormSnesContext* ctx, uint32_t id);

STORM_SNES_API int  storm_snes_ra_serialize_progress(const StormSnesContext* ctx, uint8_t* dst, int capacity);
STORM_SNES_API int  storm_snes_ra_deserialize_progress(StormSnesContext* ctx, const uint8_t* src, int size);

STORM_SNES_API int  storm_snes_ra_build_login_request(const char* username, const char* password, const char* api_token,
                                                      char* out_url, int url_cap, char* out_post, int post_cap);
STORM_SNES_API int  storm_snes_ra_build_start_session_request(const char* username, const char* api_token, uint32_t game_id,
                                                              const char* game_hash, int hardcore,
                                                              char* out_url, int url_cap, char* out_post, int post_cap);
STORM_SNES_API int  storm_snes_ra_build_award_request(const char* username, const char* api_token, uint32_t achievement_id,
                                                      int hardcore, const char* game_hash,
                                                      char* out_url, int url_cap, char* out_post, int post_cap);
STORM_SNES_API int  storm_snes_ra_build_lboard_request(const char* username, const char* api_token, uint32_t lboard_id,
                                                       int32_t score, const char* game_hash,
                                                       char* out_url, int url_cap, char* out_post, int post_cap);
STORM_SNES_API int  storm_snes_ra_build_ping_request(const char* username, const char* api_token, uint32_t game_id,
                                                     const char* rich_presence, const char* game_hash, int hardcore,
                                                     char* out_url, int url_cap, char* out_post, int post_cap);


/* Step B2 Unified Netplay (Local / LAN / Internet / Local-over-Internet) & SIMD */
enum {
    STORM_NETPLAY_MODE_NONE             = 0,
    STORM_NETPLAY_MODE_LOCAL            = 1,
    STORM_NETPLAY_MODE_LAN_HOST         = 2,
    STORM_NETPLAY_MODE_LAN_CLIENT       = 3,
    STORM_NETPLAY_MODE_INTERNET_HOST    = 4,
    STORM_NETPLAY_MODE_INTERNET_CLIENT  = 5,
    STORM_NETPLAY_MODE_LOCAL_NET_HOST   = 6,
    STORM_NETPLAY_MODE_LOCAL_NET_CLIENT = 7,
};

typedef struct StormNetplayStatus {
    int32_t  mode;
    int32_t  active;
    int32_t  connected;
    int32_t  player_slot;
    int32_t  player_count;
    int32_t  ping_ms;
    uint64_t tx_packets;
    uint64_t rx_packets;
    char     room_code[64];
    char     status_text[64];
} StormNetplayStatus;

typedef struct StormNetplayLanRoom {
    char     host_ip[64];
    uint16_t port;
    char     room_name[64];
    char     emulator[32];
    char     game_title[128];
    int32_t  player_count;
} StormNetplayLanRoom;

typedef int (*StormNetplayRelaySendCallback)(const char* room_code,
                                             uint32_t frame,
                                             uint16_t channel,
                                             uint8_t player_slot,
                                             uint8_t flags,
                                             const uint8_t* payload,
                                             uint16_t payload_len,
                                             void* user_data);

STORM_SNES_API int  storm_snes_netplay_start_local(StormSnesContext* ctx, const char* game_title);
STORM_SNES_API int  storm_snes_netplay_start_lan_host(StormSnesContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port);
STORM_SNES_API int  storm_snes_netplay_start_lan_client(StormSnesContext* ctx, const char* host_ip, uint16_t tcp_port);
STORM_SNES_API int  storm_snes_netplay_start_internet(StormSnesContext* ctx, int mode, const char* room_code, int player_slot,
                                        const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data);
STORM_SNES_API int  storm_snes_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms);
STORM_SNES_API int  storm_snes_netplay_push_relay_packet(StormSnesContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot,
                                           uint8_t flags, const uint8_t* payload, uint16_t payload_len);
STORM_SNES_API int  storm_snes_netplay_get_status(const StormSnesContext* ctx, StormNetplayStatus* out_status);
STORM_SNES_API void storm_snes_netplay_stop(StormSnesContext* ctx);
STORM_SNES_API int  storm_snes_netplay_send_input(StormSnesContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask);
STORM_SNES_API int  storm_snes_netplay_poll_input(StormSnesContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask);
STORM_SNES_API int  storm_snes_netplay_sync_state(StormSnesContext* ctx);
STORM_SNES_API int  storm_snes_netplay_set_relay_info(StormSnesContext* ctx, int player_count, int ping_ms);

STORM_SNES_API const char* storm_snes_b2_detect_simd(int* out_hw_simd);
STORM_SNES_API void storm_snes_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int use_simd);
STORM_SNES_API void storm_snes_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale, uint32_t* dst, int dst_stride_px, int use_simd);

#ifdef __cplusplus
}
#endif

#endif /* STORM_SNES_CORE_H */
