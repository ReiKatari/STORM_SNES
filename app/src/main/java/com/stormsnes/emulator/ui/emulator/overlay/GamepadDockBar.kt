@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.stormsnes.emulator.ui.emulator.overlay

import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.DEFAULT_HOTKEY_ORDER
import com.stormsnes.emulator.model.SystemOverlayProfile
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

internal val STORM_HOTKEY_DOCK_BG = Color(0xEB0B0F1A)
internal val STORM_HOTKEY_CRIMSON = Color(0xFFEF4444)
internal val STORM_HOTKEY_REWIND_RING = STORM_HOTKEY_CRIMSON

internal data class DockActionCallbacks(
    val onOpenMenu: () -> Unit,
    val onRewindTap: () -> Unit,
    val onRewindHoldChanged: (Boolean) -> Unit = {},
    val onToggleFastForward: () -> Unit,
    val onFastForwardActiveChanged: (Boolean) -> Unit = { _ -> onToggleFastForward() },
    val onQuickSave: () -> Unit,
    val onQuickLoad: () -> Unit,
    val onTakeScreenshot: () -> Unit,
    val onTogglePointerAimMode: (() -> Unit)? = null,
    val onPointerReload: (() -> Unit)? = null,
    val onNssKeyPulse: ((Int) -> Unit)? = null,
    val onSpecialPulse: (() -> Unit)? = null,
    val onShowToast: ((String) -> Unit)? = null,
)

private data class FloatingBtnSpec(
    val id: QuickActionId,
    val visible: Boolean,
    val iconKey: String,
    val fallbackIcon: ImageVector,
    val contentDesc: String,
    val center: Offset,
    val radius: Float,
    val accent: Color,
    val active: Boolean,
    val onAction: () -> Unit,
)

private fun buildOrderedHotkeys(
    context: android.content.Context,
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    fastForwardActive: Boolean,
    rewindActive: Boolean,
    fastForwardMultiplier: Float,
    rewindSpeedMultiplier: Float,
    maxSpeedLabel: String,
    glow: Color,
    vibrator: Vibrator?,
    actions: DockActionCallbacks,
): List<OrderedHotkeySpec> {
    if (SnesOverlayExtras.effectiveHotkeyPlacement(system, profile) == "minimal") {
        return listOf(
            OrderedHotkeySpec("MENU", Icons.Filled.Menu, Color.White, false, contentDesc = context.getString(R.string.a11y_hotkey_menu)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled)
                actions.onOpenMenu()
            },
        )
    }
    val showQuick = profile.showQuickStrip
    val showStickToggle = SnesOverlayExtras.stickToggleBtnState(system).value
    val showSwapSides = SnesOverlayExtras.swapSidesBtnState(system).value
    return SnesOverlayExtras.hotkeyOrderState(system).value.ifEmpty { DEFAULT_HOTKEY_ORDER }.mapNotNull { key ->
        when (key) {
            "MENU" -> if (profile.showMenuBtn || !showQuick) OrderedHotkeySpec("MENU", Icons.Filled.Menu, Color.White, false, contentDesc = context.getString(R.string.a11y_hotkey_menu)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onOpenMenu()
            } else null
            "QUICK_SAVE" -> if (showQuick && profile.showQuickSaveBtn) OrderedHotkeySpec("QUICK_SAVE", Icons.Filled.Save, Color(0xFF38BDF8), false, contentDesc = context.getString(R.string.a11y_hotkey_save)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onQuickSave()
            } else null
            "QUICK_LOAD" -> if (showQuick && profile.showQuickLoadBtn) OrderedHotkeySpec("QUICK_LOAD", Icons.Filled.Upload, Color(0xFFA855F7), false, contentDesc = context.getString(R.string.a11y_hotkey_load)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onQuickLoad()
            } else null
            "FAST_FORWARD" -> if (showQuick && profile.showFastForwardBtn) OrderedHotkeySpec(
                key = "FAST_FORWARD",
                fallbackIcon = Icons.Filled.FastForward,
                accent = STORM_HOTKEY_CRIMSON,
                active = fastForwardActive,
                pulseGlow = true,
                badgeText = if (fastForwardActive) formatFastForwardSpeedBadge(fastForwardMultiplier, maxSpeedLabel) else null,
                contentDesc = context.getString(R.string.a11y_hotkey_ff),
            ) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onToggleFastForward()
            } else null
            "REWIND" -> if (showQuick && profile.showRewindBtn) OrderedHotkeySpec(
                key = "REWIND",
                fallbackIcon = Icons.Filled.History,
                accent = Color(0xFFA855F7),
                active = rewindActive,
                pulseGlow = true,
                badgeText = if (rewindActive) formatRewindSpeedBadge(rewindSpeedMultiplier) else null,
                contentDesc = context.getString(R.string.a11y_hotkey_rewind),
            ) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onRewindTap()
            } else null
            "SCREENSHOT" -> if (showQuick && profile.showScreenshotBtn) OrderedHotkeySpec("SCREENSHOT", Icons.Filled.CameraAlt, Color(0xFF00E5FF), false, contentDesc = context.getString(R.string.a11y_hotkey_screenshot)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); actions.onTakeScreenshot()
            } else null
            "STICK_TOGGLE" -> if (showQuick && showStickToggle) {
                val defaultLeftMode = SnesPrefs.defaultOverlayFor(system).effectiveLeftControlMode(system)
                val curMode = profile.effectiveLeftControlMode(system)
                val stickActive = curMode != defaultLeftMode
                val stickIcon = when (curMode) {
                    1 -> Icons.Filled.SportsEsports
                    2 -> Icons.Filled.ControlCamera
                    else -> Icons.Filled.Gamepad
                }
                OrderedHotkeySpec("STICK_TOGGLE", stickIcon, STORM_HOTKEY_CRIMSON, stickActive, contentDesc = context.getString(R.string.a11y_hotkey_mode)) {
                    triggerHapticTick(vibrator, profile.hapticsEnabled)
                    val nextMode = if (meta.isArcadeSystem) {
                        if (curMode == 2) 1 else 2
                    } else {
                        (curMode + 1) % 3
                    }
                    SnesPrefs.updateOverlayProfile(system) {
                        it.copy(leftControlMode = nextMode, useAnalogStick = nextMode != 0)
                    }
                    val msg = if (meta.isArcadeSystem) {
                        if (nextMode == 2) {
                            snesUiString(context, "overlay_left_mode_arcade_floating", "Floating Arcade Stick")
                        } else {
                            snesUiString(context, "overlay_left_mode_arcade_lever", "8-Way Arcade Lever")
                        }
                    } else {
                        when (nextMode) {
                            1 -> snesUiString(context, "overlay_left_mode_stick", "Visible Analog Stick")
                            2 -> snesUiString(context, "overlay_left_mode_floating", "Floating Invisible Stick")
                            else -> snesUiString(context, "overlay_left_mode_dpad", "D-Pad")
                        }
                    }
                    actions.onShowToast?.invoke(msg)
                }
            } else null
            "SWAP_SIDES" -> if (showQuick && showSwapSides) OrderedHotkeySpec("SWAP_SIDES", Icons.Filled.SwapHoriz, STORM_HOTKEY_CRIMSON, profile.swapDpadAndStick, contentDesc = context.getString(R.string.a11y_hotkey_swap)) {
                triggerHapticTick(vibrator, profile.hapticsEnabled); SnesPrefs.updateOverlayProfile(system) { it.copy(swapDpadAndStick = !it.swapDpadAndStick) }
            } else null
            else -> null
        }
    }
}

@Composable
internal fun BoxScope.GamepadHotkeysAndDockLayer(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    style: SnesButtonStyle,
    alpha: Float,
    fastForwardActive: Boolean,
    rewindActive: Boolean,
    fastForwardMultiplier: Float,
    onFastForwardMultiplierChanged: (Float) -> Unit,
    rewindSpeedMultiplier: Float = 1.0f,
    onRewindSpeedMultiplierChanged: (Float) -> Unit = {},
    effectiveLayout: PlayfieldLayout,
    rects: ResolvedControlRects,
    touchState: GamepadTouchState,
    vibrator: Vibrator?,
    viewportW: Float,
    viewportH: Float,
    safeLeftPx: Float,
    safeTopPx: Float,
    safeRightPx: Float,
    safeBottomPx: Float,
    pointerActive: Boolean,
    pointerAimMode: Boolean,
    isMsu1Active: Boolean,
    actions: DockActionCallbacks,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    LaunchedEffect(Unit) { SnesOverlayExtras.ensureInit(context) }

    val placement = SnesOverlayExtras.effectiveHotkeyPlacement(system, profile)
    val hotkeyScale = SnesOverlayExtras.hotkeyScaleState(system).value.coerceIn(0.75f, 1.50f)
    val orderList = SnesOverlayExtras.hotkeyOrderState(system).value
    val showStickToggle = SnesOverlayExtras.stickToggleBtnState(system).value
    val showSwapSides = SnesOverlayExtras.swapSidesBtnState(system).value
    val maxSpeedLabel = stringResource(R.string.ff_speed_unlimited)
    val radialState = remember { FastForwardRadialState() }
    val rwRadialState = remember { RewindRadialState() }
    val wheelRadiusPx = with(density) { STORM_FF_WHEEL_RADIUS_DP.toPx() }
    val hubRadiusPx = wheelRadiusPx * STORM_FF_HUB_RATIO
    val wheelPadPx = with(density) { 16.dp.toPx() }

    val openFfWheelAt: (Offset) -> Unit = { anchorCenter ->
        val clamped = computeClampedRadialCenter(anchorCenter, viewportW, viewportH, safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, wheelRadiusPx, wheelPadPx)
        radialState.openAt(anchorCenter, clamped)
    }
    val openRwWheelAt: (Offset) -> Unit = { anchorCenter ->
        val clamped = computeClampedRadialCenter(anchorCenter, viewportW, viewportH, safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, wheelRadiusPx, wheelPadPx)
        rwRadialState.openAt(anchorCenter, clamped)
    }
    val ffGestureBridge = rememberSpeedHotkeyBridge(
        isActive = fastForwardActive,
        vibrator = vibrator,
        hapticsEnabled = profile.hapticsEnabled,
        onSetActive = actions.onFastForwardActiveChanged,
        onRestoreActive = actions.onFastForwardActiveChanged,
        onOpenRadial = openFfWheelAt,
        onRadialDrag = { radialState.updateDragPointer(it, wheelRadiusPx, hubRadiusPx, vibrator, profile.hapticsEnabled) },
        onRadialRelease = { radialState.finishDragRelease(onFastForwardMultiplierChanged) },
    )
    val rwGestureBridge = rememberSpeedHotkeyBridge(
        isActive = rewindActive,
        vibrator = vibrator,
        hapticsEnabled = profile.hapticsEnabled,
        onSetActive = actions.onRewindHoldChanged,
        onRestoreActive = actions.onRewindHoldChanged,
        onOpenRadial = openRwWheelAt,
        onRadialDrag = { rwRadialState.updateDragPointer(it, wheelRadiusPx, hubRadiusPx, vibrator, profile.hapticsEnabled) },
        onRadialRelease = { rwRadialState.finishDragRelease(onRewindSpeedMultiplierChanged) },
    )

    val orderedHotkeys = remember(system, profile, meta, fastForwardActive, rewindActive, fastForwardMultiplier, rewindSpeedMultiplier, maxSpeedLabel, style.glow, orderList, showStickToggle, showSwapSides, actions) {
        buildOrderedHotkeys(context, system, profile, meta, fastForwardActive, rewindActive, fastForwardMultiplier, rewindSpeedMultiplier, maxSpeedLabel, style.glow, vibrator, actions)
    }
    val hasPlatformControls = hasSystemExtraControls(system, pointerActive, isMsu1Active)
    var platformPopupOpen by remember(system) { mutableStateOf(false) }
    LaunchedEffect(hasPlatformControls) { if (!hasPlatformControls) platformPopupOpen = false }
    val togglePopup: () -> Unit = {
        triggerHapticTick(vibrator, profile.hapticsEnabled)
        platformPopupOpen = !platformPopupOpen
    }

    if (placement == "floating") {
        touchState.quickGestureHandlers[QuickActionId.REWIND] = remember(rwGestureBridge) {
            rwGestureBridge.toQuickHoldHandler()
        }
        touchState.quickGestureHandlers[QuickActionId.FAST_FORWARD] = remember(ffGestureBridge) {
            ffGestureBridge.toQuickHoldHandler()
        }
        val showAnyQuick = profile.showQuickStrip
        val specs = listOf(
            FloatingBtnSpec(QuickActionId.MENU, profile.showMenuBtn || !showAnyQuick, "MENU", Icons.Filled.Menu, context.getString(R.string.a11y_hotkey_menu), rects.menuCenter, rects.menuRadius * hotkeyScale, Color.White, false, actions.onOpenMenu),
            FloatingBtnSpec(QuickActionId.REWIND, showAnyQuick && profile.showRewindBtn, "REWIND", Icons.Filled.History, context.getString(R.string.a11y_hotkey_rewind), rects.rewindCenter, rects.rewindRadius * hotkeyScale, Color(0xFFA855F7), rewindActive, actions.onRewindTap),
            FloatingBtnSpec(QuickActionId.FAST_FORWARD, showAnyQuick && profile.showFastForwardBtn, "FAST_FORWARD", Icons.Filled.FastForward, context.getString(R.string.a11y_hotkey_ff), rects.fastForwardCenter, rects.fastForwardRadius * hotkeyScale, STORM_HOTKEY_CRIMSON, fastForwardActive, actions.onToggleFastForward),
            FloatingBtnSpec(QuickActionId.QUICK_SAVE, showAnyQuick && profile.showQuickSaveBtn, "QUICK_SAVE", Icons.Filled.Save, context.getString(R.string.a11y_hotkey_save), rects.quickSaveCenter, rects.quickSaveRadius * hotkeyScale, Color(0xFF38BDF8), false, actions.onQuickSave),
            FloatingBtnSpec(QuickActionId.QUICK_LOAD, showAnyQuick && profile.showQuickLoadBtn, "QUICK_LOAD", Icons.Filled.Upload, context.getString(R.string.a11y_hotkey_load), rects.quickLoadCenter, rects.quickLoadRadius * hotkeyScale, Color(0xFFA855F7), false, actions.onQuickLoad),
            FloatingBtnSpec(QuickActionId.SCREENSHOT, showAnyQuick && profile.showScreenshotBtn, "SCREENSHOT", Icons.Filled.CameraAlt, context.getString(R.string.a11y_hotkey_screenshot), rects.screenshotCenter, rects.screenshotRadius * hotkeyScale, Color(0xFF00E5FF), false, actions.onTakeScreenshot),
        )
        specs.forEach { spec ->
            val cb: () -> Unit = { triggerHapticTick(vibrator, profile.hapticsEnabled); spec.onAction() }
            touchState.quickCallbacks[spec.id] = cb
            if (spec.visible) {
                FloatingQuickActionButton(
                    icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides[spec.iconKey]) ?: spec.fallbackIcon,
                    center = spec.center, radiusPx = spec.radius, accent = spec.accent,
                    borderGlow = if (spec.id == QuickActionId.REWIND) STORM_HOTKEY_REWIND_RING else STORM_HOTKEY_CRIMSON,
                    active = spec.active, alpha = alpha, hotkeyStyle = profile.hotkeyStyle,
                    pulseGlow = spec.id == QuickActionId.FAST_FORWARD || spec.id == QuickActionId.REWIND,
                    badgeText = when {
                        spec.id == QuickActionId.FAST_FORWARD && fastForwardActive -> formatFastForwardSpeedBadge(fastForwardMultiplier, maxSpeedLabel)
                        spec.id == QuickActionId.REWIND && rewindActive -> formatRewindSpeedBadge(rewindSpeedMultiplier)
                        else -> null
                    },
                    contentDescription = spec.contentDesc,
                    onBoundsChanged = { touchState.quickBounds[spec.id] = it }, onClick = cb,
                )
            } else touchState.quickBounds.remove(spec.id)
        }
        if (hasPlatformControls) {
            Box(modifier = Modifier.fillMaxWidth().padding(top = with(density) { (safeTopPx + 4f).toDp() }), contentAlignment = Alignment.TopCenter) {
                SystemControlsToggleButton(system, pointerActive, isMsu1Active, style.glow, platformPopupOpen, profile.hotkeyStyle, onClick = togglePopup, pillMode = true)
            }
            if (platformPopupOpen) {
                Box(modifier = Modifier.fillMaxWidth().padding(top = with(density) { (safeTopPx + 4f).toDp() } + 34.dp), contentAlignment = Alignment.TopCenter) {
                    PlatformControlsPopupCard(system, pointerActive, pointerAimMode, isMsu1Active, style.glow, actions, onDismiss = { platformPopupOpen = false }, modifier = Modifier.widthIn(min = 230.dp, max = 280.dp))
                }
            }
        }
        StormFastForwardRadialMenu(radialState, fastForwardMultiplier, style.glow, viewportW, viewportH, safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, vibrator, profile.hapticsEnabled, onFastForwardMultiplierChanged)
        StormRewindRadialMenu(rwRadialState, rewindSpeedMultiplier, style.glow, viewportW, viewportH, safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, vibrator, profile.hapticsEnabled, onRewindSpeedMultiplierChanged)
        return
    }

    touchState.quickBounds.clear()
    touchState.quickCallbacks.clear()
    touchState.quickGestureHandlers.clear()

    if (!effectiveLayout.isLandscape && !effectiveLayout.isStretchMode) {
        val dock = effectiveLayout.dockBarRect
        val dockW = with(density) { dock.width.toDp() }
        val dockH = with(density) { dock.height.toDp() }
        val swapped = profile.swapDpadAndStick
        val rawHotkeys = if (swapped) orderedHotkeys.asReversed() else orderedHotkeys
        val displayHotkeys = rawHotkeys.take(if (hasPlatformControls) 7 else 8)
        val itemCount = (displayHotkeys.size + if (hasPlatformControls) 1 else 0).coerceIn(1, 8)
        val availW = (dockW - 16.dp).coerceAtLeast(80.dp)
        val desiredGap = (6.dp * hotkeyScale).coerceIn(4.dp, 8.dp)
        val desiredBtn = (34.dp * hotkeyScale).coerceIn(28.dp, 38.dp)
        val gap = if (itemCount <= 1) {
            0.dp
        } else {
            ((availW - desiredBtn * itemCount) / (itemCount - 1)).coerceIn(4.dp, desiredGap)
        }
        val maxFitBtn = if (itemCount <= 1) availW else (availW - gap * (itemCount - 1)) / itemCount
        val btnSize = if (maxFitBtn >= 28.dp) {
            minOf(desiredBtn, maxFitBtn).coerceIn(28.dp, 38.dp)
        } else {
            maxFitBtn.coerceAtLeast(22.dp)
        }
        val iconSize = (btnSize * 0.53f).coerceIn(13.dp, 21.dp)

        @Composable
        fun SystemToggleBtn() {
            if (hasPlatformControls) {
                SystemControlsToggleButton(system, pointerActive, isMsu1Active, style.glow, platformPopupOpen, profile.hotkeyStyle, onClick = togglePopup, pillMode = false, sizeDp = btnSize, iconSizeDp = iconSize)
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(dock.left.roundToInt(), dock.top.roundToInt()) }
                .size(dockW, dockH)
                .background(STORM_HOTKEY_DOCK_BG)
                .drawBehind {
                    val strokePx = 0.8.dp.toPx()
                    val hairline = STORM_HOTKEY_CRIMSON.copy(alpha = 0.28f)
                    drawLine(hairline, Offset(0f, strokePx * 0.5f), Offset(size.width, strokePx * 0.5f), strokePx)
                    drawLine(hairline, Offset(0f, size.height - strokePx * 0.5f), Offset(size.width, size.height - strokePx * 0.5f), strokePx)
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            ) {
                if (swapped) SystemToggleBtn()
                displayHotkeys.forEach { item ->
                    val isFf = item.key == "FAST_FORWARD"
                    val isRw = item.key == "REWIND"
                    StormDrawerIconButton(
                        icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides[item.key]) ?: item.fallbackIcon,
                        accent = item.accent, borderGlow = if (isRw) STORM_HOTKEY_REWIND_RING else STORM_HOTKEY_CRIMSON, active = item.active, onClick = item.onClick,
                        sizeDp = btnSize, iconSizeDp = iconSize, hotkeyStyle = profile.hotkeyStyle,
                        pulseGlow = item.pulseGlow, badgeText = item.badgeText, contentDescription = item.contentDesc,
                        speedGestureBridge = when { isFf -> ffGestureBridge; isRw -> rwGestureBridge; else -> null },
                    )
                }
                if (!swapped) SystemToggleBtn()
            }
        }
    } else if (effectiveLayout.hasSideWings) {
        val lw = effectiveLayout.leftWingRect
        val rw = effectiveLayout.rightWingRect
        val lwDp = with(density) { lw.width.toDp() }
        val rwDp = with(density) { rw.width.toDp() }
        val topOffsetPx = with(density) { 4.dp.toPx() }
        val gap8Px = with(density) { 12.dp.toPx() }
        val leftControlsTopPx = computeLeftWingControlsTopPx(profile, meta, rects) ?: lw.bottom
        val rightControlsTopPx = computeRightWingControlsTopPx(profile, meta, rects) ?: rw.bottom
        val minWingClearancePx = with(density) { 48.dp.toPx() }
        val leftMaxHeightDp = with(density) { ((leftControlsTopPx - gap8Px).coerceAtLeast(lw.top + topOffsetPx + minWingClearancePx) - (lw.top + topOffsetPx)).coerceAtLeast(48f).toDp() }
        val rightMaxHeightDp = with(density) { ((rightControlsTopPx - gap8Px).coerceAtLeast(rw.top + topOffsetPx + minWingClearancePx) - (rw.top + topOffsetPx)).coerceAtLeast(48f).toDp() }

        val swapped = profile.swapDpadAndStick
        val splitIdx = (orderedHotkeys.size + 1) / 2
        val dpadWingHotkeys = orderedHotkeys.take(splitIdx)
        val abWingHotkeys = orderedHotkeys.drop(splitIdx)
        val leftHotkeys = if (swapped) abWingHotkeys else dpadWingHotkeys
        val rightHotkeys = if (swapped) dpadWingHotkeys else abWingHotkeys
        val wingHotkeyStyle = profile.hotkeyStyle
        val spacingDp = 6.dp
        val sharedWingW = minOf((lwDp - 6.dp).coerceAtLeast(78.dp), (rwDp - 6.dp).coerceAtLeast(78.dp))
        val dpadWingReservedDp = if (hasPlatformControls) 32.dp else 0.dp
        val leftReservedDp = if (swapped) 0.dp else dpadWingReservedDp
        val rightReservedDp = if (swapped) dpadWingReservedDp else 0.dp
        val sharedGridMaxH = minOf((leftMaxHeightDp - leftReservedDp).coerceAtLeast(36.dp), (rightMaxHeightDp - rightReservedDp).coerceAtLeast(36.dp))
        val maxRows = maxOf(if (leftHotkeys.size > 2) (leftHotkeys.size + 1) / 2 else 1, if (rightHotkeys.size > 2) (rightHotkeys.size + 1) / 2 else 1)
        val maxCols = if (leftHotkeys.size >= 2 || rightHotkeys.size >= 2) 2 else 1
        // E250: Landscape wing hotkeys >= 46dp base (>= 1.5x larger than crushed hotkeys)
        val desiredBtnDp = (46.dp * hotkeyScale).coerceIn(38.dp, 54.dp)
        val fitW = ((sharedWingW - spacingDp * (maxCols - 1)) / maxCols.toFloat()).coerceAtLeast(36.dp)
        val fitH = ((sharedGridMaxH - spacingDp * (maxRows - 1)) / maxRows.toFloat()).coerceAtLeast(34.dp)
        val symmetricBtnDp = minOf(desiredBtnDp, fitW, fitH).coerceIn(34.dp, 54.dp)

        @Composable
        fun LandscapeWingColumn(wingRect: Rect, wingWidthDp: Dp, maxHeightDp: Dp, items: List<OrderedHotkeySpec>, isDpadSide: Boolean, isLeftWing: Boolean) {
            val rows = if (items.isEmpty()) 0 else if (items.size > 2) (items.size + 1) / 2 else 1
            val gridH = if (rows == 0) 0.dp else symmetricBtnDp * rows + spacingDp * (rows - 1)
            val remainingAfterGrid = maxHeightDp - gridH - (if (items.isNotEmpty()) 4.dp else 0.dp)
            Column(
                modifier = Modifier.offset { IntOffset(wingRect.left.roundToInt(), (wingRect.top + topOffsetPx).roundToInt()) }.width(wingWidthDp).heightIn(max = maxHeightDp).clipToBounds().padding(horizontal = 4.dp),
                horizontalAlignment = if (isLeftWing) Alignment.Start else Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (items.isNotEmpty()) LandscapeWingHotkeysGrid(items, profile, style.glow, wingHotkeyStyle, symmetricBtnDp, spacingDp, ffGestureBridge, rwGestureBridge)
                if (isDpadSide && hasPlatformControls && remainingAfterGrid >= 30.dp) {
                    SystemControlsToggleButton(system, pointerActive, isMsu1Active, style.glow, platformPopupOpen, wingHotkeyStyle, onClick = togglePopup, pillMode = true)
                }
            }
        }

        LandscapeWingColumn(lw, lwDp, leftMaxHeightDp, leftHotkeys, isDpadSide = !swapped, isLeftWing = true)
        LandscapeWingColumn(rw, rwDp, rightMaxHeightDp, rightHotkeys, isDpadSide = swapped, isLeftWing = false)
    } else {
        val handle = effectiveLayout.edgeHandleRect
        val hx = if (handle != Rect.Zero) handle.left.roundToInt() else safeLeftPx.roundToInt()
        val hy = if (handle != Rect.Zero) handle.top.roundToInt() else safeTopPx.roundToInt()
        val btnSize = (34.dp * hotkeyScale.coerceIn(0.80f, 1.25f)).coerceIn(28.dp, 42.dp)
        val iconSize = (btnSize * 0.52f).coerceIn(14.dp, 22.dp)
        val swapped = profile.swapDpadAndStick
        val displayHotkeys = if (swapped) orderedHotkeys.asReversed() else orderedHotkeys
        FlowRow(modifier = Modifier.offset { IntOffset(hx, hy) }.alpha(0.82f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (swapped && hasPlatformControls) SystemControlsToggleButton(system, pointerActive, isMsu1Active, style.glow, platformPopupOpen, profile.hotkeyStyle, onClick = togglePopup, pillMode = false, sizeDp = btnSize, iconSizeDp = iconSize)
            displayHotkeys.forEach { item ->
                val isFf = item.key == "FAST_FORWARD"
                val isRw = item.key == "REWIND"
                StormDrawerIconButton(
                    icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides[item.key]) ?: item.fallbackIcon,
                    accent = item.accent, borderGlow = if (isRw) STORM_HOTKEY_REWIND_RING else STORM_HOTKEY_CRIMSON, active = item.active, onClick = item.onClick,
                    sizeDp = btnSize, iconSizeDp = iconSize, hotkeyStyle = profile.hotkeyStyle,
                    pulseGlow = item.pulseGlow, badgeText = item.badgeText, contentDescription = item.contentDesc,
                    speedGestureBridge = when { isFf -> ffGestureBridge; isRw -> rwGestureBridge; else -> null },
                )
            }
            if (!swapped && hasPlatformControls) SystemControlsToggleButton(system, pointerActive, isMsu1Active, style.glow, platformPopupOpen, profile.hotkeyStyle, onClick = togglePopup, pillMode = false, sizeDp = btnSize, iconSizeDp = iconSize)
        }
    }

    if (platformPopupOpen && hasPlatformControls) {
        if (!effectiveLayout.isLandscape && !effectiveLayout.isStretchMode) {
            val deck = effectiveLayout.controlsDeckRect
            val controlsTopPx = computePortraitControlsTopPx(profile, meta, rects) ?: deck.bottom
            val deckWDp = with(density) { deck.width.toDp() }
            val popupW = (deckWDp - 16.dp).coerceIn(220.dp, 300.dp)
            val topPx = effectiveLayout.dockBarRect.bottom + with(density) { 6.dp.toPx() }
            val maxHPx = (controlsTopPx - with(density) { 8.dp.toPx() } - topPx).coerceAtLeast(with(density) { 72.dp.toPx() })
            val leftPx = deck.center.x - with(density) { popupW.toPx() } * 0.5f
            PlatformControlsPopupCard(system, pointerActive, pointerAimMode, isMsu1Active, style.glow, actions, onDismiss = { platformPopupOpen = false }, modifier = Modifier.offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }.width(popupW).heightIn(max = with(density) { maxHPx.toDp() }))
        } else if (effectiveLayout.hasSideWings) {
            val gameW = with(density) { effectiveLayout.gameRect.width.toDp() }
            val popupW = (gameW - 16.dp).coerceIn(224.dp, 276.dp)
            val leftPx = effectiveLayout.gameRect.center.x - with(density) { popupW.toPx() } * 0.5f
            val topPx = maxOf(safeTopPx + with(density) { 8.dp.toPx() }, with(density) { 12.dp.toPx() })
            PlatformControlsPopupCard(system, pointerActive, pointerAimMode, isMsu1Active, style.glow, actions, onDismiss = { platformPopupOpen = false }, modifier = Modifier.offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }.width(popupW))
        } else {
            Box(modifier = Modifier.fillMaxWidth().padding(top = with(density) { safeTopPx.toDp() } + 44.dp), contentAlignment = Alignment.TopCenter) {
                PlatformControlsPopupCard(system, pointerActive, pointerAimMode, isMsu1Active, style.glow, actions, onDismiss = { platformPopupOpen = false }, modifier = Modifier.widthIn(min = 230.dp, max = 280.dp))
            }
        }
    }
    StormFastForwardRadialMenu(
        state = radialState,
        currentMultiplier = fastForwardMultiplier,
        glow = style.glow,
        viewportW = viewportW,
        viewportH = viewportH,
        safeLeftPx = safeLeftPx,
        safeTopPx = safeTopPx,
        safeRightPx = safeRightPx,
        safeBottomPx = safeBottomPx,
        vibrator = vibrator,
        hapticsEnabled = profile.hapticsEnabled,
        onSelectSpeed = onFastForwardMultiplierChanged,
    )
    StormRewindRadialMenu(
        state = rwRadialState,
        currentMultiplier = rewindSpeedMultiplier,
        glow = style.glow,
        viewportW = viewportW,
        viewportH = viewportH,
        safeLeftPx = safeLeftPx,
        safeTopPx = safeTopPx,
        safeRightPx = safeRightPx,
        safeBottomPx = safeBottomPx,
        vibrator = vibrator,
        hapticsEnabled = profile.hapticsEnabled,
        onSelectSpeed = onRewindSpeedMultiplierChanged,
    )
}
