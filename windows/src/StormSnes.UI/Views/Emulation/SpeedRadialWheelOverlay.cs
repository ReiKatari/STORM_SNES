// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Media;
using Avalonia.Rendering.SceneGraph;
using Avalonia.Skia;
using SkiaSharp;

namespace StormSnes.UI.Views.Emulation;

/// <summary>
/// Circular 6-sector speed radial wheel for Fast Forward (1.5x..8x) and Rewind (0.5x..4x).
/// </summary>
internal sealed class SpeedRadialWheelOverlay : Control
{
    public static readonly float[] FastForwardPresets = [1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 8.0f];
    public static readonly float[] RewindPresets = [0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f];

    private const float WheelRadius = 112f;
    private const float HubRadius = 40f;

    private bool _isRewind;
    private float _currentSpeed = 2.0f;
    private int _hoveredSector = -1;
    private Action<float>? _onSelected;

    public SpeedRadialWheelOverlay()
    {
        IsVisible = false;
        ClipToBounds = true;
        Cursor = new Cursor(StandardCursorType.Hand);
    }

    public void Open(bool isRewind, float currentSpeed, Action<float> onSelected)
    {
        _isRewind = isRewind;
        _currentSpeed = currentSpeed;
        _hoveredSector = -1;
        _onSelected = onSelected;
        IsVisible = true;
        InvalidateVisual();
    }

    public void Dismiss()
    {
        IsVisible = false;
        _hoveredSector = -1;
        _onSelected = null;
    }

    protected override void OnPointerMoved(PointerEventArgs e)
    {
        base.OnPointerMoved(e);
        int sector = ResolveSector(e.GetPosition(this));
        if (sector != _hoveredSector)
        {
            _hoveredSector = sector;
            InvalidateVisual();
        }
    }

    protected override void OnPointerPressed(PointerPressedEventArgs e)
    {
        base.OnPointerPressed(e);
        e.Handled = true;
        int sector = ResolveSector(e.GetPosition(this));
        var presets = _isRewind ? RewindPresets : FastForwardPresets;
        if (sector >= 0 && sector < presets.Length)
        {
            var cb = _onSelected;
            float val = presets[sector];
            Dismiss();
            cb?.Invoke(val);
        }
        else
        {
            Dismiss();
        }
    }

    private int ResolveSector(Point pt)
    {
        float cx = (float)(Bounds.Width * 0.5);
        float cy = (float)(Bounds.Height * 0.5);
        float dx = (float)pt.X - cx;
        float dy = (float)pt.Y - cy;
        float dist = MathF.Sqrt(dx * dx + dy * dy);
        if (dist < HubRadius || dist > WheelRadius * 1.4f) return -1;
        double deg = ((Math.Atan2(dy, dx) * 180.0 / Math.PI) + 120.0) % 360.0;
        if (deg < 0) deg += 360.0;
        return Math.Clamp((int)(deg / 60.0), 0, 5);
    }

    public override void Render(DrawingContext context)
    {
        if (!IsVisible || Bounds.Width < 20 || Bounds.Height < 20) return;
        var presets = _isRewind ? RewindPresets : FastForwardPresets;
        var glow = _isRewind ? SKColor.Parse("#38BDF8") : SKColor.Parse("#F59E0B");
        context.Custom(new WheelDrawOp(
            new Rect(0, 0, Bounds.Width, Bounds.Height),
            presets,
            _currentSpeed,
            _hoveredSector,
            glow,
            _isRewind ? "RW" : "FF"));
    }

    private sealed class WheelDrawOp(
        Rect bounds,
        float[] presets,
        float currentSpeed,
        int hoveredSector,
        SKColor glow,
        string hubTitle) : ICustomDrawOperation
    {
        public Rect Bounds { get; } = bounds;
        public bool HitTest(Point p) => Bounds.Contains(p);
        public bool Equals(ICustomDrawOperation? other) => false;
        public void Dispose() { }

        public void Render(ImmediateDrawingContext context)
        {
            var lease = context.TryGetFeature<ISkiaSharpApiLeaseFeature>()?.Lease();
            if (lease == null) return;
            using (lease)
            {
                var c = lease.SkCanvas;
                using var dim = new SKPaint { Color = new SKColor(4, 7, 14, 110) };
                c.DrawRect(SKRect.Create(0, 0, (float)Bounds.Width, (float)Bounds.Height), dim);

                float cx = (float)(Bounds.Width * 0.5);
                float cy = (float)(Bounds.Height * 0.5);
                var wheelRect = SKRect.Create(cx - WheelRadius, cy - WheelRadius, WheelRadius * 2f, WheelRadius * 2f);

                using var bgPaint = new SKPaint { Color = new SKColor(11, 16, 29, 238), IsAntialias = true };
                c.DrawCircle(cx, cy, WheelRadius, bgPaint);

                int activeIdx = 0;
                float bestDiff = float.MaxValue;
                for (int i = 0; i < presets.Length; i++)
                {
                    float d = MathF.Abs(presets[i] - currentSpeed);
                    if (d < bestDiff) { bestDiff = d; activeIdx = i; }
                }

                for (int i = 0; i < presets.Length; i++)
                {
                    float startAngle = -120f + i * 60f;
                    bool isHov = hoveredSector == i;
                    bool isAct = activeIdx == i;
                    if (isHov || isAct)
                    {
                        using var arcPaint = new SKPaint { Color = glow.WithAlpha(isHov ? (byte)92 : (byte)36), IsAntialias = true };
                        c.DrawArc(wheelRect, startAngle, 60f, true, arcPaint);
                    }
                    double rad = startAngle * Math.PI / 180.0;
                    using var sepPaint = new SKPaint { Color = new SKColor(255, 255, 255, 36), StrokeWidth = 1.2f, IsAntialias = true };
                    c.DrawLine(cx + HubRadius * (float)Math.Cos(rad), cy + HubRadius * (float)Math.Sin(rad),
                               cx + WheelRadius * (float)Math.Cos(rad), cy + WheelRadius * (float)Math.Sin(rad), sepPaint);

                    double midRad = (-90.0 + i * 60.0) * Math.PI / 180.0;
                    float lx = cx + WheelRadius * 0.67f * (float)Math.Cos(midRad);
                    float ly = cy + WheelRadius * 0.67f * (float)Math.Sin(midRad);
                    string lbl = $"{presets[i]:0.#}x";
                    using var tf = SKTypeface.FromFamilyName("Consolas", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
                    using var font = new SKFont(tf, isHov ? 15f : 13f);
                    using var tp = new SKPaint { Color = isHov ? SKColors.White : (isAct ? glow : SKColor.Parse("#CBD5E1")), IsAntialias = true };
                    var fm = font.Metrics;
                    c.DrawText(lbl, lx, ly - (fm.Ascent + fm.Descent) * 0.5f, SKTextAlign.Center, font, tp);
                }

                using var rim = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 2f, Color = glow.WithAlpha(160), IsAntialias = true };
                c.DrawCircle(cx, cy, WheelRadius - 1f, rim);
                using var hubBg = new SKPaint { Color = new SKColor(10, 15, 28, 255), IsAntialias = true };
                c.DrawCircle(cx, cy, HubRadius, hubBg);
                c.DrawCircle(cx, cy, HubRadius, rim);

                using var hubTf = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
                using var hubFont = new SKFont(hubTf, 13f);
                using var hubTp = new SKPaint { Color = SKColors.White, IsAntialias = true };
                var hfm = hubFont.Metrics;
                c.DrawText($"{hubTitle} {currentSpeed:0.#}x", cx, cy - (hfm.Ascent + hfm.Descent) * 0.5f, SKTextAlign.Center, hubFont, hubTp);
            }
        }
    }
}
