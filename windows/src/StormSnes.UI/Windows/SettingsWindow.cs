// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Platform;
using Storm.AuroraFluid.Kit.Services;
using Storm.AuroraFluid.Kit.Themes;
using StormSnes.Core.Configuration;
using StormSnes.Core.Localization;
using StormSnes.Core.Paths;
using StormSnes.UI.Common;
using StormSnes.UI.Views.Settings;

namespace StormSnes.UI.Windows;

/// <summary>
/// Dedicated wide Settings Window (1180x760 default, min 1040x660) matching STORM SWITCH Gold Parity:
/// - Custom themed title bar + DWM dark/light integration
/// - SettingsView (sidebar with 18x18 icons + Search + Profiles)
/// - Bottom footer: Restore Defaults (left) + OK (luminance-checked accent) + red-gradient Cancel (right)
/// </summary>
public class SettingsWindow : Window
{
    private readonly SettingsView _settingsView;
    private readonly Border _titleBar;
    private readonly TextBlock _titleText;
    private readonly Border _footerBar;
    private readonly TextBlock _restoreText;
    private readonly TextBlock _okText;
    private readonly TextBlock _cancelText;
    private readonly string _initialSnapshotJson;
    private bool _accepted;

    public SettingsWindow(int initialTab = 0)
    {
        Title = SnesLoc.T("SettingsWindowTitle");
        MinWidth = 1040;
        MinHeight = 660;
        Width = 1180;
        Height = 760;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;

        WindowDecorations = WindowDecorations.BorderOnly;
        ExtendClientAreaToDecorationsHint = true;
        ExtendClientAreaTitleBarHeightHint = 38;

        string iconPath = Path.Combine(AppContext.BaseDirectory, "assets", "AppIcon.ico");
        if (File.Exists(iconPath))
        {
            try { Icon = new WindowIcon(iconPath); } catch { }
        }

        _initialSnapshotJson = SnesSettingsStore.SerializeToJson(StormSnesUiState.Instance.Settings);

        var rootGrid = new Grid { RowDefinitions = new RowDefinitions("Auto,*,Auto") };

        _titleText = new TextBlock
        {
            Text = SnesLoc.T("SettingsWindowTitle"),
            FontSize = 12.5,
            FontWeight = FontWeight.Bold,
            VerticalAlignment = VerticalAlignment.Center
        };
        var titleLeft = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 8,
            Margin = new Thickness(14, 0, 0, 0),
            VerticalAlignment = VerticalAlignment.Center,
            Children =
            {
                new AuroraVectorIcon { Kind = AuroraIconKind.SettingsCore, Size = 16, VerticalAlignment = VerticalAlignment.Center },
                _titleText
            }
        };
        var closeIcon = new AuroraVectorIcon
        {
            Kind = AuroraIconKind.WindowClose,
            Size = 13,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center
        };
        var closeBtn = new Border
        {
            Width = 38,
            Height = 38,
            Background = Brushes.Transparent,
            Cursor = new Cursor(StandardCursorType.Hand),
            HorizontalAlignment = HorizontalAlignment.Right,
            Child = closeIcon
        };
        closeBtn.PointerEntered += (_, _) =>
        {
            closeBtn.Background = new SolidColorBrush(Color.Parse("#EF4444"));
            closeIcon.CustomColorOverride = Brushes.White;
        };
        closeBtn.PointerExited += (_, _) =>
        {
            closeBtn.Background = Brushes.Transparent;
            closeIcon.CustomColorOverride = null;
        };
        closeBtn.PointerPressed += (_, e) =>
        {
            e.Handled = true;
            CancelAndClose();
        };

        var titleGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
        titleGrid.Children.Add(titleLeft);
        titleGrid.Children.Add(closeBtn);
        Grid.SetColumn(closeBtn, 1);

        _titleBar = new Border
        {
            Height = 38,
            BorderThickness = new Thickness(0, 0, 0, 1),
            Child = titleGrid
        };
        _titleBar.PointerPressed += (_, e) =>
        {
            if (e.GetCurrentPoint(this).Properties.IsLeftButtonPressed)
            {
                BeginMoveDrag(e);
            }
        };
        rootGrid.Children.Add(_titleBar);

        _settingsView = new SettingsView();
        if (initialTab > 0)
        {
            _settingsView.OpenTab(initialTab);
        }
        rootGrid.Children.Add(_settingsView);
        Grid.SetRow(_settingsView, 1);

        var footerGrid = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("Auto,*,Auto"),
            VerticalAlignment = VerticalAlignment.Center
        };

        _restoreText = new TextBlock
        {
            Text = SnesLoc.T("SettingsRestoreDefaultsBtn"),
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            VerticalAlignment = VerticalAlignment.Center
        };
        var restoreBtn = new AuroraVolumetricButton
        {
            Height = 36,
            Padding = new Thickness(14, 0),
            Content = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                Spacing = 6,
                Children =
                {
                    new AuroraVectorIcon { Kind = AuroraIconKind.ResetCycle, Size = 15, VerticalAlignment = VerticalAlignment.Center },
                    _restoreText
                }
            }
        };
        restoreBtn.Click += (_, _) => RestoreDefaults();
        footerGrid.Children.Add(restoreBtn);

        var rightButtons = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 10,
            VerticalAlignment = VerticalAlignment.Center
        };

        _okText = new TextBlock
        {
            Text = SnesLoc.T("ActionOk"),
            FontSize = 12.5,
            FontWeight = FontWeight.Bold,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center
        };
        var okBtn = new AuroraVolumetricButton
        {
            IsHero = true,
            Height = 36,
            MinWidth = 112,
            Padding = new Thickness(20, 0),
            Content = _okText
        };
        okBtn.Click += (_, _) =>
        {
            _accepted = true;
            StormSnesUiState.Instance.SaveSettings(notify: true);
            Close();
        };

        _cancelText = new TextBlock
        {
            Text = SnesLoc.T("ActionCancel"),
            FontSize = 12.5,
            FontWeight = FontWeight.Bold,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center
        };
        var cancelBtn = new AuroraVolumetricButton
        {
            IsDestructive = true,
            Height = 36,
            MinWidth = 120,
            Padding = new Thickness(20, 0),
            Content = _cancelText
        };
        cancelBtn.Click += (_, _) => CancelAndClose();

        rightButtons.Children.Add(okBtn);
        rightButtons.Children.Add(cancelBtn);
        footerGrid.Children.Add(rightButtons);
        Grid.SetColumn(rightButtons, 2);

        _footerBar = new Border
        {
            Height = 56,
            BorderThickness = new Thickness(0, 1, 0, 0),
            Padding = new Thickness(16, 0),
            Child = footerGrid
        };
        rootGrid.Children.Add(_footerBar);
        Grid.SetRow(_footerBar, 2);

        Content = rootGrid;

        void ApplyTheme()
        {
            var theme = AuroraThemeManager.Instance.CurrentTheme;
            Background = theme.BackgroundBrush;
            _titleBar.Background = theme.HeaderBrush;
            _titleBar.BorderBrush = theme.BorderBrush;
            _titleText.Foreground = theme.TextPrimaryBrush;
            _footerBar.Background = theme.HeaderBrush;
            _footerBar.BorderBrush = theme.BorderBrush;
            nint hwnd = TryGetPlatformHandle()?.Handle ?? IntPtr.Zero;
            if (hwnd != IntPtr.Zero)
            {
                AuroraWin32Interop.ApplyDwmDarkMode(hwnd, theme.IsDark, enableMica: true);
            }
        }

        void OnLanguageChanged(string _) => Dispatcher.UIThread.Post(() =>
        {
            Title = SnesLoc.T("SettingsWindowTitle");
            _titleText.Text = Title;
            _restoreText.Text = SnesLoc.T("SettingsRestoreDefaultsBtn");
            _okText.Text = SnesLoc.T("ActionOk");
            _cancelText.Text = SnesLoc.T("ActionCancel");
        });

        void OnThemeChanged(AuroraThemeDefinition _) => Dispatcher.UIThread.Post(ApplyTheme);
        AuroraThemeManager.Instance.ThemeChanged += OnThemeChanged;
        SnesLoc.LanguageChanged += OnLanguageChanged;
        Opened += (_, _) => ApplyTheme();
        Closing += (_, _) =>
        {
            if (!_accepted) RestoreSnapshot();
        };
        Closed += (_, _) =>
        {
            AuroraThemeManager.Instance.ThemeChanged -= OnThemeChanged;
            SnesLoc.LanguageChanged -= OnLanguageChanged;
        };
        KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                CancelAndClose();
                e.Handled = true;
            }
        };

        ApplyTheme();
    }

    public void OpenTab(int tabIndex) => _settingsView.OpenTab(tabIndex);
    public void FocusSearchBox() => _settingsView.FocusSearchBox();

    private void RestoreDefaults()
    {
        var ui = StormSnesUiState.Instance;
        var preservedDirs = ui.Settings.RomDirectories.ToList();
        var defaults = new SnesAppSettings
        {
            RomDirectories = preservedDirs,
        };
        SnesSettingsStore.CopyInto(defaults, ui.Settings);
        AuroraThemeManager.Instance.ApplyTheme(ui.Settings.Theme, AuroraAccentKind.DefaultThemeAccent, AuroraTypographyPreset.Inter);
        SnesLoc.CurrentLanguage = ui.Settings.Language;
        ui.SaveSettings(notify: true);
        _settingsView.RefreshAllContent();
        ui.NotifyStatus(SnesLoc.T("RestoreDefaultsConfirmMsg"));
    }

    private void CancelAndClose()
    {
        RestoreSnapshot();
        Close();
    }

    private void RestoreSnapshot()
    {
        try
        {
            var prev = SnesSettingsStore.DeserializeFromJson(_initialSnapshotJson);
            if (prev == null) return;
            var ui = StormSnesUiState.Instance;
            SnesSettingsStore.CopyInto(prev, ui.Settings);
            var accentKind = Enum.TryParse<AuroraAccentKind>(prev.AccentName, true, out var ak) ? ak : AuroraAccentKind.DefaultThemeAccent;
            var typo = Enum.TryParse<AuroraTypographyPreset>(prev.TypographyName, true, out var tp) ? tp : AuroraTypographyPreset.Inter;
            AuroraThemeManager.Instance.ApplyTheme(prev.Theme, accentKind, typo);
            SnesLoc.CurrentLanguage = prev.Language;
            ui.SaveSettings(notify: false);
        }
        catch { }
    }
}
