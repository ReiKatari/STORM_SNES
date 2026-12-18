package com.stormsnes.emulator.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.FastForwardMode
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsPreferenceCategory
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.common.StormPlatformDropdown
import com.stormsnes.emulator.ui.common.WatermelonSwitch
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.ButtonThemeManager
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.overlay.snesUiStr
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

@Composable
internal fun SettingsOverlaySection(
    cfg: SnesCoreConfig,
    controlsTabSystem: ConsoleSystem,
    onSelectControlsSystem: (ConsoleSystem) -> Unit,
    onUpdateConfig: ((SnesCoreConfig) -> SnesCoreConfig) -> Unit,
    onOpenChoice: (SettingsChoiceKind) -> Unit,
    onOpenLayoutEditor: (ConsoleSystem) -> Unit,
    onOpenSkinDialog: (ConsoleSystem) -> Unit,
    onOpenBezelDialog: (ConsoleSystem) -> Unit,
    onOpenOverlayDialog: (ConsoleSystem) -> Unit,
    onOpenGamepadPage: (Int) -> Unit,
) {
    val context = LocalContext.current
    SnesOverlayExtras.ensureInit(context)
    val ov = SnesPrefs.overlayStateFor(controlsTabSystem).value
    val sectionTitleRes = when (controlsTabSystem) {
        ConsoleSystem.SNES -> R.string.ctrl_section_snes
        ConsoleSystem.SFC -> R.string.ctrl_section_sfc
        ConsoleSystem.SATELLAVIEW -> R.string.ctrl_section_bsx
        ConsoleSystem.SUFAMI_TURBO -> R.string.ctrl_section_sufami
        ConsoleSystem.NSS -> R.string.ctrl_section_nss
        ConsoleSystem.MSU1 -> R.string.ctrl_section_msu1
    }

    StormDsPreferenceCategory(stringResource(R.string.ctrl_select_console))
    StormPlatformDropdown(
        selected = controlsTabSystem,
        onSelect = onSelectControlsSystem,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )

    ControlsStudioQuickCard(
        system = controlsTabSystem,
        profile = ov,
        onOpenLayoutEditor = { onOpenLayoutEditor(controlsTabSystem) },
        onOpenOverlayDialog = { onOpenOverlayDialog(controlsTabSystem) },
    )

    StormDsPreferenceCategory(stringResource(sectionTitleRes))
    val bezelIsActive = !ov.bezelStyle.equals("none", ignoreCase = true)
    val skinLocked = (!cfg.autoSkinBezelOrientation && bezelIsActive) || cfg.aspectMode == 2 || cfg.depth3dMode != 0
    val bezelLocked = (!cfg.autoSkinBezelOrientation && cfg.consoleSkinEnabled) || cfg.aspectMode == 2
    if (!cfg.autoSkinBezelOrientation && bezelIsActive) {
        InterlockInlineHint(
            message = stringResource(R.string.video_interlock_locked_by_bezel),
            actionLabel = stringResource(R.string.video_interlock_disable_bezel),
            isWarning = true,
            onAction = { SnesPrefs.updateOverlayProfile(controlsTabSystem) { it.copy(bezelStyle = "none") } },
        )
    } else if (!cfg.autoSkinBezelOrientation && cfg.consoleSkinEnabled) {
        InterlockInlineHint(
            message = stringResource(R.string.video_interlock_locked_by_skin),
            actionLabel = stringResource(R.string.video_interlock_disable_skin),
            isWarning = false,
            onAction = { SnesPrefs.setConsoleSkinEnabled(false) },
        )
    }
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.auto_skin_bezel_title),
        summary = stringResource(R.string.auto_skin_bezel_sub),
        checked = cfg.autoSkinBezelOrientation,
        onCheckedChange = { c -> SnesPrefs.setAutoSkinBezelOrientation(c, controlsTabSystem) },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.ctrl_skin_enabled),
        summary = if (skinLocked) stringResource(R.string.video_interlock_locked_by_bezel) else stringResource(R.string.ctrl_skin_enabled_sub),
        checked = cfg.consoleSkinEnabled && (cfg.autoSkinBezelOrientation || !bezelIsActive),
        enabled = !skinLocked,
        onCheckedChange = { c ->
            SnesPrefs.setConsoleSkinEnabled(c)
            if (c) {
                if (!cfg.autoSkinBezelOrientation) {
                    SnesPrefs.updateOverlayProfile(controlsTabSystem) { it.copy(bezelStyle = "none") }
                }
                if (cfg.aspectMode == 2 || cfg.depth3dMode != 0) {
                    onUpdateConfig {
                        it.copy(
                            aspectMode = if (it.aspectMode == 2) 0 else it.aspectMode,
                            depth3dMode = 0,
                        )
                    }
                }
            }
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.ctrl_skin_fmt, controlsTabSystem.label),
        summary = if (skinLocked) {
            stringResource(R.string.video_interlock_locked_by_bezel)
        } else if (!cfg.consoleSkinEnabled) {
            stringResource(R.string.disabled)
        } else {
            "${SnesSkinId.fromKey(SnesPrefs.getSkinKey(controlsTabSystem), controlsTabSystem).localizedLabel()} (${SnesPrefs.getSkinDimming(controlsTabSystem)}%)"
        },
        enabled = !skinLocked,
        onClick = { onOpenSkinDialog(controlsTabSystem) },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.ctrl_bezel_fmt, controlsTabSystem.label),
        summary = if (bezelLocked) {
            stringResource(R.string.video_interlock_locked_by_skin)
        } else {
            stringResource(SystemBezelStyle.fromKey(ov.bezelStyle).labelRes)
        },
        enabled = !bezelLocked,
        onClick = { onOpenBezelDialog(controlsTabSystem) },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.overlay_show_right_stick),
        summary = stringResource(R.string.overlay_show_right_stick_sub),
        checked = ov.showRightStick,
        onCheckedChange = { c -> SnesPrefs.updateOverlayProfile(controlsTabSystem) { it.copy(showRightStick = c) } },
    )
    if (ov.showRightStick) {
        val rMapLabel = when (RightStickMapping.fromKey(ov.rightStickMapping)) {
            RightStickMapping.DPAD -> R.string.rstick_map_dpad
            RightStickMapping.AB_LR -> R.string.rstick_map_ab_lr
            RightStickMapping.TURBO_AB -> R.string.rstick_map_turbo
            RightStickMapping.HOTKEYS -> R.string.rstick_map_hotkeys
        }
        StormDsPreferenceCard(
            title = stringResource(R.string.overlay_right_stick_mapping),
            summary = stringResource(rMapLabel),
            onClick = { onOpenChoice(SettingsChoiceKind.RIGHT_STICK_MAPPING) },
        )
    }
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.ctrl_show_touch_title),
        summary = stringResource(R.string.ctrl_show_touch_sub),
        checked = cfg.showTouchControls,
        onCheckedChange = { c -> onUpdateConfig { it.copy(showTouchControls = c) } },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.ctrl_hide_touch_gamepad_title),
        summary = stringResource(R.string.ctrl_hide_touch_gamepad_sub),
        checked = cfg.hideTouchOnGamepad,
        onCheckedChange = { c -> onUpdateConfig { it.copy(hideTouchOnGamepad = c) } },
    )
    if (cfg.hideTouchOnGamepad) {
        StormDsSwitchPreferenceCard(
            title = stringResource(R.string.keep_hotkeys_on_gamepad_title),
            summary = stringResource(R.string.keep_hotkeys_on_gamepad_sub),
            checked = cfg.keepHotkeysOnGamepad,
            onCheckedChange = { c -> onUpdateConfig { it.copy(keepHotkeysOnGamepad = c) } },
        )
    }
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.screen_view_lock_title),
        summary = stringResource(R.string.screen_view_lock_summary),
        checked = cfg.screenViewLocked,
        onCheckedChange = { c -> onUpdateConfig { it.copy(screenViewLocked = c) } },
    )
    StormDsSwitchPreferenceCard(
        title = stringResource(R.string.ff_mode_hold_title),
        summary = stringResource(R.string.ff_mode_hold_sub),
        checked = cfg.fastForwardMode == FastForwardMode.HOLD.prefValue,
        onCheckedChange = { hold ->
            onUpdateConfig {
                it.copy(fastForwardMode = if (hold) FastForwardMode.HOLD.prefValue else FastForwardMode.TOGGLE.prefValue)
            }
        },
    )
    StormDsPreferenceCard(
        title = stringResource(R.string.ff_speed_menu_title),
        summary = formatFastForwardSpeedBadge(cfg.fastForwardMultiplier, stringResource(R.string.ff_speed_unlimited)),
        onClick = { onOpenChoice(SettingsChoiceKind.FF_SPEED) },
    )

    StormDsPreferenceCategory(stringResource(R.string.ctrl_gamepad))
    StormDsPreferenceCard(
        title = "${stringResource(R.string.ctrl_gamepad)} - ${stringResource(R.string.player_1)}",
        summary = stringResource(R.string.ctrl_gamepad_sub),
        onClick = { onOpenGamepadPage(0) },
    )
    StormDsPreferenceCard(
        title = "${stringResource(R.string.ctrl_gamepad)} - ${stringResource(R.string.player_2)}",
        summary = stringResource(R.string.ctrl_gamepad_sub),
        onClick = { onOpenGamepadPage(1) },
    )
}

@Composable
private fun ControlsStudioQuickCard(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    onOpenLayoutEditor: () -> Unit,
    onOpenOverlayDialog: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val activeStyle = ButtonThemeManager.resolve(profile.buttonStyle)
    val dpadStyle = SnesOverlayExtras.dpadStyleState(system).value
    val isArcade = system == ConsoleSystem.NSS
    val leftMode = profile.effectiveLeftControlMode(system)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, activeStyle.glow.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(activeStyle.glow.copy(alpha = 0.16f))
                    .border(1.dp, activeStyle.glow.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Gamepad, contentDescription = null, tint = activeStyle.glow, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(snesUiStr("ctrl_studio_title", "Controls Studio"), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("${system.label} \u00B7 ${activeStyle.localizedLabel()}", color = colors.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ButtonThemeManager.STYLES.forEach { st ->
                val selected = profile.buttonStyle.equals(st.key, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(st.btnATop, st.btnBTop)))
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else st.glow.copy(alpha = 0.6f), CircleShape)
                        .clickable { SnesPrefs.updateOverlayProfile(system) { it.copy(buttonStyle = st.key) } },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(snesUiStr("overlay_left_control_mode", "LEFT CONTROL MODE"), color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            val modes = if (isArcade) {
                listOf(
                    Triple(1, "overlay_left_mode_arcade_lever", "8-Way Arcade Lever"),
                    Triple(2, "overlay_left_mode_arcade_floating", "Floating Arcade Stick"),
                )
            } else {
                listOf(
                    Triple(0, "overlay_left_mode_dpad", "D-Pad"),
                    Triple(1, "overlay_left_mode_stick", "Stick"),
                    Triple(2, "overlay_left_mode_floating", "Floating"),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                modes.forEach { (idx, resName, fallback) ->
                    val sel = leftMode == idx
                    val modeSrc = remember(idx) { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) colors.green else colors.surface2)
                            .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(10.dp))
                            .stormTvFocusRing(modeSrc, shape = RoundedCornerShape(10.dp))
                            .clickable(interactionSource = modeSrc, indication = LocalIndication.current) {
                                SnesPrefs.updateOverlayProfile(system) {
                                    it.copy(leftControlMode = idx, useAnalogStick = idx != 0)
                                }
                            }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = snesUiStr(resName, fallback),
                            color = if (sel) Color(0xFF05060A) else colors.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                        )
                    }
                }
            }
        }

        if (!isArcade) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(snesUiStr("dpad_style_title", "D-PAD DESIGN"), color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                val dpadChoices = listOf(
                    Triple("sculpted", "dpad_style_sculpted", "3D Sculpted"),
                    Triple("classic", "dpad_style_classic", "Classic Cross"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                    dpadChoices.forEach { (key, resName, fallback) ->
                        val sel = dpadStyle == key
                        val dpadSrc = remember(key) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) colors.greenDim else colors.surface2)
                                .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(10.dp))
                                .stormTvFocusRing(dpadSrc, shape = RoundedCornerShape(10.dp))
                                .clickable(interactionSource = dpadSrc, indication = LocalIndication.current) { SnesOverlayExtras.setDpadStyle(context, system, key) }
                                .padding(vertical = 7.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = snesUiStr(resName, fallback),
                                color = if (sel) colors.green else colors.text,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                softWrap = true,
                            )
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.overlay_left_handed_mode), color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            WatermelonSwitch(
                checked = profile.swapDpadAndStick,
                onCheckedChange = { c -> SnesPrefs.updateOverlayProfile(system) { it.copy(swapDpadAndStick = c) } },
            )
        }

        val editorBtnSrc = remember { MutableInteractionSource() }
        val styleBtnSrc = remember { MutableInteractionSource() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.green)
                    .stormTvFocusRing(editorBtnSrc, shape = RoundedCornerShape(12.dp))
                    .clickable(interactionSource = editorBtnSrc, indication = LocalIndication.current, onClick = onOpenLayoutEditor)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.OpenWith, contentDescription = null, tint = Color(0xFF05060A), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = snesUiStr("ctrl_open_layout_editor_studio", "Layout Editor (Grid)"),
                    color = Color(0xFF05060A),
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.green.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .stormTvFocusRing(styleBtnSrc, shape = RoundedCornerShape(12.dp))
                    .clickable(interactionSource = styleBtnSrc, indication = LocalIndication.current, onClick = onOpenOverlayDialog)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.Palette, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = snesUiStr("ctrl_open_style_hotkeys_studio", "Buttons & Hotkeys"),
                    color = colors.green,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true,
                )
            }
        }
    }
}
