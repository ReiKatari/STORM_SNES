package com.stormsnes.emulator.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.AppOrientation
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormChoiceOption
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.common.StormSettingsChoiceDialog
import com.stormsnes.emulator.ui.theme.ACCENT_PRESETS
import com.stormsnes.emulator.ui.theme.AppOrientationManager
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.Theme
import ru.stormgames.snes.NativeCore

@Composable
internal fun SettingsChoiceDialogHost(
    kind: SettingsChoiceKind,
    cfg: SnesCoreConfig,
    vkSupported: Boolean,
    shaderTabSystem: com.stormsnes.emulator.model.ConsoleSystem,
    controlsTabSystem: com.stormsnes.emulator.model.ConsoleSystem,
    onUpdateConfig: ((SnesCoreConfig) -> SnesCoreConfig) -> Unit,
    onSyncConfig: () -> Unit,
    onShaderSystemChange: (com.stormsnes.emulator.model.ConsoleSystem) -> Unit,
    onControlsSystemChange: (com.stormsnes.emulator.model.ConsoleSystem) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    if (handleVideoAndControlChoiceDialogs(
            kind = kind,
            cfg = cfg,
            vkSupported = vkSupported,
            shaderTabSystem = shaderTabSystem,
            controlsTabSystem = controlsTabSystem,
            onUpdateConfig = onUpdateConfig,
            onShaderSystemChange = onShaderSystemChange,
            onControlsSystemChange = onControlsSystemChange,
            onDismiss = onDismiss,
        )
    ) {
        return
    }

    when (kind) {
        SettingsChoiceKind.OPTIMIZATION_PROFILE -> {
            val activeOpt = SnesPrefs.getEffectiveOptimizationProfile()
            val optChoices = listOf(
                Triple(NativeCore.OPT_LITE, R.string.opt_lite, R.string.opt_lite_desc),
                Triple(NativeCore.OPT_BALANCED, R.string.opt_balanced, R.string.opt_balanced_desc),
                Triple(NativeCore.OPT_PERFORMANCE, R.string.opt_performance, R.string.opt_performance_desc),
                Triple(NativeCore.OPT_HIGH_ACCURACY, R.string.opt_accuracy, R.string.opt_accuracy_desc),
            )
            val selIdx = optChoices.indexOfFirst { it.first == activeOpt }.coerceAtLeast(1)
            val opts = optChoices.map { (_, l, d) -> StormChoiceOption(stringResource(l), stringResource(d)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.opt_profile_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Memory,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val chosen = optChoices.getOrElse(idx) { optChoices[1] }.first
                    if (chosen == NativeCore.OPT_PERFORMANCE) {
                        applyMaxPerformanceProfile()
                        onSyncConfig()
                    } else {
                        onUpdateConfig { c ->
                            when (chosen) {
                                NativeCore.OPT_LITE -> c.copy(
                                    optimizationProfile = chosen,
                                    rewindBufferMb = 4,
                                    rewindInterval = 2,
                                    runAheadFrames = 0,
                                    audioInterpMode = NativeCore.INTERP_NEAREST,
                                    hiresBlend = NativeCore.HIRES_BLEND_OFF,
                                    resolutionScale = 1,
                                )
                                NativeCore.OPT_BALANCED -> c.copy(
                                    optimizationProfile = chosen,
                                    rewindBufferMb = 16,
                                    rewindInterval = 1,
                                    audioInterpMode = NativeCore.INTERP_LINEAR,
                                )
                                else -> c.copy(
                                    optimizationProfile = chosen,
                                    rewindBufferMb = 24,
                                    rewindInterval = 1,
                                    audioInterpMode = NativeCore.INTERP_HERMITE,
                                )
                            }
                        }
                    }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.STORM_COMPILER_MODE -> {
            val modes = listOf(
                Triple(NativeCore.COMPILER_AUTO, R.string.storm_compiler_mode_auto, R.string.storm_compiler_mode_auto_desc),
                Triple(NativeCore.COMPILER_COMPATIBILITY, R.string.storm_compiler_mode_compatibility, R.string.storm_compiler_mode_compatibility_desc),
                Triple(NativeCore.COMPILER_BALANCED, R.string.storm_compiler_mode_balanced, R.string.storm_compiler_mode_balanced_desc),
                Triple(NativeCore.COMPILER_PERFORMANCE, R.string.storm_compiler_mode_performance, R.string.storm_compiler_mode_performance_desc),
                Triple(NativeCore.COMPILER_ULTRA, R.string.storm_compiler_mode_ultra, R.string.storm_compiler_mode_ultra_desc),
            )
            val selIdx = modes.indexOfFirst { it.first == cfg.stormCompilerMode }.let { if (it >= 0) it else 0 }
            val opts = modes.map { (_, r, d) -> StormChoiceOption(stringResource(r), stringResource(d)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.storm_compiler_mode_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Speed,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val chosen = modes.getOrElse(idx) { modes[0] }.first
                    onUpdateConfig {
                        it.copy(
                            enableStormCompiler = chosen != NativeCore.COMPILER_COMPATIBILITY,
                            stormCompilerMode = chosen,
                        )
                    }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.REGION_OVERRIDE -> {
            val regions = listOf(
                NativeCore.REGION_AUTO to stringResource(R.string.auto),
                NativeCore.REGION_NTSC to stringResource(R.string.region_ntsc_60hz),
                NativeCore.REGION_PAL to stringResource(R.string.region_pal_50hz),
            )
            val selIdx = regions.indexOfFirst { it.first == cfg.regionOverride }.coerceAtLeast(0)
            val opts = regions.map { (_, label) -> StormChoiceOption(label) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.info_region),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Memory,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val chosen = regions.getOrElse(idx) { regions[0] }.first
                    onUpdateConfig { it.copy(regionOverride = chosen) }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.PERIPHERAL_DEVICE -> {
            val devices = listOf(
                NativeCore.EXP_DEVICE_PAD,
                NativeCore.EXP_DEVICE_MOUSE,
                NativeCore.EXP_DEVICE_SUPERSCOPE,
                NativeCore.EXP_DEVICE_JUSTIFIER,
                NativeCore.EXP_DEVICE_MULTITAP,
            )
            val selIdx = devices.indexOf(cfg.peripheralType).coerceAtLeast(0)
            val opts = devices.map { dev -> StormChoiceOption(peripheralDeviceLabel(dev)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.peripheral_device_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Gamepad,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val chosen = devices.getOrElse(idx) { NativeCore.EXP_DEVICE_PAD }
                    onUpdateConfig { it.copy(peripheralType = chosen) }
                    com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras.syncFromNativeExpansionDevice(context, chosen)
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.NSS_DIP_SWITCHES -> {
            StormDsDialogScaffold(
                onDismiss = onDismiss,
                title = stringResource(R.string.nss_dip_switches_title),
                subtitle = "0x${cfg.nssDipMask.toString(16).uppercase().padStart(2, '0')}",
                icon = Icons.Filled.Memory,
                maxWidth = 520.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (bit in 0..7) {
                        val mask = 1 shl bit
                        val isOn = (cfg.nssDipMask and mask) != 0
                        StormDsSwitchPreferenceCard(
                            title = "DIP ${bit + 1}",
                            checked = isOn,
                            onCheckedChange = { checked ->
                                onUpdateConfig { cur ->
                                    val next = if (checked) cur.nssDipMask or mask else cur.nssDipMask and mask.inv()
                                    cur.copy(nssDipMask = next)
                                }
                            },
                        )
                    }
                }
            }
        }
        SettingsChoiceKind.FRAME_SKIP -> {
            val values = listOf(0, 1, 2, 3, 4)
            val selIdx = cfg.frameSkip.coerceIn(0, 4)
            val opts = values.map { fs -> StormChoiceOption(if (fs == 0) stringResource(R.string.off_label) else "$fs") }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.sys_frame_skip),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Speed,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(frameSkip = values.getOrElse(idx) { 0 }) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.RUN_AHEAD -> {
            val values = listOf(0, 1, 2)
            val selIdx = cfg.runAheadFrames.coerceIn(0, 2)
            val opts = values.map { ra ->
                StormChoiceOption(if (ra == 0) stringResource(R.string.off_label) else stringResource(R.string.unit_frames_short, ra))
            }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.sys_run_ahead),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Speed,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(runAheadFrames = values.getOrElse(idx) { 0 }) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.AUDIO_HIGHPASS -> {
            val hpModes = listOf(
                Triple(NativeCore.HIGHPASS_OFF, R.string.off_label, R.string.aud_hp_off_desc),
                Triple(NativeCore.HIGHPASS_ACCURATE, R.string.aud_hp_accurate, R.string.aud_hp_accurate_desc),
                Triple(NativeCore.HIGHPASS_REMOVE_DC, R.string.aud_hp_dc, R.string.aud_hp_dc_desc),
            )
            val selIdx = hpModes.indexOfFirst { it.first == cfg.audioHighpassMode }.let { if (it >= 0) it else 0 }
            val opts = hpModes.map { (_, r, d) -> StormChoiceOption(stringResource(r), stringResource(d)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.aud_highpass),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.GraphicEq,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val chosen = hpModes.getOrElse(idx) { hpModes.first() }.first
                    onUpdateConfig { it.copy(audioHighpassMode = chosen) }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.AUDIO_LATENCY -> {
            val latencies = listOf(6, 12, 24, 48, 64, 96)
            val selIdx = latencies.indexOf(cfg.audioLatencyMs).let { if (it >= 0) it else 3 }
            val opts = latencies.map { ms ->
                val label = when (ms) {
                    6 -> stringResource(R.string.audio_latency_6ms)
                    12 -> stringResource(R.string.audio_latency_12ms)
                    else -> stringResource(R.string.aud_latency_ms_fmt, ms)
                }
                StormChoiceOption(label)
            }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.aud_latency_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.GraphicEq,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    onUpdateConfig { it.copy(audioLatencyMs = latencies.getOrElse(idx) { 48 }) }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.AUDIO_STEREO_PANORAMA -> {
            val levels = (0..12).toList()
            val cur = cfg.audioStereoPanorama.coerceIn(0, 12)
            val selIdx = levels.indexOf(cur).coerceAtLeast(0)
            val opts = levels.map { lvl ->
                val title = if (lvl == 0) {
                    stringResource(R.string.audio_stereo_panorama_off)
                } else {
                    stringResource(R.string.audio_stereo_panorama_level, lvl)
                }
                StormChoiceOption(title, stringResource(R.string.audio_stereo_panorama_desc))
            }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.audio_stereo_panorama_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.GraphicEq,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    onUpdateConfig { it.copy(audioStereoPanorama = levels.getOrElse(idx) { 0 }) }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.AUDIO_INTERP -> {
            val interps = listOf(
                Triple(NativeCore.INTERP_NEAREST, R.string.aud_interp_nearest, R.string.aud_interp_nearest_desc),
                Triple(NativeCore.INTERP_LINEAR, R.string.aud_interp_linear, R.string.aud_interp_linear_desc),
                Triple(NativeCore.INTERP_HERMITE, R.string.aud_interp_hermite, R.string.aud_interp_hermite_desc),
            )
            val selIdx = interps.indexOfFirst { it.first == cfg.audioInterpMode }.coerceAtLeast(1)
            val opts = interps.map { (_, r, d) -> StormChoiceOption(stringResource(r), stringResource(d)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.aud_interp_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Tune,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(audioInterpMode = interps.getOrElse(idx) { interps[1] }.first) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.PERIODIC_SAVE -> {
            val intervals = listOf(0, 1, 5, 10)
            val selIdx = intervals.indexOf(cfg.periodicAutoSaveMin).coerceAtLeast(0)
            val opts = intervals.map { m ->
                StormChoiceOption(if (m == 0) stringResource(R.string.off_label) else stringResource(R.string.save_periodic_min_fmt, m))
            }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.save_periodic_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Save,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(periodicAutoSaveMin = intervals.getOrElse(idx) { 0 }) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.CARD_STYLE -> {
            val styles = listOf(
                "3d_boxart" to R.string.card_style_3d,
                "glassmorphism" to R.string.card_style_glass,
                "flat_minimal" to R.string.card_style_minimal,
            )
            val selIdx = styles.indexOfFirst { it.first == AppThemeManager.cardStyleState.value }.coerceAtLeast(1)
            val opts = styles.map { (_, r) -> StormChoiceOption(stringResource(r)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.card_style_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Palette,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> AppThemeManager.updateCardStyle(context, styles.getOrElse(idx) { styles[1] }.first) },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.DISPLAY_NAME -> {
            val selIdx = cfg.romDisplayNameMode.coerceIn(0, 1)
            val opts = listOf(
                StormChoiceOption(stringResource(R.string.display_name_file)),
                StormChoiceOption(stringResource(R.string.display_name_header)),
            )
            StormSettingsChoiceDialog(
                title = stringResource(R.string.display_name_mode),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Folder,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(romDisplayNameMode = idx) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.THEME -> {
            val themes = Theme.entries
            val selIdx = themes.indexOf(AppThemeManager.themeState.value).coerceAtLeast(0)
            val opts = themes.map { t -> StormChoiceOption(themeOptionLabel(t)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.themes_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Palette,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> themes.getOrNull(idx)?.let { AppThemeManager.updateTheme(context, it) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.ACCENT -> {
            val selIdx = ACCENT_PRESETS.indexOfFirst { it.key == AppThemeManager.accentColorState.value }.coerceAtLeast(0)
            StormSettingsChoiceDialog(
                title = stringResource(R.string.accents_title),
                subtitle = ACCENT_PRESETS[selIdx].localizedLabel(),
                icon = Icons.Filled.Palette,
                options = ACCENT_PRESETS.map { StormChoiceOption(it.localizedLabel(), swatchColor = it.previewColor) },
                selectedIndex = selIdx,
                onSelect = { idx -> ACCENT_PRESETS.getOrNull(idx)?.let { AppThemeManager.updateAccent(context, it.key) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.LANGUAGE -> {
            val langPairs = buildLanguageDisplayOptions().map { (tag, flag, label) -> tag to "$flag $label" }
            val selIdx = langPairs.indexOfFirst { it.first == cfg.appLanguage }.coerceAtLeast(0)
            val opts = langPairs.map { (_, label) -> StormChoiceOption(label) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.language_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Language,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    val tag = langPairs.getOrElse(idx) { langPairs.first() }.first
                    onUpdateConfig { it.copy(appLanguage = tag) }
                    SnesPrefs.applyAppLanguage(tag)
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.ORIENTATION -> {
            val optsList = listOf(
                AppOrientation.AUTO to R.string.app_orientation_auto,
                AppOrientation.PORTRAIT to R.string.app_orientation_portrait,
                AppOrientation.LANDSCAPE to R.string.app_orientation_landscape,
            )
            val cur = AppOrientation.fromPrefValue(cfg.appOrientation)
            val selIdx = optsList.indexOfFirst { it.first == cur }.coerceAtLeast(0)
            val opts = optsList.map { (_, r) -> StormChoiceOption(stringResource(r)) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.app_orientation_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.AspectRatio,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    optsList.getOrNull(idx)?.first?.let {
                        AppOrientationManager.applyAll(it)
                        onSyncConfig()
                    }
                },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.FPS_POSITION -> {
            val selIdx = cfg.fpsCounterPosition.coerceIn(0, 3)
            val opts = listOf(
                StormChoiceOption(stringResource(R.string.fps_pos_top_left)),
                StormChoiceOption(stringResource(R.string.fps_pos_top_right)),
                StormChoiceOption(stringResource(R.string.fps_pos_bottom_left)),
                StormChoiceOption(stringResource(R.string.fps_pos_bottom_right)),
            )
            StormSettingsChoiceDialog(
                title = stringResource(R.string.fps_position_title),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.Speed,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx -> onUpdateConfig { it.copy(fpsCounterPosition = idx) } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.UPDATE_CHANNEL -> {
            val opts = listOf(StormChoiceOption(stringResource(R.string.update_channel_stable)))
            StormSettingsChoiceDialog(
                title = stringResource(R.string.update_channel_title),
                subtitle = opts[0].title,
                icon = Icons.Filled.SystemUpdate,
                options = opts,
                selectedIndex = 0,
                onSelect = { onUpdateConfig { it.copy(updateChannel = "stable") } },
                onDismiss = onDismiss,
            )
        }
        SettingsChoiceKind.UPDATE_SOURCE -> {
            val sources = listOf(
                "auto" to stringResource(R.string.update_source_auto),
                "storm" to "STORM GAMES WORLD",
                "github" to stringResource(R.string.update_source_github),
            )
            val selIdx = sources.indexOfFirst { it.first == cfg.updateSourcePref }.coerceAtLeast(0)
            val opts = sources.map { (_, label) -> StormChoiceOption(label) }
            StormSettingsChoiceDialog(
                title = stringResource(R.string.update_source_default),
                subtitle = opts[selIdx].title,
                icon = Icons.Filled.SystemUpdate,
                options = opts,
                selectedIndex = selIdx,
                onSelect = { idx ->
                    onUpdateConfig { it.copy(updateSourcePref = sources.getOrElse(idx) { sources.first() }.first) }
                },
                onDismiss = onDismiss,
            )
        }
        else -> Unit
    }
}
