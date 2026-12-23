package com.stormsnes.emulator.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsPreferenceCategory
import com.stormsnes.emulator.ui.common.StormDsSeekBarPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.common.StormHintTrigger
import ru.stormgames.snes.NativeCore
import kotlin.math.roundToInt

@Composable
internal fun SettingsAudioSection(
    cfg: SnesCoreConfig,
    onUpdateConfig: ((SnesCoreConfig) -> SnesCoreConfig) -> Unit,
    onOpenChoice: (SettingsChoiceKind) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StormDsPreferenceCategory(
            title = stringResource(R.string.aud_cat_output),
            modifier = Modifier.weight(1f),
        )
        StormHintTrigger(
            title = stringResource(R.string.set_audio_title),
            message = stringResource(R.string.set_audio_summary),
        )
    }
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.aud_enable),
        checked = !cfg.audioMuted,
        onCheckedChange = { enabled -> onUpdateConfig { it.copy(audioMuted = !enabled) } },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.aud_mute_ff),
        checked = cfg.muteAudioOnFastForward,
        onCheckedChange = { m -> onUpdateConfig { it.copy(muteAudioOnFastForward = m) } },
    )
    StormDsSeekBarPreferenceCard(
        title = stringResource(R.string.aud_master),
        valueText = "${(cfg.masterVolume * 100).roundToInt()}%",
        value = cfg.masterVolume * 100f,
        valueRange = 0f..200f,
        formatValue = { "${it.roundToInt()}%" },
        onValueChangeFinished = { v ->
            onUpdateConfig { it.copy(masterVolume = (v / 100f).coerceIn(0f, 2.0f)) }
        },
    )
    StormDsSeekBarPreferenceCard(
        title = stringResource(R.string.msu1_audio_volume),
        valueText = "${(cfg.msu1Volume * 100).roundToInt()}%",
        value = cfg.msu1Volume * 100f,
        valueRange = 0f..200f,
        formatValue = { "${it.roundToInt()}%" },
        onValueChangeFinished = { v ->
            onUpdateConfig { it.copy(msu1Volume = (v / 100f).coerceIn(0f, 2.0f)) }
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.aud_latency_title),
        summary = stringResource(R.string.aud_latency_ms_fmt, cfg.audioLatencyMs),
        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_LATENCY) },
    )
    val interpLabel = stringResource(
        when (cfg.audioInterpMode) {
            NativeCore.INTERP_NEAREST -> R.string.aud_interp_nearest
            NativeCore.INTERP_HERMITE -> R.string.aud_interp_hermite
            else -> R.string.aud_interp_linear
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.aud_interp_title),
        summary = interpLabel,
        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_INTERP) },
    )
    val hpLabel = stringResource(
        when (cfg.audioHighpassMode) {
            NativeCore.HIGHPASS_ACCURATE -> R.string.aud_hp_accurate
            NativeCore.HIGHPASS_REMOVE_DC -> R.string.aud_hp_dc
            else -> R.string.off_label
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.aud_highpass),
        summary = hpLabel,
        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_HIGHPASS) },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.aud_drc),
        checked = cfg.dynamicRateControl,
        onCheckedChange = { c -> onUpdateConfig { it.copy(dynamicRateControl = c) } },
    )
    val panoLevel = cfg.audioStereoPanorama.coerceIn(0, 12)
    val panoSummary = if (panoLevel == 0) {
        stringResource(R.string.audio_stereo_panorama_off)
    } else {
        stringResource(R.string.audio_stereo_panorama_level, panoLevel)
    }
    StormDsPreferenceCard(
        title = stringResource(R.string.audio_stereo_panorama_title),
        summary = panoSummary,
        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_STEREO_PANORAMA) },
    )
}
