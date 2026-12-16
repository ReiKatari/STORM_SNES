package com.stormsnes.emulator.ui.emulator.skin

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal enum class HardwareShellForm {
    SNES_NA,
    SFC_RAINBOW,
    SNES_JR,
    SATELLAVIEW,
    SUFAMI_TURBO,
    NSS_ARCADE,
    MSU1_HIFI,
    AURORA,
}

internal data class SkinColors(
    val bodyTop: Color,
    val bodyBottom: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val accent: Color,
    val secondaryTrim: Color,
    val powerLed: Color,
    val form: HardwareShellForm,
    val translucent: Boolean = false,
    val metallic: Boolean = false,
)

internal fun DrawScope.drawSnesHardwareChassis(
    w: Float,
    h: Float,
    screenRect: Rect,
    p: SkinColors,
    dim: Float,
) {
    drawRect(
        brush = Brush.verticalGradient(listOf(p.bodyTop.scaleRgb(dim), p.bodyBottom.scaleRgb(dim))),
        size = Size(w, h),
    )
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (p.metallic) 0.28f else 0.14f) * dim),
                Color.Transparent,
                Color.Black.copy(alpha = 0.24f),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        size = Size(w, h),
    )

    if (p.metallic) {
        val bandCount = 26
        for (i in 0 until bandCount) {
            val y = (h / bandCount) * i
            val alpha = if (i % 3 == 0) 0.055f else 0.025f
            drawLine(
                color = Color.White.copy(alpha = alpha * dim),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.4f,
            )
        }
    }

    if (p.translucent) {
        drawTranslucentPcbInternals(w, h, screenRect, dim)
    }

    val edgeInset = (minOf(w, h) * 0.018f).coerceIn(4f, 12f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.32f * dim), Color.Black.copy(alpha = 0.36f)),
        ),
        topLeft = Offset(edgeInset, edgeInset),
        size = Size(w - edgeInset * 2f, h - edgeInset * 2f),
        cornerRadius = CornerRadius(24f, 24f),
        style = Stroke(width = 2.4f),
    )

    val padX = (screenRect.width * 0.095f).coerceIn(14f, 44f)
    val padTop = (screenRect.height * 0.11f).coerceIn(14f, 36f)
    val padBot = (screenRect.height * 0.16f).coerceIn(18f, 50f)
    val bezelRect = Rect(
        left = (screenRect.left - padX).coerceAtLeast(6f),
        top = (screenRect.top - padTop).coerceAtLeast(6f),
        right = (screenRect.right + padX).coerceAtMost(w - 6f),
        bottom = (screenRect.bottom + padBot).coerceAtMost(h - 6f),
    )

    when (p.form) {
        HardwareShellForm.SNES_NA -> drawSnesNaBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SFC_RAINBOW -> drawSfcRainbowBodySculpting(w, h, bezelRect, dim)
        HardwareShellForm.SNES_JR -> drawSnesJrBodySculpting(w, h, p, dim)
        HardwareShellForm.SATELLAVIEW -> drawSatellaviewBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SUFAMI_TURBO -> drawSufamiTurboBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.NSS_ARCADE -> drawNssArcadeBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.MSU1_HIFI -> drawMsu1HiFiBodySculpting(w, h, p, dim)
        HardwareShellForm.AURORA -> drawAuroraPlasmaAccents(w, h, p, dim)
    }

    val lensRadius = when (p.form) {
        HardwareShellForm.SNES_NA, HardwareShellForm.NSS_ARCADE -> 12f
        HardwareShellForm.SFC_RAINBOW, HardwareShellForm.SNES_JR -> 22f
        else -> 16f
    }
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(bezelRect.left - 2f, bezelRect.top - 1f),
        size = Size(bezelRect.width + 4f, bezelRect.height + 5f),
        cornerRadius = CornerRadius(lensRadius + 2f, lensRadius + 2f),
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(p.bezelInner.scaleRgb(dim * 1.15f), p.bezelInner.scaleRgb(dim * 0.85f)),
            startY = bezelRect.top,
            endY = bezelRect.bottom,
        ),
        topLeft = Offset(bezelRect.left, bezelRect.top),
        size = Size(bezelRect.width, bezelRect.height),
        cornerRadius = CornerRadius(lensRadius, lensRadius),
    )
    val glintPath = Path().apply {
        moveTo(bezelRect.left + lensRadius, bezelRect.top)
        lineTo(bezelRect.left + bezelRect.width * 0.45f, bezelRect.top)
        lineTo(bezelRect.left + bezelRect.width * 0.16f, bezelRect.bottom)
        lineTo(bezelRect.left, bezelRect.bottom - lensRadius)
        close()
    }
    drawPath(glintPath, color = Color.White.copy(alpha = 0.045f * dim))

    when (p.form) {
        HardwareShellForm.AURORA, HardwareShellForm.MSU1_HIFI -> drawRoundRect(
            brush = Brush.horizontalGradient(listOf(p.accent.copy(alpha = 0.9f * dim), p.secondaryTrim.copy(alpha = 0.9f * dim))),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 3f),
        )
        HardwareShellForm.SNES_NA -> drawRoundRect(
            color = p.bezelOuter.copy(alpha = 0.82f * dim),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 2.8f),
        )
        else -> drawRoundRect(
            color = p.bezelOuter.copy(alpha = 0.68f * dim),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 2.2f),
        )
    }

    drawSnesLensDetails(bezelRect, screenRect, padX, padBot, p, dim)
}

private fun DrawScope.drawTranslucentPcbInternals(w: Float, h: Float, screenRect: Rect, dim: Float) {
    val traceCol = Color(0xFFD4AF37).copy(alpha = 0.16f * dim)
    val pcbDark = Color(0xFF0A241A).copy(alpha = 0.22f * dim)
    val chipCol = Color(0xFF090B10).copy(alpha = 0.30f * dim)

    val pcbTop = (screenRect.bottom + 24f).coerceAtMost(h * 0.70f)
    drawRoundRect(
        color = pcbDark,
        topLeft = Offset(w * 0.06f, pcbTop),
        size = Size(w * 0.88f, (h - pcbTop - 16f).coerceAtLeast(24f)),
        cornerRadius = CornerRadius(14f, 14f),
    )

    val chipSize = minOf(w, h) * 0.13f
    val chipX = w * 0.44f
    val chipY = (pcbTop + 26f).coerceAtMost(h - chipSize - 24f)
    if (chipY > screenRect.bottom + 12f) {
        drawRoundRect(chipCol, Offset(chipX, chipY), Size(chipSize, chipSize), CornerRadius(4f, 4f))
        val pinStep = chipSize / 6f
        for (i in 1..5) {
            drawLine(traceCol, Offset(chipX - 5f, chipY + i * pinStep), Offset(chipX, chipY + i * pinStep), 1.4f)
            drawLine(traceCol, Offset(chipX + chipSize, chipY + i * pinStep), Offset(chipX + chipSize + 5f, chipY + i * pinStep), 1.4f)
        }
    }

    for (i in 0..6) {
        val y = h * (0.12f + i * 0.12f)
        drawLine(traceCol, Offset(w * 0.04f, y), Offset(w * 0.18f, y), 1.8f)
        drawCircle(traceCol, radius = 2.6f, center = Offset(w * 0.18f, y))
        drawLine(traceCol, Offset(w * 0.82f, y), Offset(w * 0.96f, y), 1.8f)
        drawCircle(traceCol, radius = 2.6f, center = Offset(w * 0.82f, y))
    }
}

private fun DrawScope.drawSnesNaBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    val ridgeY = (bezelRect.top * 0.46f).coerceIn(8f, 22f)
    drawLine(p.bezelOuter.copy(alpha = 0.55f * dim), Offset(w * 0.08f, ridgeY), Offset(w * 0.92f, ridgeY), 4f)
    drawLine(Color.Black.copy(alpha = 0.30f), Offset(w * 0.08f, ridgeY + 3f), Offset(w * 0.92f, ridgeY + 3f), 1.8f)
    val deckY = h - minOf(w, h) * 0.075f
    drawRoundRect(
        color = p.bezelOuter.copy(alpha = 0.25f * dim),
        topLeft = Offset(w * 0.12f, deckY),
        size = Size(w * 0.76f, minOf(w, h) * 0.055f),
        cornerRadius = CornerRadius(6f, 6f),
    )
}

private fun DrawScope.drawSfcRainbowBodySculpting(w: Float, h: Float, bezelRect: Rect, dim: Float) {
    val barY = (bezelRect.top * 0.45f).coerceIn(8f, 20f)
    val segW = (w * 0.09f).coerceIn(14f, 32f)
    val startX = w / 2f - segW * 2f
    val sfcCols = listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF3B82F6))
    sfcCols.forEachIndexed { idx, col ->
        drawRoundRect(
            color = col.copy(alpha = 0.78f * dim),
            topLeft = Offset(startX + idx * (segW + 2f), barY - 2.5f),
            size = Size(segW - 2f, 5f),
            cornerRadius = CornerRadius(3f, 3f),
        )
    }
    drawLine(Color.Black.copy(alpha = 0.24f), Offset(w * 0.10f, h - 18f), Offset(w * 0.90f, h - 18f), 2f)
}

private fun DrawScope.drawSnesJrBodySculpting(w: Float, h: Float, p: SkinColors, dim: Float) {
    val inset = (minOf(w, h) * 0.045f).coerceIn(10f, 22f)
    drawRoundRect(
        color = p.accent.copy(alpha = 0.24f * dim),
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(32f, 32f),
        style = Stroke(width = 2f),
    )
}

private fun DrawScope.drawSatellaviewBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    val railY = (bezelRect.top * 0.45f).coerceIn(8f, 20f)
    drawLine(p.accent.copy(alpha = 0.50f * dim), Offset(w * 0.14f, railY), Offset(w * 0.86f, railY), 2.5f)
    for (i in 0 until 5) {
        val cx = w * 0.82f + i * 7f
        drawCircle(p.accent.copy(alpha = (0.35f + i * 0.12f) * dim), 2.2f, Offset(cx, h - 16f))
    }
}

private fun DrawScope.drawSufamiTurboBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    val slotW = (w * 0.22f).coerceIn(32f, 92f)
    val slotY = (bezelRect.top * 0.22f).coerceIn(4f, 12f)
    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(w * 0.24f, slotY), Size(slotW, 8f), CornerRadius(3f, 3f))
    drawRoundRect(p.secondaryTrim.copy(alpha = 0.45f * dim), Offset(w * 0.54f, slotY), Size(slotW, 8f), CornerRadius(3f, 3f))
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(w * 0.12f, h - 14f), Size(w * 0.76f, 6f), CornerRadius(3f, 3f))
}

private fun DrawScope.drawNssArcadeBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    drawLine(p.accent.copy(alpha = 0.65f * dim), Offset(w * 0.06f, 10f), Offset(w * 0.94f, 10f), 3f)
    drawLine(p.secondaryTrim.copy(alpha = 0.50f * dim), Offset(w * 0.06f, h - 10f), Offset(w * 0.94f, h - 10f), 3f)
    val grilleX = bezelRect.left * 0.45f
    if (grilleX > 8f) {
        for (i in -2..2) {
            drawLine(Color.Black.copy(alpha = 0.40f), Offset(grilleX - 6f, h * 0.5f + i * 9f), Offset(grilleX + 6f, h * 0.5f + i * 9f), 2.2f)
        }
    }
}

private fun DrawScope.drawMsu1HiFiBodySculpting(w: Float, h: Float, p: SkinColors, dim: Float) {
    val barCount = 10
    val startX = w * 0.30f
    val step = (w * 0.40f) / barCount
    for (i in 0 until barCount) {
        val bh = (6f + ((i * 5) % 9)).toFloat()
        drawRoundRect(
            color = (if (i % 2 == 0) p.accent else p.secondaryTrim).copy(alpha = 0.55f * dim),
            topLeft = Offset(startX + i * step, h - 6f - bh),
            size = Size(step * 0.6f, bh),
            cornerRadius = CornerRadius(2f, 2f),
        )
    }
}

private fun DrawScope.drawAuroraPlasmaAccents(w: Float, h: Float, p: SkinColors, dim: Float) {
    drawLine(
        brush = Brush.verticalGradient(listOf(Color.Transparent, p.accent.copy(alpha = 0.8f * dim), Color.Transparent)),
        start = Offset(3f, h * 0.10f),
        end = Offset(3f, h * 0.90f),
        strokeWidth = 3.5f,
    )
    drawLine(
        brush = Brush.verticalGradient(listOf(Color.Transparent, p.secondaryTrim.copy(alpha = 0.8f * dim), Color.Transparent)),
        start = Offset(w - 3f, h * 0.10f),
        end = Offset(w - 3f, h * 0.90f),
        strokeWidth = 3.5f,
    )
}

private fun DrawScope.drawSnesLensDetails(
    bezelRect: Rect,
    screenRect: Rect,
    padX: Float,
    padBot: Float,
    p: SkinColors,
    dim: Float,
) {
    val ledCenter = Offset(bezelRect.left + padX * 0.45f, screenRect.top + screenRect.height * 0.28f)
    drawCircle(p.powerLed.copy(alpha = 0.34f), 9.5f, ledCenter)
    drawCircle(p.powerLed, 4.2f, ledCenter)
    drawCircle(Color.White.copy(alpha = 0.65f), 1.4f, Offset(ledCenter.x - 1f, ledCenter.y - 1f))

    // Pure geometry recessed hardware trim bar (text-free 3D console skin)
    val trimW = (bezelRect.width * 0.36f).coerceAtLeast(24f)
    val trimH = (padBot * 0.14f).coerceIn(2.5f, 4.5f)
    val trimY = screenRect.bottom + (padBot - trimH) * 0.52f
    drawRoundRect(
        color = p.accent.copy(alpha = 0.45f * dim),
        topLeft = Offset(bezelRect.center.x - trimW * 0.5f, trimY),
        size = Size(trimW, trimH),
        cornerRadius = CornerRadius(trimH * 0.5f, trimH * 0.5f),
    )
}

internal fun Color.scaleRgb(factor: Float): Color {
    val f = factor.coerceIn(0f, 1.5f)
    return Color(
        red = (red * f).coerceIn(0f, 1f),
        green = (green * f).coerceIn(0f, 1f),
        blue = (blue * f).coerceIn(0f, 1f),
        alpha = alpha,
    )
}
