package com.stormsnes.emulator.ui.emulator.skin

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.emulator.overlay.BezelCutoutSpec
import kotlin.math.roundToInt

internal data class BezelSystemThemeColors(
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val shellTint: Color,
    val stripeA: Color,
    val stripeB: Color,
)

internal fun bezelThemeFor(system: ConsoleSystem): BezelSystemThemeColors = when (system) {
    ConsoleSystem.SNES -> BezelSystemThemeColors(
        primary = Color(0xFFD5D3CE),
        secondary = Color(0xFF231F2C),
        accent = Color(0xFF7C3AED),
        shellTint = Color(0xFF6D28D9),
        stripeA = Color(0xFF7C3AED),
        stripeB = Color(0xFFC4B5FD),
    )
    ConsoleSystem.SFC -> BezelSystemThemeColors(
        primary = Color(0xFFD6D4CE),
        secondary = Color(0xFF1E2028),
        accent = Color(0xFFEF4444),
        shellTint = Color(0xFF525661),
        stripeA = Color(0xFFEF4444),
        stripeB = Color(0xFF22C55E),
    )
    ConsoleSystem.SATELLAVIEW -> BezelSystemThemeColors(
        primary = Color(0xFF2E3548),
        secondary = Color(0xFF101521),
        accent = Color(0xFF38BDF8),
        shellTint = Color(0xFF1D4ED8),
        stripeA = Color(0xFF38BDF8),
        stripeB = Color(0xFFF59E0B),
    )
    ConsoleSystem.SUFAMI_TURBO -> BezelSystemThemeColors(
        primary = Color(0xFF06B6D4),
        secondary = Color(0xFF111C24),
        accent = Color(0xFFFACC15),
        shellTint = Color(0xFF0E7490),
        stripeA = Color(0xFF06B6D4),
        stripeB = Color(0xFFEF4444),
    )
    ConsoleSystem.NSS -> BezelSystemThemeColors(
        primary = Color(0xFF2B303C),
        secondary = Color(0xFF0C0E13),
        accent = Color(0xFFFACC15),
        shellTint = Color(0xFFEF4444),
        stripeA = Color(0xFFFACC15),
        stripeB = Color(0xFFEF4444),
    )
    ConsoleSystem.MSU1 -> BezelSystemThemeColors(
        primary = Color(0xFF1E2028),
        secondary = Color(0xFF08090D),
        accent = Color(0xFF00E5FF),
        shellTint = Color(0xFFA855F7),
        stripeA = Color(0xFF00E5FF),
        stripeB = Color(0xFFA855F7),
    )
}

internal fun DrawScope.drawStudioImageBezelFrame(
    bmp: ImageBitmap,
    cw: Int,
    ch: Int,
    screenRect: Rect,
    dim: Float,
    cutout: BezelCutoutSpec? = null,
) {
    val bw = bmp.width.coerceAtLeast(4)
    val bh = bmp.height.coerceAtLeast(4)
    val isLandscape = cw >= ch
    if (isLandscape && bw >= bh) {
        drawRect(color = Color(0xFF06080E).copy(alpha = dim), size = Size(cw.toFloat(), ch.toFloat()))
        val cutL = (cutout?.left ?: 0.1589f).coerceIn(0.02f, 0.45f)
        val cutR = (cutout?.right ?: 0.8411f).coerceIn(0.55f, 0.98f)
        val cutT = (cutout?.top ?: 0.0454f).coerceIn(0.0f, 0.30f)
        val cutB = (cutout?.bottom ?: 0.9546f).coerceIn(0.70f, 1.0f)

        val srcCutLeft = (bw * cutL).roundToInt().coerceIn(8, bw / 2 - 4)
        val srcCutRight = (bw * cutR).roundToInt().coerceIn(bw / 2 + 4, bw - 8)
        val srcCutTop = (bh * cutT).roundToInt().coerceIn(0, bh / 2 - 4)
        val srcCutBot = (bh * cutB).roundToInt().coerceIn(bh / 2 + 4, bh)

        val dstLeftW = screenRect.left.roundToInt().coerceIn(0, cw)
        val dstRightX = screenRect.right.roundToInt().coerceIn(dstLeftW, cw)
        val dstRightW = (cw - dstRightX).coerceAtLeast(0)
        val dstTopH = screenRect.top.roundToInt().coerceIn(0, ch)
        val dstBotY = screenRect.bottom.roundToInt().coerceIn(dstTopH, ch)
        val dstBotH = (ch - dstBotY).coerceAtLeast(0)
        val midDstW = (dstRightX - dstLeftW).coerceAtLeast(0)
        val midSrcW = (srcCutRight - srcCutLeft).coerceAtLeast(1)

        if (dstLeftW > 0) {
            drawImage(bmp, IntOffset.Zero, IntSize(srcCutLeft, bh), IntOffset.Zero, IntSize(dstLeftW, ch), alpha = dim)
        }
        if (dstRightW > 0) {
            drawImage(bmp, IntOffset(srcCutRight, 0), IntSize((bw - srcCutRight).coerceAtLeast(1), bh), IntOffset(dstRightX, 0), IntSize(dstRightW, ch), alpha = dim)
        }
        if (midDstW > 0 && dstTopH > 0 && srcCutTop > 0) {
            drawImage(bmp, IntOffset(srcCutLeft, 0), IntSize(midSrcW, srcCutTop), IntOffset(dstLeftW, 0), IntSize(midDstW, dstTopH), alpha = dim)
        }
        if (midDstW > 0 && dstBotH > 0 && bh - srcCutBot > 0) {
            drawImage(bmp, IntOffset(srcCutLeft, srcCutBot), IntSize(midSrcW, (bh - srcCutBot).coerceAtLeast(1)), IntOffset(dstLeftW, dstBotY), IntSize(midDstW, dstBotH), alpha = dim)
        }
    } else if (!isLandscape && bh >= bw) {
        val cutL = (cutout?.portraitLeft ?: 0.0602f).coerceIn(0.01f, 0.30f)
        val cutR = (cutout?.portraitRight ?: 0.9398f).coerceIn(0.70f, 0.99f)
        val cutT = (cutout?.portraitTop ?: 0.1917f).coerceIn(0.02f, 0.45f)
        val cutB = (cutout?.portraitBottom ?: 0.4883f).coerceIn(0.35f, 0.85f)

        val srcCutLeft = (bw * cutL).roundToInt().coerceIn(4, bw / 2 - 4)
        val srcCutRight = (bw * cutR).roundToInt().coerceIn(bw / 2 + 4, bw - 4)
        val srcCutTop = (bh * cutT).roundToInt().coerceIn(8, bh / 2)
        val srcCutBot = (bh * cutB).roundToInt().coerceIn(srcCutTop + 4, bh - 8)

        val dstTopH = screenRect.top.roundToInt().coerceIn(0, ch)
        val dstBotY = screenRect.bottom.roundToInt().coerceIn(dstTopH, ch)
        val dstBotH = (ch - dstBotY).coerceAtLeast(0)
        val dstLeftW = screenRect.left.roundToInt().coerceIn(0, cw)
        val dstRightX = screenRect.right.roundToInt().coerceIn(dstLeftW, cw)
        val dstRightW = (cw - dstRightX).coerceAtLeast(0)
        val midDstH = (dstBotY - dstTopH).coerceAtLeast(0)
        val midSrcH = (srcCutBot - srcCutTop).coerceAtLeast(1)

        if (dstTopH > 0) {
            drawImage(bmp, IntOffset.Zero, IntSize(bw, srcCutTop), IntOffset.Zero, IntSize(cw, dstTopH), alpha = dim)
        }
        if (dstBotH > 0) {
            drawImage(bmp, IntOffset(0, srcCutBot), IntSize(bw, (bh - srcCutBot).coerceAtLeast(1)), IntOffset(0, dstBotY), IntSize(cw, dstBotH), alpha = dim)
        }
        if (midDstH > 0 && dstLeftW > 0) {
            drawImage(bmp, IntOffset(0, srcCutTop), IntSize(srcCutLeft, midSrcH), IntOffset(0, dstTopH), IntSize(dstLeftW, midDstH), alpha = dim)
        }
        if (midDstH > 0 && dstRightW > 0) {
            drawImage(bmp, IntOffset(srcCutRight, srcCutTop), IntSize((bw - srcCutRight).coerceAtLeast(1), midSrcH), IntOffset(dstRightX, dstTopH), IntSize(dstRightW, midDstH), alpha = dim)
        }
    } else {
        drawAdaptiveCustomPngBezel(bmp, cw, ch, screenRect, dim)
    }
}

private fun DrawScope.drawAdaptiveCustomPngBezel(bmp: ImageBitmap, cw: Int, ch: Int, screenRect: Rect, dim: Float) {
    val isLandscape = cw >= ch
    if (isLandscape || bmp.height >= bmp.width) {
        drawImage(bmp, IntOffset.Zero, IntSize(bmp.width, bmp.height), IntOffset.Zero, IntSize(cw, ch), alpha = dim)
    } else {
        val stripW = (bmp.width * 0.22f).roundToInt().coerceIn(32, bmp.width / 2)
        val topH = screenRect.top.roundToInt().coerceAtLeast(32)
        val botY = screenRect.bottom.roundToInt().coerceIn(topH, ch)
        val botH = (ch - botY).coerceAtLeast(32)
        drawRect(Color(0xFF0A0D16), size = Size(cw.toFloat(), ch.toFloat()), alpha = dim)
        drawImage(bmp, IntOffset.Zero, IntSize(stripW, bmp.height), IntOffset.Zero, IntSize(cw, topH), alpha = dim)
        drawImage(bmp, IntOffset(bmp.width - stripW, 0), IntSize(stripW, bmp.height), IntOffset(0, botY), IntSize(cw, botH), alpha = dim)
    }
}

internal fun DrawScope.drawBezelInnerFrame(screenRect: Rect, theme: BezelSystemThemeColors, dim: Float) {
    val rimPad = 6f
    val outer = Rect(
        left = (screenRect.left - rimPad).coerceAtLeast(0f),
        top = (screenRect.top - rimPad).coerceAtLeast(0f),
        right = (screenRect.right + rimPad).coerceAtMost(size.width),
        bottom = (screenRect.bottom + rimPad).coerceAtMost(size.height),
    )
    drawRoundRect(
        color = Color(0xFF07090F).copy(alpha = 0.94f * dim),
        topLeft = Offset(outer.left, outer.top),
        size = Size(outer.width, outer.height),
        cornerRadius = CornerRadius(9f, 9f),
        style = Stroke(width = 7f),
    )
    drawRoundRect(
        color = theme.accent.copy(alpha = 0.35f * dim),
        topLeft = Offset(screenRect.left - 1f, screenRect.top - 1f),
        size = Size(screenRect.width + 2f, screenRect.height + 2f),
        cornerRadius = CornerRadius(5f, 5f),
        style = Stroke(width = 1.6f),
    )
}

internal fun DrawScope.drawProceduralBezelArtwork(
    w: Float,
    h: Float,
    screenRect: Rect,
    system: ConsoleSystem,
    style: SystemBezelStyle,
    dim: Float,
) {
    val theme = bezelThemeFor(system)
    val isLandscape = w >= h
    fun Color.d(a: Float = 1f): Color = copy(alpha = (alpha * a * dim).coerceIn(0f, 1f))

    val bgTop = when (style) {
        SystemBezelStyle.MUSEUM_DARK -> Color(0xFF11141C)
        SystemBezelStyle.CYBER_ARCADE -> Color(0xFF060916)
        SystemBezelStyle.RETRO_MAGAZINE -> theme.secondary.copy(alpha = 0.95f)
        else -> Color(0xFF0B0E17)
    }
    val bgBot = when (style) {
        SystemBezelStyle.MUSEUM_DARK -> Color(0xFF191E28)
        SystemBezelStyle.CYBER_ARCADE -> Color(0xFF100A26)
        else -> theme.secondary
    }
    drawRect(brush = Brush.verticalGradient(listOf(bgTop.d(), bgBot.d())), size = Size(w, h))

    if (isLandscape) {
        val leftW = screenRect.left.coerceAtLeast(0f)
        val rightX = screenRect.right.coerceAtMost(w)
        val rightW = (w - rightX).coerceAtLeast(0f)
        if (leftW > 8f) {
            drawPillarDecor(Offset.Zero, Size(leftW, h), isLeft = true, theme = theme, style = style, dim = dim)
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.d(0.70f)), startX = (leftW - 18f).coerceAtLeast(0f), endX = leftW),
                topLeft = Offset((leftW - 18f).coerceAtLeast(0f), 0f),
                size = Size(minOf(18f, leftW), h),
            )
        }
        if (rightW > 8f) {
            drawPillarDecor(Offset(rightX, 0f), Size(rightW, h), isLeft = false, theme = theme, style = style, dim = dim)
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Black.d(0.70f), Color.Transparent), startX = rightX, endX = (rightX + 18f).coerceAtMost(w)),
                topLeft = Offset(rightX, 0f),
                size = Size(minOf(18f, rightW), h),
            )
        }
    } else {
        drawPortraitBezelDecor(w, h, screenRect.top.coerceAtLeast(0f), screenRect.bottom.coerceAtMost(h), (h - screenRect.bottom).coerceAtLeast(0f), theme, style, dim)
    }
}

private fun DrawScope.drawPillarDecor(origin: Offset, area: Size, isLeft: Boolean, theme: BezelSystemThemeColors, style: SystemBezelStyle, dim: Float) {
    fun Color.d(a: Float = 1f): Color = copy(alpha = (alpha * a * dim).coerceIn(0f, 1f))
    val px = origin.x; val pw = area.width; val ph = area.height
    when (style) {
        SystemBezelStyle.HARDWARE_ART -> {
            drawRect(Brush.linearGradient(listOf(theme.shellTint.d(0.92f), theme.secondary.d(0.98f)), Offset(px, 0f), Offset(px + pw, ph)), origin, area)
            val artCx = px + pw * (if (isLeft) 0.34f else 0.66f); val artCy = ph * 0.54f
            val cardW = pw * 0.85f; val cardH = ph * 0.68f
            rotate(degrees = if (isLeft) -16f else 14f, pivot = Offset(artCx, artCy)) {
                drawRoundRect(Brush.verticalGradient(listOf(theme.primary.d(0.95f), theme.shellTint.d(0.85f))), Offset(artCx - cardW / 2f, artCy - cardH / 2f), Size(cardW, cardH), CornerRadius(24f, 24f))
                drawRoundRect(Color.White.d(0.22f), Offset(artCx - cardW / 2f, artCy - cardH / 2f), Size(cardW, cardH), CornerRadius(24f, 24f), style = Stroke(2.5f))
            }
        }
        SystemBezelStyle.CLASSIC_CARTRIDGE -> {
            drawRect(theme.secondary.d(0.95f), origin, area)
            drawRoundRect(theme.primary.d(0.28f), Offset(px + pw * 0.14f, ph * 0.15f), Size(pw * 0.72f, ph * 0.70f), CornerRadius(14f, 14f))
            drawLine(theme.accent.d(0.80f), Offset(px + pw * 0.14f, ph * 0.24f), Offset(px + pw * 0.86f, ph * 0.24f), 4f)
        }
        SystemBezelStyle.SUPER_BORDER -> {
            drawRect(Brush.verticalGradient(listOf(theme.shellTint.d(0.75f), theme.secondary.d())), origin, area)
            drawRect(theme.stripeA.d(0.50f), Offset(if (isLeft) px + pw - 8f else px, 0f), Size(8f, ph))
        }
        SystemBezelStyle.CYBER_ARCADE -> {
            val beamX = if (isLeft) px + pw - 10f else px + 10f
            drawLine(theme.stripeA.d(0.95f), Offset(beamX, 0f), Offset(beamX, ph), strokeWidth = 5f)
            drawLine(theme.stripeB.d(0.85f), Offset(beamX + (if (isLeft) -14f else 14f), 0f), Offset(beamX + (if (isLeft) -14f else 14f), ph), strokeWidth = 2.5f)
            for (i in 0..8) {
                val yy = ph * (0.1f + i * 0.1f)
                drawLine(theme.accent.d(0.20f), Offset(px, yy), Offset(px + pw, yy + (if (isLeft) 28f else -28f)), strokeWidth = 1.5f)
            }
        }
        SystemBezelStyle.MUSEUM_DARK -> {
            for (i in 0..16) drawLine(Color.White.d(0.03f), Offset(px, ph * (i / 16f)), Offset(px + pw, ph * (i / 16f)), 1f)
            val lineX = if (isLeft) px + pw - 16f else px + 16f
            drawLine(theme.accent.d(0.28f), Offset(lineX, ph * 0.15f), Offset(lineX, ph * 0.85f), 2f)
        }
        SystemBezelStyle.RETRO_MAGAZINE -> {
            drawRect(theme.stripeA.d(0.22f), Offset(px, ph * 0.14f), Size(pw, ph * 0.16f))
            drawRect(theme.stripeB.d(0.28f), Offset(px, ph * 0.68f), Size(pw, ph * 0.16f))
            drawCircle(theme.accent.d(0.85f), minOf(pw, ph) * 0.24f, Offset(px + pw * 0.5f, ph * 0.48f), style = Stroke(6f))
        }
        SystemBezelStyle.NONE, SystemBezelStyle.CUSTOM -> Unit
    }
}

private fun DrawScope.drawPortraitBezelDecor(w: Float, h: Float, topH: Float, botY: Float, botH: Float, theme: BezelSystemThemeColors, style: SystemBezelStyle, dim: Float) {
    fun Color.d(a: Float = 1f): Color = copy(alpha = (alpha * a * dim).coerceIn(0f, 1f))
    if (topH > 20f) {
        drawRect(Brush.horizontalGradient(listOf(theme.secondary.d(), theme.shellTint.d(0.85f), theme.secondary.d())), Offset.Zero, Size(w, topH))
        drawRect(Brush.horizontalGradient(listOf(theme.stripeA.d(), theme.accent.d(), theme.stripeB.d())), Offset(0f, (topH - 5f).coerceAtLeast(0f)), Size(w, 5f))
    }
    if (botH > 24f) {
        drawRect(Brush.verticalGradient(listOf(theme.secondary.d(0.95f), Color(0xFF06080F).d())), Offset(0f, botY), Size(w, botH))
        if (style == SystemBezelStyle.CYBER_ARCADE || style == SystemBezelStyle.RETRO_MAGAZINE) {
            drawLine(theme.accent.d(0.35f), Offset(0f, botY + 12f), Offset(w, botY + 12f), 2f)
        } else {
            for (i in 0..4) {
                val sx = w * 0.44f + i * 14f
                drawLine(Color.Black.d(0.45f), Offset(sx, h - 28f), Offset(sx + 5f, h - 14f), 3f)
            }
        }
    }
}
