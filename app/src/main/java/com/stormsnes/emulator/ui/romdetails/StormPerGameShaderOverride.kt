package com.stormsnes.emulator.ui.romdetails

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroArchShaderPreset
import com.stormsnes.emulator.data.ShaderRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.ui.common.StormChoiceOption
import com.stormsnes.emulator.ui.common.StormSettingsChoiceDialog
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberPerGameShaderPresets(): List<RetroArchShaderPreset> {
    val context = LocalContext.current
    val presets by produceState(initialValue = emptyList<RetroArchShaderPreset>(), context) {
        value = withContext(Dispatchers.IO) { ShaderRepository.listPresets(context).filter { it.path.isNotBlank() } }
    }
    return presets
}

@Composable
internal fun shaderPresetTitle(preset: RetroArchShaderPreset): String =
    if (preset.displayNameRes != 0) stringResource(preset.displayNameRes) else preset.name

@Composable
internal fun resolvePerGameShaderLabel(path: String, presets: List<RetroArchShaderPreset>): String {
    if (path.isBlank() || path.equals("off", true) || path.equals("none", true)) return stringResource(R.string.pg_shader_off)
    val match = presets.firstOrNull { it.path == path || it.id == path }
    return if (match != null) shaderPresetTitle(match)
    else path.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').ifBlank { path }
}

@Composable
internal fun PerGameShaderOverrideRowImpl(
    rom: RomEntry,
    state: PerGameUnifiedState,
    onOpenDialog: () -> Unit,
) {
    val presets = rememberPerGameShaderPresets()
    val globalPath = SnesPrefs.overlayStateFor(rom.consoleSystem).value.retroArchShaderPath
    val value = if (state.shaderOverride.isBlank()) {
        stringResource(R.string.use_global_with_value_fmt, resolvePerGameShaderLabel(globalPath, presets))
    } else {
        resolvePerGameShaderLabel(state.shaderOverride, presets)
    }
    ConfigRow(
        title = stringResource(R.string.pg_shader_override_title),
        value = value,
        showDivider = true,
        hintMessage = stringResource(R.string.pg_shader_override_hint),
        onClick = onOpenDialog,
    )
}

@Composable
internal fun PerGameShaderOverrideDialog(
    state: PerGameUnifiedState,
    onDismissAll: () -> Unit,
) {
    val presets = rememberPerGameShaderPresets()
    val opts = listOf("" to stringResource(R.string.use_global_setting), "off" to stringResource(R.string.pg_shader_off)) +
        presets.map { it.path to shaderPresetTitle(it) }
    val sel = opts.indexOfFirst { (k, _) ->
        if (state.shaderOverride.equals("none", true)) k == "off" else k == state.shaderOverride
    }.coerceAtLeast(0)
    StormSettingsChoiceDialog(
        title = stringResource(R.string.pg_shader_override_title),
        icon = Icons.Filled.Tune,
        options = opts.map { StormChoiceOption(title = it.second) },
        selectedIndex = sel,
        onSelect = { idx ->
            val chosen = opts.getOrElse(idx) { opts.first() }.first
            state.shaderOverride = chosen
            state.saveString("rom_override_shader", chosen)
        },
        onDismiss = onDismissAll,
    )
}
