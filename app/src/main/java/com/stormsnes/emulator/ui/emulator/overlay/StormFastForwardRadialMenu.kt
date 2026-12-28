package com.stormsnes.emulator.ui.emulator.overlay

import android.os.Vibrator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal val STORM_FF_SPEED_PRESETS = listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f)
internal val STORM_FF_WHEEL_RADIUS_DP = 104.dp
internal const val STORM_FF_HUB_RATIO = 0.36f

internal fun isFastForwardUnlimited(mult: Float): Boolean = mult >= 15.5f || mult <= 0f

internal fun formatFastForwardSpeedBadge(mult: Float, maxLabel: String = "MAX"): String {
    if (isFastForwardUnlimited(mult)) return maxLabel
    if (abs(mult - 0.5f) < 0.08f) return "0.5x"
    if (abs(mult - 1.5f) < 0.2f) return "1.5x"
    return "${mult.roundToInt().coerceIn(1, 8)}x"
}

internal fun nearestFastForwardPresetIndex(mult: Float): Int =
    if (isFastForwardUnlimited(mult)) STORM_FF_SPEED_PRESETS.lastIndex
    else STORM_FF_SPEED_PRESETS.indices.minByOrNull { abs(STORM_FF_SPEED_PRESETS[it] - mult) } ?: 1

internal class FastForwardRadialState {
    var isOpen by mutableStateOf(false)
    var anchorCenterInRoot by mutableStateOf(Offset.Zero)
    var clampedCenterInRoot by mutableStateOf(Offset.Zero)
    var hoveredSector by mutableStateOf<Int?>(null)
    var dragModeActive by mutableStateOf(false)

    fun openAt(anchorCenter: Offset, clampedCenter: Offset) {
        anchorCenterInRoot = anchorCenter; clampedCenterInRoot = clampedCenter
        hoveredSector = null; dragModeActive = true; isOpen = true
    }

    fun resolveSectorAt(pointerInRoot: Offset, wheelRadiusPx: Float, hubRadiusPx: Float): Int? {
        val dx = pointerInRoot.x - clampedCenterInRoot.x
        val dy = pointerInRoot.y - clampedCenterInRoot.y
        val dist = hypot(dx, dy)
        if (dist < hubRadiusPx || dist > wheelRadiusPx * 2.35f) return null
        val sectorDeg = 360.0 / STORM_FF_SPEED_PRESETS.size.coerceAtLeast(1)
        val deg = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0 + sectorDeg * 0.5) % 360.0 + 360.0) % 360.0
        return (deg / sectorDeg).toInt().coerceIn(0, STORM_FF_SPEED_PRESETS.lastIndex)
    }

    fun updateDragPointer(pointerInRoot: Offset, wheelRadiusPx: Float, hubRadiusPx: Float, vibrator: Vibrator?, hapticsEnabled: Boolean) {
        val next = resolveSectorAt(pointerInRoot, wheelRadiusPx, hubRadiusPx)
        if (next != hoveredSector) {
            hoveredSector = next
            if (next != null) triggerHapticTick(vibrator, hapticsEnabled)
        }
    }

    fun finishDragRelease(onSelect: (Float) -> Unit) {
        val sel = hoveredSector
        if (sel != null) { onSelect(STORM_FF_SPEED_PRESETS[sel]); dismiss() }
        else dragModeActive = false
    }

    fun dismiss() { isOpen = false; hoveredSector = null; dragModeActive = false }
}

internal fun computeClampedRadialCenter(
    anchorCenter: Offset, viewportW: Float, viewportH: Float,
    safeLeftPx: Float, safeTopPx: Float, safeRightPx: Float, safeBottomPx: Float,
    wheelRadiusPx: Float, padPx: Float,
): Offset {
    val margin = wheelRadiusPx + padPx
    val minX = safeLeftPx + margin
    val maxX = (viewportW - safeRightPx - margin).coerceAtLeast(minX)
    val minY = safeTopPx + margin
    val maxY = (viewportH - safeBottomPx - margin).coerceAtLeast(minY)
    return Offset(anchorCenter.x.coerceIn(minX, maxX), anchorCenter.y.coerceIn(minY, maxY))
}

@Composable
internal fun BoxScope.StormFastForwardRadialMenu(
    state: FastForwardRadialState, currentMultiplier: Float, glow: Color,
    viewportW: Float, viewportH: Float,
    safeLeftPx: Float, safeTopPx: Float, safeRightPx: Float, safeBottomPx: Float,
    vibrator: Vibrator?, hapticsEnabled: Boolean, onSelectSpeed: (Float) -> Unit,
) {
    if (!state.isOpen) return
    val density = LocalDensity.current
    val wheelRadiusDp = STORM_FF_WHEEL_RADIUS_DP
    val wheelRadiusPx = with(density) { wheelRadiusDp.toPx() }
    val hubRadiusPx = wheelRadiusPx * STORM_FF_HUB_RATIO
    val clampedCenter = computeClampedRadialCenter(
        state.anchorCenterInRoot, viewportW, viewportH,
        safeLeftPx, safeTopPx, safeRightPx, safeBottomPx,
        wheelRadiusPx, with(density) { 16.dp.toPx() },
    )
    SideEffect { state.clampedCenterInRoot = clampedCenter }

    val scaleAnim = remember { Animatable(0.55f) }
    val alphaAnim = remember { Animatable(0f) }
    LaunchedEffect(state.isOpen) {
        scaleAnim.snapTo(0.55f); alphaAnim.snapTo(0f)
        scaleAnim.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))
    }
    LaunchedEffect(state.isOpen) { alphaAnim.animateTo(1f, tween(160)) }

    val activePresetIdx = nearestFastForwardPresetIndex(currentMultiplier)
    val maxShortLabel = stringResource(R.string.ff_speed_unlimited)
    val titleText = stringResource(R.string.ff_speed_menu_title)
    val speedSubLabel = stringResource(R.string.ff_radial_speed_label)
    val titleMaxW = 216.dp
    val titleMaxWPx = with(density) { titleMaxW.toPx() }
    val safePadPx = with(density) { 8.dp.toPx() }
    val titleAbove = clampedCenter.y - wheelRadiusPx - with(density) { 36.dp.toPx() } >= safeTopPx + with(density) { 6.dp.toPx() }
    val titleOffsetY = (if (titleAbove) clampedCenter.y - wheelRadiusPx - with(density) { 32.dp.toPx() }
    else clampedCenter.y + wheelRadiusPx + with(density) { 8.dp.toPx() }).roundToInt()
    val titleMinX = safeLeftPx + safePadPx
    val titleMaxX = (viewportW - safeRightPx - titleMaxWPx - safePadPx).coerceAtLeast(titleMinX)
    val titleBoxX = (clampedCenter.x - titleMaxWPx * 0.5f).coerceIn(titleMinX, titleMaxX).roundToInt()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x5A04070E).copy(alpha = 0.36f * alphaAnim.value))
            .pointerInput(wheelRadiusPx, hubRadiusPx) {
                detectTapGestures { pos ->
                    state.resolveSectorAt(pos, wheelRadiusPx, hubRadiusPx)?.let { hit ->
                        triggerHapticTick(vibrator, hapticsEnabled)
                        onSelectSpeed(STORM_FF_SPEED_PRESETS[hit])
                    }
                    state.dismiss()
                }
            },
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(titleBoxX, titleOffsetY) }
                .size(width = titleMaxW, height = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .widthIn(min = 124.dp, max = titleMaxW)
                    .graphicsLayer { alpha = alphaAnim.value }
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE60B101D))
                    .border(1.dp, glow.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(titleText, color = Color.White, fontFamily = SpaceGrotesk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset((clampedCenter.x - wheelRadiusPx).roundToInt(), (clampedCenter.y - wheelRadiusPx).roundToInt()) }
                .size(wheelRadiusDp * 2f)
                .graphicsLayer { scaleX = scaleAnim.value; scaleY = scaleAnim.value; alpha = alphaAnim.value },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.5f
                val c = Offset(r, r)
                drawCircle(color = Color(0xEC0B101D), radius = r, center = c)
                val sectorDeg = 360f / STORM_FF_SPEED_PRESETS.size.coerceAtLeast(1)
                for (i in STORM_FF_SPEED_PRESETS.indices) {
                    val startAngle = -90f - sectorDeg * 0.5f + i * sectorDeg
                    val isHovered = state.hoveredSector == i
                    val isSelected = activePresetIdx == i
                    if (isHovered || isSelected) {
                        drawArc(glow.copy(alpha = if (isHovered) 0.36f else 0.14f), startAngle, sectorDeg, true, Offset.Zero, Size(r * 2f, r * 2f))
                    }
                    if (isHovered) {
                        val inset = 2.dp.toPx()
                        drawArc(glow, startAngle + 2f, sectorDeg - 4f, false, Offset(inset, inset), Size((r - inset) * 2f, (r - inset) * 2f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    }
                    val rad = Math.toRadians(startAngle.toDouble())
                    drawLine(Color.White.copy(alpha = 0.14f), Offset((c.x + hubRadiusPx * cos(rad)).toFloat(), (c.y + hubRadiusPx * sin(rad)).toFloat()), Offset((c.x + r * cos(rad)).toFloat(), (c.y + r * sin(rad)).toFloat()), 1.dp.toPx())
                }
                drawCircle(glow.copy(alpha = 0.58f), r - 1.dp.toPx(), c, style = Stroke(1.4.dp.toPx()))
                drawCircle(Color(0xFF0A0F1C), hubRadiusPx, c)
                drawCircle(glow.copy(alpha = 0.65f), hubRadiusPx, c, style = Stroke(1.2.dp.toPx()))
            }

            val labelSectorDeg = 360f / STORM_FF_SPEED_PRESETS.size.coerceAtLeast(1)
            STORM_FF_SPEED_PRESETS.forEachIndexed { idx, preset ->
                val rad = Math.toRadians((-90f + idx * labelSectorDeg).toDouble())
                val lx = wheelRadiusPx + (wheelRadiusPx * 0.67f * cos(rad)).toFloat()
                val ly = wheelRadiusPx + (wheelRadiusPx * 0.67f * sin(rad)).toFloat()
                val isHovered = state.hoveredSector == idx
                val isSelected = activePresetIdx == idx
                Box(
                    modifier = Modifier
                        .offset { IntOffset((lx - with(density) { 24.dp.toPx() }).roundToInt(), (ly - with(density) { 12.dp.toPx() }).roundToInt()) }
                        .size(width = 48.dp, height = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatFastForwardSpeedBadge(preset, maxShortLabel),
                        color = when { isHovered -> Color.White; isSelected -> glow; else -> Color(0xFFCBD5E1) },
                        fontFamily = WatermelonMono,
                        fontSize = if (isHovered) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            Box(modifier = Modifier.align(Alignment.Center).size(with(density) { (hubRadiusPx * 2f).toDp() }).clip(CircleShape), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = glow, modifier = Modifier.size(16.dp))
                    Text(formatFastForwardSpeedBadge(currentMultiplier, maxShortLabel), color = Color.White, fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text(speedSubLabel, color = Color(0xFF94A3B8), fontFamily = SpaceGrotesk, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
