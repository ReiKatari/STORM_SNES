// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia.Controls;
using StormSnes.Core.Localization;

namespace StormSnes.UI.Common;

/// <summary>
/// Shared Avalonia tooltip helper applying consistent 350ms delay and Top placement across STORM SNES views.
/// </summary>
public static class StormTooltipHelper
{
    public const int DefaultShowDelayMs = 350;

    public static void SetTip(
        Control? control,
        string? text,
        PlacementMode placement = PlacementMode.Top,
        int showDelayMs = DefaultShowDelayMs)
    {
        if (control == null) return;
        if (string.IsNullOrWhiteSpace(text))
        {
            ToolTip.SetTip(control, null);
            return;
        }

        ToolTip.SetTip(control, text.Trim());
        ToolTip.SetShowDelay(control, showDelayMs);
        ToolTip.SetPlacement(control, placement);
    }

    public static void SetTipLoc(
        Control? control,
        string locKey,
        PlacementMode placement = PlacementMode.Top,
        int showDelayMs = DefaultShowDelayMs)
    {
        if (control == null || string.IsNullOrWhiteSpace(locKey)) return;
        SetTip(control, SnesLoc.T(locKey), placement, showDelayMs);
    }

    public static T WithTip<T>(
        this T control,
        string? text,
        PlacementMode placement = PlacementMode.Top,
        int showDelayMs = DefaultShowDelayMs) where T : Control
    {
        SetTip(control, text, placement, showDelayMs);
        return control;
    }
}
