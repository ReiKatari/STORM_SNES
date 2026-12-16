package com.stormsnes.emulator.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.SnesBiosEntryStatus
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.common.StormDsPreferenceCategory
import com.stormsnes.emulator.ui.common.StormDsSeekBarPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.emulator.overlay.formatRewindSpeedBadge
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import ru.stormgames.snes.NativeCore
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun SettingsCoreBiosSection(
    cfg: SnesCoreConfig,
    biosStatuses: List<SnesBiosEntryStatus>,
    onUpdateConfig: ((SnesCoreConfig) -> SnesCoreConfig) -> Unit,
    onOpenChoice: (SettingsChoiceKind) -> Unit,
    onPickBios: (String) -> Unit,
    onResetBios: (String) -> Unit,
    onPickSufamiSlotB: () -> Unit,
) {
    val compilerCaps = remember {
        Triple(
            NativeCore.CORE_BRAND_NAME,
            NativeCore.COMPILER_BRAND_NAME,
            SnesPrefs.detectedPrimaryAbi,
        )
    }
    val cModeLabel = compilerModeLabel(cfg)

    StormDsPreferenceCategory(stringResource(R.string.pref_cat_core_compiler))
    StormDsPreferenceCard(
        title = "${compilerCaps.first} \u2022 ${compilerCaps.second}",
        summary = stringResource(R.string.storm_core_status_fmt, compilerCaps.third, SnesPrefs.detectedTotalRamMb),
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.enable_storm_compiler),
        summary = stringResource(R.string.enable_storm_compiler_summary),
        checked = cfg.enableStormCompiler,
        onCheckedChange = { enabled ->
            onUpdateConfig { cur ->
                val nextMode = if (enabled) {
                    cur.stormCompilerMode.coerceIn(NativeCore.COMPILER_BALANCED, NativeCore.COMPILER_AUTO)
                } else {
                    NativeCore.COMPILER_COMPATIBILITY
                }
                cur.copy(enableStormCompiler = enabled, stormCompilerMode = nextMode)
            }
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.storm_compiler_mode_title),
        summary = cModeLabel,
        enabled = cfg.enableStormCompiler,
        onClick = { onOpenChoice(SettingsChoiceKind.STORM_COMPILER_MODE) },
    )

    val activeOpt = SnesPrefs.getEffectiveOptimizationProfile()
    val activeOptLabel = stringResource(
        when (activeOpt) {
            NativeCore.OPT_LITE -> R.string.opt_lite
            NativeCore.OPT_PERFORMANCE -> R.string.opt_performance
            NativeCore.OPT_HIGH_ACCURACY -> R.string.opt_accuracy
            else -> R.string.opt_balanced
        },
    )
    val recLabel = if (SnesPrefs.isLowEndDevice) stringResource(R.string.opt_lite) else stringResource(R.string.opt_balanced)
    val deviceInfo = stringResource(R.string.opt_device_info_fmt, SnesPrefs.detectedPrimaryAbi, SnesPrefs.detectedTotalRamMb, recLabel)
    StormDsPreferenceCategory(stringResource(R.string.opt_profile_title))
    StormDsPreferenceCard(
        title = stringResource(R.string.opt_profile_title),
        summary = "$activeOptLabel \u2022 $deviceInfo",
        onClick = { onOpenChoice(SettingsChoiceKind.OPTIMIZATION_PROFILE) },
    )

    StormDsPreferenceCategory(stringResource(R.string.sys_cat_cpu))
    val raRev = SnesPrefs.raRevisionState.intValue
    val raHardcoreLocked = (raRev >= 0 && RetroAchievementsClient.isLoggedIn()) &&
        (SnesPrefs.raHardcoreState.value || RetroAchievementsClient.isHardcore())
    if (raHardcoreLocked) {
        StormDsPreferenceCard(
            title = stringResource(R.string.sys_overclock),
            summary = "${stringResource(R.string.set_overclock_hardcore)} - ${stringResource(R.string.ra_hardcore_blocked_overclock)}",
            enabled = false,
        )
    } else {
        StormDsSeekBarPreferenceCard(
            title = stringResource(R.string.sys_overclock),
            valueText = "${cfg.cpuOverclockPct}%",
            value = cfg.cpuOverclockPct.toFloat(),
            valueRange = 50f..400f,
            steps = 13,
            formatValue = { v -> "${((v / 25f).roundToInt() * 25).coerceIn(50, 400)}%" },
            onValueChangeFinished = { v ->
                val snapped = ((v / 25f).roundToInt() * 25).coerceIn(50, 400)
                onUpdateConfig { it.copy(cpuOverclockPct = snapped) }
            },
        )
    }

    StormDsSeekBarPreferenceCard(
        title = stringResource(R.string.sys_superfx_overclock),
        valueText = "${cfg.superfxOverclockPct}%",
        value = cfg.superfxOverclockPct.toFloat(),
        valueRange = 100f..800f,
        formatValue = { "${(it.roundToInt() / 50 * 50).coerceIn(100, 800)}%" },
        onValueChangeFinished = { v ->
            val snapped = (v.roundToInt() / 50 * 50).coerceIn(100, 800)
            onUpdateConfig { it.copy(superfxOverclockPct = snapped) }
        },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.sys_reduce_slowdown),
        checked = cfg.reduceSlowdown,
        onCheckedChange = { c -> onUpdateConfig { it.copy(reduceSlowdown = c) } },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.peripheral_device_title),
        summary = peripheralDeviceLabel(cfg.peripheralType),
        onClick = { onOpenChoice(SettingsChoiceKind.PERIPHERAL_DEVICE) },
    )
    val nssDipHex = "0x${cfg.nssDipMask.toString(16).uppercase(Locale.ROOT).padStart(2, '0')}"
    StormDsPreferenceCard(
        title = stringResource(R.string.nss_dip_switches_title),
        summary = nssDipHex,
        onClick = { onOpenChoice(SettingsChoiceKind.NSS_DIP_SWITCHES) },
    )
    val regionSummary = when (cfg.regionOverride) {
        NativeCore.REGION_NTSC -> stringResource(R.string.region_ntsc_60hz)
        NativeCore.REGION_PAL -> stringResource(R.string.region_pal_50hz)
        else -> stringResource(R.string.auto)
    }
    StormDsPreferenceCard(
        title = stringResource(R.string.info_region),
        summary = regionSummary,
        onClick = { onOpenChoice(SettingsChoiceKind.REGION_OVERRIDE) },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.sys_frame_skip),
        summary = if (cfg.frameSkip == 0) stringResource(R.string.off_label) else "${cfg.frameSkip}",
        onClick = { onOpenChoice(SettingsChoiceKind.FRAME_SKIP) },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.sys_run_ahead),
        summary = if (cfg.runAheadFrames == 0) stringResource(R.string.off_label) else stringResource(R.string.unit_frames_short, cfg.runAheadFrames),
        onClick = { onOpenChoice(SettingsChoiceKind.RUN_AHEAD) },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.sys_rewind),
        checked = cfg.rewindEnabled,
        onCheckedChange = { c -> onUpdateConfig { it.copy(rewindEnabled = c) } },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.rewind_speed_menu_title),
        summary = formatRewindSpeedBadge(cfg.rewindSpeedMultiplier),
        enabled = cfg.rewindEnabled,
        onClick = { onOpenChoice(SettingsChoiceKind.REWIND_SPEED) },
    )

    StormDsPreferenceCategory(stringResource(R.string.sys_cat_bios))
    SufamiSlotBCard(
        slotBPath = cfg.sufamiSlotBPath,
        onPick = onPickSufamiSlotB,
        onClear = { onUpdateConfig { it.copy(sufamiSlotBPath = "") } },
    )
    biosStatuses.forEach { entry ->
        SnesBiosStatusCard(
            status = entry,
            onImportCustom = { onPickBios(entry.key) },
            onResetBuiltIn = { onResetBios(entry.key) },
        )
    }
}

@Composable
private fun SufamiSlotBCard(
    slotBPath: String,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = watermelon
    val hasFile = slotBPath.isNotBlank()
    val summaryText = if (hasFile) File(slotBPath).name else stringResource(R.string.bios_not_configured)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.sufami_slot_b_title),
            color = colors.text,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = summaryText,
            color = if (hasFile) colors.green else colors.text2,
            fontFamily = WatermelonMono,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.greenDim)
                    .border(1.dp, colors.green.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onPick)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.sufami_slot_b_pick),
                    color = colors.green,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (hasFile) colors.red.copy(alpha = 0.14f) else colors.surface2)
                    .border(
                        1.dp,
                        if (hasFile) colors.red.copy(alpha = 0.55f) else colors.line,
                        RoundedCornerShape(10.dp),
                    )
                    .let { m -> if (hasFile) m.clickable(onClick = onClear) else m }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.sufami_slot_b_clear),
                    color = if (hasFile) colors.red else colors.text3,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SnesBiosStatusCard(
    status: SnesBiosEntryStatus,
    onImportCustom: () -> Unit,
    onResetBuiltIn: () -> Unit,
) {
    val colors = watermelon
    val source = status.source
    val isUserOverride = source == "USER_OVERRIDE"
    val isMissing = source == "MISSING"
    val isVerified = status.isVerified

    val statusText = when {
        isMissing -> stringResource(R.string.bios_not_configured)
        isUserOverride -> stringResource(R.string.bios_status_user_override)
        isVerified -> stringResource(R.string.bios_status_builtin_verified)
        else -> stringResource(R.string.bios_status_checksum_mismatch)
    }
    val statusAccent = when {
        isMissing -> colors.red
        isVerified -> colors.green
        else -> Color(0xFFF59E0B)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = status.fileName,
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status.requiredFor.isNotBlank()) {
                    Text(
                        text = status.requiredFor,
                        color = colors.text2,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusAccent.copy(alpha = 0.16f))
                    .border(1.dp, statusAccent.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = statusText,
                    color = statusAccent,
                    fontFamily = SpaceGrotesk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!isMissing) {
            val details = buildString {
                appendLine("$source | ${status.sizeBytes} B | CRC32: ${status.crc32Hex}")
                if (status.sha256Hex.isNotBlank()) {
                    append("SHA-256: ${status.sha256Hex}")
                }
            }.trimEnd()
            Text(
                text = details,
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }

        val importSrc = remember { MutableInteractionSource() }
        val resetSrc = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.greenDim)
                    .border(1.dp, colors.green.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .stormTvFocusRing(importSrc, shape = RoundedCornerShape(10.dp))
                    .clickable(interactionSource = importSrc, indication = LocalIndication.current, onClick = onImportCustom)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.bios_import_custom),
                    color = colors.green,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isUserOverride) colors.red.copy(alpha = 0.14f) else colors.surface2)
                    .border(
                        1.dp,
                        if (isUserOverride) colors.red.copy(alpha = 0.55f) else colors.line,
                        RoundedCornerShape(10.dp),
                    )
                    .let { m ->
                        if (isUserOverride) m.stormTvFocusRing(resetSrc, shape = RoundedCornerShape(10.dp))
                            .clickable(interactionSource = resetSrc, indication = LocalIndication.current, onClick = onResetBuiltIn)
                        else m
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.bios_reset_builtin),
                    color = if (isUserOverride) colors.red else colors.text3,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
