// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using SkiaSharp;
using StormSnes.Core.Configuration;
using StormSnes.Core.Native;

namespace StormSnes.UI.Views.Emulation;

public sealed record ButtonStylePalette(
    string DisplayName,
    SKColor DeckFill,
    SKColor DpadColor,
    SKColor ButtonAFill,
    SKColor ButtonBFill,
    SKColor ButtonXFill,
    SKColor ButtonYFill,
    SKColor TriggerFill,
    SKColor StartSelectFill,
    SKColor GlyphColor,
    SKColor GlowColor
);

public readonly record struct OverlayHitbox(StormKeyMask Key, Rect Bounds, bool IsTurbo = false);

/// <summary>
/// Per-System Overlay & Interactive Button Deck renderer using SkiaSharp for SNES-family hardware.
/// Renders A/B/X/Y diamond + L/R + Select/Start + NSS Arcade COIN/1P/INST without overlap.
/// </summary>
public static class GbcaOverlayRenderer
{
    public static ButtonStylePalette GetButtonPalette(OverlayButtonStyle style) => style switch
    {
        OverlayButtonStyle.SnesNaPurple => new("SNES NA Purple", new SKColor(42, 40, 56, 155), SKColor.Parse("#3B3F4C"), SKColor.Parse("#6D28D9"), SKColor.Parse("#6D28D9"), SKColor.Parse("#A78BFA"), SKColor.Parse("#A78BFA"), SKColor.Parse("#64748B"), SKColor.Parse("#475569"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#A78BFA")),
        OverlayButtonStyle.SfcRainbow => new("SFC Rainbow", new SKColor(38, 42, 54, 155), SKColor.Parse("#374151"), SKColor.Parse("#DC2626"), SKColor.Parse("#FACC15"), SKColor.Parse("#2563EB"), SKColor.Parse("#16A34A"), SKColor.Parse("#6B7280"), SKColor.Parse("#4B5563"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#FACC15")),
        OverlayButtonStyle.BsxBroadcast => new("BS-X Broadcast", new SKColor(15, 23, 42, 160), SKColor.Parse("#1E293B"), SKColor.Parse("#0EA5E9"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F59E0B"), SKColor.Parse("#6366F1"), SKColor.Parse("#0284C7"), SKColor.Parse("#334155"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8")),
        OverlayButtonStyle.SufamiCyan => new("Sufami Teal", new SKColor(17, 24, 39, 160), SKColor.Parse("#1F2937"), SKColor.Parse("#14B8A6"), SKColor.Parse("#2DD4BF"), SKColor.Parse("#EF4444"), SKColor.Parse("#FACC15"), SKColor.Parse("#0F766E"), SKColor.Parse("#374151"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#2DD4BF")),
        OverlayButtonStyle.NssArcade => new("NSS Arcade", new SKColor(24, 24, 27, 170), SKColor.Parse("#3F3F46"), SKColor.Parse("#EF4444"), SKColor.Parse("#F59E0B"), SKColor.Parse("#3B82F6"), SKColor.Parse("#10B981"), SKColor.Parse("#D97706"), SKColor.Parse("#52525B"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#FACC15")),
        OverlayButtonStyle.Msu1Symphony => new("MSU-1 Symphony", new SKColor(24, 14, 38, 160), SKColor.Parse("#2E1065"), SKColor.Parse("#EC4899"), SKColor.Parse("#F472B6"), SKColor.Parse("#22D3EE"), SKColor.Parse("#A855F7"), SKColor.Parse("#7E22CE"), SKColor.Parse("#4C1D95"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#EC4899")),
        OverlayButtonStyle.StormNeon => new("STORM NEON", new SKColor(14, 16, 32, 150), SKColor.Parse("#1E293B"), SKColor.Parse("#6366F1"), SKColor.Parse("#8B5CF6"), SKColor.Parse("#06B6D4"), SKColor.Parse("#22D3EE"), SKColor.Parse("#0EA5E9"), SKColor.Parse("#334155"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#22D3EE")),
        OverlayButtonStyle.MatteDark => new("Matte Dark", new SKColor(18, 20, 26, 165), SKColor.Parse("#272A35"), SKColor.Parse("#323644"), SKColor.Parse("#323644"), SKColor.Parse("#3B4052"), SKColor.Parse("#3B4052"), SKColor.Parse("#272A35"), SKColor.Parse("#1F222D"), SKColor.Parse("#E2E8F0"), SKColor.Parse("#94A3B8")),
        OverlayButtonStyle.CrystalGlass => new("Crystal Glass", new SKColor(255, 255, 255, 90), new SKColor(226, 232, 240, 135), new SKColor(56, 189, 248, 150), new SKColor(168, 85, 247, 150), new SKColor(34, 211, 238, 150), new SKColor(52, 211, 153, 150), new SKColor(203, 213, 225, 135), new SKColor(148, 163, 184, 135), SKColor.Parse("#FFFFFF"), SKColor.Parse("#38BDF8")),
        OverlayButtonStyle.Cyberpunk => new("Cyberpunk", new SKColor(16, 12, 28, 160), SKColor.Parse("#1F1A38"), SKColor.Parse("#FCEE09"), SKColor.Parse("#FF007F"), SKColor.Parse("#00F0FF"), SKColor.Parse("#A855F7"), SKColor.Parse("#00F0FF"), SKColor.Parse("#312E81"), SKColor.Parse("#0B0A10"), SKColor.Parse("#FF007F")),
        OverlayButtonStyle.Sakura => new("Sakura", new SKColor(80, 28, 52, 145), SKColor.Parse("#FBCFE8"), SKColor.Parse("#F472B6"), SKColor.Parse("#EC4899"), SKColor.Parse("#F9A8D4"), SKColor.Parse("#FB7185"), SKColor.Parse("#F9A8D4"), SKColor.Parse("#9D174D"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#F472B6")),
        OverlayButtonStyle.AmberGold => new("Amber Gold", new SKColor(34, 24, 12, 160), SKColor.Parse("#451A03"), SKColor.Parse("#F59E0B"), SKColor.Parse("#D97706"), SKColor.Parse("#FACC15"), SKColor.Parse("#FB923C"), SKColor.Parse("#B45309"), SKColor.Parse("#78350F"), SKColor.Parse("#FFFBEB"), SKColor.Parse("#FACC15")),
        _ => new("Aurora Glass", new SKColor(15, 23, 42, 155), SKColor.Parse("#1E293B"), SKColor.Parse("#06B6D4"), SKColor.Parse("#38BDF8"), SKColor.Parse("#818CF8"), SKColor.Parse("#34D399"), SKColor.Parse("#0EA5E9"), SKColor.Parse("#334155"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#22D3EE")),
    };

    public static List<OverlayHitbox> ComputeHitboxes(int width, int height, SystemOverlayProfile profile, StormPlatform platform = StormPlatform.None)
    {
        var boxes = new List<OverlayHitbox>();
        if (!profile.ShowControlsDeck || width < 120 || height < 120) return boxes;

        double s = Math.Clamp(profile.Scale, 0.5, 2.0);
        double deckH = Math.Clamp(height * 0.21 * s, 82, 165);
        double cy = height - deckH * 0.50;

        // D-Pad on left
        double dpadR = Math.Clamp(deckH * 0.34, 24, 48);
        double dpadCx = Math.Clamp(width * 0.090, dpadR + 14, 130);
        double arm = dpadR * 0.72;
        boxes.Add(new(StormKeyMask.Up, new Rect(dpadCx - arm * 0.5, cy - dpadR, arm, arm)));
        boxes.Add(new(StormKeyMask.Down, new Rect(dpadCx - arm * 0.5, cy + dpadR - arm, arm, arm)));
        boxes.Add(new(StormKeyMask.Left, new Rect(dpadCx - dpadR, cy - arm * 0.5, arm, arm)));
        boxes.Add(new(StormKeyMask.Right, new Rect(dpadCx + dpadR - arm, cy - arm * 0.5, arm, arm)));

        // SNES 4-Face Diamond: X (top), Y (left), B (bottom), A (right)
        double btnR = Math.Clamp(deckH * 0.16, 13, 24);
        double spacingFactor = Math.Clamp(profile.AbSpacingPercent, 95, 200) / 100.0;
        double dOffset = btnR * (profile.SeparateABButtons ? 1.72 : 1.55) * spacingFactor;
        double faceCx = width - Math.Clamp(width * 0.115, dOffset + btnR + 14, 160);
        double faceCy = cy;

        boxes.Add(new(StormKeyMask.X, new Rect(faceCx - btnR, faceCy - dOffset - btnR, btnR * 2, btnR * 2)));
        boxes.Add(new(StormKeyMask.B, new Rect(faceCx - btnR, faceCy + dOffset - btnR, btnR * 2, btnR * 2)));
        boxes.Add(new(StormKeyMask.Y, new Rect(faceCx - dOffset - btnR, faceCy - btnR, btnR * 2, btnR * 2)));
        boxes.Add(new(StormKeyMask.A, new Rect(faceCx + dOffset - btnR, faceCy - btnR, btnR * 2, btnR * 2)));

        double topRowY = faceCy - dOffset - btnR;
        if (profile.ShowTurboButtons)
        {
            double tR = Math.Clamp(btnR * 0.65, 10, 16);
            double ty = Math.Max(8 + tR, topRowY - tR - 8);
            boxes.Add(new(StormKeyMask.B, new Rect(faceCx - dOffset - tR, ty - tR, tR * 2, tR * 2), IsTurbo: true));
            boxes.Add(new(StormKeyMask.A, new Rect(faceCx + dOffset - tR, ty - tR, tR * 2, tR * 2), IsTurbo: true));
            topRowY = ty - tR;
        }

        // Select & Start centered near bottom (plus NSS Coin / 1P / Inst on NSS)
        double pillW = Math.Clamp(52 * s, 40, 74);
        double pillH = Math.Clamp(18 * s, 14, 22);
        double midX = width * 0.5;
        double pillY = height - pillH - 8;

        if (platform == StormPlatform.Nss)
        {
            double gap = 10;
            boxes.Add(new(StormKeyMask.Coin, new Rect(midX - pillW * 1.5 - gap, pillY, pillW, pillH)));
            boxes.Add(new(StormKeyMask.Start1p, new Rect(midX - pillW * 0.5, pillY, pillW, pillH)));
            boxes.Add(new(StormKeyMask.Inst, new Rect(midX + pillW * 0.5 + gap, pillY, pillW, pillH)));
        }
        else
        {
            boxes.Add(new(StormKeyMask.Select, new Rect(midX - pillW - 8, pillY, pillW, pillH)));
            boxes.Add(new(StormKeyMask.Start, new Rect(midX + 8, pillY, pillW, pillH)));
        }

        if (profile.ShowLR)
        {
            double trigW = Math.Clamp(64 * s, 46, 90);
            double trigH = Math.Clamp(22 * s, 16, 26);
            double trigY = Math.Max(8, Math.Min(topRowY - trigH - 6, cy - dpadR - trigH - 8));
            boxes.Add(new(StormKeyMask.L, new Rect(18, trigY, trigW, trigH)));
            boxes.Add(new(StormKeyMask.R, new Rect(width - trigW - 18, trigY, trigW, trigH)));
        }

        return boxes;
    }

    public static WriteableBitmap RenderOverlayBitmap(
        int width,
        int height,
        Rect screenRect,
        StormPlatform platform,
        SystemOverlayProfile profile,
        uint pressedMask,
        uint pressedTurboMask = 0,
        bool hideControlsDeck = false)
    {
        int w = Math.Max(64, width);
        int h = Math.Max(64, height);
        var wb = new WriteableBitmap(new PixelSize(w, h), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);

        using var locked = wb.Lock();
        var info = new SKImageInfo(w, h, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColors.Transparent);

        byte alpha = (byte)Math.Clamp((int)(profile.Opacity * 255f), 25, 255);
        var pal = GetButtonPalette(profile.ButtonStyle);

        DrawBezelOverlay(canvas, screenRect, profile.OverlayLayout, pal, alpha);

        if (profile.ShowControlsDeck && !hideControlsDeck)
        {
            var hitboxes = ComputeHitboxes(w, h, profile, platform);
            DrawButtonDeck(canvas, w, h, profile, pal, hitboxes, pressedMask, alpha, platform, pressedTurboMask);
        }

        canvas.Flush();
        return wb;
    }

    public static WriteableBitmap RenderPreviewBitmap(int width, int height, StormPlatform platform, SystemOverlayProfile profile)
    {
        var wb = new WriteableBitmap(new PixelSize(width, height), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);
        using var locked = wb.Lock();
        var info = new SKImageInfo(width, height, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColor.Parse("#0B0D16"));

        var pal = GetButtonPalette(profile.ButtonStyle);
        var screenRect = new Rect(18, 10, width - 36, height * 0.50);
        DrawBezelOverlay(canvas, screenRect, profile.OverlayLayout, pal, 240);

        if (profile.ShowControlsDeck)
        {
            var miniProfile = new SystemOverlayProfile
            {
                OverlayLayout = profile.OverlayLayout,
                ButtonStyle = profile.ButtonStyle,
                Opacity = profile.Opacity,
                Scale = 0.72f,
                ShowControlsDeck = true,
                ShowLR = profile.ShowLR,
                SeparateABButtons = profile.SeparateABButtons,
                AbSpacingPercent = profile.AbSpacingPercent
            };
            var hitboxes = ComputeHitboxes(width, height, miniProfile, platform);
            DrawButtonDeck(canvas, width, height, miniProfile, pal, hitboxes, (uint)(StormKeyMask.A | StormKeyMask.Right), 240, platform);
        }

        canvas.Flush();
        return wb;
    }

    private static void DrawBezelOverlay(SKCanvas canvas, Rect screenRect, OverlayBezelStyle style, ButtonStylePalette pal, byte alpha)
    {
        if (style == OverlayBezelStyle.None) return;

        var r = new SKRect((float)screenRect.X - 4, (float)screenRect.Y - 4, (float)screenRect.Right + 4, (float)screenRect.Bottom + 4);
        var rr = new SKRoundRect(r, 8f, 8f);

        using var stroke = new SKPaint
        {
            Style = SKPaintStyle.Stroke,
            StrokeWidth = style is OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.CyberGrid ? 2.4f : 1.5f,
            Color = (style is OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.CyberGrid ? pal.GlowColor : SKColor.Parse("#94A3B8")).WithAlpha(alpha),
            IsAntialias = true
        };
        canvas.DrawRoundRect(rr, stroke);

        if (style == OverlayBezelStyle.StormNeonDeck)
        {
            using var glow = new SKPaint
            {
                Style = SKPaintStyle.Stroke,
                StrokeWidth = 4f,
                Color = pal.GlowColor.WithAlpha((byte)(alpha / 3)),
                MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 5f),
                IsAntialias = true
            };
            canvas.DrawRoundRect(rr, glow);
        }
        else if (style == OverlayBezelStyle.CyberGrid)
        {
            using var cornerPaint = new SKPaint { Color = pal.GlowColor.WithAlpha(alpha), StrokeWidth = 3f, IsAntialias = true };
            float cl = 14f;
            canvas.DrawLine(r.Left, r.Top, r.Left + cl, r.Top, cornerPaint);
            canvas.DrawLine(r.Left, r.Top, r.Left, r.Top + cl, cornerPaint);
            canvas.DrawLine(r.Right - cl, r.Top, r.Right, r.Top, cornerPaint);
            canvas.DrawLine(r.Right, r.Top, r.Right, r.Top + cl, cornerPaint);
            canvas.DrawLine(r.Left, r.Bottom, r.Left + cl, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Left, r.Bottom - cl, r.Left, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Right - cl, r.Bottom, r.Right, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Right, r.Bottom - cl, r.Right, r.Bottom, cornerPaint);
        }
    }

    private static void DrawButtonDeck(
        SKCanvas canvas,
        int w,
        int h,
        SystemOverlayProfile profile,
        ButtonStylePalette pal,
        List<OverlayHitbox> hitboxes,
        uint pressedMask,
        byte alpha,
        StormPlatform platform,
        uint pressedTurboMask = 0)
    {
        if (profile.OverlayLayout is OverlayBezelStyle.GlassDeck or OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.RetroPlastic)
        {
            float deckH = (float)Math.Clamp(h * 0.21 * profile.Scale, 68, 160);
            var deckRect = new SKRect(10, h - deckH - 4, w - 10, h - 4);
            var deckColor = pal.DeckFill.WithAlpha((byte)Math.Clamp((int)(pal.DeckFill.Alpha * (alpha / 255f)), 25, 210));
            using var deckPaint = new SKPaint { Color = deckColor, IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(deckRect, 14f), deckPaint);

            using var rim = new SKPaint
            {
                Style = SKPaintStyle.Stroke,
                StrokeWidth = 1.2f,
                Color = pal.GlowColor.WithAlpha((byte)(alpha * 0.45)),
                IsAntialias = true
            };
            canvas.DrawRoundRect(new SKRoundRect(deckRect, 14f), rim);
        }

        foreach (var box in hitboxes)
        {
            var r = new SKRect((float)box.Bounds.X, (float)box.Bounds.Y, (float)box.Bounds.Right, (float)box.Bounds.Bottom);
            if (box.IsTurbo)
            {
                bool tPressed = (pressedTurboMask & (uint)box.Key) != 0;
                SKColor tFill = tPressed ? pal.GlowColor : SKColor.Parse("#D97706");
                string tLabel = box.Key == StormKeyMask.A ? "TA" : "TB";
                DrawRoundButton(canvas, r.MidX, r.MidY, r.Width * 0.46f, tFill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), tLabel, tPressed, pal.GlowColor);
                continue;
            }

            bool pressed = (pressedMask & (uint)box.Key) != 0;

            if (box.Key is StormKeyMask.A or StormKeyMask.B or StormKeyMask.X or StormKeyMask.Y)
            {
                SKColor fill = box.Key switch
                {
                    StormKeyMask.A => pal.ButtonAFill,
                    StormKeyMask.B => pal.ButtonBFill,
                    StormKeyMask.X => pal.ButtonXFill,
                    _ => pal.ButtonYFill,
                };
                if (pressed) fill = pal.GlowColor;
                string label = box.Key switch
                {
                    StormKeyMask.A => "A",
                    StormKeyMask.B => "B",
                    StormKeyMask.X => "X",
                    _ => "Y",
                };
                DrawRoundButton(canvas, r.MidX, r.MidY, r.Width * 0.46f, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else if (box.Key is StormKeyMask.Start or StormKeyMask.Select or StormKeyMask.Coin or StormKeyMask.Start1p or StormKeyMask.Inst)
            {
                SKColor fill = pressed ? pal.GlowColor : pal.StartSelectFill;
                string label = box.Key switch
                {
                    StormKeyMask.Start => "START",
                    StormKeyMask.Coin => "COIN",
                    StormKeyMask.Start1p => "1P",
                    StormKeyMask.Inst => "INST",
                    _ => "SELECT",
                };
                DrawPillButton(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else if (box.Key is StormKeyMask.L or StormKeyMask.R)
            {
                SKColor fill = pressed ? pal.GlowColor : pal.TriggerFill;
                string label = box.Key == StormKeyMask.L ? "L" : "R";
                DrawPillButton(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else
            {
                SKColor fill = pressed ? pal.GlowColor : pal.DpadColor;
                string arrow = box.Key switch
                {
                    StormKeyMask.Up => "^",
                    StormKeyMask.Down => "v",
                    StormKeyMask.Left => "<",
                    _ => ">",
                };
                DrawDpadSegment(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), arrow, pressed);
            }
        }
    }

    private static void DrawRoundButton(SKCanvas canvas, float cx, float cy, float radius, SKColor fill, SKColor glyphCol, string text, bool pressed, SKColor glow)
    {
        if (pressed)
        {
            using var gp = new SKPaint { Color = glow.WithAlpha(160), MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 6f), IsAntialias = true };
            canvas.DrawCircle(cx, cy, radius + 3f, gp);
        }
        using (var p = new SKPaint
        {
            Shader = SKShader.CreateRadialGradient(new SKPoint(cx - radius * 0.25f, cy - radius * 0.25f), radius * 1.3f, [fill, new SKColor((byte)(fill.Red * 0.65), (byte)(fill.Green * 0.65), (byte)(fill.Blue * 0.65), fill.Alpha)], SKShaderTileMode.Clamp),
            IsAntialias = true
        })
        {
            canvas.DrawCircle(cx, cy, radius, p);
        }
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 1.4f, Color = new SKColor(255, 255, 255, 140), IsAntialias = true };
        canvas.DrawCircle(cx, cy, radius, border);

        using var tf = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Max(10f, radius * 0.92f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = cy - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(text, cx, textY, SKTextAlign.Center, font, tp);
    }

    private static void DrawPillButton(SKCanvas canvas, SKRect rect, SKColor fill, SKColor glyphCol, string text, bool pressed, SKColor glow)
    {
        if (pressed)
        {
            using var gp = new SKPaint { Color = glow.WithAlpha(150), MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 5f), IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), gp);
        }
        using var p = new SKPaint { Color = fill, IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), p);
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 1.1f, Color = new SKColor(255, 255, 255, 130), IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), border);

        using var tf = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Clamp(rect.Height * 0.56f, 8.5f, 12f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = rect.MidY - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(text, rect.MidX, textY, SKTextAlign.Center, font, tp);
    }

    private static void DrawDpadSegment(SKCanvas canvas, SKRect rect, SKColor fill, SKColor glyphCol, string arrow, bool pressed)
    {
        using var p = new SKPaint { Color = fill, IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, 5f), p);
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = pressed ? 1.6f : 1.0f, Color = new SKColor(255, 255, 255, 110), IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, 5f), border);

        using var tf = SKTypeface.FromFamilyName("Consolas", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Clamp(rect.Height * 0.56f, 9f, 13f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = rect.MidY - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(arrow, rect.MidX, textY, SKTextAlign.Center, font, tp);
    }
}
