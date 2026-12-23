// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Runtime.InteropServices;
using System.Text;

namespace StormSnes.Core.Native;

[Flags]
public enum StormKeyMask : uint
{
    None = 0,
    B = 1u << 0,
    Y = 1u << 1,
    Select = 1u << 2,
    Start = 1u << 3,
    Up = 1u << 4,
    Down = 1u << 5,
    Left = 1u << 6,
    Right = 1u << 7,
    A = 1u << 8,
    X = 1u << 9,
    L = 1u << 10,
    R = 1u << 11,
    Coin = 1u << 12,
    Start1p = 1u << 13,
    Inst = 1u << 14,
}

public enum StormPlatform : int
{
    None = 0,
    Snes = 1,
    Sfc = 2,
    Satellaview = 3,
    SufamiTurbo = 4,
    Nss = 5,
    Msu1 = 6,
}

public static class StormPlatformExtensions
{
    public static string GetDisplayName(this StormPlatform platform) => platform switch
    {
        StormPlatform.Sfc => "Nintendo Super Famicom",
        StormPlatform.Satellaview => "Nintendo Satellaview",
        StormPlatform.SufamiTurbo => "Bandai Sufami Turbo",
        StormPlatform.Nss => "Nintendo Super System",
        StormPlatform.Msu1 => "Super Nintendo Entertainment System (MSU-1)",
        _ => "Super Nintendo Entertainment System",
    };

    public static string GetLinkedGroup(this StormPlatform platform) => platform switch
    {
        StormPlatform.Snes or StormPlatform.Sfc or StormPlatform.Msu1 => "snes_family",
        StormPlatform.Satellaview => "satellaview",
        StormPlatform.SufamiTurbo => "sufami_turbo",
        StormPlatform.Nss => "nss",
        _ => "snes_family",
    };

    public static bool MatchesLinkedGroup(this StormPlatform filter, StormPlatform candidate) =>
        filter == candidate || filter.GetLinkedGroup() == candidate.GetLinkedGroup();
}

public enum StormCoreBackend : int
{
    Unified = 0,
}

public enum StormRegionOverride : int
{
    Auto = 0,
    Ntsc = 1,
    Pal = 2,
}

public enum StormHiresBlend : int
{
    Off = 0,
    Blur = 1,
    Merge = 2,
}

public enum StormPixelFormat : int
{
    Rgba8888 = 0,
    Bgra8888 = 1,
}

public enum StormColorCorrectionMode : int
{
    Disabled = 0,
    CrtGamma = 1,
    ModernBalanced = 2,
    ModernBoost = 3,
    ReduceContrast = 4,
    LowContrast = 5,
    ModernAccurate = 6,
}

public enum StormVideoFilter : int
{
    Nearest = 0,
    Bilinear = 1,
    CrtMask = 2,
    RgbSubpixel = 3,
    XbrzLite = 4,
    CrtScanlines = 5,
    SharpBilinear = 6,
    Fsr1 = 7,
    Fsr3 = 8,
}

public enum StormAudioHighpassMode : int
{
    Off = 0,
    Accurate = 1,
    RemoveDc = 2,
}

public enum StormAudioInterpMode : int
{
    Nearest = 0,
    Linear = 1,
    Gaussian = 2,
    Hermite = 3,
    Cubic = 4,
    Sinc = 5,
}

[Flags]
public enum StormHwFlags : uint
{
    None = 0,
    SuperFx = 1u << 0,
    Sa1 = 1u << 1,
    Cx4 = 1u << 2,
    Sdd1 = 1u << 3,
    Spc7110 = 1u << 4,
    Dsp = 1u << 5,
    Obc1 = 1u << 6,
    Bsx = 1u << 7,
    Sufami = 1u << 8,
    Msu1 = 1u << 9,
    Rtc = 1u << 10,
    HiRom = 1u << 11,
    Pal = 1u << 12,
}

public enum StormMemoryRegion : int
{
    CartRom = 0,
    CartRam = 1,
    Wram = 2,
    Vram = 3,
    Iram = 4,
    Oam = 5,
    Cgram = 6,
    ApuRam = 7,
    SystemBus = 8,
}

public enum StormUpscaleMode : int
{
    None = 0,
    Xbrz = 1,
    ScaleEpx = 2,
    Mmpx = 3,
    LcdHd = 4,
    CrtHd = 5,
}

public enum StormSearchCmp : int
{
    Eq = 0,
    Neq = 1,
    Gt = 2,
    Lt = 3,
    Changed = 4,
    Unchanged = 5,
    Increased = 6,
    Decreased = 7,
}

public enum StormOptimizationProfile : int
{
    Lite = 0,
    Balanced = 1,
    Performance = 2,
    HighAccuracy = 3,
}

public enum StormLinkMode : int
{
    None = 0,
    Local2P = 1,
    Multitap = 2,
}

public enum StormRaEventType : int
{
    None = 0,
    AchTriggered = 1,
    AchPrimed = 2,
    AchUnprimed = 3,
    AchMeasured = 4,
    LboardStarted = 5,
    LboardUpdated = 6,
    LboardCanceled = 7,
    LboardTriggered = 8,
    AchReset = 9,
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormSnesRaEvent
{
    public int type;
    public uint id;
    public int value;
    public int target;
    public fixed byte formatted[64];

    public readonly string GetFormatted()
    {
        fixed (byte* p = formatted) return StormSnesRomInfo.ReadFixedUtf8(p, 64);
    }
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormSnesCompilerStats
{
    public int enabled;
    public int mode;
    public int idle_opt_active;
    public int simd_enabled;
    public ulong fastmem_hits;
    public ulong fastmem_misses;
    public ulong simd_frames_processed;
    public ulong simd_rewind_blocks_scanned;
    public ulong zero_copy_frames;
    public double avg_frame_time_us;
    public fixed byte compiler_name[32];
    public fixed byte core_name[32];
    public fixed byte simd_backend[32];

    public readonly string GetCompilerName() { fixed (byte* p = compiler_name) return StormSnesRomInfo.ReadFixedUtf8(p, 32); }
    public readonly string GetCoreName() { fixed (byte* p = core_name) return StormSnesRomInfo.ReadFixedUtf8(p, 32); }
    public readonly string GetSimdBackend() { fixed (byte* p = simd_backend) return StormSnesRomInfo.ReadFixedUtf8(p, 32); }
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormSnesRomInfo
{
    public int platform;
    public fixed byte title[64];
    public fixed byte game_code[16];
    public fixed byte maker[8];
    public fixed byte region[16];
    public uint crc32;
    public fixed byte md5[33];
    public uint rom_size;
    public uint hw_flags;
    public fixed byte active_core[16];

    public readonly string GetTitle() { fixed (byte* p = title) return ReadFixedUtf8(p, 64); }
    public readonly string GetGameCode() { fixed (byte* p = game_code) return ReadFixedUtf8(p, 16); }
    public readonly string GetMaker() { fixed (byte* p = maker) return ReadFixedUtf8(p, 8); }
    public readonly string GetRegion() { fixed (byte* p = region) return ReadFixedUtf8(p, 16); }
    public readonly string GetMd5() { fixed (byte* p = md5) return ReadFixedUtf8(p, 33); }
    public readonly string GetActiveCore() { fixed (byte* p = active_core) return ReadFixedUtf8(p, 16); }

    internal static string ReadFixedUtf8(byte* ptr, int maxLen)
    {
        int len = 0;
        while (len < maxLen && ptr[len] != 0) len++;
        return len == 0 ? string.Empty : Encoding.UTF8.GetString(ptr, len);
    }
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormSnesAudioConfig
{
    public int highpass_mode;
    public int interp_mode;
    public fixed float channel_volumes[8];
    public float master_volume;
    public float msu1_volume;
    public int dynamic_rate_control;
    public float drc_max_skew;
    public int target_sample_rate;
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormSnesConfig
{
    public int region_override;
    public int overscan_crop;
    public int hires_blend;
    public int superfx_overclock_pct;
    public int reduce_slowdown;
    public int color_correction_mode;
    public int video_filter;
    public int audio_highpass_mode;
    public int audio_interp_mode;
    public fixed float channel_volumes[8];
    public float master_volume;
    public float msu1_volume;
    public int run_ahead_frames;
    public int rewind_enabled;
    public int rewind_buffer_mb;
    public int rewind_interval;
    public int dynamic_rate_control;
    public float drc_max_skew;
    public fixed byte bsx_bios_path[512];
    public fixed byte sufami_bios_path[512];
    public fixed byte sufami_slot_b_path[512];

    public void SetBsxBiosPath(string? path)
    {
        fixed (byte* p = bsx_bios_path) WriteFixedUtf8(p, 512, path);
    }

    public void SetSufamiBiosPath(string? path)
    {
        fixed (byte* p = sufami_bios_path) WriteFixedUtf8(p, 512, path);
    }

    public void SetSufamiSlotBPath(string? path)
    {
        fixed (byte* p = sufami_slot_b_path) WriteFixedUtf8(p, 512, path);
    }

    private static void WriteFixedUtf8(byte* dst, int maxLen, string? value)
    {
        new Span<byte>(dst, maxLen).Clear();
        if (string.IsNullOrWhiteSpace(value)) return;
        byte[] utf8 = Encoding.UTF8.GetBytes(value.Trim());
        int count = Math.Min(utf8.Length, maxLen - 1);
        utf8.AsSpan(0, count).CopyTo(new Span<byte>(dst, count));
    }
}


public enum StormNetplayMode : int
{
    None = 0,
    Local = 1,
    LanHost = 2,
    LanClient = 3,
    InternetHost = 4,
    InternetClient = 5,
    LocalNetHost = 6,
    LocalNetClient = 7,
}

public readonly record struct StormNetplayStatusInfo(
    StormNetplayMode Mode,
    bool Active,
    bool Connected,
    int PlayerSlot,
    int PlayerCount,
    int PingMs,
    ulong TxPackets,
    ulong RxPackets,
    string RoomCode,
    string StatusText);

public readonly record struct StormNetplayLanRoomInfo(
    string HostIp,
    ushort Port,
    string RoomName,
    string Emulator,
    string GameTitle,
    int PlayerCount);

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormNetplayStatus
{
    public int mode;
    public int active;
    public int connected;
    public int player_slot;
    public int player_count;
    public int ping_ms;
    public ulong tx_packets;
    public ulong rx_packets;
    public fixed byte room_code[64];
    public fixed byte status_text[64];

    public readonly string GetRoomCode() { fixed (byte* p = room_code) return ReadFixedUtf8(p, 64); }
    public readonly string GetStatusText() { fixed (byte* p = status_text) return ReadFixedUtf8(p, 64); }

    internal static string ReadFixedUtf8(byte* ptr, int maxLen)
    {
        int len = 0;
        while (len < maxLen && ptr[len] != 0) len++;
        return len == 0 ? string.Empty : Encoding.UTF8.GetString(ptr, len);
    }
}

[StructLayout(LayoutKind.Sequential)]
public unsafe struct StormNetplayLanRoom
{
    public fixed byte host_ip[64];
    public ushort port;
    public fixed byte room_name[64];
    public fixed byte emulator[32];
    public fixed byte game_title[128];
    public int player_count;

    public readonly string GetHostIp() { fixed (byte* p = host_ip) return StormNetplayStatus.ReadFixedUtf8(p, 64); }
    public readonly string GetRoomName() { fixed (byte* p = room_name) return StormNetplayStatus.ReadFixedUtf8(p, 64); }
    public readonly string GetEmulator() { fixed (byte* p = emulator) return StormNetplayStatus.ReadFixedUtf8(p, 32); }
    public readonly string GetGameTitle() { fixed (byte* p = game_title) return StormNetplayStatus.ReadFixedUtf8(p, 128); }
}

[UnmanagedFunctionPointer(CallingConvention.Cdecl)]
public unsafe delegate int StormNetplayRelaySendCallback(
    nint roomCodeUtf8,
    uint frame,
    ushort channel,
    byte playerSlot,
    byte flags,
    byte* payload,
    ushort payloadLen,
    nint userData);

public static unsafe class NativeCoreBindings
{
    public const string DllName = "storm_snes_core";
    public const int StormErrHardcoreBlocked = -10;

    static NativeCoreBindings()
    {
        NativeLibrary.SetDllImportResolver(typeof(NativeCoreBindings).Assembly, (name, assembly, searchPath) =>
        {
            if (!string.Equals(name, DllName, StringComparison.OrdinalIgnoreCase))
            {
                return nint.Zero;
            }

            string baseDir = AppContext.BaseDirectory;
            string[] candidates =
            [
                Path.Combine(baseDir, "storm_snes_core.dll"),
                Path.Combine(baseDir, "native", "storm_snes_core.dll"),
                Path.Combine(baseDir, "runtimes", "win-x64", "native", "storm_snes_core.dll"),
                @"F:\STORM SNES\core\build_win\storm_snes_core.dll"
            ];

            foreach (string candidate in candidates)
            {
                if (File.Exists(candidate) && NativeLibrary.TryLoad(candidate, out nint handle))
                {
                    return handle;
                }
            }

            return NativeLibrary.TryLoad(name, assembly, searchPath, out nint fallback) ? fallback : nint.Zero;
        });
    }

    public static bool IsAvailable
    {
        get
        {
            try { return !string.IsNullOrEmpty(GetVersionString()); }
            catch { return false; }
        }
    }

    public static string GetVersionString()
    {
        byte* ptr = storm_snes_version();
        return ptr == null ? string.Empty : (Marshal.PtrToStringUTF8((nint)ptr) ?? string.Empty);
    }

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern byte* storm_snes_version();
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern nint storm_snes_create();
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_destroy(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_reset(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_get_default_config(StormSnesConfig* out_cfg);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_set_config(nint ctx, StormSnesConfig* cfg);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_set_audio_config(nint ctx, StormSnesAudioConfig* cfg);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_load_rom_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string rom_path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_load_rom_buffer(nint ctx, void* data, nuint size, [MarshalAs(UnmanagedType.LPUTF8Str)] string virtual_name);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_unload_rom(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_inspect_rom_file([MarshalAs(UnmanagedType.LPUTF8Str)] string rom_path, StormSnesRomInfo* out_info);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_inspect_rom_buffer(void* data, nuint size, [MarshalAs(UnmanagedType.LPUTF8Str)] string virtual_name, StormSnesRomInfo* out_info);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_rom_info(nint ctx, StormSnesRomInfo* out_info);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_apply_patch_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string patch_path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_apply_patch_buffer(void* rom_data, nuint rom_size, void* patch_data, nuint patch_size, byte** out_patched, nuint* out_size);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_free_buffer(void* ptr);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_keys(nint ctx, uint mask);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_port_keys(nint ctx, int port, uint mask);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_player_keys(nint ctx, int player_0_to_4, uint mask);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_peripheral_device(nint ctx, int device);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_pointer_input(nint ctx, float norm_x, float norm_y, int buttons_mask, int offscreen);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_set_sufami_slot_b(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string? slot_b_path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_nss_get_state(nint ctx, int* out_credits, int* out_timer_seconds, int* out_dip_mask, int* out_flags);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_nss_set_dip(nint ctx, int dip_mask);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_run_frame(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_fast_forward(nint ctx, float mult);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_video_info(nint ctx, int* out_w, int* out_h, float* out_fps);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_copy_frame(nint ctx, uint* dst, int dst_stride_px, int pixel_format);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_raw_frame_rgba(nint ctx, uint** out_ptr, int* out_w, int* out_h);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_read_audio(nint ctx, short* dst_interleaved, int max_frames);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_msu1_volume(nint ctx, float volume);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_is_msu1_active(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_audio_buffer_level(nint ctx, float fill_ratio);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_rewind_active(nint ctx, int active);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_flush_rewind_audio(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_save_state_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_load_state_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_save_state_buffer(nint ctx, void* dst, nuint capacity, nuint* out_size);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_load_state_buffer(nint ctx, void* src, nuint size);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_save_sram_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_load_sram_file(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string path);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_is_sram_dirty(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_rewind_step(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_rewind_available_frames(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_cheats_clear(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_cheat_add(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string name, [MarshalAs(UnmanagedType.LPUTF8Str)] string code, int enabled);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern nuint storm_snes_read_memory(nint ctx, int region, uint addr, byte* dst, nuint len);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_write_memory(nint ctx, int region, uint addr, byte* src, nuint len);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_compute_ra_hash([MarshalAs(UnmanagedType.LPUTF8Str)] string rom_path, int platform, byte* out_hash_33);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_compute_ra_hash_buffer(void* data, nuint size, int platform, byte* out_hash_33);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_loaded_ra_hash(nint ctx, byte[] outHash33);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_upscale(nint ctx, int scale_1_to_4, int upscale_mode);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_upscaled_size(nint ctx, int* out_w, int* out_h);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_copy_upscaled_frame(nint ctx, uint* dst, int dst_stride_px, int pixel_format, int* out_w, int* out_h);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_performance(nint ctx, int cpu_overclock_pct, int frame_skip);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_mem_search_reset(nint ctx, int region, int value_size_bytes);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_mem_search_filter(nint ctx, int cmp_op, uint target_value);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_mem_search_get_results(nint ctx, uint* out_addrs, uint* out_vals, int max_results);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_optimization_profile(nint ctx, int profile);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_set_compiler_config(nint ctx, int enabled, int mode);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_compiler_stats(nint ctx, StormSnesCompilerStats* out_stats);

    public static StormSnesCompilerStats GetCompilerStats(nint ctx)
    {
        StormSnesCompilerStats st = default;
        if (IsAvailable && ctx != nint.Zero)
        {
            storm_snes_get_compiler_stats(ctx, &st);
        }
        return st;
    }

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_set_hardcore_mode(nint ctx, int enabled);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_get_hardcore_mode(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_ra_reset(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_ra_clear_all(nint ctx);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_activate_achievement(nint ctx, uint id, [MarshalAs(UnmanagedType.LPUTF8Str)] string memaddr);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_ra_deactivate_achievement(nint ctx, uint id);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_activate_leaderboard(nint ctx, uint id, [MarshalAs(UnmanagedType.LPUTF8Str)] string memaddr, [MarshalAs(UnmanagedType.LPUTF8Str)] string format);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern void storm_snes_ra_deactivate_leaderboard(nint ctx, uint id);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_activate_rich_presence(nint ctx, [MarshalAs(UnmanagedType.LPUTF8Str)] string script);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_poll_event(nint ctx, StormSnesRaEvent* out_event);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_get_rich_presence(nint ctx, byte* out_buf, int buf_size);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_get_achievement_measured(nint ctx, uint id, uint* out_val, uint* out_target);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_get_achievement_state(nint ctx, uint id);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_serialize_progress(nint ctx, byte* dst, int capacity);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_deserialize_progress(nint ctx, byte* src, int size);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_build_login_request([MarshalAs(UnmanagedType.LPUTF8Str)] string username, [MarshalAs(UnmanagedType.LPUTF8Str)] string password, [MarshalAs(UnmanagedType.LPUTF8Str)] string api_token, byte* out_url, int url_cap, byte* out_post, int post_cap);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_build_start_session_request([MarshalAs(UnmanagedType.LPUTF8Str)] string username, [MarshalAs(UnmanagedType.LPUTF8Str)] string api_token, uint game_id, [MarshalAs(UnmanagedType.LPUTF8Str)] string game_hash, int hardcore, byte* out_url, int url_cap, byte* out_post, int post_cap);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_build_award_request([MarshalAs(UnmanagedType.LPUTF8Str)] string username, [MarshalAs(UnmanagedType.LPUTF8Str)] string api_token, uint achievement_id, int hardcore, [MarshalAs(UnmanagedType.LPUTF8Str)] string game_hash, byte* out_url, int url_cap, byte* out_post, int post_cap);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_build_lboard_request([MarshalAs(UnmanagedType.LPUTF8Str)] string username, [MarshalAs(UnmanagedType.LPUTF8Str)] string api_token, uint lboard_id, int score, [MarshalAs(UnmanagedType.LPUTF8Str)] string game_hash, byte* out_url, int url_cap, byte* out_post, int post_cap);
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)] public static extern int storm_snes_ra_build_ping_request([MarshalAs(UnmanagedType.LPUTF8Str)] string username, [MarshalAs(UnmanagedType.LPUTF8Str)] string api_token, uint game_id, [MarshalAs(UnmanagedType.LPUTF8Str)] string rich_presence, [MarshalAs(UnmanagedType.LPUTF8Str)] string game_hash, int hardcore, byte* out_url, int url_cap, byte* out_post, int post_cap);

    public static bool PollRaEvent(nint ctx, out StormSnesRaEvent ev)
    {
        ev = default;
        if (ctx == nint.Zero || !IsAvailable) return false;
        StormSnesRaEvent tmp = default;
        if (storm_snes_ra_poll_event(ctx, &tmp) != 0)
        {
            ev = tmp;
            return true;
        }
        return false;
    }

    public static string GetRichPresence(nint ctx)
    {
        if (ctx == nint.Zero || !IsAvailable) return string.Empty;
        byte* buf = stackalloc byte[512];
        int len = storm_snes_ra_get_rich_presence(ctx, buf, 512);
        return len > 0 ? StormSnesRomInfo.ReadFixedUtf8(buf, 512) : string.Empty;
    }

    public static string? GetLoadedRaHash(nint ctx)
    {
        if (ctx == nint.Zero || !IsAvailable) return null;
        byte[] buf = new byte[33];
        if (storm_snes_get_loaded_ra_hash(ctx, buf) != 0) return null;
        int len = Array.IndexOf(buf, (byte)0);
        if (len < 0) len = buf.Length;
        if (len <= 0) return null;
        string hash = Encoding.UTF8.GetString(buf, 0, len);
        return hash.Length == 32 ? hash : null;
    }

    public static byte[] SerializeRaProgress(nint ctx)
    {
        if (ctx == nint.Zero || !IsAvailable) return [];
        int need = storm_snes_ra_serialize_progress(ctx, null, 0);
        if (need <= 0) return [];
        byte[] buf = new byte[need];
        fixed (byte* p = buf)
        {
            int written = storm_snes_ra_serialize_progress(ctx, p, buf.Length);
            if (written <= 0) return [];
            if (written < buf.Length) Array.Resize(ref buf, written);
            return buf;
        }
    }

    public static bool DeserializeRaProgress(nint ctx, byte[] data)
    {
        if (ctx == nint.Zero || data == null || data.Length == 0 || !IsAvailable) return false;
        fixed (byte* p = data)
        {
            return storm_snes_ra_deserialize_progress(ctx, p, data.Length) == 0;
        }
    }

    public static bool BuildLoginRequest(string username, string password, string apiToken, out string url, out string postBody)
    {
        url = string.Empty;
        postBody = string.Empty;
        if (!IsAvailable) return false;
        byte[] uBuf = new byte[1024];
        byte[] pBuf = new byte[2048];
        fixed (byte* pu = uBuf)
        fixed (byte* pp = pBuf)
        {
            if (storm_snes_ra_build_login_request(username ?? string.Empty, password ?? string.Empty, apiToken ?? string.Empty, pu, uBuf.Length, pp, pBuf.Length) != 0)
                return false;
            url = StormSnesRomInfo.ReadFixedUtf8(pu, uBuf.Length);
            postBody = StormSnesRomInfo.ReadFixedUtf8(pp, pBuf.Length);
            return !string.IsNullOrWhiteSpace(url);
        }
    }

    public static bool BuildStartSessionRequest(string username, string apiToken, uint gameId, string gameHash, bool hardcore, out string url, out string postBody)
    {
        url = string.Empty;
        postBody = string.Empty;
        if (!IsAvailable) return false;
        byte[] uBuf = new byte[1024];
        byte[] pBuf = new byte[2048];
        fixed (byte* pu = uBuf)
        fixed (byte* pp = pBuf)
        {
            if (storm_snes_ra_build_start_session_request(username ?? string.Empty, apiToken ?? string.Empty, gameId, gameHash ?? string.Empty, hardcore ? 1 : 0, pu, uBuf.Length, pp, pBuf.Length) != 0)
                return false;
            url = StormSnesRomInfo.ReadFixedUtf8(pu, uBuf.Length);
            postBody = StormSnesRomInfo.ReadFixedUtf8(pp, pBuf.Length);
            return !string.IsNullOrWhiteSpace(url);
        }
    }

    public static bool BuildAwardRequest(string username, string apiToken, uint achievementId, bool hardcore, string gameHash, out string url, out string postBody)
    {
        url = string.Empty;
        postBody = string.Empty;
        if (!IsAvailable) return false;
        byte[] uBuf = new byte[1024];
        byte[] pBuf = new byte[2048];
        fixed (byte* pu = uBuf)
        fixed (byte* pp = pBuf)
        {
            if (storm_snes_ra_build_award_request(username ?? string.Empty, apiToken ?? string.Empty, achievementId, hardcore ? 1 : 0, gameHash ?? string.Empty, pu, uBuf.Length, pp, pBuf.Length) != 0)
                return false;
            url = StormSnesRomInfo.ReadFixedUtf8(pu, uBuf.Length);
            postBody = StormSnesRomInfo.ReadFixedUtf8(pp, pBuf.Length);
            return !string.IsNullOrWhiteSpace(url);
        }
    }

    public static bool BuildLboardRequest(string username, string apiToken, uint lboardId, int score, string gameHash, out string url, out string postBody)
    {
        url = string.Empty;
        postBody = string.Empty;
        if (!IsAvailable) return false;
        byte[] uBuf = new byte[1024];
        byte[] pBuf = new byte[2048];
        fixed (byte* pu = uBuf)
        fixed (byte* pp = pBuf)
        {
            if (storm_snes_ra_build_lboard_request(username ?? string.Empty, apiToken ?? string.Empty, lboardId, score, gameHash ?? string.Empty, pu, uBuf.Length, pp, pBuf.Length) != 0)
                return false;
            url = StormSnesRomInfo.ReadFixedUtf8(pu, uBuf.Length);
            postBody = StormSnesRomInfo.ReadFixedUtf8(pp, pBuf.Length);
            return !string.IsNullOrWhiteSpace(url);
        }
    }

    public static bool BuildPingRequest(string username, string apiToken, uint gameId, string richPresence, string gameHash, bool hardcore, out string url, out string postBody)
    {
        url = string.Empty;
        postBody = string.Empty;
        if (!IsAvailable) return false;
        byte[] uBuf = new byte[1024];
        byte[] pBuf = new byte[4096];
        fixed (byte* pu = uBuf)
        fixed (byte* pp = pBuf)
        {
            if (storm_snes_ra_build_ping_request(username ?? string.Empty, apiToken ?? string.Empty, gameId, richPresence ?? string.Empty, gameHash ?? string.Empty, hardcore ? 1 : 0, pu, uBuf.Length, pp, pBuf.Length) != 0)
                return false;
            url = StormSnesRomInfo.ReadFixedUtf8(pu, uBuf.Length);
            postBody = StormSnesRomInfo.ReadFixedUtf8(pp, pBuf.Length);
            return !string.IsNullOrWhiteSpace(url);
        }
    }

    // Step 1.3 Part B: Unified Netplay (Local / LAN / Internet / Local-over-Internet)
    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_start_local(
        nint ctx,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string game_title);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_start_lan_host(
        nint ctx,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string game_title,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string room_name,
        ushort tcp_port);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_start_lan_client(
        nint ctx,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string host_ip,
        ushort tcp_port);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_start_internet(
        nint ctx,
        int mode,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string room_code,
        int player_slot,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string game_title,
        nint relay_cb,
        nint user_data);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern unsafe int storm_snes_netplay_discover_lan(
        StormNetplayLanRoom* out_rooms,
        int max_rooms,
        int timeout_ms);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern unsafe int storm_snes_netplay_push_relay_packet(
        nint ctx,
        uint frame,
        ushort channel,
        byte player_slot,
        byte flags,
        byte* payload,
        ushort payload_len);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern unsafe int storm_snes_netplay_get_status(
        nint ctx,
        StormNetplayStatus* out_status);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern void storm_snes_netplay_stop(nint ctx);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_send_input(
        nint ctx,
        uint frame,
        byte player_slot,
        uint pad_mask);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern unsafe int storm_snes_netplay_poll_input(
        nint ctx,
        uint* out_frame,
        byte* out_player_slot,
        uint* out_pad_mask);

    [DllImport(DllName, CallingConvention = CallingConvention.Cdecl)]
    public static extern int storm_snes_netplay_set_relay_info(
        nint ctx,
        int player_count,
        int ping_ms);

    private static StormNetplayRelaySendCallback? _activeRelayCallback;

    public static int NetplayStartLocal(nint ctx, string gameTitle)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try { return storm_snes_netplay_start_local(ctx, gameTitle ?? string.Empty); }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static int NetplayStartLanHost(nint ctx, string gameTitle, string roomName, ushort tcpPort)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try { return storm_snes_netplay_start_lan_host(ctx, gameTitle ?? string.Empty, roomName ?? "STORM-LAN", tcpPort); }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static int NetplayStartLanClient(nint ctx, string hostIp, ushort tcpPort)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try { return storm_snes_netplay_start_lan_client(ctx, hostIp ?? string.Empty, tcpPort); }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static int NetplayStartInternet(nint ctx, StormNetplayMode mode, string roomCode, int playerSlot, string gameTitle, StormNetplayRelaySendCallback? relayCb = null)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try
        {
            _activeRelayCallback = relayCb;
            nint cbPtr = relayCb != null ? Marshal.GetFunctionPointerForDelegate(relayCb) : nint.Zero;
            return storm_snes_netplay_start_internet(ctx, (int)mode, roomCode ?? string.Empty, playerSlot, gameTitle ?? string.Empty, cbPtr, nint.Zero);
        }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static unsafe List<StormNetplayLanRoomInfo> NetplayDiscoverLan(int timeoutMs = 900)
    {
        if (!IsAvailable) return [];
        try
        {
            const int maxRooms = 16;
            var rooms = new StormNetplayLanRoom[maxRooms];
            int count;
            fixed (StormNetplayLanRoom* ptr = rooms)
            {
                count = storm_snes_netplay_discover_lan(ptr, maxRooms, timeoutMs);
            }
            var list = new List<StormNetplayLanRoomInfo>();
            for (int i = 0; i < count && i < maxRooms; i++)
            {
                list.Add(new StormNetplayLanRoomInfo(
                    rooms[i].GetHostIp(),
                    rooms[i].port,
                    rooms[i].GetRoomName(),
                    rooms[i].GetEmulator(),
                    rooms[i].GetGameTitle(),
                    rooms[i].player_count));
            }
            return list;
        }
        catch (DllNotFoundException) { return []; }
        catch (EntryPointNotFoundException) { return []; }
    }

    public static unsafe int NetplayPushRelayPacket(nint ctx, uint frame, ushort channel, byte playerSlot, byte flags, byte[]? payload)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try
        {
            if (payload == null || payload.Length == 0)
            {
                return storm_snes_netplay_push_relay_packet(ctx, frame, channel, playerSlot, flags, null, 0);
            }
            fixed (byte* p = payload)
            {
                return storm_snes_netplay_push_relay_packet(ctx, frame, channel, playerSlot, flags, p, (ushort)Math.Min(payload.Length, ushort.MaxValue));
            }
        }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static unsafe bool NetplayGetStatus(nint ctx, out StormNetplayStatusInfo status)
    {
        status = new StormNetplayStatusInfo(StormNetplayMode.None, false, false, 0, 1, 0, 0, 0, string.Empty, string.Empty);
        if (ctx == nint.Zero || !IsAvailable) return false;
        try
        {
            StormNetplayStatus raw = default;
            if (storm_snes_netplay_get_status(ctx, &raw) != 0) return false;
            status = new StormNetplayStatusInfo(
                (StormNetplayMode)raw.mode,
                raw.active != 0,
                raw.connected != 0,
                raw.player_slot,
                raw.player_count,
                raw.ping_ms,
                raw.tx_packets,
                raw.rx_packets,
                raw.GetRoomCode(),
                raw.GetStatusText());
            return true;
        }
        catch (DllNotFoundException) { return false; }
        catch (EntryPointNotFoundException) { return false; }
    }

    public static void NetplayStop(nint ctx)
    {
        _activeRelayCallback = null;
        if (ctx == nint.Zero || !IsAvailable) return;
        try { storm_snes_netplay_stop(ctx); }
        catch (DllNotFoundException) { }
        catch (EntryPointNotFoundException) { }
    }

    public static int NetplaySendInput(nint ctx, uint frame, byte playerSlot, uint padMask)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try { return storm_snes_netplay_send_input(ctx, frame, playerSlot, padMask); }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }

    public static unsafe bool NetplayPollInput(nint ctx, out uint frame, out byte playerSlot, out uint padMask)
    {
        frame = 0; playerSlot = 0; padMask = 0;
        if (ctx == nint.Zero || !IsAvailable) return false;
        try
        {
            uint f = 0; byte slot = 0; uint mask = 0;
            int rc = storm_snes_netplay_poll_input(ctx, &f, &slot, &mask);
            frame = f; playerSlot = slot; padMask = mask;
            return rc > 0;
        }
        catch (DllNotFoundException) { return false; }
        catch (EntryPointNotFoundException) { return false; }
    }

    public static int NetplaySetRelayInfo(nint ctx, int playerCount, int pingMs)
    {
        if (ctx == nint.Zero || !IsAvailable) return -1;
        try { return storm_snes_netplay_set_relay_info(ctx, playerCount, pingMs); }
        catch (DllNotFoundException) { return -1; }
        catch (EntryPointNotFoundException) { return -1; }
    }
}
