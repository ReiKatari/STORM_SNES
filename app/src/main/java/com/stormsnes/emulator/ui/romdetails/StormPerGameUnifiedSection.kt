package com.stormsnes.emulator.ui.romdetails

import android.content.SharedPreferences
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.ui.common.StormChoiceOption
import com.stormsnes.emulator.ui.common.StormSettingsChoiceDialog
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle
import ru.stormgames.snes.NativeCore

private val SNES_AUDIO_LATENCIES = listOf(6, 12, 24, 32, 48, 64, 96, 128)
private val SNES_RES_SCALES = listOf(1 to "256x224", 2 to "512x448", 3 to "768x672", 4 to "1024x896")
private val SNES_DPAD_MODES = listOf("" to R.string.use_global_setting, "CROSS" to R.string.pg_dpad_cross, "STICK" to R.string.pg_dpad_stick, "FLOATING" to R.string.pg_dpad_floating)

private val SNES_COMPILER_OPTIONS = listOf(
    -1 to R.string.use_global_setting,
    NativeCore.COMPILER_AUTO to R.string.storm_compiler_mode_auto,
    NativeCore.COMPILER_COMPATIBILITY to R.string.storm_compiler_mode_compatibility,
    NativeCore.COMPILER_BALANCED to R.string.storm_compiler_mode_balanced,
    NativeCore.COMPILER_PERFORMANCE to R.string.storm_compiler_mode_performance,
    NativeCore.COMPILER_ULTRA to R.string.storm_compiler_mode_ultra,
)

private fun presetLabelRes(key: String): Int = when (OverlayLayoutPreset.fromKey(key)) {
    OverlayLayoutPreset.CLASSIC_HANDHELD -> R.string.preset_classic_handheld
    OverlayLayoutPreset.WIDE_GRIP -> R.string.preset_wide_grip
    OverlayLayoutPreset.COMPACT_MINIMAL -> R.string.preset_compact_minimal
    OverlayLayoutPreset.FLOATING_GLASS -> R.string.preset_floating_glass
    OverlayLayoutPreset.CUSTOM -> R.string.preset_custom
}

internal class PerGameUnifiedState(
    private val prefs: SharedPreferences,
    private val romKey: String,
    initialCore: Int,
) {
    var coreOverride by mutableIntStateOf(prefs.getInt("rom_override_core_$romKey", initialCore))
    var shaderOverride by mutableStateOf(prefs.getString("rom_override_shader_$romKey", "").orEmpty())
    var resScaleOverride by mutableIntStateOf(prefs.getInt("rom_override_res_scale_$romKey", -1))
    var bezelOverride by mutableStateOf(prefs.getString("rom_override_bezel_$romKey", "").orEmpty())
    var skinOverride by mutableStateOf(prefs.getString("rom_override_skin_$romKey", "").orEmpty())
    var audioLatencyOverride by mutableIntStateOf(prefs.getInt("rom_override_audio_latency_$romKey", -1))
    var stereoPanoramaOverride by mutableIntStateOf(prefs.getInt("rom_override_stereo_panorama_$romKey", -1))
    var layoutPresetOverride by mutableStateOf(prefs.getString("rom_override_layout_preset_$romKey", "").orEmpty())
    var dpadStyleOverride by mutableStateOf(prefs.getString("rom_override_dpad_style_$romKey", "").orEmpty())
    var compilerOverride by mutableIntStateOf(prefs.getInt("rom_override_compiler_$romKey", -1))
    var cheatsEnabledOverride by mutableIntStateOf(prefs.getInt("rom_override_cheats_enabled_$romKey", -1))

    val activeCount: Int
        get() = listOf(
            coreOverride >= 0,
            shaderOverride.isNotBlank(),
            resScaleOverride != -1,
            bezelOverride.isNotBlank(),
            skinOverride.isNotBlank(),
            audioLatencyOverride != -1,
            stereoPanoramaOverride != -1,
            layoutPresetOverride.isNotBlank(),
            dpadStyleOverride.isNotBlank(),
            compilerOverride != -1,
            cheatsEnabledOverride != -1,
        ).count { it }

    fun saveInt(key: String, value: Int, sentinel: Int = -1) {
        val ed = prefs.edit()
        if (value == sentinel) ed.remove("${key}_$romKey") else ed.putInt("${key}_$romKey", value)
        ed.apply()
    }

    fun saveString(key: String, value: String) {
        val ed = prefs.edit()
        if (value.isBlank()) ed.remove("${key}_$romKey") else ed.putString("${key}_$romKey", value)
        ed.apply()
    }

    fun resetAll() {
        coreOverride = -1
        shaderOverride = ""
        resScaleOverride = -1
        bezelOverride = ""
        skinOverride = ""
        audioLatencyOverride = -1
        stereoPanoramaOverride = -1
        layoutPresetOverride = ""
        dpadStyleOverride = ""
        compilerOverride = -1
        cheatsEnabledOverride = -1
        prefs.edit()
            .remove("rom_override_core_$romKey")
            .remove("rom_override_shader_$romKey")
            .remove("rom_override_res_scale_$romKey")
            .remove("rom_override_bezel_$romKey")
            .remove("rom_override_skin_$romKey")
            .remove("rom_override_audio_latency_$romKey")
            .remove("rom_override_stereo_panorama_$romKey")
            .remove("rom_override_layout_preset_$romKey")
            .remove("rom_override_dpad_style_$romKey")
            .remove("rom_override_compiler_$romKey")
            .remove("rom_override_cheats_enabled_$romKey")
            .apply()
    }
}

@Composable
internal fun rememberPerGameUnifiedState(
    prefs: SharedPreferences,
    romKey: String,
    initialCore: Int,
): PerGameUnifiedState = remember(romKey) { PerGameUnifiedState(prefs, romKey, initialCore) }

@Composable
internal fun PerGameCoreAndCompilerRows(
    state: PerGameUnifiedState,
    onOpenCoreDialog: () -> Unit,
    onOpenCompilerDialog: () -> Unit,
) {
    val cfg = SnesPrefs.coreConfigState.value
    val coreValue = if (state.coreOverride < 0) {
        stringResource(R.string.use_global_with_value_fmt, NativeCore.CORE_BRAND_NAME)
    } else {
        NativeCore.CORE_BRAND_NAME
    }
    val globalCompilerRes = SNES_COMPILER_OPTIONS.firstOrNull { it.first == cfg.stormCompilerMode }?.second
        ?: R.string.storm_compiler_mode_auto
    val compilerValue = if (state.compilerOverride == -1) {
        stringResource(R.string.use_global_with_value_fmt, stringResource(globalCompilerRes))
    } else {
        stringResource(SNES_COMPILER_OPTIONS.firstOrNull { it.first == state.compilerOverride }?.second ?: globalCompilerRes)
    }
    ConfigSection(title = stringResource(R.string.pg_core_section)) {
        ConfigRow(
            title = stringResource(R.string.pg_core_engine_title),
            value = coreValue,
            showDivider = false,
            hintMessage = stringResource(R.string.pg_core_engine_hint),
            onClick = onOpenCoreDialog,
        )
        ConfigRow(
            title = stringResource(R.string.storm_compiler_mode_title),
            value = compilerValue,
            showDivider = true,
            hintMessage = stringResource(R.string.pg_compiler_mode_hint),
            onClick = onOpenCompilerDialog,
        )
    }
}

@Composable
internal fun PerGameShaderOverrideRow(rom: RomEntry, state: PerGameUnifiedState, onOpenDialog: () -> Unit) =
    PerGameShaderOverrideRowImpl(rom, state, onOpenDialog)

@Composable
internal fun PerGameResScaleRow(
    state: PerGameUnifiedState,
    onOpenDialog: () -> Unit,
) {
    val cfg = SnesPrefs.coreConfigState.value
    val globalDims = SNES_RES_SCALES.firstOrNull { it.first == cfg.resolutionScale }?.second ?: "256x224"
    val value = if (state.resScaleOverride == -1) {
        stringResource(R.string.use_global_with_value_fmt, stringResource(R.string.vid_scale_native_res_fmt, cfg.resolutionScale, globalDims))
    } else {
        val ovDims = SNES_RES_SCALES.firstOrNull { it.first == state.resScaleOverride }?.second ?: globalDims
        stringResource(R.string.vid_scale_native_res_fmt, state.resScaleOverride, ovDims)
    }
    ConfigRow(
        title = stringResource(R.string.pg_video_res_scale_title),
        value = value,
        showDivider = true,
        hintMessage = stringResource(R.string.pg_video_res_scale_hint),
        onClick = onOpenDialog,
    )
}

@Composable
internal fun PerGameBezelSkinOverrideRows(
    rom: RomEntry,
    state: PerGameUnifiedState,
    onOpenBezelDialog: () -> Unit,
    onOpenSkinDialog: () -> Unit,
) {
    val globalBezel = stringResource(SystemBezelStyle.fromKey(SnesPrefs.overlayStateFor(rom.consoleSystem).value.bezelStyle).labelRes)
    val bezelValue = if (state.bezelOverride.isBlank()) {
        stringResource(R.string.use_global_with_value_fmt, globalBezel)
    } else {
        stringResource(SystemBezelStyle.fromKey(state.bezelOverride).labelRes)
    }
    val globalSkin = stringResource(if (SnesPrefs.coreConfigState.value.consoleSkinEnabled) R.string.pg_skin_force_on else R.string.pg_skin_force_off)
    val skinValue = when (state.skinOverride) {
        "on" -> stringResource(R.string.pg_skin_force_on)
        "off" -> stringResource(R.string.pg_skin_force_off)
        else -> stringResource(R.string.use_global_with_value_fmt, globalSkin)
    }
    ConfigRow(
        title = stringResource(R.string.pg_bezel_override_title),
        value = bezelValue,
        showDivider = true,
        hintMessage = stringResource(R.string.pg_bezel_override_hint),
        onClick = onOpenBezelDialog,
    )
    ConfigRow(
        title = stringResource(R.string.pg_skin_override_title),
        value = skinValue,
        showDivider = true,
        hintMessage = stringResource(R.string.pg_skin_override_hint),
        onClick = onOpenSkinDialog,
    )
}

@Composable
internal fun PerGameAudioControlsCheatsSections(
    rom: RomEntry,
    romKey: String,
    state: PerGameUnifiedState,
    onOpenLatency: () -> Unit,
    onOpenPanorama: () -> Unit,
    onOpenLayoutPreset: () -> Unit,
    onOpenDpadStyle: () -> Unit,
    onOpenCheats: () -> Unit,
) {
    val cfg = SnesPrefs.coreConfigState.value
    val overlay = SnesPrefs.overlayStateFor(rom.consoleSystem).value
    val cheats = remember(romKey) { SnesPrefs.getCheatsForRom(romKey) }

    val globalLatLabel = when (cfg.audioLatencyMs) {
        6 -> stringResource(R.string.audio_latency_6ms)
        12 -> stringResource(R.string.audio_latency_12ms)
        else -> stringResource(R.string.aud_latency_ms_fmt, cfg.audioLatencyMs)
    }
    val latencyValue = if (state.audioLatencyOverride == -1) {
        stringResource(R.string.use_global_with_value_fmt, globalLatLabel)
    } else {
        when (state.audioLatencyOverride) {
            6 -> stringResource(R.string.audio_latency_6ms)
            12 -> stringResource(R.string.audio_latency_12ms)
            else -> stringResource(R.string.aud_latency_ms_fmt, state.audioLatencyOverride)
        }
    }
    val globalPano = cfg.audioStereoPanorama.coerceIn(0, 12)
    val globalPanoLabel = if (globalPano == 0) stringResource(R.string.audio_stereo_panorama_off) else stringResource(R.string.audio_stereo_panorama_level, globalPano)
    val panoValue = if (state.stereoPanoramaOverride == -1) {
        stringResource(R.string.use_global_with_value_fmt, globalPanoLabel)
    } else if (state.stereoPanoramaOverride == 0) {
        stringResource(R.string.audio_stereo_panorama_off)
    } else {
        stringResource(R.string.audio_stereo_panorama_level, state.stereoPanoramaOverride)
    }

    val globalPresetLabel = stringResource(presetLabelRes(overlay.layoutPreset))
    val presetValue = if (state.layoutPresetOverride.isBlank()) {
        stringResource(R.string.use_global_with_value_fmt, globalPresetLabel)
    } else {
        stringResource(presetLabelRes(state.layoutPresetOverride))
    }
    val globalDpadKey = when (overlay.effectiveLeftControlMode()) {
        1 -> "STICK"
        2 -> "FLOATING"
        else -> "CROSS"
    }
    val globalDpadRes = SNES_DPAD_MODES.firstOrNull { it.first == globalDpadKey }?.second ?: R.string.pg_dpad_cross
    val dpadValue = if (state.dpadStyleOverride.isBlank()) {
        stringResource(R.string.use_global_with_value_fmt, stringResource(globalDpadRes))
    } else {
        stringResource(SNES_DPAD_MODES.firstOrNull { it.first == state.dpadStyleOverride }?.second ?: globalDpadRes)
    }

    ConfigSection(title = stringResource(R.string.pg_audio_section)) {
        ConfigRow(
            title = stringResource(R.string.aud_latency_title),
            value = latencyValue,
            showDivider = false,
            hintMessage = stringResource(R.string.pg_audio_latency_hint),
            onClick = onOpenLatency,
        )
        ConfigRow(
            title = stringResource(R.string.audio_stereo_panorama_title),
            value = panoValue,
            showDivider = true,
            hintMessage = stringResource(R.string.pg_audio_panorama_hint),
            onClick = onOpenPanorama,
        )
    }

    ConfigSection(title = stringResource(R.string.pg_controls_section)) {
        ConfigRow(
            title = stringResource(R.string.pg_layout_preset_title),
            value = presetValue,
            showDivider = false,
            hintMessage = stringResource(R.string.pg_layout_preset_hint),
            onClick = onOpenLayoutPreset,
        )
        ConfigRow(
            title = stringResource(R.string.pg_dpad_style_title),
            value = dpadValue,
            showDivider = true,
            hintMessage = stringResource(R.string.pg_dpad_style_hint),
            onClick = onOpenDpadStyle,
        )
    }

    ConfigSection(title = stringResource(R.string.pg_cheats_section)) {
        ConfigToggleRow(
            title = stringResource(R.string.pg_cheats_enabled_title),
            subtitle = stringResource(R.string.pg_cheats_enabled_sub),
            isOn = state.cheatsEnabledOverride != 0,
            showDivider = false,
            hintMessage = stringResource(R.string.pg_cheats_open_hint),
            onToggle = { on ->
                state.cheatsEnabledOverride = if (on) 1 else 0
                state.saveInt("rom_override_cheats_enabled", state.cheatsEnabledOverride)
            },
        )
        ConfigRow(
            title = stringResource(R.string.pg_cheats_open_title),
            value = stringResource(R.string.pg_cheats_count_value, cheats.count { it.enabled }, cheats.size),
            showDivider = true,
            hintMessage = stringResource(R.string.pg_cheats_open_hint),
            onClick = onOpenCheats,
        )
    }
}

@Composable
internal fun PerGameUnifiedDialogs(
    state: PerGameUnifiedState,
    showCore: Boolean,
    showCompiler: Boolean,
    showResScale: Boolean,
    showShader: Boolean = false,
    showBezel: Boolean,
    showSkin: Boolean,
    showLatency: Boolean,
    showPanorama: Boolean,
    showLayoutPreset: Boolean,
    showDpadStyle: Boolean,
    onSetCoreOverride: (Int) -> Unit,
    onDismissAll: () -> Unit,
) {
    if (showCore) {
        val opts = listOf(
            -1 to stringResource(R.string.use_global_with_value_fmt, NativeCore.CORE_BRAND_NAME),
            NativeCore.CORE_UNIFIED to NativeCore.CORE_BRAND_NAME,
        )
        val sel = opts.indexOfFirst { it.first == state.coreOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_core_engine_title),
            subtitle = stringResource(R.string.pg_core_single_note),
            icon = Icons.Filled.Memory,
            options = opts.map { StormChoiceOption(title = it.second) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { opts.first() }.first
                state.coreOverride = chosen
                state.saveInt("rom_override_core", chosen)
                onSetCoreOverride(chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showCompiler) {
        val sel = SNES_COMPILER_OPTIONS.indexOfFirst { it.first == state.compilerOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.storm_compiler_mode_title),
            icon = Icons.Filled.Speed,
            options = SNES_COMPILER_OPTIONS.map { StormChoiceOption(title = stringResource(it.second)) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = SNES_COMPILER_OPTIONS.getOrElse(idx) { SNES_COMPILER_OPTIONS.first() }.first
                state.compilerOverride = chosen
                state.saveInt("rom_override_compiler", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showResScale) {
        val opts = listOf(-1 to stringResource(R.string.use_global_setting)) +
            SNES_RES_SCALES.map { (s, d) -> s to stringResource(R.string.vid_scale_native_res_fmt, s, d) }
        val sel = opts.indexOfFirst { it.first == state.resScaleOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_video_res_scale_title),
            icon = Icons.Filled.AspectRatio,
            options = opts.map { StormChoiceOption(title = it.second) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { opts.first() }.first
                state.resScaleOverride = chosen
                state.saveInt("rom_override_res_scale", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showShader) PerGameShaderOverrideDialog(state, onDismissAll)
    if (showBezel) {
        val opts = listOf("" to R.string.use_global_setting) +
            SystemBezelStyle.entries.map { it.key to it.labelRes }
        val sel = opts.indexOfFirst { it.first == state.bezelOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_bezel_override_title),
            icon = Icons.Filled.Palette,
            options = opts.map { StormChoiceOption(title = stringResource(it.second)) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { opts.first() }.first
                state.bezelOverride = chosen
                state.saveString("rom_override_bezel", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showSkin) {
        val opts = listOf("" to R.string.use_global_setting, "on" to R.string.pg_skin_force_on, "off" to R.string.pg_skin_force_off)
        val sel = opts.indexOfFirst { it.first == state.skinOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_skin_override_title),
            icon = Icons.Filled.Layers,
            options = opts.map { StormChoiceOption(title = stringResource(it.second)) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { opts.first() }.first
                state.skinOverride = chosen
                state.saveString("rom_override_skin", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showLatency) {
        val opts = listOf(-1) + SNES_AUDIO_LATENCIES
        val sel = opts.indexOf(state.audioLatencyOverride).coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.aud_latency_title),
            icon = Icons.Filled.VolumeUp,
            options = opts.map { ms ->
                val lbl = when (ms) {
                    -1 -> stringResource(R.string.use_global_setting)
                    6 -> stringResource(R.string.audio_latency_6ms)
                    12 -> stringResource(R.string.audio_latency_12ms)
                    else -> stringResource(R.string.aud_latency_ms_fmt, ms)
                }
                StormChoiceOption(title = lbl)
            },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { -1 }
                state.audioLatencyOverride = chosen
                state.saveInt("rom_override_audio_latency", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showPanorama) {
        val opts = listOf(-1) + (0..12).toList()
        val sel = opts.indexOf(state.stereoPanoramaOverride).coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.audio_stereo_panorama_title),
            icon = Icons.Filled.GraphicEq,
            options = opts.map { lv ->
                val lbl = when (lv) {
                    -1 -> stringResource(R.string.use_global_setting)
                    0 -> stringResource(R.string.audio_stereo_panorama_off)
                    else -> stringResource(R.string.audio_stereo_panorama_level, lv)
                }
                StormChoiceOption(title = lbl)
            },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { -1 }
                state.stereoPanoramaOverride = chosen
                state.saveInt("rom_override_stereo_panorama", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showLayoutPreset) {
        val opts = listOf("" to R.string.use_global_setting) +
            OverlayLayoutPreset.entries.filter { it != OverlayLayoutPreset.CUSTOM }.map { it.key to presetLabelRes(it.key) }
        val sel = opts.indexOfFirst { it.first == state.layoutPresetOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_layout_preset_title),
            icon = Icons.Filled.SportsEsports,
            options = opts.map { StormChoiceOption(title = stringResource(it.second)) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = opts.getOrElse(idx) { opts.first() }.first
                state.layoutPresetOverride = chosen
                state.saveString("rom_override_layout_preset", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
    if (showDpadStyle) {
        val sel = SNES_DPAD_MODES.indexOfFirst { it.first == state.dpadStyleOverride }.coerceAtLeast(0)
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pg_dpad_style_title),
            icon = Icons.Filled.Bolt,
            options = SNES_DPAD_MODES.map { StormChoiceOption(title = stringResource(it.second)) },
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = SNES_DPAD_MODES.getOrElse(idx) { SNES_DPAD_MODES.first() }.first
                state.dpadStyleOverride = chosen
                state.saveString("rom_override_dpad_style", chosen)
            },
            onDismiss = onDismissAll,
        )
    }
}
