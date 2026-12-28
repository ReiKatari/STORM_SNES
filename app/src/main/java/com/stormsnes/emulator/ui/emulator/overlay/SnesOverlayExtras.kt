package com.stormsnes.emulator.ui.emulator.overlay

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.SystemOverlayProfile
import ru.stormgames.snes.NativeCore

internal val DEFAULT_HOTKEY_ORDER: List<String> = com.stormsnes.emulator.model.DEFAULT_HOTKEY_ORDER

internal val ALL_HOTKEY_KEYS: List<String> = listOf(
    "MENU",
    "REWIND",
    "FAST_FORWARD",
    "QUICK_SAVE",
    "QUICK_LOAD",
    "SCREENSHOT",
    "STICK_TOGGLE",
    "SWAP_SIDES",
)

internal fun SnesPrefs.overlayStateFor(system: ConsoleSystem): MutableState<SystemOverlayProfile> = when (system) {
    ConsoleSystem.SNES -> snesOverlayState
    ConsoleSystem.SFC -> sfcOverlayState
    ConsoleSystem.SATELLAVIEW -> bsxOverlayState
    ConsoleSystem.SUFAMI_TURBO -> sufamiOverlayState
    ConsoleSystem.NSS -> nssOverlayState
    ConsoleSystem.MSU1 -> msu1OverlayState
}

internal fun SnesPrefs.skinStateFor(system: ConsoleSystem): MutableState<String> = when (system) {
    ConsoleSystem.SNES -> snesSkinState
    ConsoleSystem.SFC -> sfcSkinState
    ConsoleSystem.SATELLAVIEW -> bsxSkinState
    ConsoleSystem.SUFAMI_TURBO -> sufamiSkinState
    ConsoleSystem.NSS -> nssSkinState
    ConsoleSystem.MSU1 -> msu1SkinState
}

internal fun SnesPrefs.skinDimmingStateFor(system: ConsoleSystem): MutableIntState = when (system) {
    ConsoleSystem.SNES -> snesSkinDimmingState
    ConsoleSystem.SFC -> sfcSkinDimmingState
    ConsoleSystem.SATELLAVIEW -> bsxSkinDimmingState
    ConsoleSystem.SUFAMI_TURBO -> sufamiSkinDimmingState
    ConsoleSystem.NSS -> nssSkinDimmingState
    ConsoleSystem.MSU1 -> msu1SkinDimmingState
}

/**
 * Resolves a string resource by name when available in the current APK resources,
 * falling back cleanly to [fallback] so modular UI extensions never depend on
 * unmerged XML entries and never hardcode Cyrillic literals.
 */
private fun snesUiResId(resName: String): Int = when (resName) {
    "apply" -> R.string.apply
    "aud_msu1" -> R.string.aud_msu1
    "ctrl_hide_touch_gamepad_sub" -> R.string.ctrl_hide_touch_gamepad_sub
    "ctrl_hide_touch_gamepad_title" -> R.string.ctrl_hide_touch_gamepad_title
    "ctrl_open_layout_editor_studio" -> R.string.ctrl_open_layout_editor_studio
    "ctrl_open_style_hotkeys_studio" -> R.string.ctrl_open_style_hotkeys_studio
    "ctrl_studio_title" -> R.string.ctrl_studio_title
    "dpad_style_classic" -> R.string.dpad_style_classic
    "dpad_style_disc" -> R.string.dpad_style_disc
    "dpad_style_sculpted" -> R.string.dpad_style_sculpted
    "dpad_style_title" -> R.string.dpad_style_title
    "hotkey_order_title" -> R.string.hotkey_order_title
    "hotkey_placement_bar" -> R.string.hotkey_placement_bar
    "hotkey_placement_floating" -> R.string.hotkey_placement_floating
    "hotkey_placement_minimal" -> R.string.hotkey_placement_minimal
    "hotkey_placement_title" -> R.string.hotkey_placement_title
    "hotkey_scale_title" -> R.string.hotkey_scale_title
    "layout_mirror_lr" -> R.string.layout_mirror_lr
    "layout_redo" -> R.string.layout_redo
    "layout_reset_all" -> R.string.layout_reset_all
    "layout_reset_selected" -> R.string.layout_reset_selected
    "layout_rulers" -> R.string.layout_rulers
    "load" -> R.string.load
    "overlay_hotkey_circle" -> R.string.overlay_hotkey_circle
    "overlay_hotkey_minimal" -> R.string.overlay_hotkey_minimal
    "overlay_hotkey_pill" -> R.string.overlay_hotkey_pill
    "overlay_hotkey_preview_title" -> R.string.overlay_hotkey_preview_title
    "overlay_hotkey_rounded_square" -> R.string.overlay_hotkey_rounded_square
    "overlay_icon_bolt" -> R.string.overlay_icon_bolt
    "overlay_icon_bookmark" -> R.string.overlay_icon_bookmark
    "overlay_icon_camera" -> R.string.overlay_icon_camera
    "overlay_icon_ff" -> R.string.overlay_icon_ff
    "overlay_icon_flash" -> R.string.overlay_icon_flash
    "overlay_icon_gamepad" -> R.string.overlay_icon_gamepad
    "overlay_icon_heart" -> R.string.overlay_icon_heart
    "overlay_icon_history" -> R.string.overlay_icon_history
    "overlay_icon_load" -> R.string.overlay_icon_load
    "overlay_icon_menu" -> R.string.overlay_icon_menu
    "overlay_icon_play" -> R.string.overlay_icon_play
    "overlay_icon_reset" -> R.string.overlay_icon_reset
    "overlay_icon_save" -> R.string.overlay_icon_save
    "overlay_icon_shield" -> R.string.overlay_icon_shield
    "overlay_icon_star" -> R.string.overlay_icon_star
    "overlay_icon_target" -> R.string.overlay_icon_target
    "overlay_icon_text" -> R.string.overlay_icon_text
    "overlay_icon_tune" -> R.string.overlay_icon_tune
    "overlay_left_control_mode" -> R.string.overlay_left_control_mode
    "overlay_left_handed_mode" -> R.string.overlay_left_handed_mode
    "overlay_left_mode_dpad" -> R.string.overlay_left_mode_dpad
    "overlay_left_mode_floating" -> R.string.overlay_left_mode_floating
    "overlay_left_mode_stick" -> R.string.overlay_left_mode_stick
    "overlay_section_accent_color" -> R.string.overlay_section_accent_color
    "overlay_section_button_icons" -> R.string.overlay_section_button_icons
    "overlay_section_hotkeys_style" -> R.string.overlay_section_hotkeys_style
    "overlay_section_stick_style" -> R.string.overlay_section_stick_style
    "overlay_stick_arcade_octo" -> R.string.overlay_stick_arcade_octo
    "overlay_stick_classic" -> R.string.overlay_stick_classic
    "overlay_stick_minimal_dot" -> R.string.overlay_stick_minimal_dot
    "overlay_stick_neon_ring" -> R.string.overlay_stick_neon_ring
    "overlay_stick_tactile_concave" -> R.string.overlay_stick_tactile_concave
    "overlay_tab_appearance" -> R.string.overlay_tab_appearance
    "overlay_tab_controls" -> R.string.overlay_tab_controls
    "overlay_tab_hotkeys" -> R.string.overlay_tab_hotkeys
    "pause_hw_peripheral" -> R.string.pause_hw_peripheral
    "pause_nss_dip" -> R.string.pause_nss_dip
    "pause_sufami_slot_b" -> R.string.pause_sufami_slot_b
    "play" -> R.string.play
    "reset" -> R.string.reset
    "save" -> R.string.save
    "screen_view_locked_toast" -> R.string.screen_view_locked_toast
    "screen_view_unlocked_toast" -> R.string.screen_view_unlocked_toast
    "vid_aspect_4_3" -> R.string.vid_aspect_4_3
    "vid_aspect_8_7" -> R.string.vid_aspect_8_7
    else -> 0
}

internal fun snesUiString(context: Context, resName: String, fallback: String): String {
    val id = snesUiResId(resName)
    return if (id != 0) runCatching { context.getString(id) }.getOrDefault(fallback) else fallback
}

@Composable
internal fun snesUiStr(resName: String, fallback: String): String {
    val id = snesUiResId(resName)
    return if (id != 0) stringResource(id) else fallback
}

/**
 * Stores per-system overlay enhancements (D-Pad style, hotkey placement/order/scale,
 * peripheral device mode, pointer aim toggle, NSS DIP switches, and tilt sensor toggle)
 * without modifying [SnesPrefs] or [SystemOverlayProfile].
 */
internal object SnesOverlayExtras {
    private const val PREF_NAME = "storm_snes_ui_extras"
    const val PERIPH_STANDARD_1P = 0
    const val PERIPH_COOP_2P = 1
    const val PERIPH_MULTITAP_5P = 2
    const val PERIPH_SUPER_SCOPE = 3
    const val PERIPH_SNES_MOUSE = 4
    const val PERIPH_JUSTIFIER = 5

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile var activeNativeHandle: Long = 0L

    private val dpadStyleMap = HashMap<ConsoleSystem, MutableState<String>>()
    private val hotkeyPlacementMap = HashMap<ConsoleSystem, MutableState<String>>()
    private val hotkeyOrderMap = HashMap<ConsoleSystem, MutableState<List<String>>>()
    private val hotkeyScaleMap = HashMap<ConsoleSystem, MutableState<Float>>()
    private val stickToggleBtnMap = HashMap<ConsoleSystem, MutableState<Boolean>>()
    private val swapSidesBtnMap = HashMap<ConsoleSystem, MutableState<Boolean>>()

    val peripheralModeState = mutableIntStateOf(PERIPH_STANDARD_1P)
    val pointerAimModeState = mutableStateOf(true)
    val nssDipMaskState = mutableIntStateOf(0)
    val motionTiltEnabledState = mutableStateOf(false)
    val activeVirtualPortState = mutableIntStateOf(0)

    fun ensureInit(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val cfgPerif = SnesPrefs.coreConfigState.value.peripheralType
            val defaultMode = if (cfgPerif != NativeCore.EXP_DEVICE_PAD) fromNativeExpansionDevice(cfgPerif) else PERIPH_STANDARD_1P
            peripheralModeState.intValue = if (sp.contains("peripheral_mode")) sp.getInt("peripheral_mode", defaultMode).coerceIn(0, 5) else defaultMode
            pointerAimModeState.value = sp.getBoolean("pointer_aim_mode", true)
            nssDipMaskState.intValue = sp.getInt("nss_dip_mask", 0)
            motionTiltEnabledState.value = sp.getBoolean("motion_tilt_enabled", false)
            activeVirtualPortState.intValue = 0
            ConsoleSystem.entries.forEach { sys ->
                val p = sys.name.lowercase()
                val rawDpad = sp.getString("${p}_dpad_style", "sculpted") ?: "sculpted"
                dpadStyleState(sys).value = if (rawDpad.trim().lowercase() == "classic") "classic" else "sculpted"
                hotkeyPlacementState(sys).value = sp.getString("${p}_hk_place", "pinned_bar") ?: "pinned_bar"
                val rawOrder = sp.getString("${p}_hk_order", null)
                hotkeyOrderState(sys).value = normalizeOrder(rawOrder?.split(',')?.filter { it.isNotBlank() })
                hotkeyScaleState(sys).value = sp.getFloat("${p}_hk_scale", 1.0f).coerceIn(0.75f, 1.50f)
                stickToggleBtnState(sys).value = sp.getBoolean("${p}_hk_stick_toggle", true)
                swapSidesBtnState(sys).value = sp.getBoolean("${p}_hk_swap_sides", true)
            }
        }
    }

    private fun normalizeOrder(raw: List<String>?): List<String> {
        if (raw.isNullOrEmpty()) return DEFAULT_HOTKEY_ORDER
        val seen = LinkedHashSet<String>()
        for (k in raw) {
            if (k in ALL_HOTKEY_KEYS) seen.add(k)
        }
        for (k in DEFAULT_HOTKEY_ORDER) {
            if (k !in seen) seen.add(k)
        }
        return seen.toList()
    }

    fun dpadStyleState(sys: ConsoleSystem): MutableState<String> =
        synchronized(dpadStyleMap) { dpadStyleMap.getOrPut(sys) { mutableStateOf("sculpted") } }

    fun hotkeyPlacementState(sys: ConsoleSystem): MutableState<String> =
        synchronized(hotkeyPlacementMap) { hotkeyPlacementMap.getOrPut(sys) { mutableStateOf("pinned_bar") } }

    fun hotkeyOrderState(sys: ConsoleSystem): MutableState<List<String>> =
        synchronized(hotkeyOrderMap) { hotkeyOrderMap.getOrPut(sys) { mutableStateOf(DEFAULT_HOTKEY_ORDER) } }

    fun hotkeyScaleState(sys: ConsoleSystem): MutableState<Float> =
        synchronized(hotkeyScaleMap) { hotkeyScaleMap.getOrPut(sys) { mutableStateOf(1.0f) } }

    fun stickToggleBtnState(sys: ConsoleSystem): MutableState<Boolean> =
        synchronized(stickToggleBtnMap) { stickToggleBtnMap.getOrPut(sys) { mutableStateOf(true) } }

    fun swapSidesBtnState(sys: ConsoleSystem): MutableState<Boolean> =
        synchronized(swapSidesBtnMap) { swapSidesBtnMap.getOrPut(sys) { mutableStateOf(true) } }

    fun setDpadStyle(context: Context, sys: ConsoleSystem, value: String) {
        ensureInit(context)
        val norm = when (value.trim().lowercase()) {
            "classic" -> "classic"
            else -> "sculpted"
        }
        dpadStyleState(sys).value = norm
        prefs?.edit()?.putString("${sys.name.lowercase()}_dpad_style", norm)?.apply()
    }

    fun setHotkeyPlacement(context: Context, sys: ConsoleSystem, value: String) {
        ensureInit(context)
        val norm = when (value.lowercase()) {
            "floating" -> "floating"
            "minimal" -> "minimal"
            else -> "pinned_bar"
        }
        hotkeyPlacementState(sys).value = norm
        prefs?.edit()?.putString("${sys.name.lowercase()}_hk_place", norm)?.apply()
    }

    fun setHotkeyOrder(context: Context, sys: ConsoleSystem, order: List<String>) {
        ensureInit(context)
        val norm = normalizeOrder(order)
        hotkeyOrderState(sys).value = norm
        prefs?.edit()?.putString("${sys.name.lowercase()}_hk_order", norm.joinToString(","))?.apply()
    }

    fun setHotkeyScale(context: Context, sys: ConsoleSystem, scale: Float) {
        ensureInit(context)
        val clamped = scale.coerceIn(0.75f, 1.50f)
        hotkeyScaleState(sys).value = clamped
        prefs?.edit()?.putFloat("${sys.name.lowercase()}_hk_scale", clamped)?.apply()
    }

    fun setStickToggleBtn(context: Context, sys: ConsoleSystem, show: Boolean) {
        ensureInit(context)
        stickToggleBtnState(sys).value = show
        prefs?.edit()?.putBoolean("${sys.name.lowercase()}_hk_stick_toggle", show)?.apply()
    }

    fun setSwapSidesBtn(context: Context, sys: ConsoleSystem, show: Boolean) {
        ensureInit(context)
        swapSidesBtnState(sys).value = show
        prefs?.edit()?.putBoolean("${sys.name.lowercase()}_hk_swap_sides", show)?.apply()
    }

    fun toNativeExpansionDevice(mode: Int): Int = when (mode) {
        PERIPH_MULTITAP_5P -> NativeCore.EXP_DEVICE_MULTITAP
        PERIPH_SUPER_SCOPE -> NativeCore.EXP_DEVICE_SUPERSCOPE
        PERIPH_SNES_MOUSE -> NativeCore.EXP_DEVICE_MOUSE
        PERIPH_JUSTIFIER -> NativeCore.EXP_DEVICE_JUSTIFIER
        else -> NativeCore.EXP_DEVICE_PAD
    }

    fun fromNativeExpansionDevice(device: Int): Int = when (device) {
        NativeCore.EXP_DEVICE_MULTITAP -> PERIPH_MULTITAP_5P
        NativeCore.EXP_DEVICE_SUPERSCOPE -> PERIPH_SUPER_SCOPE
        NativeCore.EXP_DEVICE_MOUSE -> PERIPH_SNES_MOUSE
        NativeCore.EXP_DEVICE_JUSTIFIER -> PERIPH_JUSTIFIER
        else -> PERIPH_STANDARD_1P
    }

    fun syncFromNativeExpansionDevice(context: Context, device: Int) {
        ensureInit(context)
        val mapped = fromNativeExpansionDevice(device)
        peripheralModeState.intValue = mapped
        prefs?.edit()?.putInt("peripheral_mode", mapped)?.apply()
        val h = activeNativeHandle
        if (h != 0L) {
            runCatching { NativeCore.nativeSetPeripheralDevice(h, device) }
        }
    }

    fun setPeripheralMode(context: Context, mode: Int, nativeHandle: Long = 0L) {
        ensureInit(context)
        val m = mode.coerceIn(0, 5)
        peripheralModeState.intValue = m
        prefs?.edit()?.putInt("peripheral_mode", m)?.apply()
        val nativeDev = toNativeExpansionDevice(m)
        SnesPrefs.updateCoreConfig { it.copy(peripheralType = nativeDev) }
        val h = if (nativeHandle != 0L) nativeHandle else activeNativeHandle
        if (h != 0L) {
            runCatching { NativeCore.nativeSetPeripheralDevice(h, nativeDev) }
        }
    }

    fun setPointerAimMode(context: Context, aim: Boolean) {
        ensureInit(context)
        pointerAimModeState.value = aim
        prefs?.edit()?.putBoolean("pointer_aim_mode", aim)?.apply()
    }

    fun toggleNssDip(context: Context, bit: Int, nativeHandle: Long = 0L) {
        ensureInit(context)
        val next = nssDipMaskState.intValue xor (1 shl bit.coerceIn(0, 7))
        nssDipMaskState.intValue = next
        prefs?.edit()?.putInt("nss_dip_mask", next)?.apply()
        val h = if (nativeHandle != 0L) nativeHandle else activeNativeHandle
        if (h != 0L) {
            runCatching { NativeCore.nativeNssSetDip(h, next) }
        }
    }

    fun setMotionTiltEnabled(context: Context, enabled: Boolean) {
        ensureInit(context)
        motionTiltEnabledState.value = enabled
        prefs?.edit()?.putBoolean("motion_tilt_enabled", enabled)?.apply()
    }

    fun setActiveVirtualPort(context: Context, @Suppress("UNUSED_PARAMETER") port: Int) {
        ensureInit(context)
        activeVirtualPortState.intValue = 0
        prefs?.edit()?.putInt("active_virtual_port", 0)?.apply()
    }

    fun effectiveHotkeyPlacement(sys: ConsoleSystem, profile: SystemOverlayProfile): String {
        if (!profile.showQuickStrip) return "minimal"
        val p = hotkeyPlacementState(sys).value
        if (p == "floating" && profile.layoutPreset == com.stormsnes.emulator.model.OverlayLayoutPreset.CUSTOM.key) {
            return "floating"
        }
        return p
    }

    fun isPointerPeripheralActive(mode: Int = peripheralModeState.intValue): Boolean =
        mode == PERIPH_SUPER_SCOPE || mode == PERIPH_SNES_MOUSE || mode == PERIPH_JUSTIFIER

    fun resetSystemExtras(context: Context, sys: ConsoleSystem) {
        setDpadStyle(context, sys, "sculpted")
        setHotkeyPlacement(context, sys, "pinned_bar")
        setHotkeyOrder(context, sys, DEFAULT_HOTKEY_ORDER)
        setHotkeyScale(context, sys, 1.0f)
        setStickToggleBtn(context, sys, true)
        setSwapSidesBtn(context, sys, true)
    }
}
