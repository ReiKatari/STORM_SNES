package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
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
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.WatermelonSwitch
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.roundToInt

@Composable
internal fun LayoutEditorScreenPanelBody(
    activeSystem: ConsoleSystem,
    coreCfg: SnesCoreConfig,
    editLandscapeScreen: Boolean,
    editedScreenCfg: ScreenRectConfig,
    onSelectOrientationTab: (Boolean) -> Unit,
    onUpdateEditedScreen: ((ScreenRectConfig) -> ScreenRectConfig) -> Unit,
) {
    val colors = watermelon
    val presets = listOf(2 to R.string.screen_preset_fullscreen, 1 to R.string.screen_preset_max_fit, 0 to R.string.screen_preset_skin, 3 to R.string.screen_preset_integer)
    val aspectModes = listOf(0 to snesUiStr("vid_aspect_4_3", "4:3 TV"), 1 to stringResource(R.string.vid_aspect_int), 2 to stringResource(R.string.layout_aspect_free), 3 to snesUiStr("vid_aspect_8_7", "8:7 PAR"))
    val snapChoices = listOf("top" to R.string.screen_snap_top, "mid" to R.string.screen_snap_middle, "bot" to R.string.screen_snap_bottom, "cx" to R.string.layout_center_x)

    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(false to R.string.layout_portrait, true to R.string.layout_landscape).forEach { (isLandTab, lblRes) ->
                val sel = editLandscapeScreen == isLandTab
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) colors.green else colors.surface2).border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp)).clickable { onSelectOrientationTab(isLandTab) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(lblRes), color = if (sel) Color(0xFF05060A) else colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.layout_geometry_fmt, activeSystem.shortEditorLabel(), stringResource(if (editLandscapeScreen) R.string.layout_landscape else R.string.layout_portrait)), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(8.dp)).clickable { onUpdateEditedScreen { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) } }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, tint = colors.green, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${editedScreenCfg.rotationDeg}°", color = colors.text, fontFamily = WatermelonMono, fontSize = 11.sp)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.ctrl_skin_enabled), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.ctrl_skin_enabled_sub), color = colors.text2, fontSize = 10.sp)
            }
            WatermelonSwitch(checked = coreCfg.consoleSkinEnabled, onCheckedChange = { SnesPrefs.setConsoleSkinEnabled(it) })
        }
        presets.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { (pid, labelRes) ->
                    val sel = !editedScreenCfg.useCustom && editedScreenCfg.screenPreset == pid
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) colors.green else colors.surface2).border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp)).clickable {
                        onUpdateEditedScreen { it.copy(useCustom = false, screenPreset = pid, aspectMode = if (pid == 2) 2 else if (pid == 3) 1 else 0, widthFraction = if (pid == 2 || pid == 1) 1.0f else it.widthFraction, heightFraction = if (pid == 2 || pid == 1) 1.0f else it.heightFraction, centerX = 0.50f, centerY = if (pid == 2 || pid == 1 || editLandscapeScreen) 0.50f else 0.32f) }
                    }.padding(vertical = 7.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(labelRes), color = if (sel) Color(0xFF05060A) else colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        aspectModes.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { (m, labelText) ->
                    val sel = editedScreenCfg.aspectMode == m
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) colors.green else colors.surface2).border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp)).clickable { onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, aspectMode = m) } }.padding(vertical = 7.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(labelText, color = if (sel) Color(0xFF05060A) else colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        snapChoices.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { (key, lblRes) ->
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(9.dp)).clickable {
                        when (key) {
                            "top" -> onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerY = 0.24f) }
                            "mid" -> onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerY = 0.50f) }
                            "bot" -> onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerY = 0.74f) }
                            else -> onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerX = 0.50f) }
                        }
                    }.padding(vertical = 7.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (key == "cx") { Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, tint = colors.green, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)) }
                            Text(stringResource(lblRes), color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        ScreenSliderRow(stringResource(R.string.layout_width), "${(editedScreenCfg.widthFraction * 100).roundToInt()}%", editedScreenCfg.widthFraction, 0.20f..1.0f) { v ->
            onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, aspectMode = if (it.aspectMode == 1) 1 else 2, widthFraction = v) }
        }
        ScreenSliderRow(stringResource(R.string.layout_height), "${(editedScreenCfg.heightFraction * 100).roundToInt()}%", editedScreenCfg.heightFraction, 0.20f..1.0f) { v ->
            onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, aspectMode = if (it.aspectMode == 1) 1 else 2, heightFraction = v) }
        }
        ScreenSliderRow(stringResource(R.string.layout_pos_x), "${(editedScreenCfg.centerX * 100).roundToInt()}%", editedScreenCfg.centerX, 0.05f..0.95f) { v ->
            onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerX = v) }
        }
        ScreenSliderRow(stringResource(R.string.layout_pos_y), "${(editedScreenCfg.centerY * 100).roundToInt()}%", editedScreenCfg.centerY, 0.05f..0.95f) { v ->
            onUpdateEditedScreen { it.copy(useCustom = true, screenPreset = 4, centerY = v) }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.screen_hide_skin_fs), color = colors.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
            WatermelonSwitch(checked = editedScreenCfg.hideSkinInFullscreen, onCheckedChange = { c -> onUpdateEditedScreen { it.copy(hideSkinInFullscreen = c) } })
        }
    }
}

@Composable
internal fun LayoutEditorElementsDialog(
    system: ConsoleSystem,
    profile: SystemOverlayProfile, dpadScale: Float, rStickScale: Float,
    onSetProfile: (SystemOverlayProfile) -> Unit, onDpadScaleChange: (Float) -> Unit,
    onRStickScaleChange: (Float) -> Unit, onDismiss: () -> Unit,
) {
    val colors = watermelon
    StormDsDialogScaffold(onDismiss = onDismiss, title = stringResource(R.string.layout_elements_title), icon = Icons.Filled.Tune, maxWidth = 520.dp, maxHeightFraction = 0.85f, fillHeight = false, showBottomBackButton = true) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.layout_elem_dpad_stick), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.showDpad, onCheckedChange = { onSetProfile(profile.copy(showDpad = it)) })
            }
            if (profile.showDpad) {
                Text(snesUiStr("overlay_left_control_mode", "LEFT CONTROL MODE"), color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                val isArcade = system == ConsoleSystem.NSS
                val leftMode = profile.effectiveLeftControlMode(system)
                val leftModes = if (isArcade) {
                    listOf(
                        Triple(1, "overlay_left_mode_arcade_lever", "8-Way Arcade Lever"),
                        Triple(2, "overlay_left_mode_arcade_floating", "Floating Arcade Stick"),
                    )
                } else {
                    listOf(
                        Triple(0, "overlay_left_mode_dpad", "D-Pad"),
                        Triple(1, "overlay_left_mode_stick", "Visible Stick"),
                        Triple(2, "overlay_left_mode_floating", "Floating Stick"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    leftModes.forEach { (mIdx, resName, fallback) ->
                        val sel = leftMode == mIdx
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (sel) colors.green else colors.surface2)
                                .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(8.dp))
                                .clickable { onSetProfile(profile.copy(leftControlMode = mIdx, useAnalogStick = mIdx != 0)) }
                                .padding(vertical = 7.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(snesUiStr(resName, fallback), color = if (sel) Color(0xFF05060A) else colors.text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                ScreenSliderRow(stringResource(R.string.layout_stick) + " / " + stringResource(R.string.layout_dpad), "${(dpadScale * 100f).roundToInt()}%", dpadScale, 0.60f..1.60f, onDpadScaleChange)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(snesUiStr("overlay_left_handed_mode", "Left-Handed Mode"), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.swapDpadAndStick, onCheckedChange = { onSetProfile(profile.copy(swapDpadAndStick = it)) })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.overlay_show_right_stick), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.overlay_show_right_stick_sub), color = colors.text2, fontSize = 10.sp)
                }
                WatermelonSwitch(checked = profile.showRightStick, onCheckedChange = { onSetProfile(profile.copy(showRightStick = it)) })
            }
            if (profile.showRightStick) {
                Text(stringResource(R.string.overlay_right_stick_mapping), color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                listOf(RightStickMapping.AB_LR to R.string.rstick_map_ab_lr, RightStickMapping.DPAD to R.string.rstick_map_dpad, RightStickMapping.TURBO_AB to R.string.rstick_map_turbo, RightStickMapping.HOTKEYS to R.string.rstick_map_hotkeys).chunked(2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { (mMode, lblRes) ->
                            val sel = RightStickMapping.fromKey(profile.rightStickMapping) == mMode
                            Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (sel) colors.green else colors.surface2).border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(8.dp)).clickable { onSetProfile(profile.copy(rightStickMapping = mMode.key)) }.padding(vertical = 7.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(lblRes), color = if (sel) Color(0xFF05060A) else colors.text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                ScreenSliderRow(stringResource(R.string.layout_rstick), "${(rStickScale * 100f).roundToInt()}%", rStickScale, 0.60f..1.60f, onRStickScaleChange)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.layout_elem_ab), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.showABButtons, onCheckedChange = { onSetProfile(profile.copy(showABButtons = it)) })
            }
            if (profile.showABButtons) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.overlay_separate_ab), color = colors.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    WatermelonSwitch(checked = profile.separateABButtons, onCheckedChange = { onSetProfile(profile.copy(separateABButtons = it)) })
                }
                if (!profile.separateABButtons) {
                    ScreenSliderRow(stringResource(R.string.overlay_ab_spacing), "${profile.abSpacingPercent}%", profile.abSpacingPercent.toFloat(), 100f..180f) { v ->
                        onSetProfile(profile.copy(abSpacingPercent = v.roundToInt().coerceIn(100, 180)))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.overlay_show_turbo), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.overlay_show_turbo_sub), color = colors.text2, fontSize = 10.sp)
                }
                WatermelonSwitch(checked = profile.showTurboButtons, onCheckedChange = { onSetProfile(profile.copy(showTurboButtons = it)) })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.layout_elem_start_select), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.showStartSelect, onCheckedChange = { onSetProfile(profile.copy(showStartSelect = it)) })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.layout_elem_shoulders), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.showShoulders, onCheckedChange = { onSetProfile(profile.copy(showShoulders = it)) })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.layout_elem_quick_master), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                WatermelonSwitch(checked = profile.showQuickStrip, onCheckedChange = { onSetProfile(profile.copy(showQuickStrip = it)) })
            }
            Text(stringResource(R.string.quick_buttons_section), color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                QuickToggleChip(stringResource(R.string.qbtn_rewind), profile.showRewindBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showRewindBtn = !profile.showRewindBtn)) }
                QuickToggleChip(stringResource(R.string.qbtn_ff), profile.showFastForwardBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showFastForwardBtn = !profile.showFastForwardBtn)) }
                QuickToggleChip(stringResource(R.string.qbtn_menu), profile.showMenuBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showMenuBtn = !profile.showMenuBtn)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                QuickToggleChip(stringResource(R.string.qbtn_qsave), profile.showQuickSaveBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showQuickSaveBtn = !profile.showQuickSaveBtn)) }
                QuickToggleChip(stringResource(R.string.qbtn_qload), profile.showQuickLoadBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showQuickLoadBtn = !profile.showQuickLoadBtn)) }
                QuickToggleChip(stringResource(R.string.qbtn_screenshot), profile.showScreenshotBtn, Modifier.weight(1f)) { onSetProfile(profile.copy(showScreenshotBtn = !profile.showScreenshotBtn)) }
            }
        }
    }
}

@Composable
private fun QuickToggleChip(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = watermelon
    Box(modifier = modifier.clip(RoundedCornerShape(8.dp)).background(if (active) colors.green else colors.surface2).border(1.dp, if (active) colors.green else colors.line, RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (active) Color(0xFF05060A) else colors.text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun LayoutEditorUnsavedDialog(onSaveAndExit: () -> Unit, onDiscardAndExit: () -> Unit, onCancel: () -> Unit) {
    val colors = watermelon
    StormDsDialogScaffold(onDismiss = onCancel, title = stringResource(R.string.layout_unsaved_title), icon = Icons.Filled.Save, maxWidth = 380.dp, maxHeightFraction = 0.85f, fillHeight = false, showBottomBackButton = true) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = stringResource(R.string.layout_unsaved_msg), color = colors.text2, fontSize = 13.sp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(colors.green).clickable(onClick = onSaveAndExit).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text(text = stringResource(R.string.layout_save_exit), color = Color(0xFF05060A), fontFamily = SpaceGrotesk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(colors.red.copy(alpha = 0.16f)).border(1.dp, colors.red.copy(alpha = 0.6f), RoundedCornerShape(11.dp)).clickable(onClick = onDiscardAndExit).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(text = stringResource(R.string.layout_discard_exit), color = colors.red, fontFamily = SpaceGrotesk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp)).clickable(onClick = onCancel).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(text = stringResource(R.string.cancel), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
