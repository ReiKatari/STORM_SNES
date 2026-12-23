// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia.Media;
using StormSnes.Core.Configuration;
using StormSnes.Core.Engine;
using StormSnes.Core.Library;
using StormSnes.Core.Localization;
using StormSnes.Core.Native;
using StormSnes.Core.Subsystems;

namespace StormSnes.UI.Common;

public enum NavSectionKind
{
    Library = 0,
    Favorites = 1,
    Recent = 2,
    SkinsAndOverlays = 3,
    Achievements = 4,
    Settings = 5,
    Catalog = 6,
    Netplay = 7,
    Stats = 8,
}

public enum SnesViewMode
{
    BentoCards = 0,
    CollectorTable = 1,
}

public sealed class StormSnesUiState
{
    private static readonly Lazy<StormSnesUiState> s_instance = new(() => new StormSnesUiState());
    public static StormSnesUiState Instance => s_instance.Value;

    public SnesAppSettings Settings { get; }
    public SnesRomLibrary Library { get; }
    public SnesEmulatorSession Emulator { get; }
    public SnesCheatService Cheats { get; }
    public RetroAchievementsService RetroAchievements { get; }
    public SgwCatalogService CatalogService { get; }

    public IReadOnlyList<SgwCatalogGame> CatalogGames { get; private set; } = [];
    public IReadOnlyDictionary<string, SgwGameUpdateInfo> AvailableRomUpdates { get; private set; } =
        new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);

    public NavSectionKind ActiveNavSection { get; private set; } = NavSectionKind.Library;
    public SnesPlatformFilter ActiveFilter { get; private set; } = SnesPlatformFilter.All;
    public string? ActiveModFilter { get; private set; }
    public SnesSortMode ActiveSort { get; private set; } = SnesSortMode.Title;
    public SnesViewMode ActiveViewMode { get; private set; } = SnesViewMode.BentoCards;
    public string SearchQuery { get; private set; } = string.Empty;

    private readonly object _metricsLock = new();
    private SnesFrameMetrics _lastMetrics;

    public SnesRomRecord? SelectedRom { get; private set; }
    public SnesRomRecord? ActiveEmulationRom { get; private set; }
    public bool IsEmulationActive { get; private set; }
    public bool IsPaused { get; private set; }
    public bool IsHiddenToTray { get; private set; }
    public bool IsFullscreen { get; private set; }
    public SnesFrameMetrics LastMetrics
    {
        get { lock (_metricsLock) return _lastMetrics; }
        set { lock (_metricsLock) _lastMetrics = value; }
    }

    public event Action? StateChanged;
    public event Action<SnesRomRecord?>? RomSelected;
    public event Action<SnesRomRecord>? EmulationStarted;
    public event Action? EmulationStopped;
    public event Action<NavSectionKind>? NavSectionChanged;
    public event Action? FilterChanged;
    public event Action? SkinOrOverlayChanged;
    public event Action? UiScaleChanged;
    public event Action? FullscreenToggled;
    public event Action<bool>? FullscreenChanged;
    public event Action<bool>? UpdateCheckRequested;
    public event Action<SnesRomRecord, int>? RomModalRequested;
    public event Action<SnesRomRecord>? CoverViewerRequested;
    public event Action<bool>? HiddenToTrayChanged;
    public event Action? SettingsSaved;
    public event Action<string>? StatusNotification;
    public event Action? RomUpdatesChanged;
    public event Action<int>? SettingsTabRequested;
    public event Action<int?>? OpenSettingsWindowRequested;
    public void RequestOpenSettingsWindow(int? tabIndex = null) => OpenSettingsWindowRequested?.Invoke(tabIndex);
    public event Action? CatalogUpdatesRequested;
    public event Action<SnesRomRecord>? DeleteRomRequested;
    public event Action<SnesRomRecord>? CloudLaunchRequested;

    public void RequestDeleteRom(SnesRomRecord rom) => DeleteRomRequested?.Invoke(rom);
    public void RequestCloudLaunch(SnesRomRecord rom) => CloudLaunchRequested?.Invoke(rom);

    public void SetDirectSgwLaunchEnabled(bool enabled)
    {
        Settings.DirectSgwLaunchEnabled = enabled;
        SnesSettingsStore.Save(Settings);
        if (enabled && CatalogGames.Count == 0)
        {
            _ = RefreshCatalogAndUpdatesAsync(forceRefresh: false);
        }
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    private StormSnesUiState()
    {
        Settings = SnesSettingsStore.Load();
        Library = new SnesRomLibrary();
        Emulator = new SnesEmulatorSession();
        Cheats = new SnesCheatService();
        RetroAchievements = new RetroAchievementsService();
        CatalogService = new SgwCatalogService();

        Library.SyncFavoritesAndRecents(Settings);
        SyncServicesFromSettings();

        Library.LibraryChanged += () =>
        {
            Library.SyncFavoritesAndRecents(Settings);
            if (Settings.ShowLibretroCovers)
            {
                _ = Library.PreloadAllMissingCoversAsync();
            }
            void NotifyOnUi()
            {
                if (SelectedRom == null && Library.AllRoms.Count > 0)
                {
                    SelectRom(Library.AllRoms[0]);
                }
                RecomputeLibraryUpdates();
                StateChanged?.Invoke();
            }
            if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
            {
                NotifyOnUi();
            }
            else
            {
                Avalonia.Threading.Dispatcher.UIThread.Post(NotifyOnUi);
            }
        };

        Emulator.FrameCompleted += metrics => LastMetrics = metrics;
        Emulator.StatusMessage += msg => NotifyStatus(msg);
    }

    public void SyncServicesFromSettings()
    {
        RetroAchievements.Username = Settings.RetroAchievementsUsername;
        RetroAchievements.Token = Settings.RetroAchievementsToken;
        RetroAchievements.IsHardcoreMode = Settings.RetroAchievementsHardcoreMode;
        RetroAchievements.IsRichPresenceEnabled = Settings.RetroAchievementsRichPresence;
        RetroAchievements.Points = Settings.RetroAchievementsPoints;
        RetroAchievements.SoftcorePoints = Settings.RetroAchievementsSoftcorePoints;
        RetroAchievements.Rank = Settings.RetroAchievementsRank;
        RetroAchievements.IsEnabled = Settings.RetroAchievementsEnabled;
        RetroAchievements.IsEncoreMode = Settings.RetroAchievementsEncoreMode;
        RetroAchievements.IsUnofficialEnabled = Settings.RetroAchievementsUnofficial;
        RetroAchievements.NotificationsEnabled = Settings.RetroAchievementsNotifications;
        RetroAchievements.LeaderboardsEnabled = Settings.RetroAchievementsLeaderboards;
        RetroAchievements.ShowLeaderboardPopups = Settings.RetroAchievementsShowLeaderboardPopups;
    }

    public void SetHardcoreModeFromUi(bool enabled)
    {
        Settings.RetroAchievementsHardcoreMode = enabled;
        if (enabled)
        {
            Settings.RetroAchievementsRichPresence = true;
            Settings.RetroAchievementsLeaderboards = true;
            Settings.RetroAchievementsUnofficial = false;
        }
        SyncServicesFromSettings();
        SnesSettingsStore.Save(Settings);
        if (IsEmulationActive)
        {
            Emulator.SetHardcoreMode(enabled, GetEffectiveSettings(ActiveEmulationRom), Cheats, RetroAchievements);
        }
        SettingsSaved?.Invoke();
        StateChanged?.Invoke();
    }

    public SnesAppSettings GetEffectiveSettings(SnesRomRecord? rom = null)
        => SnesSettingsStore.CreateEffectiveSettings(Settings, rom ?? (IsEmulationActive ? ActiveEmulationRom : SelectedRom));

    public void SavePerGameOverrides(SnesRomRecord rom)
    {
        if (!rom.IsCloudSgw)
        {
            Library.SaveLibraryCache();
        }
        if (IsEmulationActive && ActiveEmulationRom != null &&
            string.Equals(ActiveEmulationRom.FilePath, rom.FilePath, StringComparison.OrdinalIgnoreCase))
        {
            if (!ReferenceEquals(ActiveEmulationRom, rom))
            {
                ActiveEmulationRom.VideoFilterOverride = rom.VideoFilterOverride;
                ActiveEmulationRom.ScaleModeOverride = rom.ScaleModeOverride;
                ActiveEmulationRom.FastForwardMultiplierOverride = rom.FastForwardMultiplierOverride;
                ActiveEmulationRom.RewindEnabledOverride = rom.RewindEnabledOverride;
                ActiveEmulationRom.RewindSpeedMultiplierOverride = rom.RewindSpeedMultiplierOverride;
            }
            Emulator.ApplySettings(GetEffectiveSettings(ActiveEmulationRom), RetroAchievements.IsHardcoreMode);
        }
        SettingsSaved?.Invoke();
        StateChanged?.Invoke();
    }

    public void SaveSettings(bool notify = false)
    {
        SnesSettingsStore.Save(Settings);
        SyncServicesFromSettings();
        if (IsEmulationActive)
        {
            Emulator.ApplySettings(GetEffectiveSettings(ActiveEmulationRom), RetroAchievements.IsHardcoreMode);
        }
        SettingsSaved?.Invoke();
        SkinOrOverlayChanged?.Invoke();
        if (notify) NotifyStatus(SnesLoc.T("UiConfigSaved"));
    }

    public void NotifyStatus(string message) => StatusNotification?.Invoke(message ?? string.Empty);

    public void SelectRom(SnesRomRecord? rom)
    {
        SelectedRom = rom;
        if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
        {
            RomSelected?.Invoke(rom);
        }
        else
        {
            Avalonia.Threading.Dispatcher.UIThread.Post(() => RomSelected?.Invoke(rom));
        }
        if (rom != null && Settings.ShowLibretroCovers && string.IsNullOrWhiteSpace(rom.CoverLocalPath))
        {
            _ = Library.EnsureCoverArtAsync(rom);
        }
    }

    public void RequestSettingsTab(int tabIndex)
    {
        if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
        {
            SettingsTabRequested?.Invoke(tabIndex);
        }
        else
        {
            Avalonia.Threading.Dispatcher.UIThread.Post(() => SettingsTabRequested?.Invoke(tabIndex));
        }
    }

    public void SetNavSection(NavSectionKind section)
    {
        ActiveNavSection = section;
        if (section == NavSectionKind.Favorites)
        {
            ActiveFilter = SnesPlatformFilter.Favorites;
            FilterChanged?.Invoke();
        }
        else if (section is NavSectionKind.Library or NavSectionKind.Recent && ActiveFilter == SnesPlatformFilter.Favorites)
        {
            ActiveFilter = SnesPlatformFilter.All;
            FilterChanged?.Invoke();
        }
        NavSectionChanged?.Invoke(section);
        StateChanged?.Invoke();
    }

    public void SetFilter(SnesPlatformFilter filter)
    {
        ActiveFilter = filter;
        if (filter == SnesPlatformFilter.All)
        {
            ActiveModFilter = null;
        }
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetModFilter(string? modFilter)
    {
        ActiveModFilter = string.Equals(ActiveModFilter, modFilter, StringComparison.OrdinalIgnoreCase)
            ? null
            : (string.IsNullOrWhiteSpace(modFilter) ? null : modFilter);
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetSort(SnesSortMode sort)
    {
        ActiveSort = sort;
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetViewMode(SnesViewMode mode)
    {
        ActiveViewMode = mode;
        StateChanged?.Invoke();
    }

    public void SetSearchQuery(string query)
    {
        SearchQuery = query ?? string.Empty;
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void ToggleFavorite(SnesRomRecord rom)
    {
        if (rom.IsCloudSgw)
        {
            bool next = !rom.IsFavorite;
            rom.IsFavorite = next;
            Settings.CloudFavoriteKeys.RemoveAll(k => string.Equals(k, rom.FilePath, StringComparison.OrdinalIgnoreCase));
            if (next) Settings.CloudFavoriteKeys.Add(rom.FilePath);
            SnesSettingsStore.Save(Settings);
            StateChanged?.Invoke();
            return;
        }
        Library.ToggleFavorite(rom, Settings);
        SnesSettingsStore.Save(Settings);
        StateChanged?.Invoke();
    }

    public bool DeleteLocalRom(SnesRomRecord rom)
    {
        if (rom.IsCloudSgw || rom.FilePath.StartsWith("sgw://", StringComparison.OrdinalIgnoreCase))
        {
            NotifyStatus(SnesLoc.T("ErrDeleteCloudBlocked"));
            return false;
        }
        if (IsEmulationActive && string.Equals(Emulator.ActiveRomKey, rom.StorageKey, StringComparison.OrdinalIgnoreCase))
        {
            StopEmulation();
        }
        string title = rom.GetDisplayTitle();
        bool wasSelected = SelectedRom != null && string.Equals(SelectedRom.FilePath, rom.FilePath, StringComparison.OrdinalIgnoreCase);
        if (!Library.DeleteLocalRom(rom, Settings, out var err))
        {
            NotifyStatus(string.IsNullOrWhiteSpace(err) ? SnesLoc.T("ErrDeleteCloudBlocked") : err);
            return false;
        }
        if (wasSelected)
        {
            SelectRom(Library.AllRoms.FirstOrDefault());
        }
        RecomputeLibraryUpdates();
        NotifyStatus(SnesLoc.Format("ToastGameDeletedFmt", title));
        StateChanged?.Invoke();
        return true;
    }

    public bool StartEmulation(SnesRomRecord? rom = null)
    {
        var target = rom ?? SelectedRom;
        if (target == null)
        {
            NotifyStatus(SnesLoc.T("UiSelectOrDropRom"));
            return false;
        }

        if (target.IsCloudSgw || target.FilePath.StartsWith("sgw://", StringComparison.OrdinalIgnoreCase))
        {
            SelectRom(target);
            if (CloudLaunchRequested != null)
            {
                CloudLaunchRequested.Invoke(target);
                return true;
            }
            return false;
        }

        return StartEmulationInternal(target, overrideRomPath: null);
    }

    public bool StartStreamedEmulation(SnesRomRecord cloudRom, string streamedLocalPath)
    {
        SelectRom(cloudRom);
        return StartEmulationInternal(cloudRom, overrideRomPath: streamedLocalPath);
    }

    private bool StartEmulationInternal(SnesRomRecord target, string? overrideRomPath)
    {
        SelectRom(target);
        ActiveEmulationRom = target;
        bool ok = Emulator.LoadAndStartRom(target, GetEffectiveSettings(target), Cheats, RetroAchievements, overrideRomPath);
        if (!ok)
        {
            ActiveEmulationRom = null;
            NotifyStatus(SnesLoc.Format("UiLaunchFailedFmt", target.FileName));
            return false;
        }

        if (!target.IsCloudSgw)
        {
            Library.RecordPlay(target, Settings);
        }
        string hashPath = !string.IsNullOrWhiteSpace(overrideRomPath) ? overrideRomPath : target.FilePath;
        string raHash = !string.IsNullOrWhiteSpace(Emulator.LoadedRaHash)
            ? Emulator.LoadedRaHash
            : target.RaHash;
        if (string.IsNullOrWhiteSpace(raHash) && File.Exists(hashPath))
        {
            raHash = RetroAchievements.ComputeRomHash(hashPath, target.Platform);
        }
        if (!string.IsNullOrWhiteSpace(raHash))
        {
            target.RaHash = raHash;
        }
        if (RetroAchievements.IsEnabled && RetroAchievements.IsLoggedIn && !string.IsNullOrWhiteSpace(raHash))
        {
            _ = Task.Run(async () =>
            {
                var session = await RetroAchievements.FetchGameSessionAsync(raHash).ConfigureAwait(false);
                if (session != null && IsEmulationActive)
                {
                    await Emulator.ActivateRaSessionAsync(session, raHash).ConfigureAwait(false);
                    NotifyStatus(SnesLoc.Format("UiRaSummaryFmt", session.GameTitle, session.UnlockedCount, session.TotalCount, session.EarnedPoints));
                }
            });
        }

        SnesSettingsStore.Save(Settings);
        IsEmulationActive = true;
        IsPaused = false;
        EmulationStarted?.Invoke(target);
        StateChanged?.Invoke();
        return true;
    }

    public void StartRomFromPath(string romPath)
    {
        var rec = Library.ImportSingleFile(romPath);
        if (rec != null)
        {
            StartEmulation(rec);
        }
        else
        {
            NotifyStatus(SnesLoc.Format("UiUnsupportedFileFmt", Path.GetFileName(romPath)));
        }
    }

    public void StopEmulation()
    {
        Emulator.Stop();
        ActiveEmulationRom = null;
        IsEmulationActive = false;
        IsPaused = false;
        EmulationStopped?.Invoke();
        StateChanged?.Invoke();
    }

    public void TogglePause()
    {
        if (!IsEmulationActive) return;
        IsPaused = !IsPaused;
        Emulator.SetPaused(IsPaused);
        StateChanged?.Invoke();
    }

    public void SetPaused(bool paused)
    {
        if (!IsEmulationActive) return;
        IsPaused = paused;
        Emulator.SetPaused(paused);
        StateChanged?.Invoke();
    }

    public void SetHiddenToTray(bool hidden)
    {
        if (IsHiddenToTray == hidden) return;
        IsHiddenToTray = hidden;
        if (IsEmulationActive)
        {
            Emulator.SetPaused(hidden || IsPaused);
        }
        HiddenToTrayChanged?.Invoke(hidden);
        StateChanged?.Invoke();
    }

    public void ApplyLiveCheats()
    {
        if (!IsEmulationActive || Emulator.NativeContext == nint.Zero) return;
        bool allowed = !Emulator.IsHardcoreMode && RetroAchievements.IsFeatureAllowedInCurrentMode("cheats");
        Cheats.ApplyToNative(Emulator.NativeContext, allowed);
    }

    public void NotifySkinOrOverlayChanged()
    {
        SnesSettingsStore.Save(Settings);
        if (IsEmulationActive)
        {
            Emulator.ApplySettings(GetEffectiveSettings(ActiveEmulationRom), RetroAchievements.IsHardcoreMode);
        }
        SkinOrOverlayChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void NotifyUiScaleChanged() => UiScaleChanged?.Invoke();
    public void RequestToggleFullscreen() => FullscreenToggled?.Invoke();

    public void SetFullscreen(bool active)
    {
        IsFullscreen = active;
        FullscreenChanged?.Invoke(active);
    }

    public void RequestUpdateCheck(bool manual = true) => UpdateCheckRequested?.Invoke(manual);
    public void RequestCatalogUpdates()
    {
        SetNavSection(NavSectionKind.Catalog);
        CatalogUpdatesRequested?.Invoke();
    }
    public void RequestRomModal(SnesRomRecord rom, int tabIndex = 0) => RomModalRequested?.Invoke(rom, tabIndex);
    public void RequestCoverViewer(SnesRomRecord rom) => CoverViewerRequested?.Invoke(rom);

    public SgwGameUpdateInfo? GetUpdateForRom(SnesRomRecord? rom)
    {
        if (rom == null || string.IsNullOrWhiteSpace(rom.FilePath)) return null;
        return AvailableRomUpdates.TryGetValue(rom.FilePath, out var info) ? info : null;
    }

    public void RecomputeLibraryUpdates()
    {
        if (CatalogGames.Count == 0)
        {
            AvailableRomUpdates = new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);
            RomUpdatesChanged?.Invoke();
            return;
        }
        AvailableRomUpdates = CatalogService.FindUpdatesForLibrary(Library.AllRoms, CatalogGames);
        RomUpdatesChanged?.Invoke();
    }

    public async Task RefreshCatalogAndUpdatesAsync(bool forceRefresh = false, CancellationToken ct = default)
    {
        var games = await CatalogService.GetCatalogAsync(forceRefresh, ct).ConfigureAwait(false);
        CatalogGames = games;
        var updates = CatalogService.FindUpdatesForLibrary(Library.AllRoms, games);
        AvailableRomUpdates = updates;
        await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
        {
            RomUpdatesChanged?.Invoke();
            StateChanged?.Invoke();
        });
    }

    public async Task<SgwDownloadResult> DownloadCatalogGameAsync(
        SgwCatalogGame game,
        SnesRomRecord? replacingRom = null,
        IProgress<SgwDownloadProgress>? progress = null,
        CancellationToken ct = default)
    {
        if (replacingRom != null && IsEmulationActive &&
            string.Equals(Emulator.ActiveRomKey, replacingRom.FileName, StringComparison.OrdinalIgnoreCase))
        {
            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(StopEmulation);
        }

        bool wasSelected = replacingRom != null && SelectedRom != null &&
                           string.Equals(SelectedRom.FilePath, replacingRom.FilePath, StringComparison.OrdinalIgnoreCase);

        var res = await CatalogService.DownloadOrUpdateRomAsync(game, Settings, Library, replacingRom, progress, ct).ConfigureAwait(false);
        if (res.Success)
        {
            var refreshedUpdates = CatalogGames.Count > 0
                ? CatalogService.FindUpdatesForLibrary(Library.AllRoms, CatalogGames)
                : new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);
            AvailableRomUpdates = refreshedUpdates;

            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
            {
                if (wasSelected && res.NewRecord != null)
                {
                    SelectRom(res.NewRecord);
                }
                RomUpdatesChanged?.Invoke();
                StateChanged?.Invoke();
                NotifyStatus(string.Format(System.Globalization.CultureInfo.InvariantCulture,
                    StormSnes.Core.Localization.SnesLoc.T("CatalogDoneMsgFmt"),
                    res.NewRecord?.GetDisplayTitle() ?? game.Title));
            });
        }
        return res;
    }

    public (int TotalModCount, List<(string Tag, int Count)> Options) GetAvailableModOptions()
        => RomModTagExtractor.CollectAvailableModOptions(Library.AllRoms);

    public IReadOnlyList<SnesRomRecord> GetFilteredRoms()
    {
        var source = SgwDirectPlayService.MergeCatalogWithLocalRoms(Library.AllRoms, CatalogGames, CatalogService, Settings);
        var list = SnesRomLibrary.ApplyQuery(source, SearchQuery, ActiveFilter, ActiveSort);
        if (!string.IsNullOrWhiteSpace(ActiveModFilter))
        {
            list = list.Where(r => RomModTagExtractor.MatchesFilter(r.FileName, r.Title, ActiveModFilter)).ToList();
        }
        if (ActiveNavSection == NavSectionKind.Favorites)
        {
            return list.Where(r => r.IsFavorite).ToList();
        }
        if (ActiveNavSection == NavSectionKind.Recent)
        {
            return list.Where(r => r.PlayCount > 0).OrderByDescending(r => r.LastPlayedUtc).ToList();
        }
        return list;
    }

    public static Color GetPlatformBadgeColor(StormPlatform platform) => platform switch
    {
        StormPlatform.Snes => Color.Parse("#6D28D9"),
        StormPlatform.Sfc => Color.Parse("#DC2626"),
        StormPlatform.Satellaview => Color.Parse("#0EA5E9"),
        StormPlatform.SufamiTurbo => Color.Parse("#14B8A6"),
        StormPlatform.Nss => Color.Parse("#F59E0B"),
        StormPlatform.Msu1 => Color.Parse("#EC4899"),
        _ => Color.Parse("#64748B"),
    };
}
