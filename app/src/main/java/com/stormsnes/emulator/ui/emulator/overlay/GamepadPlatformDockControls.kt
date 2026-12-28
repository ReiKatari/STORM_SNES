package com.stormsnes.emulator.ui.emulator.overlay

import com.stormsnes.emulator.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.IntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import ru.stormgames.snes.NativeCore

internal fun hasSystemExtraControls(
    system: ConsoleSystem,
    pointerActive: Boolean,
    isMsu1Active: Boolean,
): Boolean = pointerActive

private data class SystemToggleSpec(
    val icon: ImageVector,
    val tag: String,
    val accent: Color,
)

private fun resolveSystemToggleSpec(
    system: ConsoleSystem,
    pointerActive: Boolean,
    isMsu1Active: Boolean,
): SystemToggleSpec = when {
    system == ConsoleSystem.NSS -> SystemToggleSpec(Icons.Filled.VideogameAsset, "NSS", Color(0xFFFACC15))
    pointerActive -> SystemToggleSpec(Icons.Filled.GpsFixed, "AIM", Color(0xFFF97316))
    system == ConsoleSystem.SATELLAVIEW -> SystemToggleSpec(Icons.Filled.SatelliteAlt, "BS-X", Color(0xFF38BDF8))
    system == ConsoleSystem.SUFAMI_TURBO -> SystemToggleSpec(Icons.Filled.Album, "SUFAMI", Color(0xFF22D3EE))
    isMsu1Active || system == ConsoleSystem.MSU1 -> SystemToggleSpec(Icons.Filled.MusicNote, "MSU-1", Color(0xFF00E5FF))
    else -> SystemToggleSpec(Icons.Filled.VideogameAsset, "SYS", Color(0xFF38BDF8))
}

@Composable
internal fun DockCompactBadge(text: String, color: Color, maxWidthDp: Dp = 76.dp) {
    Box(
        modifier = Modifier
            .widthIn(max = maxWidthDp)
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xBB111827))
            .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontFamily = WatermelonMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun DockChipButton(
    label: String,
    accent: Color,
    active: Boolean = false,
    icon: ImageVector? = null,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.25f) else Color(0xCC111827))
            .border(0.9.dp, if (active) accent else accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 3.5.dp else 4.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(if (compact) 11.dp else 12.dp))
        Text(label, color = if (active) accent else Color.White, fontFamily = WatermelonMono, fontSize = if (compact) 8.5.sp else 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun StormDrawerIconButton(
    icon: ImageVector,
    accent: Color,
    borderGlow: Color,
    active: Boolean,
    onClick: () -> Unit,
    sizeDp: Dp = 40.dp,
    iconSizeDp: Dp = 20.dp,
    hotkeyStyle: String = "circle",
    pulseGlow: Boolean = false,
    badgeText: String? = null,
    contentDescription: String? = null,
    speedGestureBridge: SpeedHotkeyGestureBridge? = null,
) {
    val shape = remember(hotkeyStyle) { OverlayCustomizationKit.resolveHotkeyShape(hotkeyStyle) }
    val isMinimal = hotkeyStyle.equals("minimal", ignoreCase = true)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val highlighted = active || isPressed
    val activeAccent = if (pulseGlow && accent == Color(0xFFA855F7)) Color(0xFF00E5FF) else lerp(borderGlow, accent, 0.35f)
    val idleBg = if (isMinimal) Color(0x55111827) else Color(0xCC111827)
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) lerp(idleBg, activeAccent, 0.30f) else idleBg,
        animationSpec = tween(220),
        label = "hkBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) activeAccent else borderGlow.copy(alpha = 0.44f),
        animationSpec = tween(220),
        label = "hkBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) lerp(activeAccent, Color.White, 0.25f) else accent,
        animationSpec = tween(220),
        label = "hkTint",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(220),
        label = "hkGlowAlpha",
    )
    val scaleAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.08f
            active -> 1.05f
            else -> 1.0f
        },
        animationSpec = tween(220),
        label = "hkScale",
    )
    val pulseFactor = if (pulseGlow && active) {
        val inf = rememberInfiniteTransition(label = "hkPulse")
        val p by inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "hkPulseVal",
        )
        p
    } else {
        1.0f
    }

    var buttonBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    val curBridge by rememberUpdatedState(speedGestureBridge)

    val gestureMod = if (speedGestureBridge != null) {
        Modifier
            .focusable(interactionSource = interactionSource)
            .pointerInput(speedGestureBridge) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val bridge = curBridge ?: return@awaitEachGesture
                bridge.onDown(buttonBoundsInRoot.center)
                var completed = false
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch == null) {
                        bridge.onCancel()
                        completed = true
                        break
                    }
                    if (!ch.pressed) {
                        ch.consume()
                        bridge.onUp()
                        completed = true
                        break
                    }
                    ch.consume()
                    val rootPt = Offset(buttonBoundsInRoot.left + ch.position.x, buttonBoundsInRoot.top + ch.position.y)
                    bridge.onMove(rootPt)
                }
                if (!completed) bridge.onCancel()
            }
        }
    } else {
        Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .onGloballyPositioned { coords -> buttonBoundsInRoot = coords.boundsInRoot() }
            .graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
            }
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val haloR = size.minDimension * 0.72f
                    val a = 0.44f * glowAlpha * pulseFactor
                    drawCircle(
                        brush = Brush.radialGradient(listOf(borderGlow.copy(alpha = a), Color.Transparent), center, haloR),
                        radius = haloR,
                        center = center,
                    )
                }
            }
            .clip(shape)
            .background(bgColor)
            .border(if (active) 1.5.dp else 1.0.dp, borderColor, shape)
            .hoverable(interactionSource)
            .stormTvFocusRing(interactionSource, shape = shape)
            .then(gestureMod),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(iconSizeDp))
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                color = Color.White,
                fontFamily = WatermelonMono,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 1.dp),
            )
        }
    }
}

@Composable
internal fun SystemControlsToggleButton(
    system: ConsoleSystem,
    pointerActive: Boolean,
    isMsu1Active: Boolean,
    borderGlow: Color,
    expanded: Boolean,
    hotkeyStyle: String,
    onClick: () -> Unit,
    pillMode: Boolean = false,
    sizeDp: Dp = 34.dp,
    iconSizeDp: Dp = 18.dp,
) {
    val spec = remember(system, pointerActive, isMsu1Active) { resolveSystemToggleSpec(system, pointerActive, isMsu1Active) }
    val pillBg by animateColorAsState(if (expanded) borderGlow.copy(alpha = 0.28f) else Color(0xCC111827), tween(220), label = "sysPillBg")
    val pillBorder by animateColorAsState(if (expanded) borderGlow else spec.accent.copy(alpha = 0.58f), tween(220), label = "sysPillBorder")
    val pillTint by animateColorAsState(if (expanded) borderGlow else spec.accent, tween(220), label = "sysPillTint")
    val interactionSource = remember { MutableInteractionSource() }
    if (pillMode) {
        val pillShape = RoundedCornerShape(9.dp)
        Row(
            modifier = Modifier
                .height(28.dp)
                .clip(pillShape)
                .background(pillBg)
                .border(if (expanded) 1.4.dp else 1.0.dp, pillBorder, pillShape)
                .hoverable(interactionSource)
                .stormTvFocusRing(interactionSource, shape = pillShape)
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(spec.icon, contentDescription = spec.tag, tint = pillTint, modifier = Modifier.size(13.dp))
            Text(spec.tag, color = if (expanded) borderGlow else Color.White, fontFamily = WatermelonMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = spec.tag, tint = pillTint, modifier = Modifier.size(12.dp))
        }
        return
    }
    val shape = remember(hotkeyStyle) { OverlayCustomizationKit.resolveHotkeyShape(hotkeyStyle) }
    val isMinimal = hotkeyStyle.equals("minimal", ignoreCase = true)
    val boxBg by animateColorAsState(if (expanded) borderGlow.copy(alpha = 0.28f) else if (isMinimal) Color(0x55111827) else Color(0xCC111827), tween(220), label = "sysBoxBg")
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(boxBg)
            .border(if (expanded) 1.5.dp else 1.0.dp, pillBorder, shape)
            .hoverable(interactionSource)
            .stormTvFocusRing(interactionSource, shape = shape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        Icon(spec.icon, contentDescription = spec.tag, tint = pillTint, modifier = Modifier.align(Alignment.Center).size(iconSizeDp))
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = spec.tag, tint = pillTint, modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).size(9.dp))
    }
}

@Composable
internal fun PlatformControlsPopupCard(
    system: ConsoleSystem,
    pointerActive: Boolean,
    pointerAimMode: Boolean,
    isMsu1Active: Boolean,
    glow: Color,
    actions: DockActionCallbacks,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xEB0B101D))
            .border(1.dp, glow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(system.label, color = Color.White, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp).clickable(onClick = onDismiss))
        }

        // SNES-070: Structured un-tilted NSS arcade control strip [COIN][1P][2P][SRV][INST]
        if (system == ConsoleSystem.NSS) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DockChipButton("COIN", Color(0xFFFACC15), icon = Icons.Filled.MonetizationOn, compact = true) { actions.onNssKeyPulse?.invoke(NativeCore.KEY_COIN) }
                DockChipButton("1P", Color(0xFF38BDF8), compact = true) { actions.onNssKeyPulse?.invoke(NativeCore.KEY_1P) }
                DockChipButton("2P", Color(0xFF22C55E), compact = true) { actions.onNssKeyPulse?.invoke(NativeCore.KEY_NSS_2P) }
                DockChipButton("SRV", Color(0xFFA855F7), compact = true) { actions.onNssKeyPulse?.invoke(NativeCore.KEY_NSS_SERVICE) }
                DockChipButton("INST", Color(0xFF00E5FF), compact = true) { actions.onNssKeyPulse?.invoke(NativeCore.KEY_INST) }
            }
        }

        // Super Scope / SNES Mouse / Justifier structured controls [Reload][Aim/Pad]
        if (pointerActive) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DockChipButton("Reload", Color(0xFFF97316), icon = Icons.Filled.GpsFixed) { actions.onPointerReload?.invoke() }
                DockChipButton(if (pointerAimMode) "Aim" else "Pad", Color(0xFF38BDF8), active = pointerAimMode) { actions.onTogglePointerAimMode?.invoke() }
            }
        }

        // Satellaview / Sufami Turbo SPECIAL hardware action
        if (system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DockChipButton("SPECIAL", Color(0xFF38BDF8), icon = Icons.Filled.SatelliteAlt) { actions.onSpecialPulse?.invoke() }
            }
        }

        // MSU-1 CD audio runs automatically (managed in Pause Menu; no on-screen badge under thumb).
    }
}

@Composable
internal fun BoxScope.MinimalFpsOverlayBadge(
    fpsState: IntState,
    screenRect: Rect,
    containerWPx: Int,
    safeTopPx: Float,
    safeRightPx: Float,
    position: Int = 1,
) {
    val density = LocalDensity.current
    val fpsAlign = when (position.coerceIn(0, 3)) {
        0 -> Alignment.TopStart
        2 -> Alignment.BottomStart
        3 -> Alignment.BottomEnd
        else -> Alignment.TopEnd
    }
    val isTop = position == 0 || position == 1
    val isStart = position == 0 || position == 2
    val fpsTopPx = maxOf(screenRect.top + with(density) { 6.dp.toPx() }, safeTopPx + with(density) { 4.dp.toPx() })
    val fpsSideMarginPx = maxOf(
        (if (isStart) screenRect.left else (containerWPx - screenRect.right)).coerceAtLeast(0f) + with(density) { 8.dp.toPx() },
        safeRightPx + with(density) { 8.dp.toPx() },
    )
    val mod = if (isTop) {
        Modifier.align(fpsAlign).padding(
            top = with(density) { fpsTopPx.toDp() },
            start = if (isStart) with(density) { fpsSideMarginPx.toDp() } else 0.dp,
            end = if (!isStart) with(density) { fpsSideMarginPx.toDp() } else 0.dp,
        )
    } else {
        Modifier.align(fpsAlign).padding(
            bottom = 12.dp,
            start = if (isStart) with(density) { fpsSideMarginPx.toDp() } else 0.dp,
            end = if (!isStart) with(density) { fpsSideMarginPx.toDp() } else 0.dp,
        )
    }
    Box(
        modifier = mod
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x990B0F1A))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text("${fpsState.intValue} FPS", color = Color(0xFF00E5FF), fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
