package com.stormsnes.emulator.ui.settings

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.PhysicalAction

internal object SnesGamepadPortPrefs {
    private const val PREFS_NAME = "storm_snes_gamepad_ports"
    private const val KEY_SWAP_P1_P2 = "swap_p1_p2"
    const val MAX_PLAYERS = 5

    val p1P2SwappedState = mutableStateOf(false)

    private fun portPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isP1P2Swapped(context: Context): Boolean {
        val v = portPrefs(context).getBoolean(KEY_SWAP_P1_P2, false)
        p1P2SwappedState.value = v
        return v
    }

    fun setP1P2Swapped(context: Context, swapped: Boolean) {
        p1P2SwappedState.value = swapped
        portPrefs(context).edit().putBoolean(KEY_SWAP_P1_P2, swapped).apply()
    }

    fun getPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction): Int {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) return SnesPrefs.getKeyCodeForAction(action)
        val key = "key_map_p${slot + 1}_${action.name}"
        return portPrefs(context).getInt(key, action.defaultKeyCode)
    }

    fun setPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction, keyCode: Int) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) {
            SnesPrefs.setKeyCodeForAction(action, keyCode)
            return
        }
        val key = "key_map_p${slot + 1}_${action.name}"
        portPrefs(context).edit().putInt(key, keyCode).apply()
    }

    fun clearPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) {
            SnesPrefs.clearKeyCodeForAction(action)
            return
        }
        val key = "key_map_p${slot + 1}_${action.name}"
        portPrefs(context).edit().putInt(key, 0).apply()
    }

    fun clearAllPlayerKeyMappings(context: Context, playerIndex: Int) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) {
            SnesPrefs.clearAllKeyMappings()
            return
        }
        val edit = portPrefs(context).edit()
        PhysicalAction.entries.forEach { edit.putInt("key_map_p${slot + 1}_${it.name}", 0) }
        edit.apply()
    }

    fun resetPlayerKeyMappings(context: Context, playerIndex: Int) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) {
            SnesPrefs.resetKeyMappings()
            return
        }
        val edit = portPrefs(context).edit()
        PhysicalAction.entries.forEach { edit.remove("key_map_p${slot + 1}_${it.name}") }
        edit.apply()
    }

    fun getPlayerDeadzone(context: Context, playerIndex: Int): Float {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        return portPrefs(context).getFloat("deadzone_p${slot + 1}", 0.45f).coerceIn(0.15f, 0.75f)
    }

    fun setPlayerDeadzone(context: Context, playerIndex: Int, deadzone: Float) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        portPrefs(context).edit().putFloat("deadzone_p${slot + 1}", deadzone.coerceIn(0.15f, 0.75f)).apply()
    }

    fun getPlayerDeviceDescriptor(context: Context, playerIndex: Int): String {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        return portPrefs(context).getString("device_desc_p${slot + 1}", "") ?: ""
    }

    fun setPlayerDeviceDescriptor(context: Context, playerIndex: Int, descriptor: String) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        val clean = descriptor.trim()
        val edit = portPrefs(context).edit()
        if (clean.isNotEmpty()) {
            for (other in 0 until MAX_PLAYERS) {
                if (other != slot && getPlayerDeviceDescriptor(context, other) == clean) {
                    edit.putString("device_desc_p${other + 1}", "")
                }
            }
        }
        edit.putString("device_desc_p${slot + 1}", clean).apply()
    }

    fun getPlayerTurboRateHz(context: Context, playerIndex: Int): Int {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (slot == 0) return SnesPrefs.coreConfigState.value.turboRateHz.coerceIn(5, 30)
        return portPrefs(context).getInt("turbo_hz_p${slot + 1}", 15).coerceIn(5, 30)
    }

    fun setPlayerTurboRateHz(context: Context, playerIndex: Int, hz: Int) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        val clamped = hz.coerceIn(5, 30)
        if (slot == 0) {
            SnesPrefs.updateCoreConfig { it.copy(turboRateHz = clamped) }
        } else {
            portPrefs(context).edit().putInt("turbo_hz_p${slot + 1}", clamped).apply()
        }
    }

    fun isPlayerVibrationEnabled(context: Context, playerIndex: Int): Boolean {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        return portPrefs(context).getBoolean("vibration_p${slot + 1}", true)
    }

    fun setPlayerVibrationEnabled(context: Context, playerIndex: Int, enabled: Boolean) {
        val slot = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        portPrefs(context).edit().putBoolean("vibration_p${slot + 1}", enabled).apply()
    }
}
