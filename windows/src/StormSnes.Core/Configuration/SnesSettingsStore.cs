// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using StormSnes.Core.Native;
using StormSnes.Core.Paths;

namespace StormSnes.Core.Configuration;

public enum SnesConsoleSkin
{
    None = 0,
    SnesNaPurple = 1,
    SnesJr = 2,
    SnesSmokedCrystal = 3,
    SnesStealthCarbon = 4,
    SnesGoldTriforce = 5,
    SnesSuperScopeNeon = 6,
    SnesAtomicAmethyst = 7,
    SnesCrimsonMetroid = 8,
    SnesArcticWhite = 9,
    SnesStormAurora = 10,
}

public enum SfcConsoleSkin
{
    None = 0,
    SfcConcaveRainbow = 1,
    SfcJrShvc = 2,
    SfcSmokedCrystal = 3,
    SfcStealthCarbon = 4,
    SfcGoldTriforce = 5,
    SfcSuperScopeNeon = 6,
    SfcSakuraRose = 7,
    SfcEmeraldCrono = 8,
    SfcObsidianBlack = 9,
    SfcStormAurora = 10,
}

public enum BsxConsoleSkin
{
    None = 0,
    BsxBaseUnit = 1,
    BsxBroadcastSilver = 2,
    BsxSmokedCrystal = 3,
    BsxStealthCarbon = 4,
    BsxGoldTriforce = 5,
    BsxSuperScopeNeon = 6,
    BsxCobaltOrbit = 7,
    BsxIndigoNight = 8,
    BsxPearlWhite = 9,
    BsxStormAurora = 10,
}

public enum SufamiConsoleSkin
{
    None = 0,
    SufamiTwinSlot = 1,
    SufamiBandaiCyan = 2,
    SufamiSmokedCrystal = 3,
    SufamiStealthCarbon = 4,
    SufamiGoldTriforce = 5,
    SufamiSuperScopeNeon = 6,
    SufamiUltramanRed = 7,
    SufamiGundamRx = 8,
    SufamiClearGlacier = 9,
    SufamiStormAurora = 10,
}

public enum NssConsoleSkin
{
    None = 0,
    NssArcadeCabinet = 1,
    NssRedTent = 2,
    NssSmokedCrystal = 3,
    NssStealthCarbon = 4,
    NssGoldTriforce = 5,
    NssSuperScopeNeon = 6,
    NssCrtSlate = 7,
    NssCobaltCoin = 8,
    NssAmberMarquee = 9,
    NssStormAurora = 10,
}

public enum Msu1ConsoleSkin
{
    None = 0,
    Msu1SymphonyBlack = 1,
    Msu1CdSilver = 2,
    Msu1SmokedCrystal = 3,
    Msu1StealthCarbon = 4,
    Msu1GoldTriforce = 5,
    Msu1SuperScopeNeon = 6,
    Msu1PurpleHiFi = 7,
    Msu1TitaniumDac = 8,
    Msu1CrimsonVinyl = 9,
    Msu1StormAurora = 10,
}

public enum OverlayBezelStyle
{
    None = 0,
    MinimalFrame = 1,
    ClassicBezel = 2,
    GlassDeck = 3,
    RetroPlastic = 4,
    StormNeonDeck = 5,
    CyberGrid = 6,
    ArcadeCabinet = 7,
}

public enum SystemBezelTheme
{
    None = 0,
    HardwareArt = 1,
    ClassicCartridge = 2,
    SuperBorder = 3,
    CyberArcade = 4,
    MuseumDark = 5,
    RetroMagazine = 6,
    CustomPng = 7,
}

public enum OverlayButtonStyle
{
    SnesNaPurple = 0,
    SfcRainbow = 1,
    BsxBroadcast = 2,
    SufamiCyan = 3,
    NssArcade = 4,
    Msu1Symphony = 5,
    StormNeon = 6,
    MatteDark = 7,
    CrystalGlass = 8,
    Cyberpunk = 9,
    Sakura = 10,
    AmberGold = 11,
    AuroraGlass = 12,
}

public enum SnesScaleMode
{
    AspectFit = 0,
    IntegerPixelPerfect = 1,
    StretchFill = 2,
}

public sealed class ScreenRectSettings
{
    public bool UseCustom { get; set; } = false;
    public int ScreenPreset { get; set; } = 0;
    public bool HideSkinInFullscreen { get; set; } = true;
    public float CenterX { get; set; } = 0.50f;
    public float CenterY { get; set; } = 0.46f;
    public float WidthFraction { get; set; } = 0.84f;
    public float HeightFraction { get; set; } = 0.80f;
    public int RotationDeg { get; set; } = 0;
}

public sealed class SystemOverlayProfile
{
    public OverlayBezelStyle OverlayLayout { get; set; } = OverlayBezelStyle.GlassDeck;
    public OverlayButtonStyle ButtonStyle { get; set; } = OverlayButtonStyle.SnesNaPurple;
    public StormVideoFilter LcdFilter { get; set; } = StormVideoFilter.CrtMask;
    public string RetroArchShaderPath { get; set; } = string.Empty;
    public float Opacity { get; set; } = 0.88f;
    public float Scale { get; set; } = 1.0f;
    public bool ShowControlsDeck { get; set; } = true;
    public bool ShowLR { get; set; } = true;
    public bool ShowTranslateButton { get; set; } = false;
    public bool SeparateABButtons { get; set; } = false;
    public int AbSpacingPercent { get; set; } = 128;
    public bool ShowTurboButtons { get; set; } = false;
    public SystemBezelTheme BezelTheme { get; set; } = SystemBezelTheme.None;
    public string CustomBezelPath { get; set; } = string.Empty;
    public int BezelDimmingPercent { get; set; } = 100;
    public ScreenRectSettings ScreenRect { get; set; } = new();
}

public sealed class SnesAppSettings
{
    public string Theme { get; set; } = "STORM MIDNIGHT";
    public string AccentName { get; set; } = "DefaultThemeAccent";
    public string TypographyName { get; set; } = "Inter";
    public string Language { get; set; } = "ru";
    public double UiScaleFactor { get; set; } = 0.0;
    public double WindowWidth { get; set; } = 1320;
    public double WindowHeight { get; set; } = 840;
    public bool WindowMaximized { get; set; } = false;
    public bool UiTactileAudioEnabled { get; set; } = true;
    public bool MinimizeToTrayOnClose { get; set; } = true;
    public bool AutoCheckUpdates { get; set; } = true;
    public string DefaultUpdateSource { get; set; } = "ask";

    [JsonIgnore]
    public int DefaultUpdateSourceSetting
    {
        get => string.Equals(DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? 2
            : (string.Equals(DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? 0 : 1);
        set => DefaultUpdateSource = value switch
        {
            0 => "ask",
            2 => "github",
            _ => "storm",
        };
    }

    public bool AutoCheckGameUpdates { get; set; } = true;
    public string SkippedUpdateVersion { get; set; } = string.Empty;
    public bool Show3DBootSplash { get; set; } = false;
    public bool AutoFetchCovers { get; set; } = false;

    public bool ShowLibretroCovers { get; set; } = true;
    public bool ShowRaCovers { get; set; } = false;
    public bool ShowPlatformBadge { get; set; } = false;
    public bool ShowRegionBadge { get; set; } = true;
    public bool ShowHardwareBadges { get; set; } = true;
    public bool ShowRaBadge { get; set; } = true;
    public int UiBadgeDefaultsVersion { get; set; } = 0;

    public StormOptimizationProfile OptimizationProfile { get; set; } = StormOptimizationProfile.Balanced;

    // SNES Controller Ports & Netplay preferences
    public string MultiplayerRoomName { get; set; } = "STORM SNES Room";
    public int MultiplayerPort { get; set; } = 54320;
    public string MultiplayerLastHostIp { get; set; } = "192.168.1.2";

    // Emulation Engine (Unified STORM CORE & STORM COMPILER pipeline)
    public bool EnableStormCompiler { get; set; } = true;
    public int StormCompilerMode { get; set; } = 4; // 0=Compatibility..4=Auto
    public StormRegionOverride RegionOverride { get; set; } = StormRegionOverride.Auto;
    public bool OverscanCrop { get; set; } = true;
    public StormHiresBlend HiresBlend { get; set; } = StormHiresBlend.Off;
    public int SuperFxOverclockPct { get; set; } = 100;
    public bool ReduceSlowdown { get; set; } = false;
    public int RunAheadFrames { get; set; } = 0;
    public bool RewindEnabled { get; set; } = true;
    public int RewindBufferMb { get; set; } = 16;
    public int RewindInterval { get; set; } = 1;
    public float RewindSpeedMultiplier { get; set; } = 1.0f;
    public float FastForwardMultiplier { get; set; } = 3.0f;
    public bool SwapGamepadPorts { get; set; } = false;
    public bool ShowTouchControls { get; set; } = true;
    public bool HideTouchOnGamepad { get; set; } = true;
    public string FastForwardMode { get; set; } = "toggle";
    public bool ScreenViewLocked { get; set; } = false;

    // Optional Expansion BIOS / Slot B
    public string BsxBiosPath { get; set; } = string.Empty;
    public string SufamiBiosPath { get; set; } = string.Empty;
    public string SufamiSlotBPath { get; set; } = string.Empty;

    // Video & Color
    public int GraphicsBackend { get; set; } = 1;
    public StormColorCorrectionMode ColorCorrectionMode { get; set; } = StormColorCorrectionMode.Disabled;
    public StormVideoFilter VideoFilter { get; set; } = StormVideoFilter.CrtMask;
    public int FsrSharpness { get; set; } = 65;
    public int FsrQualityMode { get; set; } = 1;
    public bool FrameGeneration { get; set; } = false;
    public int Depth3dMode { get; set; } = 0;
    public int Depth3dStrength { get; set; } = 50;
    public SnesScaleMode ScaleMode { get; set; } = SnesScaleMode.AspectFit;
    public int ResolutionScale { get; set; } = 1;
    public StormUpscaleMode UpscaleMode { get; set; } = StormUpscaleMode.None;
    public int CpuOverclockPct { get; set; } = 100;
    public int FrameSkip { get; set; } = 0;
    public bool ShowFpsOverlay { get; set; } = false;

    // Audio & 8-Channel S-DSP + MSU-1 Mixer
    public StormAudioHighpassMode AudioHighpassMode { get; set; } = StormAudioHighpassMode.Accurate;
    public StormAudioInterpMode AudioInterpMode { get; set; } = StormAudioInterpMode.Gaussian;
    public float MasterVolume { get; set; } = 1.0f;
    public float Msu1Volume { get; set; } = 1.0f;
    public float[] ChannelVolumes { get; set; } = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
    public bool DynamicRateControl { get; set; } = true;
    public float DrcMaxSkew { get; set; } = 0.005f;
    public bool AudioMuted { get; set; } = false;
    public int StereoPanoramaLevel { get; set; } = 0;
    public string TvCalibrationMode { get; set; } = "off";
    public bool TvCalibrationAsBackground { get; set; } = false;
    public double TvCalibrationOpacity { get; set; } = -1.0;
    public bool ShowStatusBarSpeed { get; set; } = true;
    public bool ShowStatusBarFps { get; set; } = true;
    public bool ShowStatusBarFrametime { get; set; } = true;
    public bool ShowStatusBarRam { get; set; } = true;
    public bool MuteAudioOnFastForward { get; set; } = false;

    // Independent Per-System 3D Console Skins (60 skins across 6 platforms, OFF by default)
    public bool ConsoleSkinEnabled { get; set; } = false;
    public SnesConsoleSkin SnesConsoleSkin { get; set; } = SnesConsoleSkin.SnesNaPurple;
    public SfcConsoleSkin SfcConsoleSkin { get; set; } = SfcConsoleSkin.SfcConcaveRainbow;
    public BsxConsoleSkin BsxConsoleSkin { get; set; } = BsxConsoleSkin.BsxBaseUnit;
    public SufamiConsoleSkin SufamiConsoleSkin { get; set; } = SufamiConsoleSkin.SufamiTwinSlot;
    public NssConsoleSkin NssConsoleSkin { get; set; } = NssConsoleSkin.NssArcadeCabinet;
    public Msu1ConsoleSkin Msu1ConsoleSkin { get; set; } = Msu1ConsoleSkin.Msu1SymphonyBlack;
    public bool SkinNightDimming { get; set; } = false;

    // Independent Per-System Overlay Profiles (ShowTranslateButton = false by default!)
    public SystemOverlayProfile SnesOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.ClassicBezel,
        ButtonStyle = OverlayButtonStyle.SnesNaPurple,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    public SystemOverlayProfile SfcOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.GlassDeck,
        ButtonStyle = OverlayButtonStyle.SfcRainbow,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    public SystemOverlayProfile BsxOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.StormNeonDeck,
        ButtonStyle = OverlayButtonStyle.BsxBroadcast,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    public SystemOverlayProfile SufamiOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.RetroPlastic,
        ButtonStyle = OverlayButtonStyle.SufamiCyan,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    public SystemOverlayProfile NssOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.ArcadeCabinet,
        ButtonStyle = OverlayButtonStyle.NssArcade,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    public SystemOverlayProfile Msu1OverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.StormNeonDeck,
        ButtonStyle = OverlayButtonStyle.Msu1Symphony,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
        ShowTranslateButton = false,
    };

    // Peripherals & Turbo
    public bool UseHostRtc { get; set; } = true;
    public bool RumbleToXInput { get; set; } = true;
    public float GyroSensitivity { get; set; } = 1.0f;
    public int TurboRateHz { get; set; } = 15;
    public bool XInputXYAsTurbo { get; set; } = false;
    public string RightStickLeftAction { get; set; } = "Rewind";
    public string RightStickRightAction { get; set; } = "FastForward";
    public string RightStickUpAction { get; set; } = "None";
    public string RightStickDownAction { get; set; } = "None";

    public Dictionary<string, string> XInputHotkeyBindings { get; set; } = SnesSettingsStore.CreateDefaultXInputHotkeyBindings(seedSnesRightStickDefaults: true);

    public Dictionary<string, string> KeyBindings { get; set; } = new()
    {
        ["Up"] = "Up",
        ["Down"] = "Down",
        ["Left"] = "Left",
        ["Right"] = "Right",
        ["A"] = "X",
        ["B"] = "Z",
        ["X"] = "S",
        ["Y"] = "A",
        ["L"] = "Q",
        ["R"] = "W",
        ["TurboA"] = "V",
        ["TurboB"] = "C",
        ["TurboX"] = "D",
        ["TurboY"] = "F",
        ["TurboL"] = "Number1",
        ["TurboR"] = "Number2",
        ["Start"] = "Return",
        ["Select"] = "Back",
        ["Coin"] = "F4",
        ["Start1p"] = "F6",
        ["Inst"] = "F7",
        ["FastForward"] = "Space",
        ["HoldFastForward"] = "Tab",
        ["OpenMenu"] = "F1",
        ["ToggleTouchControls"] = "F2",
        ["LockScreenView"] = "F3",
        ["Rewind"] = "R",
        ["QuickSave"] = "F5",
        ["QuickLoad"] = "F8",
    };

    // RetroAchievements
    public string RetroAchievementsUsername { get; set; } = string.Empty;
    public string RetroAchievementsToken { get; set; } = string.Empty;
    public bool RetroAchievementsHardcoreMode { get; set; } = false;
    public bool RetroAchievementsEnabled { get; set; } = true;
    public bool RetroAchievementsRichPresence { get; set; } = true;
    public bool RetroAchievementsEncoreMode { get; set; } = false;
    public bool RetroAchievementsUnofficial { get; set; } = false;
    public bool RetroAchievementsNotifications { get; set; } = true;
    public bool RetroAchievementsLeaderboards { get; set; } = true;
    public bool RetroAchievementsShowLeaderboardPopups { get; set; } = true;
    public bool RetroAchievementsProgressIndicators { get; set; } = true;
    public bool RetroAchievementsChallengeIndicators { get; set; } = true;
    public int RetroAchievementsPoints { get; set; } = 0;
    public int RetroAchievementsSoftcorePoints { get; set; } = 0;
    public int RetroAchievementsRank { get; set; } = 0;

    // Library
    public List<string> RomDirectories { get; set; } = [];
    public List<string> FavoriteRoms { get; set; } = [];
    public List<string> RecentRoms { get; set; } = [];
    public bool DirectSgwLaunchEnabled { get; set; } = false;
    public List<string> CloudFavoriteKeys { get; set; } = [];

    public SystemOverlayProfile GetOverlayProfileForPlatform(StormPlatform platform) => platform switch
    {
        StormPlatform.Sfc => SfcOverlayProfile,
        StormPlatform.Satellaview => BsxOverlayProfile,
        StormPlatform.SufamiTurbo => SufamiOverlayProfile,
        StormPlatform.Nss => NssOverlayProfile,
        StormPlatform.Msu1 => Msu1OverlayProfile,
        _ => SnesOverlayProfile,
    };
}

public sealed class SnesRomRecord
{
    public string FilePath { get; set; } = string.Empty;
    public string FileName { get; set; } = string.Empty;
    public StormPlatform Platform { get; set; } = StormPlatform.Snes;
    public string Title { get; set; } = string.Empty;
    public string GameCode { get; set; } = string.Empty;
    public string Maker { get; set; } = string.Empty;
    public string Region { get; set; } = "WW";
    public uint Crc32 { get; set; }
    public string Md5 { get; set; } = string.Empty;
    public uint RomSize { get; set; }
    public StormHwFlags HardwareFlags { get; set; } = StormHwFlags.None;
    public string ActiveCoreHint { get; set; } = string.Empty;
    public string RaHash { get; set; } = string.Empty;
    public int RaGameId { get; set; }
    public string? CoverLocalPath { get; set; }
    public bool IsFavorite { get; set; }
    public int PlayCount { get; set; }
    public long PlayTimeSeconds { get; set; }
    public DateTime? LastPlayedUtc { get; set; }

    public StormVideoFilter? VideoFilterOverride { get; set; }
    public SnesScaleMode? ScaleModeOverride { get; set; }
    public float? FastForwardMultiplierOverride { get; set; }
    public bool? RewindEnabledOverride { get; set; }
    public float? RewindSpeedMultiplierOverride { get; set; }

    [JsonIgnore]
    public bool HasPerGameOverrides =>
        VideoFilterOverride.HasValue ||
        ScaleModeOverride.HasValue ||
        FastForwardMultiplierOverride.HasValue ||
        RewindEnabledOverride.HasValue ||
        RewindSpeedMultiplierOverride.HasValue;

    [JsonIgnore]
    public bool IsCloudSgw { get; set; }
    [JsonIgnore]
    public int SgwGameId { get; set; }
    [JsonIgnore]
    public int SgwReleaseId { get; set; }
    [JsonIgnore]
    public string SgwDownloadUrl { get; set; } = string.Empty;
    [JsonIgnore]
    public List<string> SgwFallbackUrls { get; set; } = [];
    [JsonIgnore]
    public string SgwCoverUrl { get; set; } = string.Empty;
    [JsonIgnore]
    public string SgwVersion { get; set; } = string.Empty;
    [JsonIgnore]
    public bool SgwIsStormTeam { get; set; }
    [JsonIgnore]
    public string SgwTranslator { get; set; } = string.Empty;
    [JsonIgnore]
    public string StorageKey => IsCloudSgw && SgwGameId > 0
        ? $"sgw_{(int)Platform}_{SgwGameId}"
        : (!string.IsNullOrWhiteSpace(FileName) ? FileName : GameCode);

    [JsonIgnore]
    public string Crc32Hex => $"{Crc32:X8}";

    [JsonIgnore]
    public string PlatformShortName => Platform.GetDisplayName();

    [JsonIgnore]
    public string RegionBadgeCode => (Region ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "USA" or "US" or "U" => "USA",
        "EUROPE" or "EUR" or "EU" or "E" => "EUR",
        "JAPAN" or "JPN" or "JP" or "J" => "JPN",
        "RUSSIA" or "RUS" or "RU" or "R" => "RUS",
        "KOREA" or "KOR" or "KR" => "KOR",
        "CHINA" or "CHN" or "CN" => "CHN",
        "GERMANY" or "GER" or "DE" => "GER",
        "FRANCE" or "FRA" or "FR" => "FRA",
        "ITALY" or "ITA" or "IT" => "ITA",
        "SPAIN" or "SPA" or "ES" => "SPA",
        "AUSTRALIA" or "AUS" or "AU" => "AUS",
        "TAIWAN" or "TWN" or "TW" => "TWN",
        _ => "WW",
    };

    private static readonly Regex s_yearTagRegex = new(@"\s*[\(\[]\s*(?:19|20)\d{2}\b.*", RegexOptions.Compiled);
    private static readonly Regex s_metaTagRegex = new(@"\s*[\(\[].*", RegexOptions.Compiled);

    public string GetDisplayTitle()
    {
        string? arcadeTitle = ArcadeTitleResolver.ResolveOrNull(FileName);
        if (!string.IsNullOrWhiteSpace(arcadeTitle)) return arcadeTitle;
        string fileTitle = Path.GetFileNameWithoutExtension(FileName);
        if (!string.IsNullOrWhiteSpace(fileTitle)) return fileTitle;
        return !string.IsNullOrWhiteSpace(Title) ? Title : GameCode;
    }

    public string GetCleanTitleBeforeYear()
    {
        string raw = GetDisplayTitle();
        if (string.IsNullOrWhiteSpace(raw)) return raw;

        string cleaned = s_yearTagRegex.IsMatch(raw)
            ? s_yearTagRegex.Replace(raw, string.Empty)
            : s_metaTagRegex.Replace(raw, string.Empty);

        cleaned = cleaned.Trim().TrimEnd('-', '_').Trim();
        return string.IsNullOrWhiteSpace(cleaned) ? raw : cleaned;
    }
}

public sealed class SnesCheatEntry
{
    public string Name { get; set; } = string.Empty;
    public string Code { get; set; } = string.Empty;
    public bool Enabled { get; set; } = true;
}

public sealed class RetroAchievementsQueueItem
{
    public string ItemType { get; set; } = "achievement";
    public int AchievementId { get; set; }
    public int LeaderboardId { get; set; }
    public int Score { get; set; }
    public bool Hardcore { get; set; }
    public string GameHash { get; set; } = string.Empty;
    public string Username { get; set; } = string.Empty;
    public DateTime TimestampUtc { get; set; } = DateTime.UtcNow;
}

[JsonSourceGenerationOptions(WriteIndented = true)]
[JsonSerializable(typeof(SnesAppSettings))]
[JsonSerializable(typeof(SystemOverlayProfile))]
[JsonSerializable(typeof(ScreenRectSettings))]
[JsonSerializable(typeof(SnesConsoleSkin))]
[JsonSerializable(typeof(SfcConsoleSkin))]
[JsonSerializable(typeof(BsxConsoleSkin))]
[JsonSerializable(typeof(SufamiConsoleSkin))]
[JsonSerializable(typeof(NssConsoleSkin))]
[JsonSerializable(typeof(Msu1ConsoleSkin))]
[JsonSerializable(typeof(OverlayButtonStyle))]
[JsonSerializable(typeof(List<SnesRomRecord>))]
[JsonSerializable(typeof(List<SnesCheatEntry>))]
[JsonSerializable(typeof(List<RetroAchievementsQueueItem>))]
internal partial class SnesJsonContext : JsonSerializerContext
{
}

public static class SnesSettingsStore
{
    public static Dictionary<string, string> CreateDefaultXInputHotkeyBindings(bool seedSnesRightStickDefaults)
    {
        var map = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase)
        {
            ["OpenMenu"] = string.Empty,
            ["Pause"] = string.Empty,
            ["FastForward"] = seedSnesRightStickDefaults ? "RS_RIGHT" : string.Empty,
            ["HoldFastForward"] = string.Empty,
            ["Rewind"] = seedSnesRightStickDefaults ? "RS_LEFT" : string.Empty,
            ["QuickSave"] = string.Empty,
            ["QuickLoad"] = string.Empty,
            ["SlotPrev"] = string.Empty,
            ["SlotNext"] = string.Empty,
            ["Screenshot"] = string.Empty,
            ["Reset"] = string.Empty,
            ["ToggleTouchControls"] = string.Empty,
            ["LockScreenView"] = string.Empty,
            ["ShowFps"] = string.Empty,
            ["Mute"] = string.Empty,
            ["VolumeUp"] = string.Empty,
            ["VolumeDown"] = string.Empty,
        };
        return map;
    }

    public static void SyncRightStickDirectionToXInputHotkeys(SnesAppSettings s, string rsToken, string rsAction)
    {
        s.XInputHotkeyBindings ??= CreateDefaultXInputHotkeyBindings(seedSnesRightStickDefaults: false);
        foreach (var kv in s.XInputHotkeyBindings.ToList())
        {
            if (string.Equals(kv.Value, rsToken, StringComparison.OrdinalIgnoreCase))
            {
                s.XInputHotkeyBindings[kv.Key] = string.Empty;
            }
        }
        if (rsAction is "Rewind" or "FastForward" or "QuickSave" or "QuickLoad")
        {
            s.XInputHotkeyBindings[rsAction] = rsToken;
        }
    }

    public static void SyncXInputTokenToRightStick(SnesAppSettings s, string actionKey, string token, string defaultNoneOrCButton)
    {
        string normTok = token.Trim().ToUpperInvariant();
        if (actionKey is "Rewind" or "FastForward" or "QuickSave" or "QuickLoad")
        {
            if (string.Equals(s.RightStickLeftAction, actionKey, StringComparison.OrdinalIgnoreCase) && normTok != "RS_LEFT")
                s.RightStickLeftAction = defaultNoneOrCButton;
            if (string.Equals(s.RightStickRightAction, actionKey, StringComparison.OrdinalIgnoreCase) && normTok != "RS_RIGHT")
                s.RightStickRightAction = defaultNoneOrCButton;
            if (string.Equals(s.RightStickUpAction, actionKey, StringComparison.OrdinalIgnoreCase) && normTok != "RS_UP")
                s.RightStickUpAction = defaultNoneOrCButton;
            if (string.Equals(s.RightStickDownAction, actionKey, StringComparison.OrdinalIgnoreCase) && normTok != "RS_DOWN")
                s.RightStickDownAction = defaultNoneOrCButton;

            switch (normTok)
            {
                case "RS_LEFT": s.RightStickLeftAction = actionKey; break;
                case "RS_RIGHT": s.RightStickRightAction = actionKey; break;
                case "RS_UP": s.RightStickUpAction = actionKey; break;
                case "RS_DOWN": s.RightStickDownAction = actionKey; break;
            }
        }
    }

    public static SnesAppSettings Load()
    {
        StormSnesPaths.EnsureDirectories();
        string path = StormSnesPaths.SettingsFilePath;
        if (File.Exists(path))
        {
            try
            {
                string json = File.ReadAllText(path);
                var loaded = JsonSerializer.Deserialize(json, SnesJsonContext.Default.SnesAppSettings);
                if (loaded != null)
                {
                    Normalize(loaded);
                    MigrateBadgeDefaultsIfNeeded(loaded);
                    return loaded;
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"[SnesSettingsStore] Notice: Failed reading settings.json: {ex.Message}");
            }
        }

        var fresh = new SnesAppSettings();
        Normalize(fresh);
        MigrateBadgeDefaultsIfNeeded(fresh);
        return fresh;
    }

    private static void MigrateBadgeDefaultsIfNeeded(SnesAppSettings settings)
    {
        if (settings.UiBadgeDefaultsVersion < 1)
        {
            settings.ShowPlatformBadge = false;
            settings.ShowRegionBadge = true;
            settings.ShowHardwareBadges = true;
            settings.ShowRaBadge = true;
            settings.UiBadgeDefaultsVersion = 1;
            Save(settings);
        }
    }

    public static string SerializeToJson(SnesAppSettings settings)
        => JsonSerializer.Serialize(settings, SnesJsonContext.Default.SnesAppSettings);

    public static SnesAppSettings? DeserializeFromJson(string json)
        => JsonSerializer.Deserialize(json, SnesJsonContext.Default.SnesAppSettings);

    public static void CopyInto(SnesAppSettings source, SnesAppSettings target)
    {
        foreach (var prop in typeof(SnesAppSettings).GetProperties(System.Reflection.BindingFlags.Public | System.Reflection.BindingFlags.Instance))
        {
            if (prop.CanRead && prop.CanWrite)
            {
                try { prop.SetValue(target, prop.GetValue(source)); } catch { }
            }
        }
    }

    public static SnesAppSettings CreateEffectiveSettings(SnesAppSettings global, SnesRomRecord? rom)
    {
        var effective = new SnesAppSettings();
        CopyInto(global, effective);
        if (rom != null)
        {
            if (rom.VideoFilterOverride.HasValue)
            {
                var filter = rom.VideoFilterOverride.Value;
                if (effective.OptimizationProfile == StormOptimizationProfile.Lite && filter == StormVideoFilter.Fsr3)
                {
                    filter = StormVideoFilter.Bilinear;
                }
                effective.VideoFilter = filter;
            }
            if (rom.ScaleModeOverride.HasValue)
            {
                effective.ScaleMode = rom.ScaleModeOverride.Value;
            }
            if (rom.FastForwardMultiplierOverride.HasValue)
            {
                effective.FastForwardMultiplier = Math.Clamp(rom.FastForwardMultiplierOverride.Value, 1.0f, 8.0f);
            }
            if (rom.RewindEnabledOverride.HasValue)
            {
                effective.RewindEnabled = rom.RewindEnabledOverride.Value;
            }
            if (rom.RewindSpeedMultiplierOverride.HasValue)
            {
                effective.RewindSpeedMultiplier = Math.Clamp(rom.RewindSpeedMultiplierOverride.Value, 0.5f, 4.0f);
            }
        }
        return effective;
    }

    public static void Save(SnesAppSettings settings)
    {
        try
        {
            Normalize(settings);
            StormSnesPaths.EnsureDirectories();
            string json = JsonSerializer.Serialize(settings, SnesJsonContext.Default.SnesAppSettings);
            File.WriteAllText(StormSnesPaths.SettingsFilePath, json);
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"[SnesSettingsStore] Warning: Failed saving settings.json: {ex.Message}");
        }
    }

    private static void Normalize(SnesAppSettings s)
    {
        if (s.ChannelVolumes == null || s.ChannelVolumes.Length != 8)
        {
            s.ChannelVolumes = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
        }
        s.SnesOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.ClassicBezel, ButtonStyle = OverlayButtonStyle.SnesNaPurple, ShowLR = true, ShowTranslateButton = false };
        s.SfcOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.GlassDeck, ButtonStyle = OverlayButtonStyle.SfcRainbow, ShowLR = true, ShowTranslateButton = false };
        s.BsxOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.StormNeonDeck, ButtonStyle = OverlayButtonStyle.BsxBroadcast, ShowLR = true, ShowTranslateButton = false };
        s.SufamiOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.RetroPlastic, ButtonStyle = OverlayButtonStyle.SufamiCyan, ShowLR = true, ShowTranslateButton = false };
        s.NssOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.ArcadeCabinet, ButtonStyle = OverlayButtonStyle.NssArcade, ShowLR = true, ShowTranslateButton = false };
        s.Msu1OverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.StormNeonDeck, ButtonStyle = OverlayButtonStyle.Msu1Symphony, ShowLR = true, ShowTranslateButton = false };

        s.SnesOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.SfcOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.BsxOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.SufamiOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.NssOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.Msu1OverlayProfile.ScreenRect ??= new ScreenRectSettings();

        s.GraphicsBackend = Math.Clamp(s.GraphicsBackend, 0, 1);
        s.SuperFxOverclockPct = Math.Clamp(s.SuperFxOverclockPct, 100, 800);
        s.ResolutionScale = Math.Clamp(s.ResolutionScale, 1, 4);
        s.FsrSharpness = Math.Clamp(s.FsrSharpness, 0, 100);
        s.FsrQualityMode = Math.Clamp(s.FsrQualityMode, 0, 5);
        s.Depth3dMode = Math.Clamp(s.Depth3dMode, 0, 3);
        s.Depth3dStrength = s.Depth3dStrength <= 37 ? 25 : s.Depth3dStrength <= 62 ? 50 : s.Depth3dStrength <= 87 ? 75 : 100;
        s.CpuOverclockPct = Math.Clamp(s.CpuOverclockPct, 50, 400);
        s.FrameSkip = Math.Clamp(s.FrameSkip, 0, 4);
        s.RewindSpeedMultiplier = Math.Clamp(s.RewindSpeedMultiplier <= 0f ? 1.0f : s.RewindSpeedMultiplier, 0.5f, 4.0f);
        s.FastForwardMultiplier = Math.Clamp(s.FastForwardMultiplier, 1.0f, 8.0f);
        s.StormCompilerMode = Math.Clamp(s.StormCompilerMode, 0, 4);
        s.KeyBindings ??= new Dictionary<string, string>();
        s.KeyBindings.TryAdd("X", "S");
        s.KeyBindings.TryAdd("Y", "A");
        s.KeyBindings.TryAdd("Coin", "F4");
        s.KeyBindings.TryAdd("Start1p", "F6");
        s.KeyBindings.TryAdd("Inst", "F7");
        s.KeyBindings.TryAdd("TurboA", "V");
        s.KeyBindings.TryAdd("TurboB", "C");
        s.KeyBindings.TryAdd("TurboX", "D");
        s.KeyBindings.TryAdd("TurboY", "F");
        s.KeyBindings.TryAdd("TurboL", "Number1");
        s.KeyBindings.TryAdd("TurboR", "Number2");
        s.TurboRateHz = Math.Clamp(s.TurboRateHz, 5, 30);
        if (string.IsNullOrWhiteSpace(s.RightStickLeftAction)) s.RightStickLeftAction = "Rewind";
        if (string.IsNullOrWhiteSpace(s.RightStickRightAction)) s.RightStickRightAction = "FastForward";
        if (string.IsNullOrWhiteSpace(s.RightStickUpAction)) s.RightStickUpAction = "None";
        if (string.IsNullOrWhiteSpace(s.RightStickDownAction)) s.RightStickDownAction = "None";
        s.XInputHotkeyBindings ??= CreateDefaultXInputHotkeyBindings(seedSnesRightStickDefaults: true);
        foreach (var kv in CreateDefaultXInputHotkeyBindings(seedSnesRightStickDefaults: false))
        {
            s.XInputHotkeyBindings.TryAdd(kv.Key, kv.Value);
        }
        foreach (var (rsTok, rsAct) in new[] { ("RS_LEFT", s.RightStickLeftAction), ("RS_RIGHT", s.RightStickRightAction), ("RS_UP", s.RightStickUpAction), ("RS_DOWN", s.RightStickDownAction) })
        {
            if (rsAct is "Rewind" or "FastForward" or "QuickSave" or "QuickLoad" &&
                string.IsNullOrWhiteSpace(s.XInputHotkeyBindings.GetValueOrDefault(rsAct)))
            {
                s.XInputHotkeyBindings[rsAct] = rsTok;
            }
        }
        s.RomDirectories ??= [];
        s.FavoriteRoms ??= [];
        s.RecentRoms ??= [];
        s.CloudFavoriteKeys ??= [];
        EnsureDefaultBiosPaths(s);
        s.StereoPanoramaLevel = Math.Clamp(s.StereoPanoramaLevel, 0, 12);
        s.TvCalibrationMode = string.IsNullOrWhiteSpace(s.TvCalibrationMode) ? "off" : s.TvCalibrationMode.Trim().ToLowerInvariant();
        if (double.IsNaN(s.TvCalibrationOpacity) || double.IsInfinity(s.TvCalibrationOpacity))
            s.TvCalibrationOpacity = -1.0;
        else if (s.TvCalibrationOpacity >= 0.0)
            s.TvCalibrationOpacity = Math.Clamp(s.TvCalibrationOpacity, 0.05, 1.0);
        s.DefaultUpdateSource = string.Equals(s.DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? "github"
            : (string.Equals(s.DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? "ask" : "storm");
    }

    private static void EnsureDefaultBiosPaths(SnesAppSettings s)
    {
        static string SeedBios(string current, params string[] names)
        {
            if (!string.IsNullOrWhiteSpace(current) && File.Exists(current) && new FileInfo(current).Length > 0)
            {
                return current;
            }
            return StormSnesPaths.ResolveBiosFile(names) ?? current;
        }

        s.BsxBiosPath = SeedBios(s.BsxBiosPath, "BS-X.bin", "bsx_bios.bin");
        s.SufamiBiosPath = SeedBios(s.SufamiBiosPath, "STBIOS.bin", "sufami_bios.bin");
    }
}
