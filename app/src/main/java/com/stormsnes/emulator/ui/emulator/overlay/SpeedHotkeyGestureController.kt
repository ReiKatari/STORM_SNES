package com.stormsnes.emulator.ui.emulator.overlay

import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val SPEED_HOTKEY_HOLD_THRESHOLD_MS = 260L
internal const val SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS = 280L

/**
 * Pure gesture state machine for Fast Forward and Rewind hotkeys:
 * - Single short tap (< 260ms): toggle ON/OFF
 * - Press-and-hold (>= 260ms): momentary active while held, OFF on release (no radial wheel)
 * - Fast double-tap (2nd down <= 280ms after 1st short tap up): restore pre-tap state and open radial speed wheel
 */
internal class SpeedHotkeyGestureStateMachine(
    private val isCurrentlyActive: () -> Boolean,
    private val onSetActiveState: (Boolean) -> Unit,
    private val onRestoreActiveState: (Boolean) -> Unit,
    private val onOpenRadialWheel: (Offset) -> Unit,
    private val onRadialDrag: (Offset) -> Unit = {},
    private val onRadialRelease: () -> Unit = {},
    private val holdThresholdMs: Long = SPEED_HOTKEY_HOLD_THRESHOLD_MS,
    private val doubleTapWindowMs: Long = SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS,
) {
    private var preFirstTapActiveState: Boolean = false
    private var pressDownMs: Long = -1L
    private var lastShortTapUpMs: Long = -1L
    private var isPressed: Boolean = false
    private var isHoldActive: Boolean = false
    private var isDoubleTapActive: Boolean = false

    fun onDown(nowMs: Long, anchorCenter: Offset): Boolean {
        isPressed = true
        if (lastShortTapUpMs >= 0L && (nowMs - lastShortTapUpMs) in 0L..doubleTapWindowMs) {
            lastShortTapUpMs = -1L
            pressDownMs = nowMs
            isHoldActive = false
            isDoubleTapActive = true
            onRestoreActiveState(preFirstTapActiveState)
            onOpenRadialWheel(anchorCenter)
            return true
        }
        preFirstTapActiveState = isCurrentlyActive()
        pressDownMs = nowMs
        isHoldActive = false
        isDoubleTapActive = false
        return false
    }

    fun onHoldTimeout(): Boolean {
        if (!isPressed || isDoubleTapActive || isHoldActive) return false
        isHoldActive = true
        lastShortTapUpMs = -1L
        onSetActiveState(true)
        return true
    }

    fun onMove(pointerInRoot: Offset) {
        if (isPressed && isDoubleTapActive) {
            onRadialDrag(pointerInRoot)
        }
    }

    fun onUp(nowMs: Long) {
        if (!isPressed) return
        isPressed = false
        if (isDoubleTapActive) {
            isDoubleTapActive = false
            lastShortTapUpMs = -1L
            onRadialRelease()
            return
        }
        val heldDuration = if (pressDownMs >= 0L) (nowMs - pressDownMs) else 0L
        if (isHoldActive || heldDuration >= holdThresholdMs) {
            isHoldActive = false
            lastShortTapUpMs = -1L
            onSetActiveState(false)
        } else {
            val next = !preFirstTapActiveState
            lastShortTapUpMs = nowMs
            onSetActiveState(next)
        }
    }

    fun onCancel() {
        val wasHold = isHoldActive
        isPressed = false
        isHoldActive = false
        isDoubleTapActive = false
        lastShortTapUpMs = -1L
        if (wasHold) {
            onSetActiveState(false)
        }
    }
}

internal class SpeedHotkeyGestureBridge(
    private val scope: CoroutineScope,
    private val machine: SpeedHotkeyGestureStateMachine,
    private val onHapticTick: () -> Unit,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() },
) {
    private var holdJob: Job? = null

    fun onDown(anchorCenter: Offset) {
        holdJob?.cancel()
        holdJob = null
        onHapticTick()
        val openedWheel = machine.onDown(timeProviderMs(), anchorCenter)
        if (!openedWheel) {
            holdJob = scope.launch {
                delay(SPEED_HOTKEY_HOLD_THRESHOLD_MS)
                if (machine.onHoldTimeout()) {
                    onHapticTick()
                }
            }
        }
    }

    fun onMove(pointerInRoot: Offset) {
        machine.onMove(pointerInRoot)
    }

    fun onUp() {
        holdJob?.cancel()
        holdJob = null
        machine.onUp(timeProviderMs())
    }

    fun onCancel() {
        holdJob?.cancel()
        holdJob = null
        machine.onCancel()
    }

    fun toQuickHoldHandler(): QuickHoldGestureHandler = QuickHoldGestureHandler(
        onDown = ::onDown,
        onMove = ::onMove,
        onUp = ::onUp,
        onCancel = ::onCancel,
    )
}

@Composable
internal fun rememberSpeedHotkeyBridge(
    isActive: Boolean,
    vibrator: Vibrator?,
    hapticsEnabled: Boolean,
    onSetActive: (Boolean) -> Unit,
    onRestoreActive: (Boolean) -> Unit,
    onOpenRadial: (Offset) -> Unit,
    onRadialDrag: (Offset) -> Unit,
    onRadialRelease: () -> Unit,
): SpeedHotkeyGestureBridge {
    val scope = rememberCoroutineScope()
    val curActive by rememberUpdatedState(isActive)
    val curSetActive by rememberUpdatedState(onSetActive)
    val curRestore by rememberUpdatedState(onRestoreActive)
    val curOpen by rememberUpdatedState(onOpenRadial)
    val curDrag by rememberUpdatedState(onRadialDrag)
    val curRelease by rememberUpdatedState(onRadialRelease)
    val curHaptics by rememberUpdatedState(hapticsEnabled)

    val bridge = remember(scope, vibrator) {
        val sm = SpeedHotkeyGestureStateMachine(
            isCurrentlyActive = { curActive },
            onSetActiveState = { curSetActive(it) },
            onRestoreActiveState = { curRestore(it) },
            onOpenRadialWheel = { curOpen(it) },
            onRadialDrag = { curDrag(it) },
            onRadialRelease = { curRelease() },
        )
        SpeedHotkeyGestureBridge(
            scope = scope,
            machine = sm,
            onHapticTick = { triggerHapticTick(vibrator, curHaptics) },
        )
    }
    DisposableEffect(bridge) {
        onDispose { bridge.onCancel() }
    }
    return bridge
}
