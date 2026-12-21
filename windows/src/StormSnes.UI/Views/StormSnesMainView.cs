// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Platform;
using Storm.AuroraFluid.Kit.Services;
using StormSnes.Core.Configuration;
using StormSnes.Core.Library;
using StormSnes.Core.Localization;
using StormSnes.Core.Native;
using StormSnes.Core.Subsystems;
using StormSnes.UI.Common;
using StormSnes.UI.Views.Bento;
using StormSnes.UI.Views.Emulation;
using StormSnes.UI.Views.Inspector;
using StormSnes.UI.Views.Modals;
using StormSnes.UI.Views.Navigation;
using StormSnes.UI.Views.Sections;
using StormSnes.UI.Views.Settings;
using StormSnes.UI.Views.Skins;
using StormSnes.UI.Views.StatusBar;
using StormSnes.UI.Views.TitleBar;
using StormSnes.UI.Windows;

namespace StormSnes.UI.Views;

public class StormSnesMainView : Grid
{
    private readonly Window? _hostWindow;
    private readonly CustomTitleBar? _titleBar;
    private readonly Grid _bodyHeaderGrid;
    private readonly Grid _centerGrid;
    private readonly StormTvCalibrationControl _tvCalibBg;
    private readonly NavRailView _navRail;
    private readonly NavDockView _navDock;
    private readonly BentoWorkspaceView _bentoWorkspace;
    private readonly CatalogView _catalogView;
    private readonly SnesSkinAndOverlayViews _skinsView;
    private readonly AchievementsView _achievementsView;
    private readonly NetplayView _netplayView;
    private readonly PlayerStatsView _statsView;
    private readonly SettingsView _settingsView;
    private readonly RomInspectorPane _inspectorPane;
    private readonly SingleScreenSessionView _emulationView;
    private readonly StormStatusBar _statusBar;
    private readonly DropImportOverlay _dropOverlay;
    private readonly AuroraModalHost _modalHost;

    private SettingsWindow? _settingsWindow;
    private AuroraSearchBox? _searchBox;
    private Button? _fileMenuBtn;
    private Button? _emuMenuBtn;
    private Button? _toolsMenuBtn;
    private Button? _skinsMenuBtn;
    private Button? _configMenuBtn;
    private Button? _helpMenuBtn;
    private TextBlock? _stormTitleText;
    private TextBlock? _gbcaTitleText;
    private TextBlock? _subTitleText;

    public StormSnesMainView(Window? hostWindow = null, bool includeTitleBar = true)
    {
        _hostWindow = hostWindow;
        ClipToBounds = true;
        Focusable = true;

        int rowOffset = includeTitleBar ? 1 : 0;
        int totalRows = includeTitleBar ? 4 : 3;
        RowDefinitions = includeTitleBar
            ? new RowDefinitions("Auto,Auto,*,Auto")
            : new RowDefinitions("Auto,*,Auto");

        _tvCalibBg = new StormTvCalibrationControl
        {
            BackgroundMode = true,
            IsHitTestVisible = false,
            ZIndex = -10
        };
        Children.Add(_tvCalibBg);
        Grid.SetRowSpan(_tvCalibBg, totalRows);

        if (includeTitleBar)
        {
            _titleBar = new CustomTitleBar(_hostWindow);
            Children.Add(_titleBar);
            Grid.SetRow(_titleBar, 0);
        }

        _bodyHeaderGrid = BuildTopCommandAndHeader();
        Children.Add(_bodyHeaderGrid);
        Grid.SetRow(_bodyHeaderGrid, rowOffset);

        var workspaceGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*,Auto") };

        _navRail = new NavRailView();
        workspaceGrid.Children.Add(_navRail);

        _centerGrid = new Grid();
        _bentoWorkspace = new BentoWorkspaceView();
        _catalogView = new CatalogView { IsVisible = false };
        _skinsView = new SnesSkinAndOverlayViews { IsVisible = false };
        _achievementsView = new AchievementsView { IsVisible = false };
        _netplayView = new NetplayView { IsVisible = false };
        _statsView = new PlayerStatsView { IsVisible = false };
        _settingsView = new SettingsView { IsVisible = false };
        _emulationView = new SingleScreenSessionView { IsVisible = false };

        _centerGrid.Children.Add(_bentoWorkspace);
        _centerGrid.Children.Add(_catalogView);
        _centerGrid.Children.Add(_skinsView);
        _centerGrid.Children.Add(_achievementsView);
        _centerGrid.Children.Add(_netplayView);
        _centerGrid.Children.Add(_statsView);
        _centerGrid.Children.Add(_settingsView);
        _centerGrid.Children.Add(_emulationView);
        workspaceGrid.Children.Add(_centerGrid);
        Grid.SetColumn(_centerGrid, 1);

        _inspectorPane = new RomInspectorPane((rom, tab) => ShowRomModal(rom, tab));
        workspaceGrid.Children.Add(_inspectorPane);
        Grid.SetColumn(_inspectorPane, 2);

        Children.Add(workspaceGrid);
        Grid.SetRow(workspaceGrid, rowOffset + 1);

        _navDock = new NavDockView { IsVisible = false };
        Children.Add(_navDock);
        Grid.SetRow(_navDock, rowOffset + 1);

        _statusBar = new StormStatusBar();
        Children.Add(_statusBar);
        Grid.SetRow(_statusBar, rowOffset + 2);

        _dropOverlay = new DropImportOverlay { IsVisible = false };
        Children.Add(_dropOverlay);
        Grid.SetRowSpan(_dropOverlay, totalRows);

        _modalHost = new AuroraModalHost();
        _modalHost.Closed += (_, _) =>
        {
            if (_emulationView.IsVisible && StormSnesUiState.Instance.IsEmulationActive)
            {
                _emulationView.Focus();
            }
        };
        Children.Add(_modalHost);
        Grid.SetRowSpan(_modalHost, totalRows);

        DragDrop.SetAllowDrop(this, true);
        AddHandler(DragDrop.DragEnterEvent, (_, _) => _dropOverlay.IsVisible = true);
        AddHandler(DragDrop.DragLeaveEvent, (_, _) => _dropOverlay.IsVisible = false);
        AddHandler(DragDrop.DropEvent, OnDrop);

        KeyDown += OnRootKeyDown;
        StormSnesUiState.Instance.NavSectionChanged += OnNavSectionChanged;
        StormSnesUiState.Instance.SkinOrOverlayChanged += RefreshTvCalibrationBackground;
        StormSnesUiState.Instance.SettingsSaved += RefreshTvCalibrationBackground;
        RefreshTvCalibrationBackground();
        StormSnesUiState.Instance.OpenSettingsWindowRequested += OpenSettingsWindow;
        StormSnesUiState.Instance.SettingsTabRequested += tabIdx => OpenSettingsWindow(tabIdx);
        StormSnesUiState.Instance.CatalogUpdatesRequested += () => _catalogView.OpenUpdatesTab();
        StormSnesUiState.Instance.EmulationStarted += _ => SwitchToEmulation(true);
        StormSnesUiState.Instance.EmulationStopped += () => SwitchToEmulation(false);
        StormSnesUiState.Instance.FullscreenChanged += OnFullscreenChanged;
        StormSnesUiState.Instance.UpdateCheckRequested += manual => _ = CheckAndShowUpdateModalAsync(manual);
        StormSnesUiState.Instance.RomModalRequested += ShowRomModal;
        StormSnesUiState.Instance.CoverViewerRequested += ShowCoverViewer;
        StormSnesUiState.Instance.DeleteRomRequested += ShowDeleteConfirmModal;
        StormSnesUiState.Instance.CloudLaunchRequested += ShowCloudLaunchModal;
        SnesLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(ApplyHeaderTextsAndTheme);
        StormThemeBrushes.BindTheme(this, ApplyHeaderTextsAndTheme);

        _ = ScanLibraryAndCheckGameUpdatesAsync();

        if (StormSnesUiState.Instance.Settings.AutoCheckUpdates)
        {
            DispatcherTimer.RunOnce(() => _ = CheckAndShowUpdateModalAsync(manual: false), TimeSpan.FromMilliseconds(1400));
        }
    }

    private async Task ScanLibraryAndCheckGameUpdatesAsync()
    {
        try
        {
            await StormSnesUiState.Instance.Library.ScanDirectoriesAsync(StormSnesUiState.Instance.Settings.RomDirectories);
            if (StormSnesUiState.Instance.Settings.AutoCheckGameUpdates || StormSnesUiState.Instance.Settings.DirectSgwLaunchEnabled)
            {
                await StormSnesUiState.Instance.RefreshCatalogAndUpdatesAsync(forceRefresh: false);
            }
        }
        catch
        {
        }
    }

    private Grid BuildTopCommandAndHeader()
    {
        var root = new Grid
        {
            RowDefinitions = new RowDefinitions("Auto,Auto"),
            Margin = new Thickness(0, 0, 0, 4)
        };

        var menuStrip = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, Margin = new Thickness(14, 2, 14, 2) };
        _fileMenuBtn = CreateMenuButton(SnesLoc.T("MenuFile"), ShowFileMenu);
        _emuMenuBtn = CreateMenuButton(SnesLoc.T("MenuEmulation"), ShowEmulationMenu);
        _toolsMenuBtn = CreateMenuButton(SnesLoc.T("MenuTools"), ShowToolsMenu);
        _skinsMenuBtn = CreateMenuButton(SnesLoc.T("MenuSkins"), _ => StormSnesUiState.Instance.SetNavSection(NavSectionKind.SkinsAndOverlays));
        _configMenuBtn = CreateMenuButton(SnesLoc.T("MenuSettings"), _ => OpenSettingsWindow(null));
        _helpMenuBtn = CreateMenuButton(SnesLoc.T("MenuHelp"), ShowHelpMenu);

        menuStrip.Children.Add(_fileMenuBtn);
        menuStrip.Children.Add(_emuMenuBtn);
        menuStrip.Children.Add(_toolsMenuBtn);
        menuStrip.Children.Add(_skinsMenuBtn);
        menuStrip.Children.Add(_configMenuBtn);
        menuStrip.Children.Add(_helpMenuBtn);
        root.Children.Add(menuStrip);

        var headerBar = new Grid
        {
            Margin = new Thickness(16, 6, 16, 6),
            ColumnDefinitions = new ColumnDefinitions("Auto,*,Auto")
        };
        var brandStack = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        _stormTitleText = new TextBlock { Text = "STORM", FontSize = 18, FontWeight = FontWeight.Black, Foreground = StormThemeBrushes.Accent, VerticalAlignment = VerticalAlignment.Center };
        _gbcaTitleText = new TextBlock { Text = "SNES", FontSize = 18, FontWeight = FontWeight.Black, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        _subTitleText = new TextBlock { Text = "- " + SnesLoc.T("AppSubtitle"), FontSize = 12, Foreground = StormThemeBrushes.SecondaryText, VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(4, 0, 0, 0) };
        brandStack.Children.Add(_stormTitleText);
        brandStack.Children.Add(_gbcaTitleText);
        brandStack.Children.Add(_subTitleText);
        headerBar.Children.Add(brandStack);

        _searchBox = new AuroraSearchBox
        {
            PlaceholderText = SnesLoc.T("SearchLibraryPlaceholder"),
            HotkeyHint = "Ctrl+K",
            MinWidth = 200,
            MaxWidth = 320,
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Center
        };
        _searchBox.TextChanged += (_, _) => StormSnesUiState.Instance.SetSearchQuery(_searchBox.Text ?? string.Empty);
        headerBar.Children.Add(_searchBox);
        Grid.SetColumn(_searchBox, 2);

        headerBar.PropertyChanged += (_, ch) =>
        {
            if (ch.Property == BoundsProperty && headerBar.Bounds.Width > 0)
            {
                double hw = headerBar.Bounds.Width;
                _subTitleText.IsVisible = hw >= 880;
                if (_searchBox != null)
                {
                    _searchBox.Width = hw >= 980 ? 320 : Math.Max(200, hw * 0.34);
                }
            }
        };

        root.Children.Add(headerBar);
        Grid.SetRow(headerBar, 1);
        return root;
    }

    private void RefreshTvCalibrationBackground()
    {
        var s = StormSnesUiState.Instance.Settings;
        string mode = string.IsNullOrWhiteSpace(s.TvCalibrationMode) ? "off" : s.TvCalibrationMode.Trim().ToLowerInvariant();
        bool active = s.TvCalibrationAsBackground && mode != "off";
        _tvCalibBg.IsDarkTheme = StormThemeBrushes.IsDark;
        _tvCalibBg.Mode = active ? mode : "off";
        _tvCalibBg.CardOpacity = s.TvCalibrationOpacity >= 0.0
            ? s.TvCalibrationOpacity
            : (StormThemeBrushes.IsDark ? 0.52 : 0.38);
        _tvCalibBg.IsVisible = active;
        _bodyHeaderGrid.Background = active ? Brushes.Transparent : StormThemeBrushes.ChromeSurface;
    }

    private void ApplyHeaderTextsAndTheme()
    {
        RefreshTvCalibrationBackground();
        if (_stormTitleText != null) _stormTitleText.Foreground = StormThemeBrushes.Accent;
        if (_gbcaTitleText != null) _gbcaTitleText.Foreground = StormThemeBrushes.PrimaryText;
        if (_subTitleText != null)
        {
            _subTitleText.Foreground = StormThemeBrushes.SecondaryText;
            _subTitleText.Text = "- " + SnesLoc.T("AppSubtitle");
        }
        if (_searchBox != null)
        {
            _searchBox.PlaceholderText = SnesLoc.T("SearchLibraryPlaceholder");
        }
        SetMenuText(_fileMenuBtn, SnesLoc.T("MenuFile"));
        SetMenuText(_emuMenuBtn, SnesLoc.T("MenuEmulation"));
        SetMenuText(_toolsMenuBtn, SnesLoc.T("MenuTools"));
        SetMenuText(_skinsMenuBtn, SnesLoc.T("MenuSkins"));
        SetMenuText(_configMenuBtn, SnesLoc.T("MenuSettings"));
        SetMenuText(_helpMenuBtn, SnesLoc.T("MenuHelp"));
    }

    private static void SetMenuText(Button? btn, string text)
    {
        if (btn == null) return;
        btn.Resources["ButtonBackgroundPointerOver"] = StormThemeBrushes.HoverSurface;
        btn.Resources["ButtonBackgroundPressed"] = StormThemeBrushes.RowSurface;
        if (btn.Content is TextBlock tb)
        {
            tb.Text = text;
            tb.Foreground = StormThemeBrushes.BodyText;
        }
    }

    private static Button CreateMenuButton(string text, Action<Button> onClick)
    {
        var btn = new Button
        {
            Padding = new Thickness(8, 4),
            Background = Brushes.Transparent,
            BorderThickness = new Thickness(0),
            CornerRadius = new CornerRadius(6),
            Cursor = new Cursor(StandardCursorType.Hand),
            Content = new TextBlock { Text = text, FontSize = 11.5, FontWeight = FontWeight.Medium, Foreground = StormThemeBrushes.BodyText }
        };
        btn.Resources["ButtonBackground"] = Brushes.Transparent;
        btn.Resources["ButtonBackgroundPointerOver"] = StormThemeBrushes.HoverSurface;
        btn.Resources["ButtonBackgroundPressed"] = StormThemeBrushes.RowSurface;
        btn.PointerEntered += (_, _) => btn.Background = StormThemeBrushes.HoverSurface;
        btn.PointerExited += (_, _) => btn.Background = Brushes.Transparent;
        btn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick(btn);
        };
        return btn;
    }

    private static MenuItem CreateMenuItem(string header, Action action, bool enabled = true)
    {
        var item = new MenuItem { Header = header, IsEnabled = enabled };
        item.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            action();
        };
        return item;
    }

    private void ShowFileMenu(Button anchor)
    {
        var flyout = new MenuFlyout();
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuOpenRom"), () => _ = PickAndOpenRomAsync()));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuScanFolder"), () => _ = PickAndScanFolderAsync()));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuRescanLibrary"), () => _ = StormSnesUiState.Instance.Library.ScanDirectoriesAsync(StormSnesUiState.Instance.Settings.RomDirectories)));
        flyout.Items.Add(new Separator());
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuExit"), () => AuroraTrayManager.Instance.RequestExit()));
        flyout.ShowAt(anchor, true);
    }

    private void ShowEmulationMenu(Button anchor)
    {
        bool active = StormSnesUiState.Instance.IsEmulationActive;
        bool paused = StormSnesUiState.Instance.IsPaused;
        var flyout = new MenuFlyout();
        flyout.Items.Add(CreateMenuItem(active ? (paused ? SnesLoc.T("MenuResume") : SnesLoc.T("MenuPause")) : SnesLoc.T("LaunchGame"), () =>
        {
            if (active) StormSnesUiState.Instance.TogglePause();
            else StormSnesUiState.Instance.StartEmulation();
        }));
        flyout.Items.Add(new Separator());
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuReset"), () => StormSnesUiState.Instance.Emulator.Reset(), active));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuQuickSave"), () => StormSnesUiState.Instance.Emulator.SaveState(0), active));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuQuickLoad"), () =>
        {
            if (StormSnesUiState.Instance.RetroAchievements.IsFeatureAllowedInCurrentMode("loadstate"))
            {
                StormSnesUiState.Instance.Emulator.LoadState(0);
            }
        }, active));
        flyout.ShowAt(anchor, true);
    }

    private void ShowToolsMenu(Button anchor)
    {
        var flyout = new MenuFlyout();
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("NavAchievements"), () => StormSnesUiState.Instance.SetNavSection(NavSectionKind.Achievements)));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("NavNetplay"), () => StormSnesUiState.Instance.SetNavSection(NavSectionKind.Netplay)));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("NavCatalog"), () => StormSnesUiState.Instance.SetNavSection(NavSectionKind.Catalog)));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuSkins"), () => StormSnesUiState.Instance.SetNavSection(NavSectionKind.SkinsAndOverlays)));
        flyout.Items.Add(new Separator());
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuCommandPalette"), ShowCommandPalette));
        flyout.ShowAt(anchor, true);
    }

    private void ShowHelpMenu(Button anchor)
    {
        var flyout = new MenuFlyout();
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuCheckUpdates"), () => StormSnesUiState.Instance.RequestUpdateCheck(true)));
        flyout.Items.Add(CreateMenuItem(SnesLoc.T("MenuAbout"), ShowAboutModal));
        flyout.ShowAt(anchor, true);
    }

    private void ShowAboutModal()
    {
        var card = new AuroraGlassCard { Width = 520, Padding = new Thickness(22), SpotlightEnabled = true };
        var sp = new StackPanel { Spacing = 10 };
        sp.Children.Add(new TextBlock { Text = $"STORM SNES {SnesLoc.AppVersion}", FontSize = 18, FontWeight = FontWeight.Black, Foreground = StormThemeBrushes.Accent });
        sp.Children.Add(new TextBlock { Text = SnesLoc.T("AppSubtitle"), FontSize = 12.5, Foreground = StormThemeBrushes.PrimaryText, TextWrapping = TextWrapping.Wrap });
        sp.Children.Add(new TextBlock { Text = SnesLoc.Format("MainCoresVersionFmt", NativeCoreBindings.GetVersionString()), FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap });
        sp.Children.Add(new TextBlock { Text = $"{SnesLoc.T("StatusGpuDeviceLabel")}: {SkiaLcdViewportControl.ActiveRendererInfo}", FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap });
        sp.Children.Add(new TextBlock { Text = SnesLoc.T("AboutOpenSourceDesc"), FontSize = 11.5, Foreground = StormThemeBrushes.BodyText, TextWrapping = TextWrapping.Wrap });

        sp.Children.Add(new TextBlock
        {
            Text = SnesLoc.T("AboutCreditsTitle"),
            FontSize = 13,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            Margin = new Thickness(0, 4, 0, 0)
        });
        var creditsScroll = new ScrollViewer
        {
            MaxHeight = 160,
            Content = new TextBlock
            {
                Text = SnesLoc.T("AboutCreditsBody"),
                FontSize = 11,
                LineHeight = 16,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            }
        };
        sp.Children.Add(creditsScroll);

        var linkRow = new WrapPanel { Orientation = Orientation.Horizontal };
        void AddLink(string title, string url)
        {
            var lb = new AuroraVolumetricButton { Height = 28, Padding = new Thickness(10, 0), Margin = new Thickness(0, 0, 8, 4) };
            lb.Content = new TextBlock { Text = title, FontSize = 11, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.Accent, VerticalAlignment = VerticalAlignment.Center };
            lb.Click += (_, _) => { try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(url) { UseShellExecute = true }); } catch { } };
            linkRow.Children.Add(lb);
        }
        AddLink(SnesLoc.T("PrivacyPolicyLink"), "https://github.com/ReiKatari/STORM_SNES/blob/main/PRIVACY_POLICY.md");
        AddLink(SnesLoc.T("ThirdPartyLicensesLink"), "https://github.com/ReiKatari/STORM_SNES/blob/main/THIRD_PARTY_LICENSES.md");
        sp.Children.Add(linkRow);

        var closeBtn = new AuroraVolumetricButton { Height = 32, Width = 140, HorizontalAlignment = HorizontalAlignment.Right };
        closeBtn.Content = new TextBlock { Text = SnesLoc.T("ActionClose"), FontWeight = FontWeight.SemiBold, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        closeBtn.Click += (_, _) => _modalHost.Dismiss();
        sp.Children.Add(closeBtn);
        card.Content = sp;
        _modalHost.Show(card);
    }

    private async Task PickAndOpenRomAsync()
    {
        var top = TopLevel.GetTopLevel(this);
        if (top?.StorageProvider == null) return;
        var files = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = SnesLoc.T("MenuOpenRom"),
            AllowMultiple = false,
            FileTypeFilter =
            [
                new FilePickerFileType(SnesLoc.T("DialogRomFilterName")) { Patterns = ["*.gb", "*.gbc", "*.gba", "*.sgb", "*.min", "*.pocket", "*.zip", "*.7z"] },
                FilePickerFileTypes.All
            ]
        });
        string? path = files.Count > 0 ? files[0].TryGetLocalPath() : null;
        if (!string.IsNullOrWhiteSpace(path) && File.Exists(path))
        {
            StormSnesUiState.Instance.StartRomFromPath(path);
        }
    }

    private async Task PickAndScanFolderAsync()
    {
        var top = TopLevel.GetTopLevel(this);
        if (top?.StorageProvider == null) return;
        var folders = await top.StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions { Title = SnesLoc.T("MenuScanFolder"), AllowMultiple = false });
        string? folder = folders.Count > 0 ? folders[0].TryGetLocalPath() : null;
        if (!string.IsNullOrWhiteSpace(folder) && Directory.Exists(folder))
        {
            if (!StormSnesUiState.Instance.Settings.RomDirectories.Contains(folder, StringComparer.OrdinalIgnoreCase))
            {
                StormSnesUiState.Instance.Settings.RomDirectories.Add(folder);
                StormSnesUiState.Instance.SaveSettings();
            }
            await StormSnesUiState.Instance.Library.ScanDirectoriesAsync(StormSnesUiState.Instance.Settings.RomDirectories);
        }
    }

    private async Task CheckAndShowUpdateModalAsync(bool manual)
    {
        StormUpdateModal? modal = null;
        if (manual)
        {
            modal = new StormUpdateModal(StormUpdateModal.UpdateModalMode.Checking, onRetry: () => _ = CheckAndShowUpdateModalAsync(true));
            modal.CloseRequested += () => _modalHost.Dismiss();
            _modalHost.Show(modal);
        }

        try
        {
            var curVer = AuroraDualMirrorUpdater.TryParseSemanticVersion(SnesLoc.AppVersion, out var parsed) ? parsed : new Version(1, 1, 1);
            var updater = new AuroraDualMirrorUpdater();
            var res = await updater.CheckStormSnesUpdateAsync(curVer, StormSnesUiState.Instance.Settings.DefaultUpdateSource);

            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                if (res.IsUpdateAvailable)
                {
                    string cleanNew = res.LatestVersion.ToString().TrimStart('v', 'V');
                    if (!manual && string.Equals(StormSnesUiState.Instance.Settings.SkippedUpdateVersion, cleanNew, StringComparison.OrdinalIgnoreCase))
                    {
                        return;
                    }
                    if (modal == null)
                    {
                        modal = new StormUpdateModal(StormUpdateModal.UpdateModalMode.UpdateAvailable, res, onRetry: () => _ = CheckAndShowUpdateModalAsync(true));
                        modal.CloseRequested += () => _modalHost.Dismiss();
                        _modalHost.Show(modal);
                    }
                    else
                    {
                        modal.UpdateState(StormUpdateModal.UpdateModalMode.UpdateAvailable, res);
                    }
                }
                else if (manual && modal != null)
                {
                    modal.UpdateState(res.CheckSucceeded ? StormUpdateModal.UpdateModalMode.UpToDate : StormUpdateModal.UpdateModalMode.Error, res);
                }
            });
        }
        catch (Exception ex)
        {
            if (manual && modal != null)
            {
                var curVer = new Version(1, 4, 3);
                await Dispatcher.UIThread.InvokeAsync(() =>
                {
                    modal.UpdateState(StormUpdateModal.UpdateModalMode.Error, new AuroraUpdateCheckResult(false, curVer, curVer, string.Empty, string.Empty, null, "None", CheckSucceeded: false, ErrorMessage: ex.Message));
                });
            }
        }
    }

    private void ShowCommandPalette()
    {
        var palette = new CommandPaletteModal();
        palette.CloseRequested += () => _modalHost.Dismiss();
        _modalHost.Show(palette);
    }

    private void ShowRomModal(SnesRomRecord rom, int tabIdx)
    {
        var modal = new RomDetailsModal(rom, tabIdx);
        modal.CloseRequested += () => _modalHost.Dismiss();
        _modalHost.Show(modal);
    }

    private void ShowCoverViewer(SnesRomRecord rom)
    {
        var viewer = new CoverViewerModal(rom);
        viewer.CloseRequested += () => _modalHost.Dismiss();
        _modalHost.Show(viewer);
    }

    private void ShowDeleteConfirmModal(SnesRomRecord rom)
    {
        if (rom.IsCloudSgw || rom.FilePath.StartsWith("sgw://", StringComparison.OrdinalIgnoreCase)) return;
        var card = new AuroraGlassCard { Width = 440, Padding = new Thickness(22), SpotlightEnabled = true };
        var sp = new StackPanel { Spacing = 12 };
        sp.Children.Add(new TextBlock
        {
            Text = SnesLoc.T("ConfirmDeleteTitle"),
            FontSize = 16,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.PrimaryText,
            TextWrapping = TextWrapping.Wrap
        });
        sp.Children.Add(new TextBlock
        {
            Text = SnesLoc.Format("ConfirmDeleteMsgFmt", rom.GetDisplayTitle(), rom.FileName),
            FontSize = 12.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });

        var btnRow = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 10,
            HorizontalAlignment = HorizontalAlignment.Right,
            Margin = new Thickness(0, 4, 0, 0)
        };
        var cancelBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(16, 0) };
        cancelBtn.Content = new TextBlock
        {
            Text = SnesLoc.T("CatalogCancelBtn"),
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        cancelBtn.Click += (_, _) => _modalHost.Dismiss();
        btnRow.Children.Add(cancelBtn);

        var deleteBtn = new AuroraVolumetricButton
        {
            Height = 34,
            Padding = new Thickness(16, 0),
            Background = new SolidColorBrush(Color.Parse("#EF4444")),
            BorderBrush = new SolidColorBrush(Color.Parse("#DC2626"))
        };
        deleteBtn.Content = new TextBlock
        {
            Text = SnesLoc.T("BtnDelete"),
            FontSize = 12,
            FontWeight = FontWeight.Bold,
            Foreground = Brushes.White,
            VerticalAlignment = VerticalAlignment.Center
        };
        deleteBtn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            _modalHost.Dismiss();
            StormSnesUiState.Instance.DeleteLocalRom(rom);
        };
        btnRow.Children.Add(deleteBtn);
        sp.Children.Add(btnRow);
        card.Content = sp;
        _modalHost.Show(card);
    }

    private void ShowCloudLaunchModal(SnesRomRecord cloudRom)
    {
        var cts = new CancellationTokenSource();
        var card = new AuroraGlassCard { Width = 440, Padding = new Thickness(22), SpotlightEnabled = true };
        var sp = new StackPanel { Spacing = 10 };
        sp.Children.Add(new TextBlock
        {
            Text = SnesLoc.T("SgwStreamLaunchingTitle"),
            FontSize = 15,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            TextWrapping = TextWrapping.Wrap
        });
        sp.Children.Add(new TextBlock
        {
            Text = cloudRom.GetDisplayTitle(),
            FontSize = 13,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            TextWrapping = TextWrapping.Wrap
        });
        var bar = new ProgressBar { Minimum = 0, Maximum = 100, IsIndeterminate = true, Height = 8 };
        sp.Children.Add(bar);
        var statsText = new TextBlock
        {
            Text = SnesLoc.T("CatalogLoadingMsg"),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        };
        sp.Children.Add(statsText);

        var cancelBtn = new AuroraVolumetricButton
        {
            Height = 32,
            Padding = new Thickness(16, 0),
            HorizontalAlignment = HorizontalAlignment.Right
        };
        cancelBtn.Content = new TextBlock
        {
            Text = SnesLoc.T("CatalogCancelBtn"),
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        cancelBtn.Click += (_, _) =>
        {
            cts.Cancel();
            _modalHost.Dismiss();
        };
        sp.Children.Add(cancelBtn);
        card.Content = sp;
        _modalHost.Show(card);

        var progress = new Progress<SgwDownloadProgress>(p =>
        {
            Dispatcher.UIThread.Post(() =>
            {
                if (p.TotalBytes > 0)
                {
                    bar.IsIndeterminate = false;
                    bar.Value = Math.Clamp(p.DownloadedBytes * 100.0 / p.TotalBytes, 0.0, 100.0);
                    double dlMb = p.DownloadedBytes / (1024.0 * 1024.0);
                    double totMb = p.TotalBytes / (1024.0 * 1024.0);
                    statsText.Text = $"{dlMb:0.1} / {totMb:0.1} MB ({bar.Value:0}%)";
                }
                else if (!string.IsNullOrWhiteSpace(p.StatusText))
                {
                    statsText.Text = p.StatusText;
                }
            });
        });

        _ = Task.Run(async () =>
        {
            var res = await SgwDirectPlayService.StreamAndMaterializeCloudRomAsync(
                cloudRom,
                StormSnesUiState.Instance.CatalogService,
                StormSnesUiState.Instance.Library,
                progress,
                cts.Token).ConfigureAwait(false);
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                if (cts.IsCancellationRequested) return;
                _modalHost.Dismiss();
                if (res.Success && !string.IsNullOrWhiteSpace(res.FinalFilePath))
                {
                    StormSnesUiState.Instance.StartStreamedEmulation(cloudRom, res.FinalFilePath);
                }
                else if (!string.IsNullOrWhiteSpace(res.ErrorMessage))
                {
                    StormSnesUiState.Instance.NotifyStatus(res.ErrorMessage);
                }
            });
        });
    }

    private void OnNavSectionChanged(NavSectionKind section)
    {
        if (StormSnesUiState.Instance.IsEmulationActive) return;
        _bentoWorkspace.IsVisible = section is NavSectionKind.Library or NavSectionKind.Favorites or NavSectionKind.Recent;
        _catalogView.IsVisible = section == NavSectionKind.Catalog;
        _skinsView.IsVisible = section == NavSectionKind.SkinsAndOverlays;
        _achievementsView.IsVisible = section == NavSectionKind.Achievements;
        _netplayView.IsVisible = section == NavSectionKind.Netplay;
        _statsView.IsVisible = section == NavSectionKind.Stats;
        _settingsView.IsVisible = section == NavSectionKind.Settings;
        if (_catalogView.IsVisible) _ = _catalogView.EnsureLoadedAsync();
        if (_skinsView.IsVisible) _skinsView.RefreshBody();
        if (_achievementsView.IsVisible) _achievementsView.RefreshData();
        if (_netplayView.IsVisible) _netplayView.RefreshData();
        if (_statsView.IsVisible) _statsView.Refresh();
        UpdateResponsiveChrome();
    }

    private void SwitchToEmulation(bool active)
    {
        var sec = StormSnesUiState.Instance.ActiveNavSection;
        _emulationView.IsVisible = active;
        _bodyHeaderGrid.IsVisible = !active;
        _bentoWorkspace.IsVisible = !active && sec is NavSectionKind.Library or NavSectionKind.Favorites or NavSectionKind.Recent;
        _catalogView.IsVisible = !active && sec == NavSectionKind.Catalog;
        _skinsView.IsVisible = !active && sec == NavSectionKind.SkinsAndOverlays;
        _achievementsView.IsVisible = !active && sec == NavSectionKind.Achievements;
        _netplayView.IsVisible = !active && sec == NavSectionKind.Netplay;
        _statsView.IsVisible = !active && sec == NavSectionKind.Stats;
        _settingsView.IsVisible = !active && sec == NavSectionKind.Settings;
        UpdateResponsiveChrome();
        if (active) _emulationView.Focus();
    }

    private void OnFullscreenChanged(bool isFullscreen)
    {
        if (_titleBar != null) _titleBar.IsVisible = !isFullscreen;
        _statusBar.IsVisible = !isFullscreen;
        if (!isFullscreen)
        {
            _bodyHeaderGrid.IsVisible = !StormSnesUiState.Instance.IsEmulationActive;
            UpdateResponsiveChrome();
        }
    }

    private void UpdateResponsiveChrome()
    {
        double w = Bounds.Width;
        if (w <= 0) return;
        bool emulating = StormSnesUiState.Instance.IsEmulationActive;
        bool isDesktop = w >= 840;
        _navRail.IsVisible = !emulating && isDesktop;
        _navDock.IsVisible = !emulating && !isDesktop;
        bool isLibrarySection = StormSnesUiState.Instance.ActiveNavSection is NavSectionKind.Library or NavSectionKind.Favorites or NavSectionKind.Recent;
        _inspectorPane.IsVisible = !emulating && isDesktop && isLibrarySection && w >= 1120;
        _centerGrid.Margin = _navDock.IsVisible ? new Thickness(0, 0, 0, 76) : new Thickness(0);
    }

    private void OpenSettingsWindow(int? tabIndex)
    {
        if (_settingsWindow != null)
        {
            if (tabIndex.HasValue) _settingsWindow.OpenTab(tabIndex.Value);
            _settingsWindow.Activate();
            return;
        }
        var win = new SettingsWindow(tabIndex ?? 0);
        _settingsWindow = win;
        win.Closed += (_, _) => { if (ReferenceEquals(_settingsWindow, win)) _settingsWindow = null; };
        var owner = _hostWindow ?? TopLevel.GetTopLevel(this) as Window;
        if (owner != null) win.Show(owner);
        else win.Show();
    }

    public bool TryDismissOpenModal()
    {
        if (!_modalHost.IsOpen) return false;
        if (_modalHost.Content is StormUpdateModal upd) upd.RequestSafeClose();
        else _modalHost.Dismiss();
        return true;
    }

    protected override void OnPropertyChanged(AvaloniaPropertyChangedEventArgs change)
    {
        base.OnPropertyChanged(change);
        if (change.Property == BoundsProperty) UpdateResponsiveChrome();
    }

    private void OnRootKeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key == Key.OemComma && (e.KeyModifiers & KeyModifiers.Control) != 0)
        {
            OpenSettingsWindow(null);
            e.Handled = true;
            return;
        }
        if (e.Key == Key.K && (e.KeyModifiers & KeyModifiers.Control) != 0)
        {
            ShowCommandPalette();
            e.Handled = true;
            return;
        }
        if (e.Key == Key.F && (e.KeyModifiers & KeyModifiers.Control) != 0)
        {
            if (_settingsView.IsVisible)
            {
                _settingsView.FocusSearchBox();
            }
            else
            {
                _searchBox?.Focus();
            }
            e.Handled = true;
            return;
        }
        if (e.Key == Key.Escape && TryDismissOpenModal())
        {
            e.Handled = true;
        }
    }

    private void OnDrop(object? sender, DragEventArgs e)
    {
        _dropOverlay.IsVisible = false;
        var files = e.DataTransfer?.TryGetFiles();
        if (files == null) return;

        foreach (var item in files)
        {
            string? path = item.TryGetLocalPath();
            if (string.IsNullOrWhiteSpace(path)) continue;
            if (Directory.Exists(path))
            {
                if (!StormSnesUiState.Instance.Settings.RomDirectories.Contains(path, StringComparer.OrdinalIgnoreCase))
                {
                    StormSnesUiState.Instance.Settings.RomDirectories.Add(path);
                    StormSnesUiState.Instance.SaveSettings();
                }
                _ = StormSnesUiState.Instance.Library.ScanDirectoriesAsync([path]);
                AuroraTactileFeedbackService.Instance.PlayAchievementChime();
            }
            else if (File.Exists(path) && SnesRomLibrary.IsSupportedRomExtension(path))
            {
                StormSnesUiState.Instance.StartRomFromPath(path);
                AuroraTactileFeedbackService.Instance.PlayLaunchChord();
                break;
            }
        }
    }
}
