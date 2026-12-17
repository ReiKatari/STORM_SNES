package com.stormsnes.emulator.ui.emulator

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.SnesCoreConfig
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
