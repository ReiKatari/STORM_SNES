package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.model.SystemOverlayProfile

internal data class OrderedHotkeySpec(
    val key: String,
    val fallbackIcon: ImageVector,
    val accent: Color,
    val active: Boolean,
    val pulseGlow: Boolean = false,
    val badgeText: String? = null,
    val contentDesc: String? = null,
    val onClick: () -> Unit,
)

internal fun computePortraitControlsTopPx(
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    rects: ResolvedControlRects,
): Float? = listOfNotNull(
    if (profile.showDpad) rects.dpadCenter.y - rects.dpadRadius else null,
    if (profile.showABButtons) rects.btnXCenter.y - rects.btnXRadius else null,
    if (profile.showABButtons) rects.btnYCenter.y - rects.btnYRadius else null,
    if (profile.showTurboButtons) rects.turboBCenter.y - rects.turboBRadius else null,
    if (profile.showTurboButtons) rects.turboACenter.y - rects.turboARadius else null,
    if (profile.showRightStick) rects.rightStickCenter.y - rects.rightStickRadius else null,
    if (meta.showStartButton) rects.startCenter.y - rects.startH * 0.5f else null,
    if (meta.showSelectButton) rects.selectCenter.y - rects.selectH * 0.5f else null,
    if (meta.showPlatActions) rects.shoulderLCenter.y - rects.shoulderLH * 0.5f else null,
    if (meta.showPlatActions) rects.shoulderRCenter.y - rects.shoulderRH * 0.5f else null,
).minOrNull()

internal fun computeLeftWingControlsTopPx(
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    rects: ResolvedControlRects,
): Float? = if (profile.swapDpadAndStick) computeAbSideControlsTopPx(profile, meta, rects) else computeDpadSideControlsTopPx(profile, meta, rects)

internal fun computeRightWingControlsTopPx(
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    rects: ResolvedControlRects,
): Float? = if (profile.swapDpadAndStick) computeDpadSideControlsTopPx(profile, meta, rects) else computeAbSideControlsTopPx(profile, meta, rects)

private fun computeDpadSideControlsTopPx(profile: SystemOverlayProfile, meta: PlatformLayoutMeta, rects: ResolvedControlRects): Float? = listOfNotNull(
    if (meta.showPlatActions) rects.shoulderLCenter.y - rects.shoulderLH * 0.5f else null,
    if (profile.showDpad) rects.dpadCenter.y - rects.dpadRadius else null,
    if (meta.showSelectButton) rects.selectCenter.y - rects.selectH * 0.5f else null,
).minOrNull()

private fun computeAbSideControlsTopPx(profile: SystemOverlayProfile, meta: PlatformLayoutMeta, rects: ResolvedControlRects): Float? = listOfNotNull(
    if (meta.showPlatActions) rects.shoulderRCenter.y - rects.shoulderRH * 0.5f else null,
    if (profile.showTurboButtons) rects.turboBCenter.y - rects.turboBRadius else null,
    if (profile.showTurboButtons) rects.turboACenter.y - rects.turboARadius else null,
    if (profile.showABButtons) rects.btnXCenter.y - rects.btnXRadius else null,
    if (profile.showRightStick) rects.rightStickCenter.y - rects.rightStickRadius else null,
    if (meta.showStartButton) rects.startCenter.y - rects.startH * 0.5f else null,
).minOrNull()

@Composable
internal fun LandscapeWingHotkeysGrid(
    items: List<OrderedHotkeySpec>,
    profile: SystemOverlayProfile,
    glow: Color,
    hotkeyStyle: String,
    btnSizeDp: Dp,
    spacingDp: Dp,
    ffGestureBridge: SpeedHotkeyGestureBridge,
    rwGestureBridge: SpeedHotkeyGestureBridge,
) {
    if (items.isEmpty()) return
    val cols = if (items.size > 2) 2 else items.size.coerceAtLeast(1)
    val iconSize = (btnSizeDp * 0.52f).coerceIn(13.dp, 26.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(spacingDp)) {
        items.chunked(cols).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacingDp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                rowItems.forEach { item ->
                    val isFf = item.key == "FAST_FORWARD"
                    val isRw = item.key == "REWIND"
                    Box(modifier = Modifier.size(btnSizeDp).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        StormDrawerIconButton(
                            icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides[item.key]) ?: item.fallbackIcon,
                            accent = item.accent, borderGlow = if (isRw) STORM_HOTKEY_REWIND_RING else STORM_HOTKEY_CRIMSON, active = item.active, onClick = item.onClick,
                            sizeDp = btnSizeDp, iconSizeDp = iconSize, hotkeyStyle = hotkeyStyle,
                            pulseGlow = item.pulseGlow, badgeText = item.badgeText, contentDescription = item.contentDesc,
                            speedGestureBridge = when { isFf -> ffGestureBridge; isRw -> rwGestureBridge; else -> null },
                        )
                    }
                }
            }
        }
    }
}
