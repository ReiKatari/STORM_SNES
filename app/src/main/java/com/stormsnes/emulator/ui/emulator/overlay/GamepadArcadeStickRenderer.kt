package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
internal fun ModernAnalogStick(
    center: Offset,
    radius: Float,
    stickDxProvider: () -> Float,
    stickDyProvider: () -> Float,
    style: SnesButtonStyle,
    @Suppress("UNUSED_PARAMETER") touchMaskProvider: () -> Int,
    centerBadge: String? = null,
    stickStyle: String = "classic",
    isArcadeLever: Boolean = false,
) {
    val targetDx = stickDxProvider()
    val targetDy = stickDyProvider()
    val stickSpring = remember { spring<Float>(stiffness = 680f, dampingRatio = 0.68f) }
    val animDx by animateFloatAsState(targetDx, stickSpring, label = "stickDx")
    val animDy by animateFloatAsState(targetDy, stickSpring, label = "stickDy")

    val isDeflected by remember(radius, centerBadge) {
        derivedStateOf { hypot(stickDxProvider(), stickDyProvider()) > radius * 0.06f }
    }
    val activeGlowAnim by animateFloatAsState(
        targetValue = if (isDeflected) 1f else 0f,
        animationSpec = spring(stiffness = 680f, dampingRatio = 0.72f),
        label = "stickActiveGlow",
    )

    val socketR = radius * 0.98f
    val thumbR = radius * 0.52f

    val socketWellBrush = remember(center, socketR, style) {
        Brush.radialGradient(
            colors = listOf(Color(0xCC04060B), style.dpadBgBottom.copy(alpha = 0.66f), style.dpadBgBottom.copy(alpha = 0.34f)),
            center = center,
            radius = socketR,
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val isArcadeBallTop = isArcadeLever || stickStyle == "arcade_octo"
        if (isArcadeBallTop) {
            drawCircle(brush = socketWellBrush, radius = socketR, center = center)
            val octo = Path().apply {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val px = center.x + (cos(a) * socketR * 0.94f).toFloat()
                    val py = center.y + (sin(a) * socketR * 0.94f).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(octo, color = Color(0xCC060911))
            drawPath(octo, color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, 0.30f + 0.70f * activeGlowAnim), style = Stroke(width = 3.2f, join = StrokeJoin.Round))
            val deflDist8 = hypot(animDx, animDy)
            val deflAngle = if (deflDist8 > radius * 0.10f) {
                var deg = Math.toDegrees(atan2(animDy.toDouble(), animDx.toDouble()))
                if (deg < 0.0) deg += 360.0
                deg
            } else -1.0
            for (i in 0 until 8) {
                val deg = i * 45.0
                val rad = Math.toRadians(deg)
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val diff = if (deflAngle >= 0.0) {
                    val d = abs(deflAngle - deg)
                    minOf(d, 360.0 - d)
                } else 999.0
                val gateLit = diff < 26.0
                val notchIn = socketR * (if (i % 2 == 0) 0.74f else 0.80f)
                val notchOut = socketR * 0.92f
                drawLine(
                    color = if (gateLit) style.glow else style.dpadBorder.copy(alpha = 0.55f),
                    start = Offset(center.x + cosA * notchIn, center.y + sinA * notchIn),
                    end = Offset(center.x + cosA * notchOut, center.y + sinA * notchOut),
                    strokeWidth = if (gateLit) 3.8f else 2.2f,
                    cap = StrokeCap.Round,
                )
            }

            val washerC = Offset(center.x + animDx * 0.24f, center.y + animDy * 0.24f)
            val washerR = socketR * 0.42f
            drawCircle(color = Color(0xE00A0D16), radius = washerR, center = washerC)
            drawCircle(color = Color.White.copy(alpha = 0.14f), radius = washerR, center = washerC, style = Stroke(width = 1.6f))
            drawCircle(color = Color(0xFF030508), radius = washerR * 0.42f, center = washerC)

            val ballCenter = Offset(center.x + animDx * 1.08f, center.y + animDy * 1.08f)
            val ballR = radius * 0.46f
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = Offset(washerC.x + 2f, washerC.y + 4f),
                end = Offset(ballCenter.x + 2f, ballCenter.y + 5f),
                strokeWidth = radius * 0.20f,
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.linearGradient(colors = listOf(Color(0xFF475569), Color(0xFFE2E8F0), Color(0xFF64748B)), start = washerC, end = ballCenter),
                start = washerC,
                end = ballCenter,
                strokeWidth = radius * 0.17f,
                cap = StrokeCap.Round,
            )

            drawCircle(
                brush = Brush.radialGradient(colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent), center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f), radius = ballR * 1.25f),
                radius = ballR * 1.25f,
                center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f),
            )
            if (activeGlowAnim > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(colors = listOf(style.glow.copy(alpha = 0.52f * activeGlowAnim), Color.Transparent), center = ballCenter, radius = ballR * 1.32f),
                    radius = ballR * 1.32f,
                    center = ballCenter,
                )
            }
            val ballHighlight = Offset(ballCenter.x - ballR * 0.30f, ballCenter.y - ballR * 0.32f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lerp(style.btnATop, Color.White, 0.35f), style.btnATop, style.btnABottom, Color(0xFF0A0D16)),
                    center = ballHighlight,
                    radius = ballR * 1.55f,
                ),
                radius = ballR,
                center = ballCenter,
            )
            drawCircle(
                brush = Brush.radialGradient(colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent), center = ballHighlight, radius = ballR * 0.42f),
                radius = ballR * 0.42f,
                center = ballHighlight,
            )
            drawCircle(color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, activeGlowAnim), radius = ballR, center = ballCenter, style = Stroke(width = 2.0f + 1.2f * activeGlowAnim))
            return@Canvas
        }

        val isMinimalStick = stickStyle == "minimal_dot"
        val isNeonStick = stickStyle == "neon_ring"
        if (!isMinimalStick) drawCircle(brush = socketWellBrush, radius = socketR, center = center)
        if (isNeonStick) {
            drawCircle(color = style.glow.copy(alpha = 0.72f + 0.28f * activeGlowAnim), radius = socketR, center = center, style = Stroke(width = 3.6f))
        }
        drawCircle(color = lerp(style.dpadBorder.copy(alpha = 0.52f), style.glow.copy(alpha = 0.85f), activeGlowAnim * 0.55f), radius = socketR, center = center, style = Stroke(width = 2.4f))

        val thumbCenter = Offset(center.x + animDx, center.y + animDy)
        drawCircle(
            brush = Brush.verticalGradient(colors = listOf(style.dpadBgTop, style.dpadBgBottom), startY = thumbCenter.y - thumbR, endY = thumbCenter.y + thumbR),
            radius = thumbR,
            center = thumbCenter,
        )
        drawCircle(color = lerp(style.dpadBorder.copy(alpha = 0.72f), style.glow, activeGlowAnim), radius = thumbR, center = thumbCenter, style = Stroke(width = 2.0f + 1.0f * activeGlowAnim))
        val dishR = thumbR * 0.66f
        drawCircle(
            brush = Brush.verticalGradient(colors = listOf(style.dpadBgBottom, style.dpadBgTop.copy(alpha = 0.92f)), startY = thumbCenter.y - dishR, endY = thumbCenter.y + dishR),
            radius = dishR,
            center = thumbCenter,
        )
        if (!centerBadge.isNullOrBlank()) {
            drawIntoCanvas { canvas ->
                val txtP = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = style.labelColor.copy(alpha = 0.85f).toArgb()
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (thumbR * 0.42f).coerceIn(10f, 22f)
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                }
                canvas.nativeCanvas.drawText(centerBadge, thumbCenter.x, thumbCenter.y + txtP.textSize * 0.36f, txtP)
            }
        }
    }
}

@Composable
internal fun FloatingInvisibleAnalogStick(
    origin: Offset,
    radius: Float,
    stickDxProvider: () -> Float,
    stickDyProvider: () -> Float,
    style: SnesButtonStyle,
) {
    val dx = stickDxProvider()
    val dy = stickDyProvider()
    val ringR = radius * 0.86f
    val nubR = radius * 0.44f
    Canvas(modifier = Modifier.fillMaxSize().alpha(0.58f)) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x5504060B), style.dpadBgBottom.copy(alpha = 0.38f), Color.Transparent),
                center = origin,
                radius = ringR * 1.06f,
            ),
            radius = ringR,
            center = origin,
        )
        drawCircle(
            color = style.glow.copy(alpha = 0.72f),
            radius = ringR,
            center = origin,
            style = Stroke(width = 2.6f),
        )
        val nubCenter = Offset(origin.x + dx, origin.y + dy)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(style.glow.copy(alpha = 0.45f), Color.Transparent),
                center = nubCenter,
                radius = nubR * 1.4f,
            ),
            radius = nubR * 1.4f,
            center = nubCenter,
        )
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(style.dpadBgTop, style.dpadBgBottom),
                startY = nubCenter.y - nubR,
                endY = nubCenter.y + nubR,
            ),
            radius = nubR,
            center = nubCenter,
        )
        drawCircle(
            color = style.glow,
            radius = nubR,
            center = nubCenter,
            style = Stroke(width = 2.2f),
        )
    }
}
