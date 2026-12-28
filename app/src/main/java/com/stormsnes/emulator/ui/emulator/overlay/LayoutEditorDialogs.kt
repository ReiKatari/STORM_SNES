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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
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
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import androidx.compose.ui.geometry.Offset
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

@Composable
internal fun LayoutEditorQuickHotkeyNodes(
    profile: SystemOverlayProfile,
    currentControls: OrientationControlsLayout,
    ctrlRects: ResolvedControlRects,
    safeL: Float,
    safeT: Float,
    safeW: Float,
    safeH: Float,
    mirrored: Boolean,
    gridSnapMode: GridSnapMode,
    gameRectFrac: Rect?,
    lwFrac: Float?,
    rwFrac: Float?,
    liveTestMode: Boolean,
    selectedElement: EditorElement?,
    livePressedLabel: String?,
    green: Color,
    sibsFor: (EditorElement) -> List<SnapSibling>,
    pressCb: (String) -> (Boolean) -> Unit,
    onSelect: (EditorElement) -> Unit,
    onStartDrag: (EditorElement) -> Unit,
    onGuides: (List<SnapGuideLine>) -> Unit,
    onMove: (EditorElement, CustomControlPos) -> Unit,
) {
    if (profile.showQuickStrip && profile.showRewindBtn) {
        val lbl = stringResource(R.string.qbtn_rewind)
        DraggableIconNode(Icons.Filled.History, lbl, currentControls.rewindBtnPos, ctrlRects.rewindCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF94A3B8), gridSnapMode, sibsFor(EditorElement.REWIND), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.REWIND, livePressedLabel == lbl, { onSelect(EditorElement.REWIND) }, pressCb(lbl), { onStartDrag(EditorElement.REWIND) }, onGuides) { n -> onMove(EditorElement.REWIND, n) }
    }
    if (profile.showQuickStrip && profile.showFastForwardBtn) {
        val lbl = stringResource(R.string.qbtn_ff)
        DraggableIconNode(Icons.Filled.FastForward, lbl, currentControls.fastForwardBtnPos, ctrlRects.fastForwardCenter, safeL, safeT, safeW, safeH, mirrored, green, gridSnapMode, sibsFor(EditorElement.FAST_FORWARD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.FAST_FORWARD, livePressedLabel == lbl, { onSelect(EditorElement.FAST_FORWARD) }, pressCb(lbl), { onStartDrag(EditorElement.FAST_FORWARD) }, onGuides) { n -> onMove(EditorElement.FAST_FORWARD, n) }
    }
    if (profile.showQuickStrip && profile.showQuickSaveBtn) {
        val lbl = stringResource(R.string.qbtn_qsave)
        DraggableIconNode(Icons.Filled.Save, lbl, currentControls.quickSaveBtnPos, ctrlRects.quickSaveCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF38BDF8), gridSnapMode, sibsFor(EditorElement.QUICK_SAVE), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.QUICK_SAVE, livePressedLabel == lbl, { onSelect(EditorElement.QUICK_SAVE) }, pressCb(lbl), { onStartDrag(EditorElement.QUICK_SAVE) }, onGuides) { n -> onMove(EditorElement.QUICK_SAVE, n) }
    }
    if (profile.showQuickStrip && profile.showQuickLoadBtn) {
        val lbl = stringResource(R.string.qbtn_qload)
        DraggableIconNode(Icons.Filled.Upload, lbl, currentControls.quickLoadBtnPos, ctrlRects.quickLoadCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFFA855F7), gridSnapMode, sibsFor(EditorElement.QUICK_LOAD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.QUICK_LOAD, livePressedLabel == lbl, { onSelect(EditorElement.QUICK_LOAD) }, pressCb(lbl), { onStartDrag(EditorElement.QUICK_LOAD) }, onGuides) { n -> onMove(EditorElement.QUICK_LOAD, n) }
    }
    if (profile.showQuickStrip && profile.showScreenshotBtn) {
        val lbl = stringResource(R.string.qbtn_screenshot)
        DraggableIconNode(Icons.Filled.CameraAlt, lbl, currentControls.screenshotBtnPos, ctrlRects.screenshotCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF00E5FF), gridSnapMode, sibsFor(EditorElement.SCREENSHOT), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SCREENSHOT, livePressedLabel == lbl, { onSelect(EditorElement.SCREENSHOT) }, pressCb(lbl), { onStartDrag(EditorElement.SCREENSHOT) }, onGuides) { n -> onMove(EditorElement.SCREENSHOT, n) }
    }
    if (profile.showMenuBtn || !profile.showQuickStrip) {
        val lbl = stringResource(R.string.qbtn_menu)
        DraggableIconNode(Icons.Filled.Menu, lbl, currentControls.menuBtnPos, ctrlRects.menuCenter, safeL, safeT, safeW, safeH, mirrored, Color.White, gridSnapMode, sibsFor(EditorElement.MENU), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.MENU, livePressedLabel == lbl, { onSelect(EditorElement.MENU) }, pressCb(lbl), { onStartDrag(EditorElement.MENU) }, onGuides) { n -> onMove(EditorElement.MENU, n) }
    }
}

@Composable
internal fun LayoutEditorModalsHost(
    activeSystem: ConsoleSystem,
    coreCfg: SnesCoreConfig,
    profile: SystemOverlayProfile,
    currentControls: OrientationControlsLayout,
    isLandscape: Boolean,
    panelExpanded: Boolean,
    elementsPanelExpanded: Boolean,
    showExitConfirm: Boolean,
    setDraftProfile: (SystemOverlayProfile) -> Unit,
    onDpadScaleChange: (Float) -> Unit,
    onRStickScaleChange: (Float) -> Unit,
    onDismissPanel: () -> Unit,
    onDismissElements: () -> Unit,
    onSaveAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onCancelExit: () -> Unit,
) {
    if (panelExpanded) {
        var editLandscapeScreen by remember(panelExpanded, isLandscape) { mutableStateOf(isLandscape) }
        val editedScreenCfg = if (editLandscapeScreen) profile.landscapeScreen else profile.portraitScreen
        StormDsDialogScaffold(
            onDismiss = onDismissPanel,
            title = stringResource(R.string.layout_screen_btn),
            icon = Icons.Filled.Fullscreen,
            maxWidth = 520.dp,
            maxHeightFraction = 0.85f,
            fillHeight = false,
            showBottomBackButton = true,
        ) {
            LayoutEditorScreenPanelBody(
                activeSystem = activeSystem,
                coreCfg = coreCfg,
                editLandscapeScreen = editLandscapeScreen,
                editedScreenCfg = editedScreenCfg,
                onSelectOrientationTab = { editLandscapeScreen = it },
                onUpdateEditedScreen = { transform ->
                    val nextCfg = transform(editedScreenCfg)
                    setDraftProfile(if (editLandscapeScreen) profile.copy(landscapeScreen = nextCfg) else profile.copy(portraitScreen = nextCfg))
                },
            )
        }
    }
    if (elementsPanelExpanded) {
        LayoutEditorElementsDialog(
            system = activeSystem,
            profile = profile,
            dpadScale = currentControls.dpadPos.scale,
            rStickScale = currentControls.rightStickPos.scale,
            onSetProfile = setDraftProfile,
            onDpadScaleChange = onDpadScaleChange,
            onRStickScaleChange = onRStickScaleChange,
            onDismiss = onDismissElements,
        )
    }
    if (showExitConfirm) {
        LayoutEditorUnsavedDialog(
            onSaveAndExit = onSaveAndExit,
            onDiscardAndExit = onDiscardAndExit,
            onCancel = onCancelExit,
        )
    }
}

@Composable
internal fun LayoutEditorPrimaryNodes(
    profile: SystemOverlayProfile,
    meta: PlatformLayoutMeta,
    currentControls: OrientationControlsLayout,
    ctrlRects: ResolvedControlRects,
    abClusterCenter: Offset,
    safeL: Float,
    safeT: Float,
    safeW: Float,
    safeH: Float,
    mirrored: Boolean,
    gridSnapMode: GridSnapMode,
    gameRectFrac: Rect?,
    lwFrac: Float?,
    rwFrac: Float?,
    liveTestMode: Boolean,
    selectedElement: EditorElement?,
    livePressedLabel: String?,
    green: Color,
    red: Color,
    sibsFor: (EditorElement) -> List<SnapSibling>,
    pressCb: (String) -> (Boolean) -> Unit,
    onSelect: (EditorElement) -> Unit,
    onStartDrag: (EditorElement) -> Unit,
    onGuides: (List<SnapGuideLine>) -> Unit,
    onMove: (EditorElement, CustomControlPos) -> Unit,
) {
    if (profile.showDpad) {
        val lbl = editorElementLabel(EditorElement.DPAD, profile)
        DraggableNode(lbl, currentControls.dpadPos, ctrlRects.dpadCenter, safeL, safeT, safeW, safeH, mirrored, 96, green, gridSnapMode, sibsFor(EditorElement.DPAD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.DPAD, livePressedLabel == lbl, { onSelect(EditorElement.DPAD) }, pressCb(lbl), { onStartDrag(EditorElement.DPAD) }, onGuides) { n -> onMove(EditorElement.DPAD, n) }
    }
    if (profile.showRightStick) {
        val lbl = stringResource(R.string.layout_rstick)
        DraggableNode(lbl, currentControls.rightStickPos, ctrlRects.rightStickCenter, safeL, safeT, safeW, safeH, mirrored, 88, Color(0xFF00E5FF), gridSnapMode, sibsFor(EditorElement.RIGHT_STICK), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.RIGHT_STICK, livePressedLabel == lbl, { onSelect(EditorElement.RIGHT_STICK) }, pressCb(lbl), { onStartDrag(EditorElement.RIGHT_STICK) }, onGuides) { n -> onMove(EditorElement.RIGHT_STICK, n) }
    }
    if (profile.showABButtons) {
        if (profile.separateABButtons) {
            DraggableNode("A", currentControls.btnAPos, ctrlRects.btnACenter, safeL, safeT, safeW, safeH, mirrored, 60, green, gridSnapMode, sibsFor(EditorElement.BTN_A), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_A, livePressedLabel == "A", { onSelect(EditorElement.BTN_A) }, pressCb("A"), { onStartDrag(EditorElement.BTN_A) }, onGuides) { n -> onMove(EditorElement.BTN_A, n) }
            DraggableNode("B", currentControls.btnBPos, ctrlRects.btnBCenter, safeL, safeT, safeW, safeH, mirrored, 60, red, gridSnapMode, sibsFor(EditorElement.BTN_B), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_B, livePressedLabel == "B", { onSelect(EditorElement.BTN_B) }, pressCb("B"), { onStartDrag(EditorElement.BTN_B) }, onGuides) { n -> onMove(EditorElement.BTN_B, n) }
            DraggableNode("X", currentControls.btnXPos, ctrlRects.btnXCenter, safeL, safeT, safeW, safeH, mirrored, 60, Color(0xFF3B82F6), gridSnapMode, sibsFor(EditorElement.BTN_X), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_X, livePressedLabel == "X", { onSelect(EditorElement.BTN_X) }, pressCb("X"), { onStartDrag(EditorElement.BTN_X) }, onGuides) { n -> onMove(EditorElement.BTN_X, n) }
            DraggableNode("Y", currentControls.btnYPos, ctrlRects.btnYCenter, safeL, safeT, safeW, safeH, mirrored, 60, Color(0xFF22C55E), gridSnapMode, sibsFor(EditorElement.BTN_Y), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_Y, livePressedLabel == "Y", { onSelect(EditorElement.BTN_Y) }, pressCb("Y"), { onStartDrag(EditorElement.BTN_Y) }, onGuides) { n -> onMove(EditorElement.BTN_Y, n) }
        } else {
            DraggableNode("Y / X / B / A", currentControls.abPos, abClusterCenter, safeL, safeT, safeW, safeH, mirrored, 102, red, gridSnapMode, sibsFor(EditorElement.AB_CLUSTER), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.AB_CLUSTER, livePressedLabel == "Y / X / B / A", { onSelect(EditorElement.AB_CLUSTER) }, pressCb("Y / X / B / A"), { onStartDrag(EditorElement.AB_CLUSTER) }, onGuides) { n -> onMove(EditorElement.AB_CLUSTER, n) }
        }
    }
    if (profile.showTurboButtons) {
        DraggableNode("TA", currentControls.turboAPos, ctrlRects.turboACenter, safeL, safeT, safeW, safeH, mirrored, 48, Color(0xFFF59E0B), gridSnapMode, sibsFor(EditorElement.TURBO_A), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.TURBO_A, livePressedLabel == "TA", { onSelect(EditorElement.TURBO_A) }, pressCb("TA"), { onStartDrag(EditorElement.TURBO_A) }, onGuides) { n -> onMove(EditorElement.TURBO_A, n) }
        DraggableNode("TB", currentControls.turboBPos, ctrlRects.turboBCenter, safeL, safeT, safeW, safeH, mirrored, 48, Color(0xFFF59E0B), gridSnapMode, sibsFor(EditorElement.TURBO_B), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.TURBO_B, livePressedLabel == "TB", { onSelect(EditorElement.TURBO_B) }, pressCb("TB"), { onStartDrag(EditorElement.TURBO_B) }, onGuides) { n -> onMove(EditorElement.TURBO_B, n) }
    }
    if (meta.showSelectButton) {
        DraggableNode("SELECT", currentControls.selectPos, ctrlRects.selectCenter, safeL, safeT, safeW, safeH, mirrored, 68, green, gridSnapMode, sibsFor(EditorElement.SELECT), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SELECT, livePressedLabel == "SELECT", { onSelect(EditorElement.SELECT) }, pressCb("SELECT"), { onStartDrag(EditorElement.SELECT) }, onGuides) { n -> onMove(EditorElement.SELECT, n) }
    }
    if (meta.showStartButton) {
        DraggableNode("START", currentControls.startPos, ctrlRects.startCenter, safeL, safeT, safeW, safeH, mirrored, 68, green, gridSnapMode, sibsFor(EditorElement.START), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.START, livePressedLabel == "START", { onSelect(EditorElement.START) }, pressCb("START"), { onStartDrag(EditorElement.START) }, onGuides) { n -> onMove(EditorElement.START, n) }
    }
    if (meta.showSpecialPill && profile.showStartSelect) {
        DraggableNode("SPECIAL", currentControls.specialBtnPos, ctrlRects.specialCenter, safeL, safeT, safeW, safeH, mirrored, 68, Color(0xFF38BDF8), gridSnapMode, sibsFor(EditorElement.SPECIAL), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SPECIAL, livePressedLabel == "SPECIAL", { onSelect(EditorElement.SPECIAL) }, pressCb("SPECIAL"), { onStartDrag(EditorElement.SPECIAL) }, onGuides) { n -> onMove(EditorElement.SPECIAL, n) }
    }
    if (meta.showNssPills && profile.showStartSelect) {
        DraggableNode("COIN", currentControls.nssCoinPos, ctrlRects.nssCoinCenter, safeL, safeT, safeW, safeH, mirrored, 64, Color(0xFFFACC15), gridSnapMode, sibsFor(EditorElement.NSS_COIN), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.NSS_COIN, livePressedLabel == "COIN", { onSelect(EditorElement.NSS_COIN) }, pressCb("COIN"), { onStartDrag(EditorElement.NSS_COIN) }, onGuides) { n -> onMove(EditorElement.NSS_COIN, n) }
        DraggableNode("1P", currentControls.nss1pPos, ctrlRects.nss1pCenter, safeL, safeT, safeW, safeH, mirrored, 64, Color(0xFFFACC15), gridSnapMode, sibsFor(EditorElement.NSS_1P), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.NSS_1P, livePressedLabel == "1P", { onSelect(EditorElement.NSS_1P) }, pressCb("1P"), { onStartDrag(EditorElement.NSS_1P) }, onGuides) { n -> onMove(EditorElement.NSS_1P, n) }
    }
    if (profile.showShoulders) {
        DraggableNode("L", currentControls.lPos, ctrlRects.shoulderLCenter, safeL, safeT, safeW, safeH, mirrored, 78, green, gridSnapMode, sibsFor(EditorElement.SHOULDER_L), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SHOULDER_L, livePressedLabel == "L", { onSelect(EditorElement.SHOULDER_L) }, pressCb("L"), { onStartDrag(EditorElement.SHOULDER_L) }, onGuides) { n -> onMove(EditorElement.SHOULDER_L, n) }
        DraggableNode("R", currentControls.rPos, ctrlRects.shoulderRCenter, safeL, safeT, safeW, safeH, mirrored, 78, green, gridSnapMode, sibsFor(EditorElement.SHOULDER_R), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SHOULDER_R, livePressedLabel == "R", { onSelect(EditorElement.SHOULDER_R) }, pressCb("R"), { onStartDrag(EditorElement.SHOULDER_R) }, onGuides) { n -> onMove(EditorElement.SHOULDER_R, n) }
    }
}
