// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Interactivity;
using Avalonia.Threading;

namespace StormSnes.UI.Views.Emulation;

/// <summary>
/// Unified Rule 27 gesture controller for Windows HUD Fast Forward & Rewind buttons:
/// - Single short tap (&lt; 260ms): toggle ON/OFF
/// - Hold (&gt;= 260ms): momentary active while held, OFF on release
/// - Fast double-tap (2nd down &lt;= 280ms after 1st short tap up): restore pre-tap state &amp; open circular speed radial wheel
/// </summary>
internal sealed class WindowsSpeedHotkeyGesture
{
    public const long HoldThresholdMs = 260;
    public const long DoubleTapWindowMs = 280;

    private readonly Func<bool> _isActive;
    private readonly Action<bool> _setActive;
    private readonly Action<bool> _restoreActive;
    private readonly Action _openRadialWheel;
    private readonly DispatcherTimer _holdTimer;

    private bool _preTapActive;
    private long _pressDownMs = -1;
    private long _lastShortTapUpMs = -1;
    private bool _isPressed;
    private bool _isHoldActive;
    private bool _isDoubleTapActive;

    private WindowsSpeedHotkeyGesture(
        Func<bool> isActive,
        Action<bool> setActive,
        Action<bool> restoreActive,
        Action openRadialWheel)
    {
        _isActive = isActive;
        _setActive = setActive;
        _restoreActive = restoreActive;
        _openRadialWheel = openRadialWheel;
        _holdTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(HoldThresholdMs) };
        _holdTimer.Tick += (_, _) =>
        {
            _holdTimer.Stop();
            if (!_isPressed || _isDoubleTapActive || _isHoldActive) return;
            _isHoldActive = true;
            _lastShortTapUpMs = -1;
            _setActive(true);
        };
    }

    public static void Attach(
        Control button,
        Func<bool> isActive,
        Action<bool> setActive,
        Action<bool> restoreActive,
        Action openRadialWheel)
    {
        var g = new WindowsSpeedHotkeyGesture(isActive, setActive, restoreActive, openRadialWheel);
        button.AddHandler(InputElement.PointerPressedEvent, (_, e) =>
        {
            if (!e.GetCurrentPoint(button).Properties.IsLeftButtonPressed) return;
            e.Handled = true;
            g.OnDown(Environment.TickCount64);
        }, RoutingStrategies.Tunnel);

        button.AddHandler(InputElement.PointerReleasedEvent, (_, e) =>
        {
            e.Handled = true;
            g.OnUp(Environment.TickCount64);
        }, RoutingStrategies.Tunnel);

        button.AddHandler(InputElement.PointerCaptureLostEvent, (_, _) => g.OnCancel(), RoutingStrategies.Tunnel);
    }

    private void OnDown(long nowMs)
    {
        _holdTimer.Stop();
        _isPressed = true;
        if (_lastShortTapUpMs >= 0 && (nowMs - _lastShortTapUpMs) is >= 0 and <= DoubleTapWindowMs)
        {
            _lastShortTapUpMs = -1;
            _pressDownMs = nowMs;
            _isHoldActive = false;
            _isDoubleTapActive = true;
            _restoreActive(_preTapActive);
            _openRadialWheel();
            return;
        }
        _preTapActive = _isActive();
        _pressDownMs = nowMs;
        _isHoldActive = false;
        _isDoubleTapActive = false;
        _holdTimer.Start();
    }

    private void OnUp(long nowMs)
    {
        _holdTimer.Stop();
        if (!_isPressed) return;
        _isPressed = false;
        if (_isDoubleTapActive)
        {
            _isDoubleTapActive = false;
            _lastShortTapUpMs = -1;
            return;
        }
        long heldMs = _pressDownMs >= 0 ? (nowMs - _pressDownMs) : 0;
        if (_isHoldActive || heldMs >= HoldThresholdMs)
        {
            _isHoldActive = false;
            _lastShortTapUpMs = -1;
            _setActive(false);
        }
        else
        {
            _lastShortTapUpMs = nowMs;
            _setActive(!_preTapActive);
        }
    }

    private void OnCancel()
    {
        _holdTimer.Stop();
        bool wasHold = _isHoldActive;
        _isPressed = false;
        _isHoldActive = false;
        _isDoubleTapActive = false;
        _lastShortTapUpMs = -1;
        if (wasHold) _setActive(false);
    }
}
