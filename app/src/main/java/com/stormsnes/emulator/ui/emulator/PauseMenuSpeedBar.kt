package com.stormsnes.emulator.ui.emulator

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormHintTrigger
import com.stormsnes.emulator.ui.common.bouncingClickable
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.STORM_FF_SPEED_PRESETS
import com.stormsnes.emulator.ui.emulator.overlay.STORM_RW_SPEED_PRESETS
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import com.stormsnes.emulator.ui.emulator.overlay.formatRewindSpeedBadge
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

@Composable
internal fun PauseSpeedSelectorBar(
    cfg: SnesCoreConfig,
    horizontalEdge: Dp,
    onConfigApplied: () -> Unit,
) {
    val colors = watermelon
    val ffSrc = remember { MutableInteractionSource() }
    val rwSrc = remember { MutableInteractionSource() }
    val ffLabel = formatFastForwardSpeedBadge(cfg.fastForwardMultiplier, stringResource(R.string.ff_speed_unlimited))
    val rwLabel = formatRewindSpeedBadge(cfg.rewindSpeedMultiplier)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalEdge, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                .stormTvFocusRing(ffSrc, shape = RoundedCornerShape(10.dp))
                .clickable(interactionSource = ffSrc, indication = LocalIndication.current) {
                    val idx = STORM_FF_SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - cfg.fastForwardMultiplier) < 0.08f }
                    val next = STORM_FF_SPEED_PRESETS[(idx + 1) % STORM_FF_SPEED_PRESETS.size]
                    SnesPrefs.updateCoreConfig { it.copy(fastForwardMultiplier = next) }
                    onConfigApplied()
                }.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.ff_speed_menu_title), color = colors.text2, fontFamily = SpaceGrotesk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(ffLabel, color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                .stormTvFocusRing(rwSrc, shape = RoundedCornerShape(10.dp))
                .clickable(interactionSource = rwSrc, indication = LocalIndication.current) {
                    val idx = STORM_RW_SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - cfg.rewindSpeedMultiplier) < 0.08f }
                    val next = STORM_RW_SPEED_PRESETS[(idx + 1) % STORM_RW_SPEED_PRESETS.size]
                    SnesPrefs.updateCoreConfig { it.copy(rewindSpeedMultiplier = next) }
                    onConfigApplied()
                }.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.rewind_speed_menu_title), color = colors.text2, fontFamily = SpaceGrotesk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(rwLabel, color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun PauseMenuFooterControlsRow(
    isLandscape: Boolean,
    horizontalEdge: Dp,
    activeQuickSlot: Int,
    isExtended: Boolean,
    onOpenSlots: () -> Unit,
    onOpenCustomizer: () -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalEdge, vertical = if (isLandscape) 2.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLandscape) {
            val landSlotSrc = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.height(36.dp).clip(RoundedCornerShape(11.dp)).background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                    .stormTvFocusRing(landSlotSrc, shape = RoundedCornerShape(11.dp))
                    .clickable(interactionSource = landSlotSrc, indication = LocalIndication.current) { onOpenSlots() }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        val extSrc = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.weight(1f).height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                .stormTvFocusRing(extSrc, shape = RoundedCornerShape(11.dp))
                .clickable(interactionSource = extSrc, indication = LocalIndication.current) { SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = !isExtended) } }.padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = if (isExtended) colors.green else colors.text2, modifier = Modifier.size(15.dp))
                Text(stringResource(R.string.pause_extended_menu), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(
                checked = isExtended,
                onCheckedChange = { v -> SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = v) } },
                colors = SwitchDefaults.colors(checkedThumbColor = colors.green, checkedTrackColor = colors.greenDim, uncheckedThumbColor = colors.text, uncheckedTrackColor = colors.line),
            )
        }
        val custSrc = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier.height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                .stormTvFocusRing(custSrc, shape = RoundedCornerShape(11.dp))
                .bouncingClickable(interactionSource = custSrc) { onOpenCustomizer() }.padding(horizontal = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                Text(stringResource(R.string.pause_customize), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        StormHintTrigger(
            title = stringResource(R.string.pause_paused_label),
            message = stringResource(R.string.pause_confirm_exit),
        )
    }
}
