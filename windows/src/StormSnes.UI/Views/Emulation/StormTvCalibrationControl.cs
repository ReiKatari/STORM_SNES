using System;
using System.IO;
using System.Runtime.InteropServices;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Avalonia.Threading;
using StormSnes.Core.Localization;
using SkiaSharp;
using StormSnes.Core.Configuration;

namespace StormSnes.UI.Views.Emulation;

/// <summary>
/// Block 23 authentic TV Calibration renderer (White Snow + 7 broadcast test cards).
/// Renders via SkiaSharp into WriteableBitmap (100% AOT-safe, zero reflection).
/// Opacity matches Android E307: 0.52 dark / 0.38 light; scrim 0.22 dark / 0.30 light.
/// </summary>
public sealed class StormTvCalibrationControl : Control
{
    public static readonly string[] SelectableModes =
    [
        "white_snow", "ueit", "tit_0249", "smpte", "pm5544", "ebu", "fubk", "indian_head"
    ];

    private static readonly SKColor[] Smpte75 =
    [
        new(191, 191, 191), new(191, 191, 0), new(0, 191, 191), new(0, 191, 0),
        new(191, 0, 191), new(191, 0, 0), new(0, 0, 191)
    ];

    private static readonly SKColor[] UeitPastel =
    [
        new(191, 191, 191), new(191, 191, 96), new(96, 191, 191), new(96, 191, 96),
        new(191, 96, 191), new(191, 96, 96), new(96, 96, 191), new(96, 96, 96)
    ];

    private static readonly SKColor[] UeitFull =
    [
        new(191, 191, 191), new(192, 192, 0), new(0, 192, 192), new(0, 192, 0),
        new(192, 0, 192), new(192, 0, 0), new(0, 0, 192), new(0, 0, 0)
    ];

    private static readonly SKColor[] EbuPure =
    [
        new(255, 255, 255), new(192, 192, 0), new(0, 192, 192), new(0, 192, 0),
        new(192, 0, 192), new(192, 0, 0), new(0, 0, 192), new(0, 0, 0)
    ];

    private static readonly SKColor[] Pm5544Colors =
    [
        new(191, 191, 0), new(0, 191, 191), new(0, 191, 0),
        new(191, 0, 191), new(191, 0, 0), new(0, 0, 191)
    ];

    private static SKBitmap? s_indianHead;
    private static bool s_indianHeadLoaded;

    private string _mode = "off";
    private bool _backgroundMode;
    private bool _isDarkTheme = true;
    private double _opacity = -1.0;
    private uint _rng = 0x5A17C391u;
    private WriteableBitmap? _bitmap;
    private SKBitmap? _snowBmp;
    private readonly DispatcherTimer _snowTimer;
    private bool _dirty = true;

    public static string GetModeLabel(string mode, bool isRu) => mode switch
    {
        "white_snow" => SnesLoc.T("TvModeSnow"),
        "ueit" => SnesLoc.T("TvModeUeit"),
        "tit_0249" => SnesLoc.T("TvModeTit0249"),
        "smpte" => "SMPTE",
        "pm5544" => "Philips PM5544",
        "ebu" => "EBU",
        "fubk" => "Telefunken FuBK",
        "indian_head" => SnesLoc.T("TvModeIndianHead"),
        _ => SnesLoc.T("TvCalibOff")
    };

    public string Mode
    {
        get => _mode;
        set
        {
            string norm = string.IsNullOrWhiteSpace(value) ? "off" : value.Trim().ToLowerInvariant();
            if (_mode != norm)
            {
                _mode = norm;
                _dirty = true;
                UpdateTimer();
                InvalidateVisual();
            }
        }
    }

    public bool BackgroundMode
    {
        get => _backgroundMode;
        set { if (_backgroundMode != value) { _backgroundMode = value; _dirty = true; InvalidateVisual(); } }
    }

    public bool IsDarkTheme
    {
        get => _isDarkTheme;
        set { if (_isDarkTheme != value) { _isDarkTheme = value; _dirty = true; InvalidateVisual(); } }
    }

    public double CardOpacity
    {
        get => _opacity;
        set { if (Math.Abs(_opacity - value) > 0.001) { _opacity = value; InvalidateVisual(); } }
    }

    public StormTvCalibrationControl()
    {
        IsHitTestVisible = false;
        _snowTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(45) };
        _snowTimer.Tick += (_, _) =>
        {
            if (_mode == "white_snow" && IsVisible)
            {
                _dirty = true;
                InvalidateVisual();
            }
        };
        AttachedToVisualTree += (_, _) => UpdateTimer();
        DetachedFromVisualTree += (_, _) => _snowTimer.Stop();
    }

    private void UpdateTimer()
    {
        if (_mode == "white_snow" && IsVisible && VisualRoot != null)
            _snowTimer.Start();
        else
            _snowTimer.Stop();
    }

    private static SKBitmap? LoadIndianHead()
    {
        if (s_indianHeadLoaded) return s_indianHead;
        s_indianHeadLoaded = true;
        try
        {
            var uri = new Uri("avares://StormSnes.UI/Assets/tv_card_indian_head.png");
            using Stream s = AssetLoader.Open(uri);
            s_indianHead = SKBitmap.Decode(s);
        }
        catch { s_indianHead = null; }
        return s_indianHead;
    }

    private void EnsureRendered(int targetW, int targetH)
    {
        int w = Math.Clamp(targetW, 160, 1280);
        int h = Math.Clamp(targetH, 120, 960);
        if (_bitmap == null || _bitmap.PixelSize.Width != w || _bitmap.PixelSize.Height != h)
        {
            _bitmap?.Dispose();
            _bitmap = new WriteableBitmap(new PixelSize(w, h), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);
            _dirty = true;
        }
        if (!_dirty) return;
        _dirty = false;

        using var fb = _bitmap.Lock();
        var info = new SKImageInfo(w, h, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, fb.Address, fb.RowBytes);
        if (surface == null) return;
        var canvas = surface.Canvas;
        canvas.Clear(SKColors.Black);

        if (_mode == "white_snow")
        {
            DrawWhiteSnow(canvas, w, h);
            return;
        }
        if (_mode == "ebu")
        {
            DrawColorBars(canvas, 0, 0, w, h, EbuPure);
            return;
        }
        if (_mode == "smpte")
        {
            DrawSmpte(canvas, w, h);
            return;
        }

        // Aspect-correct 4:3 framing so circles stay true circles
        float targetAspect = 4f / 3f;
        float fw, fh;
        if ((float)w / h > targetAspect) { fh = h; fw = fh * targetAspect; }
        else { fw = w; fh = fw / targetAspect; }
        float fx = (w - fw) * 0.5f;
        float fy = (h - fh) * 0.5f;

        using var bgPaint = new SKPaint { Color = new SKColor(52, 52, 52), IsAntialias = true };
        canvas.DrawRect(0, 0, w, h, bgPaint);
        canvas.Save();
        canvas.ClipRect(new SKRect(fx, fy, fx + fw, fy + fh));
        switch (_mode)
        {
            case "ueit": DrawUeit(canvas, fx, fy, fw, fh); break;
            case "tit_0249": DrawTit0249(canvas, fx, fy, fw, fh); break;
            case "pm5544": DrawPm5544(canvas, fx, fy, fw, fh); break;
            case "fubk": DrawFubk(canvas, fx, fy, fw, fh); break;
            case "indian_head": DrawIndianHead(canvas, fx, fy, fw, fh); break;
        }
        canvas.Restore();
    }

    private void DrawWhiteSnow(SKCanvas c, float w, float h)
    {
        const int nw = 320, nh = 180;
        _snowBmp ??= new SKBitmap(nw, nh, SKColorType.Bgra8888, SKAlphaType.Opaque);
        var ptr = _snowBmp.GetPixels();
        int total = nw * nh;
        var buf = new uint[total];
        uint x = _rng == 0 ? 0x6D2B79F5u : _rng;
        for (int i = 0; i < total; i++)
        {
            x ^= x << 13;
            x ^= x >> 17;
            x ^= x << 5;
            int soft = (int)(((x & 0xFFu) + ((x >> 8) & 0xFFu)) >> 1);
            int y = i / nw;
            float scan = (y & 1) == 0 ? 0.91f : 1.04f;
            float luma = 18f + soft * 0.88f * scan;
            byte r = (byte)Math.Clamp((int)(luma * 1.02f), 0, 255);
            byte g = (byte)Math.Clamp((int)(luma * 1.00f), 0, 255);
            byte b = (byte)Math.Clamp((int)(luma * 0.98f), 0, 255);
            buf[i] = 0xFF000000u | ((uint)r << 16) | ((uint)g << 8) | b;
        }
        _rng = x;
        Marshal.Copy(MemoryMarshal.Cast<uint, int>(buf.AsSpan()).ToArray(), 0, ptr, total);
        c.DrawBitmap(_snowBmp, new SKRect(0, 0, w, h));
    }

    private static void DrawColorBars(SKCanvas c, float x, float y, float w, float h, SKColor[] colors)
    {
        using var p = new SKPaint { Style = SKPaintStyle.Fill };
        float bw = w / colors.Length;
        for (int i = 0; i < colors.Length; i++)
        {
            p.Color = colors[i];
            c.DrawRect(x + i * bw, y, bw + 0.5f, h, p);
        }
    }

    private static void DrawVGrill(SKCanvas c, float x, float y, float w, float h, int pairs, SKColor c1, SKColor c2)
    {
        using var p = new SKPaint { Style = SKPaintStyle.Fill };
        int n = Math.Max(2, pairs * 2);
        float sw = w / n;
        for (int i = 0; i < n; i++)
        {
            p.Color = (i & 1) == 0 ? c1 : c2;
            c.DrawRect(x + i * sw, y, sw + 0.4f, h, p);
        }
    }

    private static void DrawSinGrill(SKCanvas c, float x, float y, float w, float h, int cycles)
    {
        using var p = new SKPaint { Style = SKPaintStyle.Fill };
        int steps = Math.Max(16, cycles * 6);
        float dx = w / steps;
        for (int i = 0; i < steps; i++)
        {
            byte v = (byte)Math.Clamp((int)MathF.Round(128f + 124f * MathF.Sin((i / (float)steps) * cycles * 2f * MathF.PI)), 0, 255);
            p.Color = new SKColor(v, v, v);
            c.DrawRect(x + i * dx, y, dx + 0.5f, h, p);
        }
    }

    private static void DrawSmpte(SKCanvas c, float w, float h)
    {
        float topH = h * 0.67f;
        float midH = h * 0.75f;
        DrawColorBars(c, 0, 0, w, topH, Smpte75);
        DrawColorBars(c, 0, topH, w, midH - topH, [
            new(0,0,191), new(16,16,16), new(191,0,191), new(16,16,16),
            new(0,191,191), new(16,16,16), new(191,191,191)
        ]);
        using var p = new SKPaint { Style = SKPaintStyle.Fill };
        float u = w / 28f;
        float x = 0;
        p.Color = new SKColor(0, 33, 76); c.DrawRect(x, midH, u * 5, h - midH, p); x += u * 5;
        p.Color = SKColors.White; c.DrawRect(x, midH, u * 5, h - midH, p); x += u * 5;
        p.Color = new SKColor(50, 0, 106); c.DrawRect(x, midH, u * 5, h - midH, p); x += u * 5;
        p.Color = new SKColor(16, 16, 16); c.DrawRect(x, midH, u * 5, h - midH, p); x += u * 5;
        float pw = u * (4f / 3f);
        p.Color = new SKColor(6, 6, 6); c.DrawRect(x, midH, pw, h - midH, p);
        p.Color = new SKColor(16, 16, 16); c.DrawRect(x + pw, midH, pw, h - midH, p);
        p.Color = new SKColor(28, 28, 28); c.DrawRect(x + pw * 2, midH, u * 4 - pw * 2, h - midH, p); x += u * 4;
        p.Color = new SKColor(16, 16, 16); c.DrawRect(x, midH, w - x, h - midH, p);
    }

    private static void DrawUeit(SKCanvas c, float fx, float fy, float fw, float fh)
    {
        using var fp = new SKPaint { Style = SKPaintStyle.Fill, IsAntialias = true };
        using var sp = new SKPaint { Style = SKPaintStyle.Stroke, IsAntialias = true };
        fp.Color = new SKColor(112, 112, 112); c.DrawRect(fx, fy, fw, fh, fp);
        float bx = fw * 0.03f, by = fh * 0.032f, iw = fw - 2 * bx, ih = fh - 2 * by;
        float cw = iw / 16f, ch = ih / 12f;
        sp.Color = new SKColor(198, 198, 198); sp.StrokeWidth = Math.Max(1.1f, fw * 0.0024f);
        for (int i = 0; i <= 16; i++) c.DrawLine(fx + bx + i * cw, fy + by, fx + bx + i * cw, fy + by + ih, sp);
        for (int r = 0; r <= 12; r++) c.DrawLine(fx + bx, fy + by + r * ch, fx + bx + iw, fy + by + r * ch, sp);
        for (int i = 0; i < 16; i++)
        {
            fp.Color = (i & 1) == 0 ? SKColors.White : SKColors.Black;
            c.DrawRect(fx + bx + i * cw, fy, cw, by * 0.55f, fp);
            c.DrawRect(fx + bx + i * cw, fy + fh - by * 0.55f, cw, by * 0.55f, fp);
            fp.Color = (i & 1) == 0 ? SKColors.Black : SKColors.White;
            c.DrawRect(fx + bx + i * cw, fy + by * 0.55f, cw, by * 0.45f, fp);
            c.DrawRect(fx + bx + i * cw, fy + fh - by, cw, by * 0.45f, fp);
        }
        float cx = fx + fw * 0.5f, cy = fy + fh * 0.5f, mainR = fh * 0.415f;
        fp.Color = new SKColor(180, 180, 180); c.DrawCircle(cx, cy, mainR, fp);
        DrawColorBars(c, fx + bx, fy + fh * 0.242f, iw, fh * 0.098f, UeitPastel);
        fp.Color = SKColors.Black; c.DrawRect(fx + bx, fy + fh * 0.340f, iw, fh * 0.058f, fp);
        float gsW = fw * 0.704f / 9f;
        for (int i = 0; i < 9; i++)
        {
            byte v = (byte)Math.Round(255f * i / 8f);
            fp.Color = new SKColor(v, v, v);
            c.DrawRect(fx + fw * 0.148f + i * gsW, fy + fh * 0.340f, gsW + 0.5f, fh * 0.058f, fp);
        }
        fp.Shader = SKShader.CreateLinearGradient(
            new SKPoint(fx + fw * 0.18f, fy + fh * 0.552f), new SKPoint(fx + fw * 0.82f, fy + fh * 0.552f),
            [new SKColor(0, 232, 0), new SKColor(255, 0, 255)], SKShaderTileMode.Clamp);
        c.DrawRect(fx + fw * 0.18f, fy + fh * 0.552f, fw * 0.64f, fh * 0.053f, fp);
        fp.Shader = null;
        int[] mb = [12, 18, 26, 36, 26, 18, 12, 10];
        float msw = iw / mb.Length;
        for (int i = 0; i < mb.Length; i++)
            DrawVGrill(c, fx + bx + i * msw, fy + fh * 0.605f, msw, fh * 0.055f, mb[i], new(188, 188, 188), new(48, 48, 48));
        DrawColorBars(c, fx + bx, fy + fh * 0.660f, iw, fh * 0.100f, UeitFull);
        float cR = fh * 0.102f;
        foreach (var (px, py) in new[] { (0.15f, 0.14f), (0.85f, 0.14f), (0.15f, 0.86f), (0.85f, 0.86f) })
        {
            fp.Color = new SKColor(180, 180, 180); c.DrawCircle(fx + fw * px, fy + fh * py, cR, fp);
            DrawVGrill(c, fx + fw * px - cR * 0.34f, fy + fh * py - cR * 0.48f, cR * 0.82f, cR * 0.34f, 14, new(210, 210, 210), new(42, 42, 42));
            DrawVGrill(c, fx + fw * px - cR * 0.34f, fy + fh * py + cR * 0.14f, cR * 0.82f, cR * 0.34f, 14, new(210, 210, 210), new(42, 42, 42));
        }
    }

    private static void DrawTit0249(SKCanvas c, float fx, float fy, float fw, float fh)
    {
        using var fp = new SKPaint { Style = SKPaintStyle.Fill, IsAntialias = true };
        using var sp = new SKPaint { Style = SKPaintStyle.Stroke, IsAntialias = true };
        using var tp = new SKPaint { Color = SKColors.Black, IsAntialias = true, TextAlign = SKTextAlign.Center, Typeface = SKTypeface.Default };
        var gray = new SKColor(112, 112, 112);
        var white = new SKColor(248, 248, 248);
        var black = new SKColor(10, 10, 10);
        fp.Color = white; c.DrawRect(fx, fy, fw, fh, fp);
        float colW = fw / 8f, rowH = fh / 6f;
        fp.Color = gray;
        c.DrawRect(fx, fy, fw, rowH, fp); c.DrawRect(fx, fy + fh - rowH, fw, rowH, fp);
        c.DrawRect(fx, fy + rowH, colW, fh - 2 * rowH, fp); c.DrawRect(fx + fw - colW, fy + rowH, colW, fh - 2 * rowH, fp);
        c.DrawRect(fx, fy, colW * 2, rowH * 1.82f, fp); c.DrawRect(fx + fw - colW * 2, fy, colW * 2, rowH * 1.82f, fp);
        c.DrawRect(fx, fy + fh - rowH * 1.82f, colW * 2, rowH * 1.82f, fp); c.DrawRect(fx + fw - colW * 2, fy + fh - rowH * 1.82f, colW * 2, rowH * 1.82f, fp);
        sp.Color = black; sp.StrokeWidth = Math.Max(1.6f, fw * 0.0052f);
        for (int i = 0; i <= 8; i++)
        {
            float gx = fx + i * colW;
            if (i == 0 || i == 8) c.DrawLine(gx, fy, gx, fy + fh, sp);
            else if (i == 1 || i == 7) c.DrawLine(gx, fy + rowH, gx, fy + fh - rowH, sp);
            else { c.DrawLine(gx, fy, gx, fy + rowH, sp); c.DrawLine(gx, fy + fh - rowH, gx, fy + fh, sp); }
        }
        for (int r = 0; r <= 6; r++) c.DrawLine(fx, fy + r * rowH, fx + fw, fy + r * rowH, sp);
        float cx = fx + fw * 0.5f, cy = fy + fh * 0.5f, mainR = fh * 0.345f;
        fp.Color = white; c.DrawCircle(cx, cy, mainR, fp);
        sp.StrokeWidth = Math.Max(2.2f, fh * 0.0085f); c.DrawCircle(cx, cy, mainR, sp);
        float cr = fh * 0.118f;
        foreach (var (px, py) in new[] { (0.140f, 0.152f), (0.860f, 0.152f), (0.140f, 0.848f), (0.860f, 0.848f) })
        {
            fp.Color = white; c.DrawCircle(fx + fw * px, fy + fh * py, cr, fp);
            sp.StrokeWidth = Math.Max(1.4f, cr * 0.04f); c.DrawCircle(fx + fw * px, fy + fh * py, cr, sp);
        }
        tp.TextSize = fh * 0.052f;
        for (int i = 0; i < 6; i++)
        {
            float tx = fx + (i + 1.5f) * colW + (i == 0 ? colW * 0.24f : (i == 5 ? -colW * 0.24f : 0));
            c.DrawText((i + 2).ToString(), tx, fy + rowH * 0.42f, tp);
            c.DrawText((i + 2).ToString(), tx, fy + fh - rowH * 0.20f, tp);
        }
        string[] side = ["\u0411", "\u0412", "\u0413", "\u0414"];
        for (int i = 0; i < 4; i++)
        {
            float ty = fy + (i + 1.5f) * rowH + tp.TextSize * 0.35f;
            c.DrawText(side[i], fx + colW * 0.28f, ty, tp);
            c.DrawText(side[i], fx + fw - colW * 0.28f, ty, tp);
        }
        tp.TextSize = fh * 0.036f;
        c.DrawText("\u0422\u0430\u0431\u043B\u0438\u0446\u0430", cx - fw * 0.095f, cy - fh * 0.115f, tp);
        c.DrawText("0249", cx - fw * 0.105f, cy - fh * 0.064f, tp);
        tp.TextSize = fh * 0.022f;
        c.DrawText("\u0431\u0438\u0441", cx - fw * 0.050f, cy - fh * 0.082f, tp);
        fp.Color = black; c.DrawRect(cx - fw * 0.06f, cy + fh * 0.072f, fw * 0.12f, fh * 0.032f, fp);
        for (int i = 0; i < 4; i++)
            DrawVGrill(c, cx - fw * 0.122f + i * fw * 0.061f + 1, cy + fh * 0.174f, fw * 0.061f - 2, fh * 0.026f, 6 + i * 3, white, black);
        for (int i = 4; i >= 1; i--)
        {
            fp.Color = (i & 1) == 0 ? white : black;
            c.DrawCircle(cx, cy, fh * 0.028f * (i / 4f), fp);
        }
    }

    private static void DrawPm5544(SKCanvas c, float fx, float fy, float fw, float fh)
    {
        using var fp = new SKPaint { Style = SKPaintStyle.Fill, IsAntialias = true };
        using var sp = new SKPaint { Style = SKPaintStyle.Stroke, IsAntialias = true };
        fp.Color = new SKColor(128, 128, 128); c.DrawRect(fx, fy, fw, fh, fp);
        float cell = fw * (28f / 500f), cx = fx + fw * 0.5f, cy = fy + fh * 0.5f;
        sp.Color = SKColors.White; sp.StrokeWidth = Math.Max(1.2f, fw * 0.0038f);
        for (float gx = cx; gx >= fx; gx -= cell) c.DrawLine(gx, fy, gx, fy + fh, sp);
        for (float gx = cx + cell; gx <= fx + fw; gx += cell) c.DrawLine(gx, fy, gx, fy + fh, sp);
        for (float gy = cy; gy >= fy; gy -= cell) c.DrawLine(fx, gy, fx + fw, gy, sp);
        for (float gy = cy + cell; gy <= fy + fh; gy += cell) c.DrawLine(fx, gy, fx + fw, gy, sp);
        float r = 6f * cell;
        using var clipPath = new SKPath(); clipPath.AddCircle(cx, cy, r);
        c.Save(); c.ClipPath(clipPath);
        fp.Color = SKColors.White; c.DrawRect(cx - r, cy - r, 2 * r, 2 * r, fp);
        fp.Color = SKColors.Black; c.DrawRect(cx - 2 * cell, cy - 5.5f * cell, 4 * cell, 1.1f * cell, fp);
        DrawColorBars(c, cx - r, cy - 2.5f * cell, 2 * r, 2 * cell, Pm5544Colors);
        fp.Color = SKColors.Black; c.DrawRect(cx - r, cy - 0.5f * cell, 2 * r, cell, fp);
        c.DrawLine(cx - r, cy, cx + r, cy, sp);
        fp.Color = SKColors.Black; c.DrawRect(cx - r, cy + 0.5f * cell, 2 * r, 2 * cell, fp);
        int[] freqs = [6, 12, 18, 25, 34];
        for (int i = 0; i < 5; i++) DrawSinGrill(c, cx - 5 * cell + i * 2 * cell, cy + 0.5f * cell, 2 * cell, 2 * cell, freqs[i]);
        for (int i = 0; i < 5; i++)
        {
            byte v = (byte)Math.Round(255f * i / 4f);
            fp.Color = new SKColor(v, v, v);
            c.DrawRect(cx - 5 * cell + i * 2 * cell, cy + 2.5f * cell, 2 * cell + 0.5f, cell, fp);
        }
        fp.Color = SKColors.Black; c.DrawRect(cx - 3 * cell, cy + 3.5f * cell, 6 * cell, cell, fp);
        fp.Color = new SKColor(192, 192, 0); c.DrawRect(cx - r, cy + 4.5f * cell, 2 * r, 1.5f * cell, fp);
        fp.Color = new SKColor(191, 0, 0); c.DrawRect(cx - 0.5f * cell, cy + 4.5f * cell, cell, 1.5f * cell, fp);
        c.Restore();
    }

    private static void DrawFubk(SKCanvas c, float fx, float fy, float fw, float fh)
    {
        using var fp = new SKPaint { Style = SKPaintStyle.Fill, IsAntialias = true };
        using var sp = new SKPaint { Style = SKPaintStyle.Stroke, IsAntialias = true };
        fp.Color = new SKColor(62, 62, 62); c.DrawRect(fx, fy, fw, fh, fp);
        float cell = fw * (26f / 500f), cx = fx + fw * 0.5f, cy = fy + fh * 0.5f;
        sp.Color = SKColors.White; sp.StrokeWidth = Math.Max(1.1f, fw * 0.0032f);
        for (float gx = cx; gx >= fx; gx -= cell) c.DrawLine(gx, fy, gx, fy + fh, sp);
        for (float gx = cx + cell; gx <= fx + fw; gx += cell) c.DrawLine(gx, fy, gx, fy + fh, sp);
        for (float gy = cy; gy >= fy; gy -= cell) c.DrawLine(fx, gy, fx + fw, gy, sp);
        for (float gy = cy + cell; gy <= fy + fh; gy += cell) c.DrawLine(fx, gy, fx + fw, gy, sp);
        float rL = cx - 6 * cell, rT = cy - 5 * cell, rW = 12 * cell;
        DrawColorBars(c, rL, rT, rW, 3 * cell, UeitFull);
        SKColor[] gs = [SKColors.Black, new(62, 62, 62), new(128, 128, 128), new(191, 191, 191), SKColors.White];
        for (int i = 0; i < 5; i++) { fp.Color = gs[i]; c.DrawRect(rL + i * 2.4f * cell, rT + 3 * cell, 2.4f * cell + 0.5f, 2 * cell, fp); }
        fp.Color = SKColors.White; c.DrawRect(rL, rT + 5 * cell, rW, 3 * cell, fp);
        fp.Color = SKColors.Black; c.DrawRect(cx - 3.6f * cell, rT + 5 * cell, 3.56f * cell, cell, fp);
        c.DrawRect(cx + 0.04f * cell, rT + 5 * cell, 3.56f * cell, cell, fp);
        fp.Color = new SKColor(128, 128, 128); c.DrawRect(cx - 4.6f * cell, rT + 6 * cell, 10.6f * cell, cell, fp);
        DrawSinGrill(c, cx - 4.3f * cell, rT + 6 * cell, 1.8f * cell, cell, 6);
        DrawSinGrill(c, cx - 2.2f * cell, rT + 6 * cell, 1.7f * cell, cell, 10);
        DrawSinGrill(c, cx + 0.5f * cell, rT + 6 * cell, 1.7f * cell, cell, 14);
        fp.Color = new SKColor(177, 128, 0); c.DrawRect(cx + 2.5f * cell, rT + 6 * cell, 3f * cell, cell, fp);
        float cT = rT + 8 * cell, rampW = 8 * cell;
        fp.Shader = SKShader.CreateLinearGradient(new(rL, cT), new(rL + rampW, cT), [new(254, 13, 94), SKColors.Black], SKShaderTileMode.Clamp);
        c.DrawRect(rL, cT, rampW, cell, fp);
        fp.Shader = SKShader.CreateLinearGradient(new(rL, cT + cell), new(rL + rampW, cT + cell), [new(95, 64, 255), SKColors.Black], SKShaderTileMode.Clamp);
        c.DrawRect(rL, cT + cell, rampW, cell, fp);
        fp.Shader = null;
        sp.StrokeWidth = Math.Max(1.5f, fw * 0.0040f); c.DrawCircle(cx, cy, 6.72f * cell, sp);
    }

    private static void DrawIndianHead(SKCanvas c, float fx, float fy, float fw, float fh)
    {
        var bmp = LoadIndianHead();
        if (bmp != null)
        {
            c.DrawBitmap(bmp, new SKRect(fx, fy, fx + fw, fy + fh));
            return;
        }
        using var fp = new SKPaint { Style = SKPaintStyle.Fill, Color = new SKColor(42, 42, 42) };
        c.DrawRect(fx, fy, fw, fh, fp);
        using var sp = new SKPaint { Style = SKPaintStyle.Stroke, Color = new SKColor(220, 218, 206), StrokeWidth = 2, IsAntialias = true };
        c.DrawCircle(fx + fw * 0.5f, fy + fh * 0.5f, fh * 0.42f, sp);
    }

    public override void Render(DrawingContext context)
    {
        base.Render(context);
        if (_mode == "off" || Bounds.Width < 2 || Bounds.Height < 2) return;
        EnsureRendered((int)Math.Min(Bounds.Width, 960), (int)Math.Min(Bounds.Height, 720));
        if (_bitmap == null) return;

        double effOpacity = _backgroundMode
            ? (_opacity >= 0 ? Math.Clamp(_opacity, 0.05, 0.90) : (_isDarkTheme ? 0.52 : 0.38))
            : 1.0;

        using (context.PushOpacity(effOpacity))
        {
            context.DrawImage(_bitmap, new Rect(0, 0, Bounds.Width, Bounds.Height));
        }

        if (_backgroundMode)
        {
            var scrim = _isDarkTheme
                ? Color.FromArgb((byte)(0.22 * 255), 10, 12, 18)
                : Color.FromArgb((byte)(0.30 * 255), 246, 247, 250);
            context.FillRectangle(new SolidColorBrush(scrim), new Rect(0, 0, Bounds.Width, Bounds.Height));
        }
    }
}

public sealed class StormTvCalibrationWindow : Window
{
    private readonly StormTvCalibrationControl _canvas;
    private readonly ToggleSwitch _bgToggle;
    private readonly TextBlock _titleLbl;
    private readonly Action<string, bool> _onChanged;
    private readonly bool _isRu;
    private int _modeIdx;

    public StormTvCalibrationWindow(string initialMode, bool initialBg, bool isRu, bool isDark, Action<string, bool> onChanged)
    {
        _isRu = isRu;
        _onChanged = onChanged;
        Title = SnesLoc.T("TvCalibTitle");
        Width = 960;
        Height = 680;
        Background = Brushes.Black;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;

        _modeIdx = Math.Max(0, Array.IndexOf(StormTvCalibrationControl.SelectableModes, initialMode));
        string startMode = StormTvCalibrationControl.SelectableModes[_modeIdx];

        var root = new Grid();
        _canvas = new StormTvCalibrationControl
        {
            Mode = startMode,
            BackgroundMode = false,
            IsDarkTheme = isDark,
        };
        root.Children.Add(_canvas);

        _titleLbl = new TextBlock
        {
            Text = $"{Title} - {StormTvCalibrationControl.GetModeLabel(startMode, isRu)}",
            Foreground = Brushes.White,
            FontWeight = FontWeight.SemiBold,
            VerticalAlignment = VerticalAlignment.Center
        };

        var prevBtn = new Button { Content = "<" };
        prevBtn.Click += (_, _) => Step(-1);
        var nextBtn = new Button { Content = ">" };
        nextBtn.Click += (_, _) => Step(1);
        var closeBtn = new Button { Content = SnesLoc.T("TvCalibCloseBtn") };
        closeBtn.Click += (_, _) => Close();

        _bgToggle = new ToggleSwitch
        {
            Content = SnesLoc.T("TvCalibUseAsBg"),
            IsChecked = initialBg,
            Foreground = Brushes.White,
            OnContent = SnesLoc.T("TvCalibOn"),
            OffContent = SnesLoc.T("TvCalibOff")
        };
        _bgToggle.IsCheckedChanged += (_, _) =>
        {
            bool active = _bgToggle.IsChecked == true;
            _onChanged(_canvas.Mode, active);
        };

        var bar = new Border
        {
            Background = new SolidColorBrush(Color.FromArgb(204, 17, 22, 34)),
            Padding = new Thickness(14, 10),
            VerticalAlignment = VerticalAlignment.Bottom,
            Child = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                Spacing = 12,
                Children = { prevBtn, _titleLbl, nextBtn, _bgToggle, closeBtn }
            }
        };
        root.Children.Add(bar);
        Content = root;

        KeyDown += (_, e) =>
        {
            if (e.Key == Key.Left) Step(-1);
            else if (e.Key == Key.Right) Step(1);
            else if (e.Key == Key.Escape) Close();
        };
    }

    private void Step(int delta)
    {
        var arr = StormTvCalibrationControl.SelectableModes;
        _modeIdx = (_modeIdx + delta + arr.Length) % arr.Length;
        string mode = arr[_modeIdx];
        _canvas.Mode = mode;
        _titleLbl.Text = $"{Title} - {StormTvCalibrationControl.GetModeLabel(mode, _isRu)}";
        _onChanged(mode, _bgToggle.IsChecked == true);
    }
}
