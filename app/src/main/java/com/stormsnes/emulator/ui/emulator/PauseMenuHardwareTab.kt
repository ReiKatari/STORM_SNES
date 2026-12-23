package com.stormsnes.emulator.ui.emulator

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.StormDsSwitch
import com.stormsnes.emulator.ui.common.WatermelonSwitch
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.snesUiStr
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.roundToInt

@Composable
internal fun SensorsDialog(
    system: ConsoleSystem,
    @Suppress("UNUSED_PARAMETER") nativeHandle: Long = 0L,
    isMsu1Active: Boolean = false,
    onPickSufamiSlotB: () -> Unit = {},
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = watermelon
    val cfg = SnesPrefs.coreConfigState.value
    LaunchedEffect(Unit) { SnesOverlayExtras.ensureInit(context) }

    val peripheralMode = SnesOverlayExtras.peripheralModeState.intValue
    val nssDipMask = SnesOverlayExtras.nssDipMaskState.intValue
    val motionTiltEnabled = SnesOverlayExtras.motionTiltEnabledState.value

    val peripherals = remember {
        listOf(
            SnesOverlayExtras.PERIPH_STANDARD_1P to "Standard 1P",
            SnesOverlayExtras.PERIPH_COOP_2P to "2P Co-Op",
            SnesOverlayExtras.PERIPH_MULTITAP_5P to "Multitap (5P)",
            SnesOverlayExtras.PERIPH_SUPER_SCOPE to "Super Scope",
            SnesOverlayExtras.PERIPH_SNES_MOUSE to "SNES Mouse",
            SnesOverlayExtras.PERIPH_JUSTIFIER to "Justifier",
        )
    }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.pause_sensors),
        subtitle = system.label,
        icon = Icons.Filled.Sensors,
        maxWidth = 540.dp,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. SNES Peripheral Device selector (SNES-064 / SNES-072)
            Text(
                text = snesUiStr("pause_hw_peripheral", "PERIPHERAL DEVICE"),
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            peripherals.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (mode, label) ->
                        val selected = peripheralMode == mode
                        val modeSrc = remember(mode) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.greenDim else colors.surface2)
                                .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(10.dp))
                                .stormTvFocusRing(modeSrc, shape = RoundedCornerShape(10.dp))
                                .clickable(interactionSource = modeSrc, indication = LocalIndication.current) {
                                    SnesOverlayExtras.setPeripheralMode(context, mode)
                                    onConfigApplied()
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) colors.green else colors.text,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // 2. Sufami Turbo Slot B Picker (SNES-063)
            Text(
                text = snesUiStr("pause_sufami_slot_b", "SUFAMI TURBO SLOT B"),
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            val slotBName = remember(cfg.sufamiSlotBPath) {
                cfg.sufamiSlotBPath.substringAfterLast('/').substringAfterLast('\\').ifBlank { "---" }
            }
            val slotBSrc = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.surface2)
                    .border(1.dp, if (cfg.sufamiSlotBPath.isNotBlank()) colors.green else colors.line, RoundedCornerShape(11.dp))
                    .stormTvFocusRing(slotBSrc, shape = RoundedCornerShape(11.dp))
                    .clickable(interactionSource = slotBSrc, indication = LocalIndication.current, onClick = onPickSufamiSlotB)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = colors.green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(slotBName, color = colors.text, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Slot B (.st)", color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.sp)
                }
                if (cfg.sufamiSlotBPath.isNotBlank()) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = null,
                        tint = colors.red,
                        modifier = Modifier.size(20.dp).clickable {
                            SnesPrefs.updateCoreConfig { it.copy(sufamiSlotBPath = "") }
                            onConfigApplied()
                        },
                    )
                }
            }

            // 3. NSS DIP Switches (SNES-061 / SNES-072)
            if (system == ConsoleSystem.NSS) {
                Text(
                    text = snesUiStr("pause_nss_dip", "NSS DIP SWITCHES"),
                    color = colors.text2,
                    fontFamily = WatermelonMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (0..3).chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { bit ->
                                val on = (nssDipMask and (1 shl bit)) != 0
                                val dipSrc = remember(bit) { MutableInteractionSource() }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (on) colors.greenDim else colors.surface)
                                        .border(1.dp, if (on) colors.green else colors.line, RoundedCornerShape(8.dp))
                                        .stormTvFocusRing(dipSrc, shape = RoundedCornerShape(8.dp))
                                        .clickable(interactionSource = dipSrc, indication = LocalIndication.current) { SnesOverlayExtras.toggleNssDip(context, bit); onConfigApplied() }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("DIP ${bit + 1}", color = if (on) colors.green else colors.text, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(if (on) "ON" else "OFF", color = if (on) colors.green else colors.text3, fontFamily = WatermelonMono, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 4. MSU-1 Volume Control
            var msu1Slider by remember(cfg.msu1Volume) { mutableFloatStateOf(cfg.msu1Volume.coerceIn(0f, 2.0f)) }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface2).border(1.dp, if (isMsu1Active) colors.green.copy(alpha = 0.55f) else colors.line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (isMsu1Active) colors.green else colors.text3))
                        Text(snesUiStr("aud_msu1", "MSU-1 Audio"), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("${(msu1Slider * 100).roundToInt()}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = msu1Slider,
                    onValueChange = { msu1Slider = it },
                    onValueChangeFinished = {
                        SnesPrefs.updateCoreConfig { it.copy(msu1Volume = msu1Slider.coerceIn(0f, 2.0f)) }
                        onConfigApplied()
                    },
                    valueRange = 0f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                )
            }

            // 5. Sensors (SNES-072: sensor_tilt NEVER toggles hiresBlend!)
            HardwareToggleRow(
                title = stringResource(R.string.hw_rumble),
                checked = cfg.rumbleEnabled,
            ) { c ->
                SnesPrefs.updateCoreConfig { it.copy(rumbleEnabled = c) }
                onConfigApplied()
            }
            HardwareToggleRow(
                title = stringResource(R.string.hw_tilt),
                checked = motionTiltEnabled,
            ) { c ->
                SnesOverlayExtras.setMotionTiltEnabled(context, c)
                onConfigApplied()
            }
            HardwareToggleRow(
                title = stringResource(R.string.sys_superfx_overclock),
                checked = cfg.superfxOverclockPct > 100,
                subtitle = "${cfg.superfxOverclockPct}%",
            ) { c ->
                SnesPrefs.updateCoreConfig { it.copy(superfxOverclockPct = if (c) 200 else 100) }
                onConfigApplied()
            }
        }
    }
}

@Composable
private fun HardwareToggleRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = watermelon
    val hwSrc = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.surface2)
            .stormTvFocusRing(hwSrc, shape = RoundedCornerShape(10.dp))
            .clickable(interactionSource = hwSrc, indication = LocalIndication.current) { onCheckedChange(!checked) }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = colors.green, fontFamily = WatermelonMono, fontSize = 10.sp)
        }
        WatermelonSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
