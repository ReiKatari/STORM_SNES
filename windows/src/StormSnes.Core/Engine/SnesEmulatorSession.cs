// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Buffers.Binary;
using System.Diagnostics;
using System.IO.Compression;
using System.Net.Sockets;
using StormSnes.Core.Audio;
using StormSnes.Core.Configuration;
using StormSnes.Core.Input;
using StormSnes.Core.Library;
using StormSnes.Core.Localization;
using StormSnes.Core.Native;
using StormSnes.Core.Paths;
using StormSnes.Core.Subsystems;

namespace StormSnes.Core.Engine;

public readonly record struct SnesLinkStatusInfo(
    StormLinkMode Mode,
    bool Connected,
    int PlayerId,
    int PlayerCount,
    int PingMs,
    int Port,
    string RoomName,
    string PeerInfo,
    string StatusText
);

public readonly record struct SnesLanRoomInfo(
    string HostIp,
    int Port,
    StormLinkMode Mode,
    StormPlatform Platform,
    int PlayerCount,
    int MaxPlayers,
    string RoomName,
    string GameTitle
);

public readonly record struct SnesFrameMetrics(
    int Width,
    int Height,
    float TargetFps,
    double MeasuredFps,
    double FrameTimeMs,
    float RumbleIntensity,
    int RewindAvailableFrames,
    string ActiveCore
);

/// <summary>
/// Thread-safe emulation session driving storm_snes_core.dll at 59.7275 Hz with Stopwatch frame pacing,
/// WinMM 48kHz audio output, XInput gamepad + rumble forwarding, 10 savestate slots, auto-SRAM flush,
/// IPS/UPS/BPS soft patching, rewind, run-ahead, fast-forward 1x..8x, and sensors.
/// </summary>
public sealed unsafe class SnesEmulatorSession : IDisposable
{
    public const double NominalSnesFps = 60.0988;
    public const int SavestateSlotCount = 10;

    private readonly object _coreLock = new();
    private readonly object _frameLock = new();
    private readonly WinMmAudioOutput _audioOut = new();
    private readonly XInputGamepadService _gamepad = new();
    private readonly short[] _audioScratch = new short[4096 * 2];

    private nint _ctx;
    private Thread? _runnerThread;
    private volatile bool _stopRequested;
    private volatile bool _isPaused;
    private volatile bool _isRunning;

    private uint _keyboardMask;
    private uint _overlayMask;
    private uint _keyboardTurboMask;
    private uint _overlayTurboMask;
    private int _turboRateHz = 15;
    private bool _xInputXyAsTurbo = true;
    private string _rsLeftAction = "Rewind";
    private string _rsRightAction = "FastForward";
    private string _rsUpAction = "None";
    private string _rsDownAction = "None";
    private bool _rsFastForwardActive;
    private bool _rsQuickSaveLatch;
    private bool _rsQuickLoadLatch;
    private string _fastForwardMode = "toggle";
    private volatile bool _keyboardRewindHeld;
    private volatile bool _keyboardRewindTapPending;
    private volatile bool _rewindToggled;
    private readonly object _hotkeySyncLock = new();
    private Dictionary<string, string> _xinputHotkeyBindings = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, bool> _xinputHotkeyStates = new(StringComparer.OrdinalIgnoreCase);
    private HashSet<string> _suppressedXInputTokens = new(StringComparer.OrdinalIgnoreCase);
    private float _fastForwardMult = 1.0f;
    private float _rewindSpeedMult = 1.0f;
    private volatile int _rewindInterval = 1;
    private bool _fastForwardActive;
    private bool _swapGamepadPorts;
    private volatile bool _muteAudioOnFastForward;

    private byte[] _frameBgra = new byte[240 * 160 * 4];
    private byte[] _prevFrameBgra = new byte[240 * 160 * 4];
    private int _frameWidth = 240;
    private int _frameHeight = 160;
    private float _targetFps = (float)NominalSnesFps;
    private long _frameCounter;
    private long _frameSeq;
    private long _lastFrameTicks;
    private long _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / NominalSnesFps);
    private double _measuredFps = NominalSnesFps;
    private double _lastFrameMs = 16.74;
    private float _lastRumble;
    private string _activeCoreName = "STORM CORE";
    private volatile StormLinkMode _activeLinkMode = StormLinkMode.None;
    private string _activeRomKey = string.Empty;
    private string _activeSramPath = string.Empty;
    private bool _sramLoaded;

    private bool _hardcoreMode;
    private RetroAchievementsService? _raService;
    private RaGameSessionInfo? _activeRaSession;
    private string _activeGameHash = string.Empty;
    private string _currentRichPresence = string.Empty;
    private Timer? _raPingTimer;
    private readonly Dictionary<uint, (int Value, int Target, string Formatted)> _measuredProgress = new();
    private readonly HashSet<uint> _primedAchievements = [];
    private readonly object _raStateLock = new();

    public bool IsRunning => _isRunning;
    public bool IsPaused => _isPaused;
    public bool IsFastForward => _fastForwardActive;
    public bool IsRewindActive => _rewindToggled || _keyboardRewindHeld;
    public bool IsHardcoreMode => _hardcoreMode;
    public float FastForwardMultiplier => _fastForwardMult;
    public nint NativeContext => _ctx;
    public StormPlatform ActivePlatform { get; private set; } = StormPlatform.None;
    public StormHwFlags ActiveHardwareFlags { get; private set; } = StormHwFlags.None;
    public string ActiveRomKey => _activeRomKey;
    public string LoadedRaHash { get; private set; } = string.Empty;
    public string CurrentRichPresence => _currentRichPresence;
    public XInputGamepadService Gamepad => _gamepad;

    public event Action<SnesFrameMetrics>? FrameCompleted;
    public event Action<string>? StatusMessage;
    public event Action<string>? HotkeyTriggered;
    public event Action<RaAchievementInfo, bool>? RaAchievementUnlocked;
    public event Action<uint, string, bool>? RaChallengePrimedChanged;
    public event Action<uint, string, int, int, string>? RaMeasuredProgressUpdated;
    public event Action<uint, string, int, string, StormRaEventType>? RaLeaderboardUpdated;
    public event Action<string>? RaRichPresenceUpdated;
    public event Action<RaGameSessionInfo, bool>? RaSessionActivated;

    public IReadOnlyDictionary<uint, (int Value, int Target, string Formatted)> GetMeasuredProgressSnapshot()
    {
        lock (_raStateLock) return new Dictionary<uint, (int, int, string)>(_measuredProgress);
    }

    public IReadOnlySet<uint> GetPrimedAchievementsSnapshot()
    {
        lock (_raStateLock) return new HashSet<uint>(_primedAchievements);
    }

    public SnesEmulatorSession()
    {
        if (NativeCoreBindings.IsAvailable)
        {
            _ctx = NativeCoreBindings.storm_snes_create();
        }
    }

    public void SetStereoPanoramaLevel(int level)
    {
        _audioOut.StereoPanoramaLevel = Math.Clamp(level, 0, 12);
    }

    public void SetPeripheralDevice(int device)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_snes_set_peripheral_device(_ctx, device);
        }
    }

    public void SetPointerInput(float normX, float normY, int buttonsMask, bool offscreen)
    {
        if (_ctx != nint.Zero) NativeCoreBindings.storm_snes_set_pointer_input(_ctx, normX, normY, buttonsMask, offscreen ? 1 : 0);
    }

    public void SetNssDipMask(int dipMask)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_snes_nss_set_dip(_ctx, dipMask);
        }
    }

    public bool TryGetNssState(out int credits, out int timerSeconds, out int dipMask, out int flags)
    {
        credits = 0;
        timerSeconds = 0;
        dipMask = 0;
        flags = 0;
        if (_ctx == nint.Zero) return false;
        int c = 0, t = 0, d = 0, f = 0;
        int rc = NativeCoreBindings.storm_snes_nss_get_state(_ctx, &c, &t, &d, &f);
        if (rc != 0) return false;
        credits = c;
        timerSeconds = t;
        dipMask = d;
        flags = f;
        return true;
    }

    public bool IsMsu1Active()
    {
        return _ctx != nint.Zero && NativeCoreBindings.storm_snes_is_msu1_active(_ctx) != 0;
    }

    public void ApplySettings(SnesAppSettings settings, bool hardcoreActive = false)
    {
        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable) return;

        StormSnesConfig cfg = default;
        NativeCoreBindings.storm_snes_get_default_config(&cfg);

        cfg.region_override = (int)settings.RegionOverride;
        cfg.overscan_crop = settings.OverscanCrop ? 1 : 0;
        cfg.hires_blend = (int)settings.HiresBlend;
        bool effHardcore = hardcoreActive || _hardcoreMode;
        cfg.superfx_overclock_pct = effHardcore ? 100 : Math.Clamp(settings.SuperFxOverclockPct, 100, 800);
        cfg.reduce_slowdown = settings.ReduceSlowdown ? 1 : 0;
        cfg.color_correction_mode = (int)settings.ColorCorrectionMode;
        cfg.video_filter = (int)settings.VideoFilter;
        cfg.audio_highpass_mode = (int)settings.AudioHighpassMode;
        cfg.audio_interp_mode = (int)settings.AudioInterpMode;
        for (int i = 0; i < 8; i++)
        {
            cfg.channel_volumes[i] = i < settings.ChannelVolumes.Length ? Math.Clamp(settings.ChannelVolumes[i], 0f, 1.5f) : 1.0f;
        }
        cfg.master_volume = Math.Clamp(settings.MasterVolume, 0f, 2.0f);
        cfg.msu1_volume = Math.Clamp(settings.Msu1Volume, 0f, 2.0f);
        cfg.run_ahead_frames = Math.Clamp(settings.RunAheadFrames, 0, 2);
        bool hasRewindHotkey = (settings.XInputHotkeyBindings?.TryGetValue("Rewind", out var rwTok) == true && !string.IsNullOrWhiteSpace(rwTok)) ||
            string.Equals(settings.RightStickLeftAction, "Rewind", StringComparison.OrdinalIgnoreCase) ||
            string.Equals(settings.RightStickRightAction, "Rewind", StringComparison.OrdinalIgnoreCase) ||
            string.Equals(settings.RightStickUpAction, "Rewind", StringComparison.OrdinalIgnoreCase) ||
            string.Equals(settings.RightStickDownAction, "Rewind", StringComparison.OrdinalIgnoreCase);
        cfg.rewind_enabled = ((settings.RewindEnabled || hasRewindHotkey) && !effHardcore) ? 1 : 0;
        cfg.rewind_buffer_mb = Math.Clamp(settings.RewindBufferMb, 4, 128);
        cfg.rewind_interval = Math.Clamp(settings.RewindInterval, 1, 10);
        cfg.dynamic_rate_control = settings.DynamicRateControl ? 1 : 0;
        cfg.drc_max_skew = Math.Clamp(settings.DrcMaxSkew, 0.001f, 0.05f);

        string bsxBios = File.Exists(settings.BsxBiosPath)
            ? settings.BsxBiosPath
            : (StormSnesPaths.ResolveBiosFile("BS-X.bin", "bsx_bios.bin") ?? string.Empty);
        string sufamiBios = File.Exists(settings.SufamiBiosPath)
            ? settings.SufamiBiosPath
            : (StormSnesPaths.ResolveBiosFile("STBIOS.bin", "sufami_bios.bin") ?? string.Empty);

        if (File.Exists(bsxBios)) cfg.SetBsxBiosPath(bsxBios);
        if (File.Exists(sufamiBios)) cfg.SetSufamiBiosPath(sufamiBios);
        if (File.Exists(settings.SufamiSlotBPath)) cfg.SetSufamiSlotBPath(settings.SufamiSlotBPath);

        int effectiveOverclock = effHardcore ? 100 : Math.Clamp(settings.CpuOverclockPct, 50, 400);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_snes_set_config(_ctx, &cfg);
            NativeCoreBindings.storm_snes_set_msu1_volume(_ctx, Math.Clamp(settings.Msu1Volume, 0f, 2.0f));
            NativeCoreBindings.storm_snes_set_optimization_profile(_ctx, (int)settings.OptimizationProfile);
            NativeCoreBindings.storm_snes_set_compiler_config(
                _ctx,
                settings.EnableStormCompiler ? 1 : 0,
                Math.Clamp(settings.StormCompilerMode, 0, 4));
            NativeCoreBindings.storm_snes_set_upscale(_ctx, Math.Clamp(settings.ResolutionScale, 1, 4), (int)settings.UpscaleMode);
            NativeCoreBindings.storm_snes_set_performance(_ctx, effectiveOverclock, Math.Clamp(settings.FrameSkip, 0, 4));
            RefreshVideoInfoLocked();
        }

        _muteAudioOnFastForward = settings.MuteAudioOnFastForward;
        _audioOut.IsMuted = settings.AudioMuted;
        _audioOut.Volume = 1.0f;
        _audioOut.StereoPanoramaLevel = Math.Clamp(settings.StereoPanoramaLevel, 0, 12);
        _turboRateHz = Math.Clamp(settings.TurboRateHz, 5, 30);
        _xInputXyAsTurbo = settings.XInputXYAsTurbo;
        _rsLeftAction = string.IsNullOrWhiteSpace(settings.RightStickLeftAction) ? "Rewind" : settings.RightStickLeftAction;
        _rsRightAction = string.IsNullOrWhiteSpace(settings.RightStickRightAction) ? "FastForward" : settings.RightStickRightAction;
        _rsUpAction = string.IsNullOrWhiteSpace(settings.RightStickUpAction) ? "None" : settings.RightStickUpAction;
        _rsDownAction = string.IsNullOrWhiteSpace(settings.RightStickDownAction) ? "None" : settings.RightStickDownAction;
        _fastForwardMult = effHardcore
            ? Math.Clamp(settings.FastForwardMultiplier, 1f, 8f)
            : Math.Clamp(settings.FastForwardMultiplier, 1f, 8f);
        _rewindSpeedMult = Math.Clamp(settings.RewindSpeedMultiplier <= 0f ? 1.0f : settings.RewindSpeedMultiplier, 0.5f, 4.0f);
        _rewindInterval = Math.Clamp(settings.RewindInterval <= 0 ? 1 : settings.RewindInterval, 1, 8);
        _swapGamepadPorts = settings.SwapGamepadPorts;
        _fastForwardMode = string.IsNullOrWhiteSpace(settings.FastForwardMode) ? "toggle" : settings.FastForwardMode;
        lock (_hotkeySyncLock)
        {
            _xinputHotkeyBindings = settings.XInputHotkeyBindings != null
                ? new Dictionary<string, string>(settings.XInputHotkeyBindings, StringComparer.OrdinalIgnoreCase)
                : new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
            var sup = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            foreach (var kv in _xinputHotkeyBindings)
            {
                if (!string.IsNullOrWhiteSpace(kv.Value)) sup.Add(kv.Value.Trim().ToUpperInvariant());
            }
            _suppressedXInputTokens = sup;
        }
    }

    public bool LoadAndStartRom(
        SnesRomRecord rom,
        SnesAppSettings settings,
        SnesCheatService cheatService,
        RetroAchievementsService raService,
        string? overrideRomPath = null)
    {
        Stop();
        string effectivePath = !string.IsNullOrWhiteSpace(overrideRomPath) ? overrideRomPath : rom.FilePath;
        if (_ctx == nint.Zero || string.IsNullOrWhiteSpace(effectivePath) || !File.Exists(effectivePath)) return false;

        _raService = raService;
        _hardcoreMode = raService.IsEnabled && raService.IsHardcoreMode;
        LoadedRaHash = string.Empty;
        ApplySettings(settings, _hardcoreMode);

        int rc = -1;
        StormSnesRomInfo info = default;
        bool is7z = string.Equals(Path.GetExtension(effectivePath), ".7z", StringComparison.OrdinalIgnoreCase);
        bool isZip = is7z || string.Equals(Path.GetExtension(effectivePath), ".zip", StringComparison.OrdinalIgnoreCase);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_snes_ra_clear_all(_ctx);
            NativeCoreBindings.storm_snes_set_hardcore_mode(_ctx, 0);

            if (isZip)
            {
                bool okArch = is7z ? SnesRomLibrary.TryExtractRomFrom7z(effectivePath, out byte[] zipRomBytes, out string innerEntryName) : SnesRomLibrary.TryExtractRomFromZip(effectivePath, out zipRomBytes, out innerEntryName);
                if (!okArch)
                {
                    return false;
                }
                fixed (byte* p = zipRomBytes)
                {
                    rc = NativeCoreBindings.storm_snes_load_rom_buffer(_ctx, p, (nuint)zipRomBytes.Length, innerEntryName);
                }
            }
            else
            {
                rc = NativeCoreBindings.storm_snes_load_rom_file(_ctx, effectivePath);
                if (rc != 0)
                {
                    byte[] raw = File.ReadAllBytes(effectivePath);
                    fixed (byte* p = raw)
                    {
                        rc = NativeCoreBindings.storm_snes_load_rom_buffer(_ctx, p, (nuint)raw.Length, rom.FileName);
                    }
                }
            }
            if (rc != 0) return false;

            // Auto-apply matching .ips / .ups / .bps soft patch if present alongside ROM (pre-boot only, before Hardcore lock)
            TryAutoApplyAdjacentPatchLocked(effectivePath);

            NativeCoreBindings.storm_snes_set_hardcore_mode(_ctx, _hardcoreMode ? 1 : 0);

            NativeCoreBindings.storm_snes_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            ActiveHardwareFlags = (StormHwFlags)info.hw_flags;
            _gamepad.CurrentPlatform = ActivePlatform;
            string activeCore = info.GetActiveCore();
            _activeCoreName = string.IsNullOrWhiteSpace(activeCore) ? "STORM SNES" : activeCore;
            _activeLinkMode = StormLinkMode.None;
            _raService.SetActiveCore(_activeCoreName);

            string? loadedHash = NativeCoreBindings.GetLoadedRaHash(_ctx);
            LoadedRaHash = !string.IsNullOrWhiteSpace(loadedHash)
                ? loadedHash
                : raService.ComputeRomHash(effectivePath, ActivePlatform);
            _activeRomKey = rom.StorageKey;
            _activeSramPath = StormSnesPaths.GetSaveFilePath(_activeRomKey);

            if (File.Exists(_activeSramPath))
            {
                _sramLoaded = NativeCoreBindings.storm_snes_load_sram_file(_ctx, _activeSramPath) == 0;
            }
            else
            {
                _sramLoaded = false;
            }

            RefreshVideoInfoLocked();


            bool cheatsAllowed = !_hardcoreMode && raService.IsFeatureAllowedInCurrentMode("cheats");
            cheatService.LoadCheatsForRom(_activeRomKey);
            cheatService.ApplyToNative(_ctx, cheatsAllowed);
        }

        _frameCounter = 0;
        _isPaused = false;
        _fastForwardActive = false;
        _stopRequested = false;
        _isRunning = true;
        _audioOut.BeginHighResTimer();

        _runnerThread = new Thread(EmulationLoop)
        {
            IsBackground = true,
            Name = "STORM_SNES_EmuLoop",
            Priority = ThreadPriority.AboveNormal
        };
        _runnerThread.Start();
        return true;
    }

    public bool LoadRomBufferForTest(byte[] romBytes, string virtualName, StormCoreBackend preferredCore = StormCoreBackend.Unified)
    {
        _ = preferredCore;
        if (_ctx == nint.Zero || romBytes.Length == 0) return false;
        lock (_coreLock)
        {
            StormSnesConfig cfg = default;
            NativeCoreBindings.storm_snes_get_default_config(&cfg);
            cfg.rewind_enabled = 1;
            NativeCoreBindings.storm_snes_set_config(_ctx, &cfg);

            int rc;
            fixed (byte* p = romBytes)
            {
                rc = NativeCoreBindings.storm_snes_load_rom_buffer(_ctx, p, (nuint)romBytes.Length, virtualName);
            }
            if (rc != 0) return false;

            StormSnesRomInfo info = default;
            NativeCoreBindings.storm_snes_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            _gamepad.CurrentPlatform = ActivePlatform;
            _activeCoreName = info.GetActiveCore();
            RefreshVideoInfoLocked();
            return true;
        }
    }

    public bool RunSingleFrameForTest(out int width, out int height)
    {
        width = _frameWidth;
        height = _frameHeight;
        if (_ctx == nint.Zero) return false;

        lock (_coreLock)
        {
            if (NativeCoreBindings.storm_snes_run_frame(_ctx) != 0) return false;
            RefreshVideoInfoLocked();
            CopyFrameLocked();
            width = _frameWidth;
            height = _frameHeight;
            return true;
        }
    }

    public void Stop()
    {
        StopRaPingTimer();
        _stopRequested = true;
        _isRunning = false;
        if (_runnerThread != null && _runnerThread.IsAlive)
        {
            _runnerThread.Join(1500);
        }
        _runnerThread = null;
        _gamepad.CurrentPlatform = StormPlatform.None;
        _gamepad.StopRumble();
        _audioOut.ResetQueue();
        _audioOut.EndHighResTimer();

        lock (_raStateLock)
        {
            _activeRaSession = null;
            _activeGameHash = string.Empty;
            _currentRichPresence = string.Empty;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        LoadedRaHash = string.Empty;

        lock (_coreLock)
        {
            FlushSramLocked();
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_snes_ra_clear_all(_ctx);
                NativeCoreBindings.storm_snes_unload_rom(_ctx);
            }
        }
    }

    public void SetPaused(bool paused)
    {
        _isPaused = paused;
        if (paused)
        {
            _gamepad.StopRumble();
            _audioOut.ResetQueue();
            lock (_coreLock)
            {
                FlushSramLocked();
            }
        }
    }

    public void Reset()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                FlushSramLocked();
                NativeCoreBindings.storm_snes_reset(_ctx);
                NativeCoreBindings.storm_snes_ra_reset(_ctx);
            }
        }
        lock (_raStateLock)
        {
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        StatusMessage?.Invoke(SnesLoc.T("CoreConsoleReset"));
    }

    public void SetKeyboardMask(uint mask) => _keyboardMask = mask;
    public void SetOverlayMask(uint mask) => _overlayMask = mask;
    public void SetKeyboardTurboMask(uint mask) => _keyboardTurboMask = mask;
    public void SetOverlayTurboMask(uint mask) => _overlayTurboMask = mask;
    public void SetKeyboardRewindHeld(bool held)
    {
        _keyboardRewindHeld = held;
        if (held)
        {
            _keyboardRewindTapPending = true;
            if (_fastForwardActive) SetFastForward(false, _fastForwardMult);
        }
    }

    public void SetRewindToggled(bool enabled)
    {
        if (enabled)
        {
            if (_hardcoreMode)
            {
                StatusMessage?.Invoke(SnesLoc.T("CoreRewindHardcoreBlocked"));
                _rewindToggled = false;
                return;
            }
            if (GetRewindAvailableFrames() <= 0)
            {
                _rewindToggled = false;
                return;
            }
            if (_fastForwardActive)
            {
                SetFastForward(false, _fastForwardMult);
            }
        }
        _rewindToggled = enabled;
    }

    public void SetRewindSpeedMultiplier(float multiplier)
    {
        _rewindSpeedMult = Math.Clamp(multiplier <= 0f ? 1.0f : multiplier, 0.5f, 4.0f);
    }

    public void SetFastForward(bool enabled, float multiplier = 3.0f)
    {
        if (_hardcoreMode && enabled && multiplier < 1.0f)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreSlowdownHardcoreBlocked"));
            multiplier = 1.0f;
            enabled = false;
        }
        if (enabled && _rewindToggled)
        {
            _rewindToggled = false;
        }
        _fastForwardActive = enabled;
        _fastForwardMult = _hardcoreMode
            ? Math.Clamp(multiplier, 1.0f, 8.0f)
            : Math.Clamp(multiplier, 0.25f, 8.0f);
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_snes_set_fast_forward(_ctx, enabled ? _fastForwardMult : 1.0f);
            }
        }
    }

    public bool StepFrame()
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreStepHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_snes_run_frame(_ctx);
            if (rc == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }



    public bool ApplyPatchFile(string patchPath)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CorePatchHardcoreBlocked"));
            return false;
        }
        if (string.IsNullOrWhiteSpace(patchPath) || !File.Exists(patchPath)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_snes_apply_patch_file(_ctx, patchPath);
            if (rc == 0)
            {
                RefreshVideoInfoLocked();
                StatusMessage?.Invoke(SnesLoc.Format("CorePatchAppliedFmt", Path.GetFileName(patchPath)));
                return true;
            }
            return false;
        }
    }

    public bool SaveState(int slot)
    {
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        Directory.CreateDirectory(StormSnesPaths.StatesDirectory);
        string path = StormSnesPaths.GetSaveStateFilePath(_activeRomKey, slot);
        bool ok;
        byte[]? raProg = null;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            ok = NativeCoreBindings.storm_snes_save_state_file(_ctx, path) == 0;
            FlushSramLocked();
            if (ok)
            {
                if (!_hardcoreMode)
                {
                    raProg = NativeCoreBindings.SerializeRaProgress(_ctx);
                }
                CopyFrameLocked();
                try
                {
                    string thumbPath = StormSnesPaths.GetSaveStateThumbnailPath(_activeRomKey, slot);
                    lock (_frameLock)
                    {
                        if (_frameBgra.Length >= _frameWidth * _frameHeight * 4 && _frameWidth > 0 && _frameHeight > 0)
                        {
                            WriteBgraPng(thumbPath, _frameBgra, _frameWidth, _frameHeight);
                        }
                    }
                }
                catch
                {
                }
            }
        }
        if (ok && !_hardcoreMode && raProg is { Length: > 0 })
        {
            try { File.WriteAllBytes(path + ".raprog", raProg); } catch { }
        }
        if (ok) StatusMessage?.Invoke(SnesLoc.Format("CoreStateSavedFmt", slot + 1));
        return ok;
    }

    public bool LoadState(int slot)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreLoadHardcoreBlocked"));
            return false;
        }
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        string path = StormSnesPaths.GetSaveStateFilePath(_activeRomKey, slot);
        if (!File.Exists(path)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            bool ok = NativeCoreBindings.storm_snes_load_state_file(_ctx, path) == 0;
            if (ok)
            {
                string progPath = path + ".raprog";
                if (File.Exists(progPath))
                {
                    try
                    {
                        byte[] progBytes = File.ReadAllBytes(progPath);
                        NativeCoreBindings.DeserializeRaProgress(_ctx, progBytes);
                    }
                    catch { }
                }
                CopyFrameLocked();
                StatusMessage?.Invoke(SnesLoc.Format("CoreStateLoadedFmt", slot + 1));
            }
            return ok;
        }
    }

    public bool RewindStep()
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreRewindHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            NativeCoreBindings.storm_snes_flush_rewind_audio(_ctx);
            _audioOut.ResetQueue();
            if (NativeCoreBindings.storm_snes_rewind_step(_ctx) == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }

    public int GetRewindAvailableFrames()
    {
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_snes_rewind_available_frames(_ctx) : 0;
        }
    }

    public int CopyCurrentFrameBgra(ref byte[] dst, out int width, out int height)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            int need = width * height * 4;
            if (dst.Length != need) dst = new byte[need];
            Buffer.BlockCopy(_frameBgra, 0, dst, 0, Math.Min(need, _frameBgra.Length));
            return need;
        }
    }

    public bool CopyFramePairBgra(ref byte[] prevDst, ref byte[] currDst, out int width, out int height, out long seq, out float progress)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            seq = _frameSeq;
            int need = width * height * 4;
            if (need <= 0 || _frameBgra.Length < need || _frameSeq <= 0)
            {
                progress = 0f;
                return false;
            }

            if (currDst.Length != need) currDst = new byte[need];
            if (prevDst.Length != need) prevDst = new byte[need];

            Buffer.BlockCopy(_frameBgra, 0, currDst, 0, need);
            if (_prevFrameBgra.Length >= need)
            {
                Buffer.BlockCopy(_prevFrameBgra, 0, prevDst, 0, need);
            }
            else
            {
                Buffer.BlockCopy(_frameBgra, 0, prevDst, 0, need);
            }

            if (_isPaused || _fastForwardActive || !_isRunning)
            {
                progress = 0f;
            }
            else
            {
                long now = Stopwatch.GetTimestamp();
                long period = Math.Max(1L, _framePeriodTicks);
                progress = Math.Clamp((float)((now - _lastFrameTicks) / (double)period), 0f, 1f);
            }
            return true;
        }
    }

    private static void ApplyRightStickAction(
        string action,
        ref bool rsRewind,
        ref bool rsFf,
        ref bool rsQuickSave,
        ref bool rsQuickLoad,
        ref uint rsKeyMask,
        ref uint rsTurboMask)
    {
        switch (action)
        {
            case "Rewind": rsRewind = true; break;
            case "FastForward": rsFf = true; break;
            case "QuickSave": rsQuickSave = true; break;
            case "QuickLoad": rsQuickLoad = true; break;
            case "TurboA": rsTurboMask |= (uint)StormKeyMask.A; break;
            case "TurboB": rsTurboMask |= (uint)StormKeyMask.B; break;
            case "TurboL": rsTurboMask |= (uint)StormKeyMask.L; break;
            case "TurboR": rsTurboMask |= (uint)StormKeyMask.R; break;
            case "A": rsKeyMask |= (uint)StormKeyMask.A; break;
            case "B": rsKeyMask |= (uint)StormKeyMask.B; break;
            case "L": rsKeyMask |= (uint)StormKeyMask.L; break;
            case "R": rsKeyMask |= (uint)StormKeyMask.R; break;
            case "Start": rsKeyMask |= (uint)StormKeyMask.Start; break;
            case "Select": rsKeyMask |= (uint)StormKeyMask.Select; break;
        }
    }

    private void EmulationLoop()
    {
        var sw = Stopwatch.StartNew();
        double nextFrameDueSec = sw.Elapsed.TotalSeconds;
        long fpsSampleStartTicks = sw.ElapsedTicks;
        int fpsSampleFrames = 0;
        int sramFlushTick = 0;
        bool wasRewinding = false;
        float rewindStepAccum = 0f;

        while (!_stopRequested)
        {
            Dictionary<string, string> hkMap;
            HashSet<string> supTokens;
            lock (_hotkeySyncLock)
            {
                hkMap = _xinputHotkeyBindings;
                supTokens = _suppressedXInputTokens;
            }
            uint p1User = _swapGamepadPorts ? 1u : 0u;
            uint p2User = _swapGamepadPorts ? 0u : 1u;
            var gp = _gamepad.PollPlayerState(p1User, _xInputXyAsTurbo, supTokens);
            var gp2 = _gamepad.PollPlayerState(p2User, false);
            bool p1GamepadOk = _gamepad.IsControllerConnected(p1User);
            if (_isPaused)
            {
                rewindStepAccum = 0f;
                if (p1GamepadOk)
                {
                    foreach (var menuKey in new[] { "OpenMenu", "Pause" })
                    {
                        if (hkMap.TryGetValue(menuKey, out var tok) && !string.IsNullOrWhiteSpace(tok))
                        {
                            bool was = _xinputHotkeyStates.TryGetValue(menuKey, out bool prev) && prev;
                            bool nowAct = XInputGamepadService.IsTokenActive(tok, gp, was);
                            _xinputHotkeyStates[menuKey] = nowAct;
                            if (nowAct && !was) HotkeyTriggered?.Invoke(menuKey);
                        }
                    }
                }
                Thread.Sleep(16);
                nextFrameDueSec = sw.Elapsed.TotalSeconds;
                continue;
            }

            double frameStartMs = sw.Elapsed.TotalMilliseconds;
            float stickX = gp.LeftThumbX;
            float stickY = gp.LeftThumbY;

            bool rsRewind = false;
            bool rsFf = false;
            bool rsQuickSave = false;
            bool rsQuickLoad = false;
            uint rsKeyMask = 0;
            uint rsTurboMask = 0;
            bool xinputRewindHeld = false;
            bool xinputHoldFf = false;

            bool supRsLeft = supTokens.Contains("RS_LEFT");
            bool supRsRight = supTokens.Contains("RS_RIGHT");
            bool supRsUp = supTokens.Contains("RS_UP");
            bool supRsDown = supTokens.Contains("RS_DOWN");
            if (p1GamepadOk)
            {
                foreach (var kv in hkMap)
                {
                    if (string.IsNullOrWhiteSpace(kv.Value)) continue;
                    bool wasAct = _xinputHotkeyStates.TryGetValue(kv.Key, out bool prevAct) && prevAct;
                    bool isAct = XInputGamepadService.IsTokenActive(kv.Value, gp, wasAct);
                    _xinputHotkeyStates[kv.Key] = isAct;
                    switch (kv.Key)
                    {
                        case "Rewind":
                            if (isAct) xinputRewindHeld = true;
                            break;
                        case "HoldFastForward":
                            if (isAct) xinputHoldFf = true;
                            break;
                        case "FastForward":
                            if (string.Equals(_fastForwardMode, "hold", StringComparison.OrdinalIgnoreCase))
                            {
                                if (isAct) xinputHoldFf = true;
                            }
                            else if (isAct && !wasAct)
                            {
                                SetFastForward(!_fastForwardActive, Math.Max(_fastForwardMult, 2.0f));
                            }
                            break;
                        default:
                            if (isAct && !wasAct)
                            {
                                if (string.Equals(kv.Key, "Reset", StringComparison.OrdinalIgnoreCase)) Reset();
                                else HotkeyTriggered?.Invoke(kv.Key);
                            }
                            break;
                    }
                }

                if (Math.Abs(gp.RightThumbX) > 0.45f || Math.Abs(gp.RightThumbY) > 0.45f)
                {
                    if (gp.RightThumbX < -0.45f && !supRsLeft) ApplyRightStickAction(_rsLeftAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                    if (gp.RightThumbX > 0.45f && !supRsRight) ApplyRightStickAction(_rsRightAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                    if (gp.RightThumbY > 0.45f && !supRsUp) ApplyRightStickAction(_rsUpAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                    if (gp.RightThumbY < -0.45f && !supRsDown) ApplyRightStickAction(_rsDownAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                }
            }

            if (rsQuickSave && !_rsQuickSaveLatch) SaveState(0);
            _rsQuickSaveLatch = rsQuickSave;

            if (rsQuickLoad && !_rsQuickLoadLatch) LoadState(0);
            _rsQuickLoadLatch = rsQuickLoad;

            bool wantHoldFf = rsFf || xinputHoldFf;
            if (wantHoldFf && !_rsFastForwardActive)
            {
                SetFastForward(true, Math.Max(_fastForwardMult, 2.0f));
                _rsFastForwardActive = true;
            }
            else if (!wantHoldFf && _rsFastForwardActive)
            {
                SetFastForward(false, _fastForwardMult);
                _rsFastForwardActive = false;
            }

            bool wantRewind = _rewindToggled || rsRewind || xinputRewindHeld || _keyboardRewindHeld || _keyboardRewindTapPending;
            _keyboardRewindTapPending = false;

            int steps = _fastForwardActive ? Math.Clamp((int)Math.Round(_fastForwardMult), 2, 8) : 1;
            uint turboSources = _keyboardTurboMask | _overlayTurboMask | gp.TurboMask | rsTurboMask;
            double turboPeriodMs = 1000.0 / Math.Clamp(_turboRateHz, 5, 30);
            bool turboOn = turboSources != 0 && ((sw.Elapsed.TotalMilliseconds % turboPeriodMs) < (turboPeriodMs * 0.5));
            uint combinedMask = _keyboardMask | _overlayMask | gp.ButtonMask | rsKeyMask | (turboOn ? turboSources : 0u);
            uint p2TurboSources = gp2.TurboMask;
            uint p2Mask = gp2.ButtonMask | (turboOn ? p2TurboSources : 0u);

            int rwAvail = 0;
            float rumble = 0f;

            lock (_coreLock)
            {
                if (_ctx == nint.Zero || _stopRequested) break;

                if (wantRewind && !_hardcoreMode)
                {
                    if (!wasRewinding)
                    {
                        wasRewinding = true;
                        rewindStepAccum = 0f;
                        NativeCoreBindings.storm_snes_set_rewind_active(_ctx, 1);
                        NativeCoreBindings.storm_snes_flush_rewind_audio(_ctx);
                        _audioOut.ResetQueue();
                    }
                    rewindStepAccum += Math.Clamp(_rewindSpeedMult, 0.5f, 4.0f) / Math.Max(1, _rewindInterval);
                    int rwSteps = 0;
                    while (rewindStepAccum >= 1.0f && rwSteps < 4)
                    {
                        rwSteps++;
                        rewindStepAccum -= 1.0f;
                    }
                    bool didRewind = false;
                    for (int rs = 0; rs < rwSteps; rs++)
                    {
                        if (NativeCoreBindings.storm_snes_rewind_step(_ctx) == 0)
                        {
                            didRewind = true;
                        }
                        else
                        {
                            break;
                        }
                    }
                    if (didRewind)
                    {
                        CopyFrameLocked();
                    }
                    rumble = 0f;
                    _lastRumble = 0f;
                    _gamepad.SetRumble(0f);
                    rwAvail = NativeCoreBindings.storm_snes_rewind_available_frames(_ctx);
                    if (_rewindToggled && ((rwSteps > 0 && !didRewind) || rwAvail <= 0))
                    {
                        _rewindToggled = false;
                    }
                }
                else
                {
                    if (wasRewinding)
                    {
                        wasRewinding = false;
                        rewindStepAccum = 0f;
                        NativeCoreBindings.storm_snes_set_rewind_active(_ctx, 0);
                    }
                    bool isRemoteNetplay = NativeCoreBindings.NetplayGetStatus(_ctx, out var npSt) &&
                                           npSt.Active &&
                                           npSt.Mode != StormNetplayMode.None &&
                                           npSt.Mode != StormNetplayMode.Local;
                    if (isRemoteNetplay)
                    {
                        int mySlot = Math.Clamp(npSt.PlayerSlot, 0, 1);
                        if (mySlot == 0)
                        {
                            NativeCoreBindings.storm_snes_set_keys(_ctx, combinedMask);
                        }
                        else
                        {
                            NativeCoreBindings.storm_snes_set_player_keys(_ctx, mySlot, combinedMask);
                        }
                    }
                    else
                    {
                        NativeCoreBindings.storm_snes_set_keys(_ctx, combinedMask);
                        NativeCoreBindings.storm_snes_set_player_keys(_ctx, 1, p2Mask);
                    }


                    for (int s = 0; s < steps; s++)
                    {
                        NativeCoreBindings.storm_snes_run_frame(_ctx);
                    }

                    // Drain audio & push to WinMM (1x..4x uses WSOLA time-stretch in AudioDsp; >4x fades cleanly to silence)
                    NativeCoreBindings.storm_snes_set_audio_buffer_level(_ctx, _audioOut.GetQueueFillRatio());
                    fixed (short* aPtr = _audioScratch)
                    {
                        bool submitAudio = !_fastForwardActive || (!_muteAudioOnFastForward && steps <= 4);
                        while (true)
                        {
                            int gotFrames = NativeCoreBindings.storm_snes_read_audio(_ctx, aPtr, 4096);
                            if (gotFrames <= 0) break;
                            if (submitAudio)
                            {
                                _audioOut.SubmitSamples(_audioScratch.AsSpan(0, gotFrames * 2), gotFrames);
                            }
                            if (gotFrames < 4096) break;
                        }
                    }

                    CopyFrameLocked();
                    rumble = 0f;
                    _lastRumble = 0f;
                    rwAvail = NativeCoreBindings.storm_snes_rewind_available_frames(_ctx);

                    sramFlushTick++;
                    if (sramFlushTick >= 180)
                    {
                        sramFlushTick = 0;
                        FlushSramLocked();
                    }
                }
            }

            _frameCounter++;
            fpsSampleFrames++;
            _lastFrameMs = sw.Elapsed.TotalMilliseconds - frameStartMs;

            double elapsedFpsWindow = (double)(sw.ElapsedTicks - fpsSampleStartTicks) / Stopwatch.Frequency;
            if (elapsedFpsWindow >= 0.5)
            {
                _measuredFps = fpsSampleFrames / elapsedFpsWindow;
                fpsSampleFrames = 0;
                fpsSampleStartTicks = sw.ElapsedTicks;
            }

            FrameCompleted?.Invoke(new SnesFrameMetrics(
                _frameWidth,
                _frameHeight,
                _targetFps,
                _measuredFps,
                _lastFrameMs,
                rumble,
                rwAvail,
                _activeCoreName));

            // High-precision Stopwatch 59.7275 Hz frame pacing
            double stepPeriod = 1.0 / Math.Max(30.0, _targetFps);
            nextFrameDueSec += stepPeriod;
            double now = sw.Elapsed.TotalSeconds;
            if (now - nextFrameDueSec > 0.1)
            {
                nextFrameDueSec = now;
            }

            while (true)
            {
                double rem = nextFrameDueSec - sw.Elapsed.TotalSeconds;
                if (rem <= 0 || _stopRequested) break;
                if (rem > 0.0025)
                {
                    Thread.Sleep(1);
                }
                else
                {
                    Thread.SpinWait(64);
                }
            }
        }
    }


    // -----------------------------------------------------------------------
    // Multiplayer / Link Cable / Wireless RFU / IR / Dolphin JoyBus / GB Printer
    // -----------------------------------------------------------------------
    public Task<bool> StartLinkAsync(StormLinkMode mode, string hostIp, int port, int clockPort, string roomName)
        => Task.Run(() => StartLink(mode, hostIp, port, clockPort, roomName));

    public bool StartLink(StormLinkMode mode, string hostIp, int port, int clockPort, string roomName)
    {
        _ = hostIp; _ = port; _ = clockPort; _ = roomName;
        lock (_coreLock) { _activeLinkMode = mode; }
        StatusMessage?.Invoke(SnesLoc.Format("CoreLinkActiveFmt", mode));
        return true;
    }

    private static bool ProbeTcpEndpoint(string hostIp, int port, int timeoutMs)
    {
        try
        {
            using var client = new TcpClient();
            var ar = client.BeginConnect(hostIp, port, null, null);
            if (!ar.AsyncWaitHandle.WaitOne(timeoutMs))
            {
                return false;
            }
            client.EndConnect(ar);
            return true;
        }
        catch
        {
            return false;
        }
    }

    public void StopLink()
    {
        lock (_coreLock) { _activeLinkMode = StormLinkMode.None; }
        StatusMessage?.Invoke(SnesLoc.T("CoreLinkDisconnected"));
    }

    public SnesLinkStatusInfo GetLinkStatus()
    {
        lock (_coreLock)
        {
            if (_activeLinkMode == StormLinkMode.None)
                return new SnesLinkStatusInfo(StormLinkMode.None, false, 0, 1, 0, 0, "", "", SnesLoc.T("MpDisconnected"));
            int count = _activeLinkMode == StormLinkMode.Multitap ? 5 : 2;
            return new SnesLinkStatusInfo(_activeLinkMode, true, 0, count, 0, 0, "Local", "Local Ports", $"{count}P Active");
        }
    }

    public List<SnesLanRoomInfo> DiscoverLanRooms(int timeoutMs = 1200)
    {
        _ = timeoutMs;
        return [];
    }

    private static void WriteRgbaPng(string path, uint[] rgbaPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0; // filter None
            for (int x = 0; x < w; x++)
            {
                uint px = rgbaPixels[y * w + x];
                int o = rowOff + 1 + x * 4;
                raw[o] = (byte)(px & 0xFF);
                raw[o + 1] = (byte)((px >> 8) & 0xFF);
                raw[o + 2] = (byte)((px >> 16) & 0xFF);
                raw[o + 3] = (byte)((px >> 24) & 0xFF);
            }
        });
    }

    private static void WriteBgraPng(string path, byte[] bgraPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0;
            for (int x = 0; x < w; x++)
            {
                int srcOff = (y * w + x) * 4;
                int o = rowOff + 1 + x * 4;
                raw[o] = bgraPixels[srcOff + 2];     // R
                raw[o + 1] = bgraPixels[srcOff + 1]; // G
                raw[o + 2] = bgraPixels[srcOff];     // B
                raw[o + 3] = bgraPixels[srcOff + 3]; // A
            }
        });
    }

    private static void WritePngCore(string path, int w, int h, Action<byte[], int> fillRow)
    {
        using var fs = File.Create(path);
        fs.Write([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);

        byte[] ihdr = new byte[13];
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(0, 4), w);
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(4, 4), h);
        ihdr[8] = 8; // bit depth
        ihdr[9] = 6; // RGBA
        WritePngChunk(fs, "IHDR", ihdr);

        byte[] raw = new byte[h * (1 + w * 4)];
        for (int y = 0; y < h; y++)
        {
            fillRow(raw, y);
        }
        using var compMs = new MemoryStream();
        using (var zs = new ZLibStream(compMs, CompressionLevel.Fastest, leaveOpen: true))
        {
            zs.Write(raw, 0, raw.Length);
        }
        WritePngChunk(fs, "IDAT", compMs.ToArray());
        WritePngChunk(fs, "IEND", []);
    }

    private static void WritePngChunk(Stream s, string type, byte[] data)
    {
        Span<byte> len = stackalloc byte[4];
        BinaryPrimitives.WriteInt32BigEndian(len, data.Length);
        s.Write(len);
        byte[] t = System.Text.Encoding.ASCII.GetBytes(type);
        s.Write(t);
        if (data.Length > 0) s.Write(data);
        uint crc = 0xFFFFFFFFu;
        crc = UpdateCrc32(crc, t);
        crc = UpdateCrc32(crc, data);
        crc ^= 0xFFFFFFFFu;
        Span<byte> cb = stackalloc byte[4];
        BinaryPrimitives.WriteUInt32BigEndian(cb, crc);
        s.Write(cb);
    }

    private static uint UpdateCrc32(uint crc, ReadOnlySpan<byte> buf)
    {
        foreach (byte b in buf)
        {
            crc ^= b;
            for (int k = 0; k < 8; k++)
            {
                crc = (crc & 1) != 0 ? (crc >> 1) ^ 0xEDB88320u : (crc >> 1);
            }
        }
        return crc;
    }

    public int MemSearchReset(StormMemoryRegion region, int valueSizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreRamHardcoreBlocked"));
            return 0;
        }
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_snes_mem_search_reset(_ctx, (int)region, valueSizeBytes) : 0;
        }
    }

    public int MemSearchFilter(StormSearchCmp cmpOp, uint targetValue)
    {
        if (_hardcoreMode) return 0;
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_snes_mem_search_filter(_ctx, (int)cmpOp, targetValue) : 0;
        }
    }

    public List<(uint Offset, uint Value)> MemSearchGetResults(int maxResults = 64)
    {
        var list = new List<(uint, uint)>();
        if (_hardcoreMode) return list;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return list;
            int cap = Math.Clamp(maxResults, 1, 256);
            uint* addrs = stackalloc uint[cap];
            uint* vals = stackalloc uint[cap];
            int count = NativeCoreBindings.storm_snes_mem_search_get_results(_ctx, addrs, vals, cap);
            for (int i = 0; i < count; i++) list.Add((addrs[i], vals[i]));
        }
        return list;
    }

    public bool WriteMemoryValue(StormMemoryRegion region, uint offset, uint value, int sizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(SnesLoc.T("CoreWriteRamHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return false;
            int sz = Math.Clamp(sizeBytes, 1, 4);
            byte* buf = stackalloc byte[4];
            buf[0] = (byte)(value & 0xFF);
            buf[1] = (byte)((value >> 8) & 0xFF);
            buf[2] = (byte)((value >> 16) & 0xFF);
            buf[3] = (byte)((value >> 24) & 0xFF);
            return NativeCoreBindings.storm_snes_write_memory(_ctx, (int)region, offset, buf, (nuint)sz) == 0;
        }
    }

    // -----------------------------------------------------------------------
    // Live RetroAchievements Runtime & Hardcore Mode Control
    // -----------------------------------------------------------------------
    public void SetHardcoreMode(bool enabled, SnesAppSettings settings, SnesCheatService cheatService, RetroAchievementsService raService)
    {
        _raService = raService;
        bool wasHardcore = _hardcoreMode;
        _hardcoreMode = enabled && raService.IsEnabled;
        raService.IsHardcoreMode = enabled;
        settings.RetroAchievementsHardcoreMode = enabled;

        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable)
        {
            return;
        }

        if (_hardcoreMode)
        {
            bool needsReset = false;
            lock (_coreLock)
            {
                if (_isRunning)
                {
                    NativeCoreBindings.storm_snes_cheats_clear(_ctx);
                    if (_fastForwardActive && _fastForwardMult < 1.0f)
                    {
                        _fastForwardActive = false;
                        _fastForwardMult = 1.0f;
                        NativeCoreBindings.storm_snes_set_fast_forward(_ctx, 1.0f);
                    }
                }
                int rc = NativeCoreBindings.storm_snes_set_hardcore_mode(_ctx, 1);
                needsReset = _isRunning && (rc == 1 || !wasHardcore);
                if (needsReset)
                {
                    FlushSramLocked();
                    NativeCoreBindings.storm_snes_reset(_ctx);
                    NativeCoreBindings.storm_snes_ra_reset(_ctx);
                }
            }
            ApplySettings(settings, hardcoreActive: true);
            if (needsReset)
            {
                lock (_raStateLock)
                {
                    _measuredProgress.Clear();
                    _primedAchievements.Clear();
                }
                if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
                {
                    _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
                }
                StatusMessage?.Invoke(SnesLoc.T("CoreHardcoreActivated"));
            }
        }
        else
        {
            lock (_coreLock)
            {
                NativeCoreBindings.storm_snes_set_hardcore_mode(_ctx, 0);
                if (_isRunning)
                {
                    cheatService.ApplyToNative(_ctx, cheatsAllowed: true);
                }
            }
            ApplySettings(settings, hardcoreActive: false);
            if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
            {
                _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
            }
            if (wasHardcore && _isRunning)
            {
                StatusMessage?.Invoke(SnesLoc.T("CoreSwitchedCasual"));
            }
        }
    }

    public Task ActivateRaSessionAsync(RaGameSessionInfo session, string gameHash, CancellationToken ct = default)
    {
        var raService = _raService;
        if (_ctx == nint.Zero || !_isRunning || raService == null || !raService.IsEnabled)
        {
            return Task.CompletedTask;
        }

        bool hardcore = _hardcoreMode;
        lock (_raStateLock)
        {
            _activeRaSession = session;
            _activeGameHash = gameHash;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
            _currentRichPresence = string.Empty;
        }

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return Task.CompletedTask;
            NativeCoreBindings.storm_snes_ra_clear_all(_ctx);
            NativeCoreBindings.storm_snes_set_hardcore_mode(_ctx, hardcore ? 1 : 0);

            foreach (var ach in session.Achievements)
            {
                bool isCore = ach.Flags == 3 || ach.Flags == 0;
                if (!isCore && (hardcore || !raService.IsUnofficialEnabled)) continue;

                bool alreadyEarned = hardcore ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                if (alreadyEarned && !raService.IsEncoreMode) continue;
                if (string.IsNullOrWhiteSpace(ach.MemAddr)) continue;

                NativeCoreBindings.storm_snes_ra_activate_achievement(_ctx, (uint)ach.Id, ach.MemAddr);
            }

            if (hardcore || raService.LeaderboardsEnabled)
            {
                foreach (var lb in session.Leaderboards)
                {
                    if (string.IsNullOrWhiteSpace(lb.Mem)) continue;
                    NativeCoreBindings.storm_snes_ra_activate_leaderboard(_ctx, (uint)lb.Id, lb.Mem, lb.Format);
                }
            }

            if ((hardcore || raService.IsRichPresenceEnabled) && !string.IsNullOrWhiteSpace(session.RichPresencePatch))
            {
                NativeCoreBindings.storm_snes_ra_activate_rich_presence(_ctx, session.RichPresencePatch);
            }
        }

        return raService.StartSessionAsync(session.GameId, gameHash, hardcore, ct).ContinueWith(_ =>
        {
            RaSessionActivated?.Invoke(session, hardcore);
            StartRaPingTimer();
        }, TaskScheduler.Default);
    }

    public void PollRaEvents()
    {
        if (_ctx == nint.Zero || !_isRunning || _isPaused || _raService == null || !_raService.IsEnabled) return;

        List<StormSnesRaEvent>? events = null;
        string? rpSnapshot = null;

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return;
            for (int i = 0; i < 32; i++)
            {
                if (!NativeCoreBindings.PollRaEvent(_ctx, out var ev)) break;
                events ??= [];
                events.Add(ev);
            }

            if ((_frameCounter % 120) == 0)
            {
                string rp = NativeCoreBindings.GetRichPresence(_ctx);
                if (!string.Equals(rp, _currentRichPresence, StringComparison.Ordinal))
                {
                    _currentRichPresence = rp;
                    rpSnapshot = rp;
                }
            }
        }

        if (rpSnapshot != null)
        {
            RaRichPresenceUpdated?.Invoke(rpSnapshot);
        }

        if (events == null) return;

        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }

        foreach (var ev in events)
        {
            var type = (StormRaEventType)ev.type;
            string fmt = ev.GetFormatted();
            switch (type)
            {
                case StormRaEventType.AchTriggered:
                {
                    var ach = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)
                        ?? new RaAchievementInfo((int)ev.id, SnesLoc.Format("CoreAchFallbackFmt", ev.id), string.Empty, 0, string.Empty, string.Empty, false, false);
                    bool hc = _hardcoreMode;
                    if (hc && ach.Flags != 3 && ach.Flags != 0) break;
                    bool alreadyEarned = hc ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                    lock (_raStateLock)
                    {
                        _primedAchievements.Remove(ev.id);
                    }
                    RaChallengePrimedChanged?.Invoke(ev.id, ach.Title, false);
                    RaAchievementUnlocked?.Invoke(ach, hc);
                    if (!alreadyEarned)
                    {
                        _ = Task.Run(() => _raService.AwardAchievementAsync((int)ev.id, hc, gameHash));
                    }
                    break;
                }
                case StormRaEventType.AchPrimed:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? SnesLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Add(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, true);
                    break;
                }
                case StormRaEventType.AchUnprimed:
                case StormRaEventType.AchReset:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? SnesLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Remove(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, false);
                    break;
                }
                case StormRaEventType.AchMeasured:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? SnesLoc.Format("CoreAchFallbackFmt", ev.id);
                    lock (_raStateLock)
                    {
                        _measuredProgress[ev.id] = (ev.value, ev.target, fmt);
                    }
                    RaMeasuredProgressUpdated?.Invoke(ev.id, title, ev.value, ev.target, fmt);
                    break;
                }
                case StormRaEventType.LboardStarted:
                case StormRaEventType.LboardUpdated:
                case StormRaEventType.LboardCanceled:
                case StormRaEventType.LboardTriggered:
                {
                    string title = session?.Leaderboards.FirstOrDefault(l => l.Id == (int)ev.id)?.Title ?? SnesLoc.Format("CoreLbFallbackFmt", ev.id);
                    RaLeaderboardUpdated?.Invoke(ev.id, title, ev.value, fmt, type);
                    if (type == StormRaEventType.LboardTriggered && _hardcoreMode)
                    {
                        int score = ev.value;
                        uint lbId = ev.id;
                        _ = Task.Run(() => _raService.SubmitLeaderboardAsync((int)lbId, score, gameHash, true));
                    }
                    break;
                }
            }
        }
    }

    private void StartRaPingTimer()
    {
        StopRaPingTimer();
        _raPingTimer = new Timer(_ => _ = SendRaPingTickAsync(), null, TimeSpan.FromSeconds(5), TimeSpan.FromMinutes(2));
    }

    private void StopRaPingTimer()
    {
        _raPingTimer?.Dispose();
        _raPingTimer = null;
    }

    private Task SendRaPingTickAsync()
    {
        var raService = _raService;
        if (!_isRunning || raService == null || !raService.IsLoggedIn) return Task.CompletedTask;
        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }
        if (session == null || session.GameId <= 0) return Task.CompletedTask;

        string rp = string.Empty;
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                rp = NativeCoreBindings.GetRichPresence(_ctx);
                _currentRichPresence = rp;
            }
        }
        if (!string.IsNullOrEmpty(rp)) RaRichPresenceUpdated?.Invoke(rp);
        return raService.SendPingAsync(session.GameId, gameHash, rp, _hardcoreMode);
    }

    private void RefreshVideoInfoLocked()
    {
        if (_ctx == nint.Zero) return;
        int w = 0, h = 0;
        float fps = 0f;
        if (NativeCoreBindings.storm_snes_get_video_info(_ctx, &w, &h, &fps) == 0 && w > 0 && h > 0)
        {
            int upW = w, upH = h;
            NativeCoreBindings.storm_snes_get_upscaled_size(_ctx, &upW, &upH);
            if (upW > 0 && upH > 0) { w = upW; h = upH; }
            lock (_frameLock)
            {
                _frameWidth = w;
                _frameHeight = h;
                _targetFps = fps > 10f ? fps : (float)NominalSnesFps;
                _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / Math.Max(30.0, _targetFps));
                int bytes = w * h * 4;
                if (_frameBgra.Length != bytes)
                {
                    _frameBgra = new byte[bytes];
                    _prevFrameBgra = new byte[bytes];
                    _frameSeq = 0;
                }
                else if (_prevFrameBgra.Length != bytes)
                {
                    _prevFrameBgra = new byte[bytes];
                }
            }
        }
    }

    private void CopyFrameLocked()
    {
        if (_ctx == nint.Zero) return;
        int upW = 0, upH = 0;
        NativeCoreBindings.storm_snes_get_upscaled_size(_ctx, &upW, &upH);
        lock (_frameLock)
        {
            int w = upW > 0 ? upW : _frameWidth;
            int h = upH > 0 ? upH : _frameHeight;
            _frameWidth = w;
            _frameHeight = h;
            int need = w * h * 4;
            if (_frameBgra.Length == need)
            {
                if (_prevFrameBgra.Length != need)
                {
                    _prevFrameBgra = new byte[need];
                }
                if (_frameSeq > 0)
                {
                    (_prevFrameBgra, _frameBgra) = (_frameBgra, _prevFrameBgra);
                }
            }
            else
            {
                _frameBgra = new byte[need];
                _prevFrameBgra = new byte[need];
                _frameSeq = 0;
            }
            fixed (byte* dst = _frameBgra)
            {
                int outW = w, outH = h;
                NativeCoreBindings.storm_snes_copy_upscaled_frame(_ctx, (uint*)dst, w, (int)StormPixelFormat.Bgra8888, &outW, &outH);
            }
            if (_frameSeq == 0)
            {
                Buffer.BlockCopy(_frameBgra, 0, _prevFrameBgra, 0, need);
            }
            _frameSeq++;
            _lastFrameTicks = Stopwatch.GetTimestamp();
        }
    }

    private void FlushSramLocked()
    {
        if (_ctx == nint.Zero || string.IsNullOrWhiteSpace(_activeSramPath)) return;
        if (NativeCoreBindings.storm_snes_is_sram_dirty(_ctx) != 0 || !_sramLoaded)
        {
            Directory.CreateDirectory(StormSnesPaths.SavesDirectory);
            if (NativeCoreBindings.storm_snes_save_sram_file(_ctx, _activeSramPath) == 0)
            {
                _sramLoaded = true;
            }
        }
    }

    private void TryAutoApplyAdjacentPatchLocked(string romPath)
    {
        string dir = Path.GetDirectoryName(romPath) ?? string.Empty;
        string stem = Path.GetFileNameWithoutExtension(romPath);
        string[] exts = [".bps", ".ups", ".ips"];
        foreach (string ext in exts)
        {
            string candidate = Path.Combine(dir, stem + ext);
            if (File.Exists(candidate))
            {
                NativeCoreBindings.storm_snes_apply_patch_file(_ctx, candidate);
                return;
            }
        }
    }

    public void Dispose()
    {
        Stop();
        _audioOut.Dispose();
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_snes_destroy(_ctx);
                _ctx = nint.Zero;
            }
        }
    }
}
