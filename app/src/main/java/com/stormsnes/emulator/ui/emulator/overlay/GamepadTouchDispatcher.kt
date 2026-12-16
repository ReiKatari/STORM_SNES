package com.stormsnes.emulator.ui.emulator.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInteropFilter
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.SystemOverlayProfile
import ru.stormgames.snes.NativeCore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

internal const val VIS_SELECT = 1 shl 0
internal const val VIS_START = 1 shl 1
internal const val VIS_L = 1 shl 2
internal const val VIS_R = 1 shl 3
internal const val VIS_SPECIAL = 1 shl 4
internal const val VIS_COIN = 1 shl 5
internal const val VIS_1P = 1 shl 6

internal data class PillHitResult(
    val coreMask: Int,
    val visualBit: Int,
)

internal fun resolveVibrator(context: Context): Vibrator? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}.getOrNull()

internal fun triggerHapticTick(vibrator: Vibrator?, enabled: Boolean) {
    if (!enabled || vibrator == null) return
    runCatching {
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(14L, 90))
        }
    }
}

internal data class QuickHoldGestureHandler(
    val onDown: (Offset) -> Unit,
    val onMove: (Offset) -> Unit,
    val onUp: () -> Unit,
    val onCancel: () -> Unit = onUp,
)

internal class GamepadTouchState {
    var activeTouchMask by mutableIntStateOf(0)
    var activeTurboMask by mutableIntStateOf(0)
    var activeVisualControlBits by mutableIntStateOf(0)
    val touchMaskProvider: () -> Int = { activeTouchMask }
    val turboMaskProvider: () -> Int = { activeTurboMask }
    val visualControlMaskProvider: () -> Int = { activeVisualControlBits }

    val pointerButtons: MutableMap<Int, Int> = mutableMapOf()
    val pointerVisualControl: MutableMap<Int, Int> = mutableMapOf()
    val pointerTurboButtons: MutableMap<Int, Int> = mutableMapOf()
    val quickBounds: SnapshotStateMap<QuickActionId, Rect> = mutableStateMapOf()
    val pointerQuickButtons: MutableMap<Int, QuickActionId> = mutableMapOf()
    val quickCallbacks: MutableMap<QuickActionId, () -> Unit> = mutableMapOf()
    val quickGestureHandlers: MutableMap<QuickActionId, QuickHoldGestureHandler> = mutableMapOf()

    var stickDx by mutableFloatStateOf(0f)
    var stickDy by mutableFloatStateOf(0f)
    var stickPointerId by mutableIntStateOf(-1)
    var floatingStickOrigin by mutableStateOf<Offset?>(null)
    val stickDxProvider: () -> Float = { stickDx }
    val stickDyProvider: () -> Float = { stickDy }
    val floatingStickOriginProvider: () -> Offset? = { floatingStickOrigin }

    var rightStickDx by mutableFloatStateOf(0f)
    var rightStickDy by mutableFloatStateOf(0f)
    var rightStickPointerId by mutableIntStateOf(-1)
    var rightStickHotkeyDir by mutableIntStateOf(0)
    val rightStickDxProvider: () -> Float = { rightStickDx }
    val rightStickDyProvider: () -> Float = { rightStickDy }
}

@Composable
internal fun rememberGamepadTouchState(): GamepadTouchState = remember { GamepadTouchState() }

private fun angleTo8WayMask(angleDeg: Double, rightBit: Int, downBit: Int, leftBit: Int, upBit: Int): Int {
    return when {
        angleDeg >= 337.5 || angleDeg < 22.5 -> rightBit
        angleDeg < 67.5 -> rightBit or downBit
        angleDeg < 112.5 -> downBit
        angleDeg < 157.5 -> downBit or leftBit
        angleDeg < 202.5 -> leftBit
        angleDeg < 247.5 -> leftBit or upBit
        angleDeg < 292.5 -> upBit
        else -> upBit or rightBit
    }
}

internal fun resolveDirectionalMask(
    dx: Float,
    dy: Float,
    dpadRadius: Float,
    useAnalogOrArcade: Boolean,
): Int {
    val dist = hypot(dx, dy)
    if (useAnalogOrArcade) {
        val deadzone = dpadRadius * 0.14f
        if (dist < deadzone) return 0
        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
        if (angle < 0.0) angle += 360.0
        return angleTo8WayMask(angle, NativeCore.KEY_RIGHT, NativeCore.KEY_DOWN, NativeCore.KEY_LEFT, NativeCore.KEY_UP)
    }
    val dead = dpadRadius * 0.22f
    var mask = 0
    if (dx < -dead) mask = mask or NativeCore.KEY_LEFT
    if (dx > dead) mask = mask or NativeCore.KEY_RIGHT
    if (dy < -dead) mask = mask or NativeCore.KEY_UP
    if (dy > dead) mask = mask or NativeCore.KEY_DOWN
    return mask
}

private fun clampStickDisplacement(dx: Float, dy: Float, radius: Float): Pair<Float, Float> {
    val maxTravel = radius * 0.44f
    val dist = hypot(dx, dy)
    return if (dist > maxTravel && dist > 0.001f) {
        val s = maxTravel / dist
        (dx * s) to (dy * s)
    } else {
        dx to dy
    }
}

private fun isInsideCircleArea(pt: Offset, center: Offset, radius: Float, multiplier: Float): Boolean {
    val dx = pt.x - center.x
    val dy = pt.y - center.y
    val hitR = radius * multiplier
    return dx * dx + dy * dy <= hitR * hitR
}

internal fun isInsideFloatingStickZone(
    pt: Offset,
    layout: PlayfieldLayout,
    swapDpadAndStick: Boolean,
): Boolean {
    val w = layout.containerW.toFloat().coerceAtLeast(1f)
    val inHalf = if (!swapDpadAndStick) pt.x < w * 0.5f else pt.x >= w * 0.5f
    val inPortraitArea = layout.isLandscape || layout.isStretchMode || pt.y >= layout.dockBarRect.bottom
    return inHalf && inPortraitArea
}

private data class PillCandidate(
    val center: Offset,
    val w: Float,
    val h: Float,
    val coreMask: Int,
    val visualBit: Int,
)

internal fun resolvePillHitAt(
    pt: Offset,
    rects: ResolvedControlRects,
    meta: PlatformLayoutMeta,
): PillHitResult {
    val pills = ArrayList<PillCandidate>(7)
    if (meta.showSelectButton) {
        pills.add(PillCandidate(rects.selectCenter, rects.selectW, rects.selectH, NativeCore.KEY_SELECT, VIS_SELECT))
    }
    if (meta.showStartButton) {
        pills.add(PillCandidate(rects.startCenter, rects.startW, rects.startH, NativeCore.KEY_START, VIS_START))
    }
    if (meta.showPlatActions) {
        pills.add(PillCandidate(rects.shoulderLCenter, rects.shoulderLW, rects.shoulderLH, NativeCore.KEY_L, VIS_L))
        pills.add(PillCandidate(rects.shoulderRCenter, rects.shoulderRW, rects.shoulderRH, NativeCore.KEY_R, VIS_R))
    }
    if (meta.showSpecialPill) {
        pills.add(PillCandidate(rects.specialCenter, rects.specialW, rects.specialH, NativeCore.KEY_SELECT or NativeCore.KEY_START, VIS_SPECIAL))
    }
    if (meta.showNssPills) {
        pills.add(PillCandidate(rects.nssCoinCenter, rects.nssCoinW, rects.nssCoinH, NativeCore.KEY_COIN, VIS_COIN))
        pills.add(PillCandidate(rects.nss1pCenter, rects.nss1pW, rects.nss1pH, NativeCore.KEY_1P, VIS_1P))
    }
    var bestHit: PillHitResult? = null
    var bestD2 = Float.MAX_VALUE
    for (i in pills.indices) {
        val p = pills[i]
        var minStackedHalfDist = Float.MAX_VALUE
        for (j in pills.indices) {
            if (i == j) continue
            val other = pills[j]
            if (abs(p.center.x - other.center.x) <= (p.w + other.w) * 0.60f) {
                val halfDist = abs(p.center.y - other.center.y) * 0.5f
                if (halfDist < minStackedHalfDist) minStackedHalfDist = halfDist
            }
        }
        val maxHalfH = if (minStackedHalfDist < Float.MAX_VALUE) {
            minOf(p.h * 0.65f, minStackedHalfDist * 0.90f)
        } else {
            p.h * 0.65f
        }
        if (abs(pt.x - p.center.x) <= p.w * 0.60f && abs(pt.y - p.center.y) <= maxHalfH) {
            val dx = pt.x - p.center.x
            val dy = pt.y - p.center.y
            val d2 = dx * dx + dy * dy
            if (d2 < bestD2) {
                bestD2 = d2
                bestHit = PillHitResult(p.coreMask, p.visualBit)
            }
        }
    }
    return bestHit ?: PillHitResult(0, 0)
}

internal fun resolveNonDpadHitAt(
    pt: Offset,
    rects: ResolvedControlRects,
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
): PillHitResult {
    if (profile.showABButtons) {
        val candidates = listOf(
            Triple(rects.btnACenter, rects.btnARadius, NativeCore.KEY_A),
            Triple(rects.btnBCenter, rects.btnBRadius, NativeCore.KEY_B),
            Triple(rects.btnXCenter, rects.btnXRadius, NativeCore.KEY_X),
            Triple(rects.btnYCenter, rects.btnYRadius, NativeCore.KEY_Y),
        )
        var bestBit = 0
        var bestD2 = Float.MAX_VALUE
        for ((c, rad, bit) in candidates) {
            val hitR2 = (rad * 1.18f) * (rad * 1.18f)
            val dx = pt.x - c.x
            val dy = pt.y - c.y
            val d2 = dx * dx + dy * dy
            if (d2 <= hitR2 && d2 < bestD2) {
                bestD2 = d2
                bestBit = bit
            }
        }
        if (bestBit != 0) return PillHitResult(bestBit, 0)
    }
    return resolvePillHitAt(pt, rects, meta)
}

private fun resolveTurboMaskAt(pt: Offset, rects: ResolvedControlRects, profile: SystemOverlayProfile): Int {
    if (!profile.showTurboButtons) return 0
    if (isInsideCircleArea(pt, rects.turboACenter, rects.turboARadius, 1.24f)) return NativeCore.KEY_A
    if (isInsideCircleArea(pt, rects.turboBCenter, rects.turboBRadius, 1.24f)) return NativeCore.KEY_B
    return 0
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.gamepadTouchDispatcher(
    state: GamepadTouchState,
    rects: ResolvedControlRects,
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    effectiveLayout: PlayfieldLayout,
    hideGameplayControls: Boolean,
    vibrator: Vibrator?,
    onKeyMaskChanged: (Int) -> Unit,
    onTurboMaskChanged: (Int) -> Unit,
    onToggleFastForward: () -> Unit,
    onRewindTap: () -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
): Modifier {
    val curRects by rememberUpdatedState(rects)
    val curProfile by rememberUpdatedState(profile)
    val curMeta by rememberUpdatedState(meta)
    val curLayout by rememberUpdatedState(effectiveLayout)
    val curHide by rememberUpdatedState(hideGameplayControls)
    val curKeyMaskCb by rememberUpdatedState(onKeyMaskChanged)
    val curTurboMaskCb by rememberUpdatedState(onTurboMaskChanged)
    val curFfCb by rememberUpdatedState(onToggleFastForward)
    val curRewCb by rememberUpdatedState(onRewindTap)
    val curQsCb by rememberUpdatedState(onQuickSave)
    val curQlCb by rememberUpdatedState(onQuickLoad)

    return this.pointerInteropFilter { ev ->
        val r = curRects
        val prof = curProfile
        val m = curMeta
        val layout = curLayout
        val hide = curHide
        val rawLeftMode = prof.effectiveLeftControlMode()
        val leftMode = if (m.isArcadeSystem && rawLeftMode == 0) 1 else rawLeftMode
        val isFloatingStick = leftMode == 2 && prof.showDpad
        val useAnalogOrArcade = leftMode != 0 || m.isArcadeSystem

        fun resolveRightStickMasks(dx: Float, dy: Float): Pair<Int, Int> {
            val dist = hypot(dx, dy)
            val deadzone = r.rightStickRadius * 0.18f
            if (dist < deadzone) {
                state.rightStickHotkeyDir = 0
                return 0 to 0
            }
            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
            if (angle < 0.0) angle += 360.0
            return when (m.rightStickMapping) {
                RightStickMapping.DPAD ->
                    angleTo8WayMask(angle, NativeCore.KEY_RIGHT, NativeCore.KEY_DOWN, NativeCore.KEY_LEFT, NativeCore.KEY_UP) to 0
                RightStickMapping.AB_LR ->
                    angleTo8WayMask(angle, NativeCore.KEY_A, NativeCore.KEY_B, NativeCore.KEY_X, NativeCore.KEY_Y) to 0
                RightStickMapping.TURBO_AB ->
                    0 to angleTo8WayMask(angle, NativeCore.KEY_A, NativeCore.KEY_B, NativeCore.KEY_X, NativeCore.KEY_Y)
                RightStickMapping.HOTKEYS -> {
                    val activateThreshold = r.rightStickRadius * 0.50f
                    val releaseThreshold = r.rightStickRadius * 0.24f
                    if (dist < releaseThreshold) {
                        state.rightStickHotkeyDir = 0
                    } else if (dist >= activateThreshold) {
                        val dir = if (abs(dx) >= abs(dy)) (if (dx >= 0f) 1 else 2) else (if (dy < 0f) 3 else 4)
                        if (state.rightStickHotkeyDir != dir) {
                            state.rightStickHotkeyDir = dir
                            triggerHapticTick(vibrator, prof.hapticsEnabled)
                            when (dir) { 1 -> curFfCb(); 2 -> curRewCb(); 3 -> curQsCb(); 4 -> curQlCb() }
                        }
                    }
                    0 to 0
                }
            }
        }

        fun dispatchQuickAt(pt: Offset): QuickActionId? {
            for ((id, rect) in state.quickBounds) {
                if (rect.contains(pt)) {
                    val handler = state.quickGestureHandlers[id]
                    if (handler != null) handler.onDown(rect.center)
                    else state.quickCallbacks[id]?.invoke()
                    return id
                }
            }
            return null
        }

        fun applyNonDpadHit(pid: Int, hit: PillHitResult): Boolean {
            var didChange = false
            val prevMask = state.pointerButtons[pid] ?: 0
            val prevVis = state.pointerVisualControl[pid] ?: 0
            if (hit.coreMask != prevMask) {
                if (hit.coreMask == 0) state.pointerButtons.remove(pid) else state.pointerButtons[pid] = hit.coreMask
                didChange = true
            }
            if (hit.visualBit != prevVis) {
                if (hit.visualBit == 0) state.pointerVisualControl.remove(pid) else state.pointerVisualControl[pid] = hit.visualBit
                didChange = true
            }
            return didChange
        }

        val action = ev.actionMasked
        val idx = ev.actionIndex
        var changed = false
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pid = ev.getPointerId(idx)
                val pt = Offset(ev.getX(idx), ev.getY(idx))
                val quickId = dispatchQuickAt(pt)
                if (quickId != null) {
                    state.pointerQuickButtons[pid] = quickId
                } else if (!hide) {
                    if (!isFloatingStick && state.stickPointerId == -1 && prof.showDpad && isInsideCircleArea(pt, r.dpadCenter, r.dpadRadius, 1.25f)) {
                        state.stickPointerId = pid
                        val dx = pt.x - r.dpadCenter.x; val dy = pt.y - r.dpadCenter.y
                        val (sx, sy) = clampStickDisplacement(dx, dy, r.dpadRadius)
                        state.stickDx = sx; state.stickDy = sy
                        state.pointerButtons[pid] = resolveDirectionalMask(dx, dy, r.dpadRadius, useAnalogOrArcade)
                        changed = true
                    } else if (state.rightStickPointerId == -1 && prof.showRightStick && isInsideCircleArea(pt, r.rightStickCenter, r.rightStickRadius, 1.25f)) {
                        state.rightStickPointerId = pid
                        val dx = pt.x - r.rightStickCenter.x; val dy = pt.y - r.rightStickCenter.y
                        val (rx, ry) = clampStickDisplacement(dx, dy, r.rightStickRadius)
                        state.rightStickDx = rx; state.rightStickDy = ry
                        val (rm, rtm) = resolveRightStickMasks(dx, dy)
                        if (rm != 0) state.pointerButtons[pid] = rm
                        if (rtm != 0) state.pointerTurboButtons[pid] = rtm
                        changed = true
                    } else {
                        val hit = resolveNonDpadHitAt(pt, r, prof, m)
                        if (hit.coreMask != 0) {
                            if (applyNonDpadHit(pid, hit)) changed = true
                        } else {
                            val tMask = resolveTurboMaskAt(pt, r, prof)
                            if (tMask != 0) {
                                state.pointerTurboButtons[pid] = tMask
                                changed = true
                            } else if (isFloatingStick && state.stickPointerId == -1 && isInsideFloatingStickZone(pt, layout, prof.swapDpadAndStick)) {
                                state.stickPointerId = pid
                                state.floatingStickOrigin = pt
                                state.stickDx = 0f
                                state.stickDy = 0f
                                state.pointerButtons[pid] = 0
                                changed = true
                            }
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until ev.pointerCount) {
                    val pid = ev.getPointerId(i)
                    val pt = Offset(ev.getX(i), ev.getY(i))
                    val qId = state.pointerQuickButtons[pid]
                    if (qId != null) {
                        state.quickGestureHandlers[qId]?.onMove(pt)
                        continue
                    }
                    if (hide) continue
                    if (pid == state.stickPointerId) {
                        val origin = if (isFloatingStick) (state.floatingStickOrigin ?: r.dpadCenter) else r.dpadCenter
                        val dx = pt.x - origin.x; val dy = pt.y - origin.y
                        if (isFloatingStick || useAnalogOrArcade || (prof.showDpad && isInsideCircleArea(pt, origin, r.dpadRadius, 1.32f))) {
                            val (sx, sy) = clampStickDisplacement(dx, dy, r.dpadRadius)
                            state.stickDx = sx; state.stickDy = sy
                            val mask = resolveDirectionalMask(dx, dy, r.dpadRadius, useAnalogOrArcade)
                            if (mask != (state.pointerButtons[pid] ?: 0)) { state.pointerButtons[pid] = mask; changed = true }
                        } else {
                            state.stickPointerId = -1; state.stickDx = 0f; state.stickDy = 0f; state.floatingStickOrigin = null
                            val hit = resolveNonDpadHitAt(pt, r, prof, m)
                            if (applyNonDpadHit(pid, hit)) changed = true
                        }
                    } else if (pid == state.rightStickPointerId) {
                        val dx = pt.x - r.rightStickCenter.x; val dy = pt.y - r.rightStickCenter.y
                        val (rx, ry) = clampStickDisplacement(dx, dy, r.rightStickRadius)
                        state.rightStickDx = rx; state.rightStickDy = ry
                        val (rm, rtm) = resolveRightStickMasks(dx, dy)
                        if (rm != (state.pointerButtons[pid] ?: 0)) {
                            if (rm == 0) state.pointerButtons.remove(pid) else state.pointerButtons[pid] = rm
                            changed = true
                        }
                        if (rtm != (state.pointerTurboButtons[pid] ?: 0)) {
                            if (rtm == 0) state.pointerTurboButtons.remove(pid) else state.pointerTurboButtons[pid] = rtm
                            changed = true
                        }
                    } else if (!isFloatingStick && state.stickPointerId == -1 && prof.showDpad && isInsideCircleArea(pt, r.dpadCenter, r.dpadRadius, 1.25f)) {
                        state.stickPointerId = pid
                        state.pointerVisualControl.remove(pid)
                        val dx = pt.x - r.dpadCenter.x; val dy = pt.y - r.dpadCenter.y
                        val (sx, sy) = clampStickDisplacement(dx, dy, r.dpadRadius)
                        state.stickDx = sx; state.stickDy = sy
                        val mask = resolveDirectionalMask(dx, dy, r.dpadRadius, useAnalogOrArcade)
                        if (mask != (state.pointerButtons[pid] ?: 0)) { state.pointerButtons[pid] = mask; changed = true }
                    } else {
                        val hit = resolveNonDpadHitAt(pt, r, prof, m)
                        if (applyNonDpadHit(pid, hit)) changed = true
                        val tMask = if (hit.coreMask == 0) resolveTurboMaskAt(pt, r, prof) else 0
                        if (tMask != (state.pointerTurboButtons[pid] ?: 0)) {
                            if (tMask == 0) state.pointerTurboButtons.remove(pid) else state.pointerTurboButtons[pid] = tMask
                            changed = true
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pid = ev.getPointerId(idx)
                state.pointerQuickButtons.remove(pid)?.let { qId ->
                    state.quickGestureHandlers[qId]?.onUp()
                }
                if (pid == state.stickPointerId) {
                    state.stickPointerId = -1; state.stickDx = 0f; state.stickDy = 0f; state.floatingStickOrigin = null
                }
                if (pid == state.rightStickPointerId) {
                    state.rightStickPointerId = -1; state.rightStickDx = 0f; state.rightStickDy = 0f; state.rightStickHotkeyDir = 0
                }
                if (state.pointerButtons.remove(pid) != null) changed = true
                if (state.pointerVisualControl.remove(pid) != null) changed = true
                if (state.pointerTurboButtons.remove(pid) != null) changed = true
            }
            MotionEvent.ACTION_CANCEL -> {
                state.pointerQuickButtons.values.forEach { qId ->
                    state.quickGestureHandlers[qId]?.onCancel?.invoke()
                }
                state.pointerQuickButtons.clear()
                state.stickPointerId = -1; state.stickDx = 0f; state.stickDy = 0f; state.floatingStickOrigin = null
                state.rightStickPointerId = -1; state.rightStickDx = 0f; state.rightStickDy = 0f; state.rightStickHotkeyDir = 0
                if (state.pointerButtons.isNotEmpty()) { state.pointerButtons.clear(); changed = true }
                if (state.pointerVisualControl.isNotEmpty()) { state.pointerVisualControl.clear(); changed = true }
                if (state.pointerTurboButtons.isNotEmpty()) { state.pointerTurboButtons.clear(); changed = true }
            }
        }
        if (changed) {
            var combined = 0
            for (btnMask in state.pointerButtons.values) combined = combined or btnMask
            val prevCombined = state.activeTouchMask
            if (combined != prevCombined) {
                if ((combined and prevCombined.inv()) != 0) triggerHapticTick(vibrator, prof.hapticsEnabled)
                state.activeTouchMask = combined
                curKeyMaskCb(combined)
            }
            var combinedVisual = 0
            for (visBit in state.pointerVisualControl.values) combinedVisual = combinedVisual or visBit
            if (combinedVisual != state.activeVisualControlBits) {
                state.activeVisualControlBits = combinedVisual
            }
            var combinedTurbo = 0
            for (tMask in state.pointerTurboButtons.values) combinedTurbo = combinedTurbo or tMask
            if (combinedTurbo != state.activeTurboMask) {
                if ((combinedTurbo and state.activeTurboMask.inv()) != 0) triggerHapticTick(vibrator, prof.hapticsEnabled)
                state.activeTurboMask = combinedTurbo
                curTurboMaskCb(combinedTurbo)
            }
        }
        state.pointerButtons.isNotEmpty() || state.pointerTurboButtons.isNotEmpty() ||
            state.stickPointerId != -1 || state.rightStickPointerId != -1 || state.pointerQuickButtons.isNotEmpty()
    }
}
