package com.stormsnes.emulator.ui.emulator

import android.content.Context
import android.hardware.input.InputManager
import android.util.SparseIntArray
import android.view.InputDevice
import android.view.KeyEvent
import com.stormsnes.emulator.model.GamepadAxisBinding
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.ui.settings.SnesGamepadPortPrefs

internal class FastPlayerInputTable(
    val keyMasks: Map<Int, Int>,
    val turboMasks: Map<Int, Int>,
    val hotkeyActions: Map<Int, IntArray>,
    val axisCodes: IntArray,
    val axisPositive: BooleanArray,
    val axisCoreMasks: IntArray,
    val axisIsTurbo: BooleanArray,
    val axisActionOrdinals: IntArray,
    val boundAxisDirMasks: Map<Int, Int>,
)

internal data class AxisMotionEvalResult(
    val customKeyBits: Int,
    val customTurboBits: Int,
)

internal fun buildFastInputTableImpl(
    slot: Int,
    isAxisBinding: (Int) -> Boolean = { code -> GamepadAxisBinding.isAxis(code) },
    keyCodeProvider: (PhysicalAction) -> Int,
): FastPlayerInputTable {
    val grouped = LinkedHashMap<Int, MutableList<PhysicalAction>>()
    for (act in PhysicalAction.entries) {
        if (slot > 0 && act.coreKeyMask == 0) continue
        val code = runCatching { keyCodeProvider(act) }.getOrDefault(0)
        if (code != 0) grouped.getOrPut(code) { ArrayList(2) }.add(act)
    }

    val keyMasks = HashMap<Int, Int>()
    val turboMasks = HashMap<Int, Int>()
    val hotkeyMap = HashMap<Int, IntArray>()
    val axCodes = ArrayList<Int>()
    val axPos = ArrayList<Boolean>()
    val axMasks = ArrayList<Int>()
    val axTurbo = ArrayList<Boolean>()
    val axOrds = ArrayList<Int>()
    val boundAxisDirMasks = HashMap<Int, Int>()

    for ((code, actions) in grouped) {
        val hasHotkey = actions.any { it.coreKeyMask == 0 }
        if (isAxisBinding(code)) {
            val axis = GamepadAxisBinding.axisCode(code)
            val pos = GamepadAxisBinding.isPositive(code)
            val dirBit = if (pos) EmulatorInputBridge.DIR_POS else EmulatorInputBridge.DIR_NEG
            boundAxisDirMasks[axis] = (boundAxisDirMasks[axis] ?: 0) or dirBit
            for (act in actions) {
                if (hasHotkey && act.coreKeyMask != 0) continue
                axCodes.add(axis)
                axPos.add(pos)
                axMasks.add(act.coreKeyMask)
                axTurbo.add(act.isTurbo)
                axOrds.add(if (act.coreKeyMask == 0) act.ordinal else -1)
            }
        } else {
            var kMask = 0
            var tMask = 0
            var hkCount = 0
            for (act in actions) {
                if (act.coreKeyMask == 0) {
                    hkCount++
                } else if (!hasHotkey) {
                    if (act.isTurbo) tMask = tMask or act.coreKeyMask else kMask = kMask or act.coreKeyMask
                }
            }
            if (kMask != 0) keyMasks[code] = kMask
            if (tMask != 0) turboMasks[code] = tMask
            if (hkCount > 0) {
                val arr = IntArray(hkCount)
                var idx = 0
                for (act in actions) if (act.coreKeyMask == 0) arr[idx++] = act.ordinal
                hotkeyMap[code] = arr
            }
        }
    }

    return FastPlayerInputTable(
        keyMasks = keyMasks,
        turboMasks = turboMasks,
        hotkeyActions = hotkeyMap,
        axisCodes = axCodes.toIntArray(),
        axisPositive = axPos.toBooleanArray(),
        axisCoreMasks = axMasks.toIntArray(),
        axisIsTurbo = axTurbo.toBooleanArray(),
        axisActionOrdinals = axOrds.toIntArray(),
        boundAxisDirMasks = boundAxisDirMasks,
    )
}

internal fun evaluateAxisBindingsImpl(
    table: FastPlayerInputTable,
    slotHotkeys: BooleanArray,
    axisValueProvider: (Int) -> Float,
    onHotkeyChanged: (PhysicalAction, Boolean) -> Unit,
): AxisMotionEvalResult {
    val allActions = PhysicalAction.entries
    var customKeyBits = 0
    var customTurboBits = 0
    for (i in table.axisCodes.indices) {
        val value = axisValueProvider(table.axisCodes[i])
        val cMask = table.axisCoreMasks[i]
        if (cMask != 0) {
            val pressed = GamepadAxisBinding.evaluateAxisWithHysteresis(
                normalizedValue = value,
                positive = table.axisPositive[i],
                wasPressed = false,
            )
            if (pressed) {
                if (table.axisIsTurbo[i]) customTurboBits = customTurboBits or cMask
                else customKeyBits = customKeyBits or cMask
            }
        } else {
            val actOrd = table.axisActionOrdinals[i]
            if (actOrd in slotHotkeys.indices && actOrd in allActions.indices && slotHotkeys[actOrd]) {
                val pressed = GamepadAxisBinding.evaluateAxisWithHysteresis(
                    normalizedValue = value,
                    positive = table.axisPositive[i],
                    wasPressed = true,
                )
                if (!pressed) {
                    slotHotkeys[actOrd] = false
                    onHotkeyChanged(allActions[actOrd], false)
                }
            }
        }
    }
    for (i in table.axisCodes.indices) {
        if (table.axisCoreMasks[i] != 0) continue
        val actOrd = table.axisActionOrdinals[i]
        if (actOrd in slotHotkeys.indices && actOrd in allActions.indices && !slotHotkeys[actOrd]) {
            val pressed = GamepadAxisBinding.evaluateAxisWithHysteresis(
                normalizedValue = axisValueProvider(table.axisCodes[i]),
                positive = table.axisPositive[i],
                wasPressed = false,
            )
            if (pressed) {
                slotHotkeys[actOrd] = true
                onHotkeyChanged(allActions[actOrd], true)
            }
        }
    }
    return AxisMotionEvalResult(customKeyBits, customTurboBits)
}

internal fun isPhysicalGamepadDevice(dev: InputDevice?): Boolean {
    if (dev == null || dev.isVirtual) return false
    val nameLower = dev.name?.lowercase().orEmpty()
    if (nameLower.contains("fingerprint") || nameLower.contains("uinput-fpc") ||
        nameLower.contains("touchscreen") || nameLower.contains("qwerty")
    ) {
        return false
    }
    val src = dev.sources
    val hasGamepadSource = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
    if (hasGamepadSource) return true
    val hasJoystickSource = (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
    if (!hasJoystickSource) return false
    return dev.hasKeys(
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_1,
    ).any { it }
}

internal fun discoverGamepadDeviceSlots(
    context: Context,
    im: InputManager,
    maxPlayers: Int,
    swapP1P2: Boolean,
): Pair<Boolean, SparseIntArray> {
    var connected = false
    val slotMap = SparseIntArray()
    val usedSlots = BooleanArray(maxPlayers)
    val padDevices = ArrayList<InputDevice>()

    for (id in im.inputDeviceIds) {
        val dev = im.getInputDevice(id) ?: continue
        if (isPhysicalGamepadDevice(dev)) {
            connected = true
            padDevices.add(dev)
        }
    }
    val pinnedByDesc = HashMap<String, Int>()
    for (slot in 0 until maxPlayers) {
        val desc = SnesGamepadPortPrefs.getPlayerDeviceDescriptor(context, slot)
        if (desc.isNotBlank() && !pinnedByDesc.containsKey(desc)) {
            pinnedByDesc[desc] = slot
        }
    }
    val remainingAfterPin = ArrayList<InputDevice>()
    for (dev in padDevices) {
        val pinned = pinnedByDesc[dev.descriptor]
        if (pinned != null && pinned in 0 until maxPlayers && !usedSlots[pinned]) {
            usedSlots[pinned] = true
            slotMap.put(dev.id, pinned)
        } else {
            remainingAfterPin.add(dev)
        }
    }
    val unassigned = ArrayList<InputDevice>()
    for (dev in remainingAfterPin) {
        val cn = dev.controllerNumber
        if (cn in 1..maxPlayers && !usedSlots[cn - 1]) {
            usedSlots[cn - 1] = true
            slotMap.put(dev.id, cn - 1)
        } else {
            unassigned.add(dev)
        }
    }
    for (dev in unassigned) {
        val freeSlot = usedSlots.indexOfFirst { !it }
        val slot = if (freeSlot >= 0) {
            usedSlots[freeSlot] = true
            freeSlot
        } else 0
        slotMap.put(dev.id, slot)
    }
    if (swapP1P2 && maxPlayers >= 2) {
        for (i in 0 until slotMap.size()) {
            val s = slotMap.valueAt(i)
            if (s == 0) slotMap.setValueAt(i, 1)
            else if (s == 1) slotMap.setValueAt(i, 0)
        }
    }
    return connected to slotMap
}
