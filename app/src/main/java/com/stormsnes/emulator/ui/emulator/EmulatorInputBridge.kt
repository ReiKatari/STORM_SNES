package com.stormsnes.emulator.ui.emulator

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.util.SparseIntArray
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.ui.settings.SnesGamepadPortPrefs
import com.stormsnes.emulator.model.AppOrientation
import com.stormsnes.emulator.model.FastForwardMode
import com.stormsnes.emulator.model.GamepadAxisBinding
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.overlay.snesUiString
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.stormgames.snes.NativeCore
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.math.abs

internal class EmulatorInputBridge(
    private val context: Context,
    private val activityScope: CoroutineScope,
    private val controller: EmulatorController,
    private val onSetRewindHeld: (Boolean) -> Unit,
    private val onToggleOrientationLock: () -> Unit = {},
    private val isAxisBinding: (Int) -> Boolean = { code -> GamepadAxisBinding.isAxis(code) },
) {
    companion object {
        const val MAX_PLAYERS = 5
        const val DIR_POS = 1
        const val DIR_NEG = 2

        internal fun buildFastInputTable(
            slot: Int,
            isAxisBinding: (Int) -> Boolean = { code -> GamepadAxisBinding.isAxis(code) },
            keyCodeProvider: (PhysicalAction) -> Int,
        ): FastPlayerInputTable = buildFastInputTableImpl(slot, isAxisBinding, keyCodeProvider)

        internal fun evaluateAxisBindings(
            table: FastPlayerInputTable,
            slotHotkeys: BooleanArray,
            axisValueProvider: (Int) -> Float,
            onHotkeyChanged: (PhysicalAction, Boolean) -> Unit,
        ): AxisMotionEvalResult = evaluateAxisBindingsImpl(table, slotHotkeys, axisValueProvider, onHotkeyChanged)
    }

    val isGamepadConnectedState = mutableStateOf(false)
    val touchKeyMask = AtomicInteger(0)
    val touchTurboMask = AtomicInteger(0)
    val playerKeyMasks = AtomicIntegerArray(MAX_PLAYERS)
    val playerTurboMasks = AtomicIntegerArray(MAX_PLAYERS)
    val playerAxisKeyMasks = AtomicIntegerArray(MAX_PLAYERS)
    val playerAxisTurboMasks = AtomicIntegerArray(MAX_PLAYERS)
    val playerAxisDpadMasks = AtomicIntegerArray(MAX_PLAYERS)
    val sensorKeyMask = AtomicInteger(0)

    val pointerReticleState = mutableStateOf<Pair<Offset, Long>?>(null)
    val pointerReticleNormalizedState = mutableStateOf<Offset?>(null)
    val pointerFlashPulseState = mutableLongStateOf(0L)

    private var inputManagerRef: InputManager? = null
    private var inputDeviceListener: InputManager.InputDeviceListener? = null

    @Volatile private var deviceIdToPlayerSlot = SparseIntArray()
    @Volatile private var fastInputTables: Array<FastPlayerInputTable?> = arrayOfNulls(MAX_PLAYERS)
    @Volatile private var playerDeadzones = FloatArray(MAX_PLAYERS) { 0.45f }
    private val activeAxisHotkeys = Array(MAX_PLAYERS) { BooleanArray(PhysicalAction.entries.size) }

    fun registerDeviceListener() {
        val im = context.getSystemService(InputManager::class.java) ?: return
        inputManagerRef = im
        refreshConnectedGamepadState()
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedGamepadState()
            override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedGamepadState()
            override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedGamepadState()
        }
        inputDeviceListener = listener
        im.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
    }

    fun unregisterDeviceListener() {
        inputDeviceListener?.let { l -> inputManagerRef?.unregisterInputDeviceListener(l) }
        inputDeviceListener = null
    }

    fun rebuildFastInputCache() {
        refreshConnectedGamepadState()
        val tables = arrayOfNulls<FastPlayerInputTable>(MAX_PLAYERS)
        val deadzones = FloatArray(MAX_PLAYERS) { 0.45f }
        for (slot in 0 until MAX_PLAYERS) {
            activeAxisHotkeys[slot].fill(false)
            deadzones[slot] = SnesGamepadPortPrefs.getPlayerDeadzone(context, slot)
            tables[slot] = buildFastInputTable(slot, isAxisBinding) { act ->
                if (slot == 0) SnesPrefs.getKeyCodeForAction(act)
                else SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, slot, act)
            }
        }
        playerDeadzones = deadzones
        fastInputTables = tables
    }

    fun refreshConnectedGamepadState() {
        val im = inputManagerRef ?: context.getSystemService(InputManager::class.java) ?: return
        val swapped = SnesGamepadPortPrefs.isP1P2Swapped(context)
        val (connected, slotMap) = discoverGamepadDeviceSlots(context, im, MAX_PLAYERS, swapped)
        deviceIdToPlayerSlot = slotMap
        isGamepadConnectedState.value = connected
        val activeSlots = BooleanArray(MAX_PLAYERS)
        for (i in 0 until slotMap.size()) {
            val s = slotMap.valueAt(i)
            if (s in 0 until MAX_PLAYERS) activeSlots[s] = true
        }
        var clearedAny = false
        for (slot in 0 until MAX_PLAYERS) {
            if (!activeSlots[slot] && (playerKeyMasks.get(slot) != 0 || playerTurboMasks.get(slot) != 0 ||
                    playerAxisKeyMasks.get(slot) != 0 || playerAxisTurboMasks.get(slot) != 0 ||
                    playerAxisDpadMasks.get(slot) != 0)) {
                playerKeyMasks.set(slot, 0)
                playerTurboMasks.set(slot, 0)
                playerAxisKeyMasks.set(slot, 0)
                playerAxisTurboMasks.set(slot, 0)
                playerAxisDpadMasks.set(slot, 0)
                activeAxisHotkeys[slot].fill(false)
                clearedAny = true
            }
        }
        if (clearedAny) pushCombinedKeys()
    }

    inline fun updateAtomicSlotMask(arr: AtomicIntegerArray, slot: Int, transform: (Int) -> Int) {
        while (true) {
            val prev = arr.get(slot)
            val next = transform(prev)
            if (prev == next || arr.compareAndSet(slot, prev, next)) break
        }
    }

    fun computeFrameP1Mask(turboPulse: Boolean): Int = computeFrameSlotMask(0, turboPulse)

    fun computeFrameSlotMask(slot: Int, turboPulse: Boolean): Int {
        val s = slot.coerceIn(0, MAX_PLAYERS - 1)
        // Touch overlay is strictly Single-Player ONLY (always drives Port 0 / P1)
        val vTouchKey = if (s == 0) touchKeyMask.get() else 0
        val vTouchTurbo = if (s == 0) touchTurboMask.get() else 0
        val vSensor = if (s == 0) sensorKeyMask.get() else 0
        val slotTurbo = if (turboPulse) (playerTurboMasks.get(s) or playerAxisTurboMasks.get(s) or vTouchTurbo) else 0
        return playerKeyMasks.get(s) or playerAxisKeyMasks.get(s) or playerAxisDpadMasks.get(s) or
            vTouchKey or vSensor or slotTurbo
    }

    fun pushCombinedKeys() = pushCombinedKeysForTick(turboPulse = false)

    fun pushCombinedKeysForTick(turboPulse: Boolean) {
        val h = controller.nativeHandle
        if (h == 0L) return
        val np = controller.netplayBridge
        val p1Mask = computeFrameSlotMask(0, turboPulse)
        if (np.isRemoteNetplayActive()) {
            val mySlot = np.activePlayerSlot.coerceIn(0, 1)
            if (mySlot == 0) NativeCore.nativeSetKeys(h, p1Mask)
            else NativeCore.nativeSetPlayerKeys(h, mySlot, p1Mask)
            return
        }
        NativeCore.nativeSetKeys(h, p1Mask)
        val maxPorts = if (SnesOverlayExtras.peripheralModeState.intValue == SnesOverlayExtras.PERIPH_MULTITAP_5P) MAX_PLAYERS else 2
        for (port in 1 until maxPorts) {
            NativeCore.nativeSetPlayerKeys(h, port, computeFrameSlotMask(port, turboPulse))
        }
    }

    fun pulseCoreKey(playerSlot: Int, keyBit: Int) {
        val slot = playerSlot.coerceIn(0, MAX_PLAYERS - 1)
        updateAtomicSlotMask(playerKeyMasks, slot) { it or keyBit }
        pushCombinedKeys()
        activityScope.launch(Dispatchers.Main) {
            delay(100L)
            updateAtomicSlotMask(playerKeyMasks, slot) { it and keyBit.inv() }
            pushCombinedKeys()
        }
    }

    fun resolvePlayerSlot(deviceId: Int): Int {
        if (deviceId < 0) return 0
        val idx = deviceIdToPlayerSlot.indexOfKey(deviceId)
        return if (idx >= 0) deviceIdToPlayerSlot.valueAt(idx).coerceIn(0, MAX_PLAYERS - 1) else 0
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean? = handleKeyEvent(keyCode, event, pressed = true)

    fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean? = handleKeyEvent(keyCode, event, pressed = false)

    private fun handleKeyEvent(keyCode: Int, event: KeyEvent?, pressed: Boolean): Boolean? {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return null
        if (pressed && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_BUTTON_MODE)) {
            if (event == null || event.repeatCount == 0) controller.togglePauseMenu()
            return true
        }
        val slot = resolvePlayerSlot(event?.deviceId ?: -1)
        val table = fastInputTables[slot] ?: fastInputTables[0] ?: return null
        val kMask = table.keyMasks[keyCode] ?: 0
        val tMask = table.turboMasks[keyCode] ?: 0
        val hkOrds = table.hotkeyActions[keyCode]
        if (kMask == 0 && tMask == 0 && hkOrds == null) return null

        var updatedMask = false
        if (tMask != 0) {
            updateAtomicSlotMask(playerTurboMasks, slot) { if (pressed) it or tMask else it and tMask.inv() }
            updatedMask = true
        }
        if (kMask != 0) {
            updateAtomicSlotMask(playerKeyMasks, slot) { if (pressed) it or kMask else it and kMask.inv() }
            updatedMask = true
        }
        if (hkOrds != null && (!pressed || event == null || event.repeatCount == 0)) {
            val allActions = PhysicalAction.entries
            for (i in hkOrds.indices) {
                val ord = hkOrds[i]
                if (ord in allActions.indices) handleHotkey(allActions[ord], pressed)
            }
        }
        if (updatedMask) pushCombinedKeys()
        return true
    }

    fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event == null) return false
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        val isGamepad = (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick && !isGamepad) return false

        val slot = resolvePlayerSlot(event.deviceId)
        val table = fastInputTables[slot] ?: fastInputTables[0]
        val dev = event.device
        fun readNormalizedAxis(axis: Int): Float {
            val raw = event.getAxisValue(axis)
            val range = dev?.getMotionRange(axis, event.source) ?: dev?.getMotionRange(axis)
            return if (range != null) {
                GamepadAxisBinding.normalizeAxisValue(axis, raw, range.min, range.max)
            } else {
                GamepadAxisBinding.normalizeAxisValue(axis, raw)
            }
        }
        val eval = if (table != null) {
            evaluateAxisBindings(table, activeAxisHotkeys[slot], ::readNormalizedAxis) { act, pressed ->
                handleHotkey(act, pressed)
            }
        } else {
            AxisMotionEvalResult(0, 0)
        }
        // Keep L2/R2 trigger axes independent from digital L1/R1 (SNES-073)
        playerAxisKeyMasks.set(slot, eval.customKeyBits)
        playerAxisTurboMasks.set(slot, eval.customTurboBits)

        val dirMasks = table?.boundAxisDirMasks
        fun filterUnboundAxis(axis: Int): Float {
            val v = event.getAxisValue(axis)
            val mask = dirMasks?.get(axis) ?: 0
            if (mask == 0) return v
            if (v > 0f && (mask and DIR_POS) != 0) return 0f
            if (v < 0f && (mask and DIR_NEG) != 0) return 0f
            return v
        }
        val hatX = filterUnboundAxis(MotionEvent.AXIS_HAT_X)
        val hatY = filterUnboundAxis(MotionEvent.AXIS_HAT_Y)
        val stickX = filterUnboundAxis(MotionEvent.AXIS_X)
        val stickY = filterUnboundAxis(MotionEvent.AXIS_Y)
        val ax = if (abs(hatX) > 0.3f) hatX else stickX
        val ay = if (abs(hatY) > 0.3f) hatY else stickY

        val dz = playerDeadzones.getOrElse(slot) { 0.45f }.coerceIn(0.15f, 0.75f)
        var maskBits = 0
        if (ax < -dz) maskBits = maskBits or NativeCore.KEY_LEFT
        if (ax > dz) maskBits = maskBits or NativeCore.KEY_RIGHT
        if (ay < -dz) maskBits = maskBits or NativeCore.KEY_UP
        if (ay > dz) maskBits = maskBits or NativeCore.KEY_DOWN
        // Stored separately from playerKeyMasks so analog sticks never clobber digital D-Pad (SNES-073)
        playerAxisDpadMasks.set(slot, maskBits)
        pushCombinedKeys()
        return true
    }

    fun handleHotkey(action: PhysicalAction, pressed: Boolean) {
        val cfg = SnesPrefs.coreConfigState.value
        when (action) {
            PhysicalAction.FAST_FORWARD -> {
                if (cfg.fastForwardMode == FastForwardMode.HOLD.prefValue) {
                    controller.applyFastForwardState(pressed)
                } else if (pressed) {
                    val next = !controller.fastForward.get()
                    val mult = controller.applyFastForwardState(next)
                    val speedLabel = formatFastForwardSpeedBadge(mult, context.getString(R.string.ff_speed_unlimited))
                    controller.showToast(
                        if (next) context.getString(R.string.toast_ff_on_str_fmt, speedLabel)
                        else context.getString(R.string.toast_ff_off),
                    )
                }
            }
            PhysicalAction.HOLD_FAST_FORWARD -> controller.applyFastForwardState(pressed)
            PhysicalAction.OPEN_MENU, PhysicalAction.PAUSE_TOGGLE -> if (pressed) controller.togglePauseMenu()
            PhysicalAction.TOGGLE_SOFT_INPUT -> if (pressed) {
                SnesPrefs.updateCoreConfig { it.copy(showTouchControls = !it.showTouchControls) }
            }
            PhysicalAction.SCREEN_VIEW_LOCK -> if (pressed) {
                SnesPrefs.updateCoreConfig { it.copy(screenViewLocked = !it.screenViewLocked) }
                val locked = SnesPrefs.coreConfigState.value.screenViewLocked
                controller.showToast(
                    snesUiString(
                        context,
                        if (locked) "screen_view_locked_toast" else "screen_view_unlocked_toast",
                        if (locked) "Screen view locked" else "Screen view unlocked",
                    ),
                )
            }
            PhysicalAction.TAKE_SCREENSHOT -> if (pressed) controller.saveManager.captureScreenshot()
            PhysicalAction.RESET_ROM -> if (pressed) controller.resetRomLocked()
            PhysicalAction.REWIND -> onSetRewindHeld(pressed)
            PhysicalAction.SLOW_MOTION -> if (pressed) controller.toggleSlowMotion()
            PhysicalAction.FRAME_ADVANCE -> if (pressed) controller.frameAdvanceStep()
            PhysicalAction.QUICK_SAVE -> if (pressed) controller.saveManager.saveStateSlot(SnesPrefs.getActiveQuickSlot())
            PhysicalAction.QUICK_LOAD -> if (pressed) controller.saveManager.loadStateSlot(SnesPrefs.getActiveQuickSlot())
            PhysicalAction.SAVE_SLOT_PREV -> if (pressed) {
                val next = if (SnesPrefs.getActiveQuickSlot() <= 1) 10 else SnesPrefs.getActiveQuickSlot() - 1
                SnesPrefs.setActiveQuickSlot(next)
                controller.showToast(context.getString(R.string.pause_quick_slot_fmt, next))
            }
            PhysicalAction.SAVE_SLOT_NEXT -> if (pressed) {
                val next = if (SnesPrefs.getActiveQuickSlot() >= 10) 1 else SnesPrefs.getActiveQuickSlot() + 1
                SnesPrefs.setActiveQuickSlot(next)
                controller.showToast(context.getString(R.string.pause_quick_slot_fmt, next))
            }
            PhysicalAction.LOCK_ROTATION -> if (pressed) onToggleOrientationLock()
            PhysicalAction.CYCLE_LAYOUT -> if (pressed) {
                val presets = listOf(
                    OverlayLayoutPreset.CLASSIC_HANDHELD,
                    OverlayLayoutPreset.WIDE_GRIP,
                    OverlayLayoutPreset.COMPACT_MINIMAL,
                    OverlayLayoutPreset.FLOATING_GLASS,
                )
                val sys = controller.activeSystem
                val cur = OverlayLayoutPreset.fromKey(SnesPrefs.overlayStateFor(sys).value.layoutPreset)
                val next = presets[(presets.indexOf(cur) + 1) % presets.size]
                SnesPrefs.updateOverlayProfile(sys) { it.copy(layoutPreset = next.key) }
                controller.showToast(next.name.replace('_', ' '))
            }
            else -> {}
        }
    }

    fun handlePointerTouch(ev: MotionEvent, screenRect: Rect): Boolean {
        val h = controller.nativeHandle
        if (h == 0L || screenRect.width <= 1f || screenRect.height <= 1f) return false
        val action = ev.actionMasked
        val pressed = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE
        val nx = ((ev.x - screenRect.left) / screenRect.width).coerceIn(0f, 1f)
        val ny = ((ev.y - screenRect.top) / screenRect.height).coerceIn(0f, 1f)
        if (action == MotionEvent.ACTION_DOWN) {
            val now = System.currentTimeMillis()
            pointerReticleState.value = Offset(ev.x, ev.y) to now
            pointerReticleNormalizedState.value = Offset(nx, ny)
            pointerFlashPulseState.longValue = now
        } else if (action == MotionEvent.ACTION_MOVE) {
            pointerReticleNormalizedState.value = Offset(nx, ny)
        }
        val buttonsMask = if (pressed) 1 else 0
        NativeCore.nativeSetPointerInput(h, nx, ny, buttonsMask, false)
        return action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL
    }

    fun triggerPointerOffscreenReload() {
        pointerFlashPulseState.longValue = System.currentTimeMillis()
        val h = controller.nativeHandle
        if (h != 0L) {
            val pos = pointerReticleNormalizedState.value ?: Offset(0.5f, 0.5f)
            NativeCore.nativeSetPointerInput(h, pos.x, pos.y, 0, true)
            activityScope.launch(Dispatchers.Main) {
                delay(100L)
                if (controller.nativeHandle == h) {
                    NativeCore.nativeSetPointerInput(h, pos.x, pos.y, 0, false)
                }
            }
        }
        controller.showToast("Reload")
    }

    fun clearAllOnPause() {
        sensorKeyMask.set(0)
        if (controller.rewindHeld.get()) onSetRewindHeld(false)
        for (slot in 0 until MAX_PLAYERS) {
            activeAxisHotkeys[slot].fill(false)
            playerKeyMasks.set(slot, 0)
            playerTurboMasks.set(slot, 0)
            playerAxisKeyMasks.set(slot, 0)
            playerAxisTurboMasks.set(slot, 0)
            playerAxisDpadMasks.set(slot, 0)
        }
        pushCombinedKeys()
    }

    fun dispose() {
        sensorKeyMask.set(0)
        unregisterDeviceListener()
    }
}
