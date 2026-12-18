package com.stormsnes.emulator.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

@DrawableRes
fun platformIconRes(system: ConsoleSystem?): Int = when (system) {
    null -> R.drawable.ic_plat_all
    ConsoleSystem.SNES -> R.drawable.ic_plat_snes
    ConsoleSystem.SFC -> R.drawable.ic_plat_sfc
    ConsoleSystem.SATELLAVIEW -> R.drawable.ic_plat_satellaview
    ConsoleSystem.SUFAMI_TURBO -> R.drawable.ic_plat_sufami_turbo
    ConsoleSystem.NSS -> R.drawable.ic_plat_nss
    ConsoleSystem.MSU1 -> R.drawable.ic_plat_msu1
}

@Composable
fun platformLocalizedLabel(system: ConsoleSystem?): String = when (system) {
    null -> stringResource(R.string.platform_all)
    ConsoleSystem.SNES -> stringResource(R.string.sgw_tab_snes)
    ConsoleSystem.SFC -> stringResource(R.string.sgw_tab_sfc)
    ConsoleSystem.SATELLAVIEW -> stringResource(R.string.sgw_tab_bsx)
    ConsoleSystem.SUFAMI_TURBO -> stringResource(R.string.sgw_tab_sufami)
    ConsoleSystem.NSS -> stringResource(R.string.sgw_tab_nss)
    ConsoleSystem.MSU1 -> stringResource(R.string.sgw_tab_msu1)
}

data class StormDropdownOption<T>(
    val key: T,
    val label: String,
    @DrawableRes val iconRes: Int? = null,
    val badgeCount: Int? = null,
    val vectorIcon: ImageVector? = null,
)

@Composable
fun <T> StormIconDropdown(
    selected: T,
    options: List<StormDropdownOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentColor: Color = watermelon.green,
    compact: Boolean = false,
) {
    val active = options.firstOrNull { it.key == selected } ?: options.firstOrNull()
    StormIconFilterDropdown(
        selectedKey = selected,
        selectedLabel = active?.label.orEmpty(),
        selectedIconRes = active?.iconRes,
        selectedVectorIcon = active?.vectorIcon,
        selectedBadgeCount = active?.badgeCount,
        highlighted = highlighted,
        options = options,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
fun StormPlatformDropdown(
    selected: ConsoleSystem,
    onSelect: (ConsoleSystem) -> Unit,
    modifier: Modifier = Modifier,
    counts: Map<ConsoleSystem, Int>? = null,
    highlighted: Boolean = false,
) {
    val options = ConsoleSystem.entries.map { sys ->
        StormDropdownOption(
            key = sys,
            label = platformLocalizedLabel(sys),
            iconRes = platformIconRes(sys),
            badgeCount = counts?.get(sys),
        )
    }
    StormIconFilterDropdown(
        selectedKey = selected,
        selectedLabel = platformLocalizedLabel(selected),
        selectedIconRes = platformIconRes(selected),
        selectedBadgeCount = counts?.get(selected),
        highlighted = highlighted,
        options = options,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
fun <T> StormIconFilterDropdown(
    selectedKey: T,
    selectedLabel: String,
    @DrawableRes selectedIconRes: Int? = null,
    selectedBadgeCount: Int? = null,
    highlighted: Boolean = false,
    options: List<StormDropdownOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    selectedVectorIcon: ImageVector? = null,
) {
    val colors = watermelon
    val accentColor = Color(AppThemeManager.getAccentColor())
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    val bgColor = when {
        highlighted -> accentColor.copy(alpha = if (colors.isDark) 0.16f else 0.14f)
        colors.isDark -> colors.surface2
        else -> colors.surface3
    }
    val borderColor = when {
        isFocused -> Color(0xFF00E5FF)
        highlighted -> accentColor
        else -> colors.line
    }
    val borderWidth = if (isFocused) 2.dp else if (highlighted) 1.25.dp else 0.85.dp

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(shape)
                .background(bgColor)
                .border(borderWidth, borderColor, shape)
                .stormTvFocusRing(interactionSource, shape = shape)
                .clickable(interactionSource = interactionSource, indication = null) { expanded = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (selectedIconRes != null) {
                Image(
                    painter = painterResource(selectedIconRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.width(8.dp))
            } else if (selectedVectorIcon != null) {
                Icon(
                    imageVector = selectedVectorIcon,
                    contentDescription = null,
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = selectedLabel,
                color = if (highlighted) accentColor else colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
            )
            if (selectedBadgeCount != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surface3)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = selectedBadgeCount.toString(),
                        color = if (highlighted) accentColor else colors.text2,
                        fontFamily = WatermelonMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = if (highlighted) accentColor else colors.text2,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(colors.surface)
                .heightIn(max = 380.dp),
        ) {
            StormPopupImmersiveEffect()
            options.forEach { opt ->
                val isSelected = opt.key == selectedKey
                DropdownMenuItem(
                    onClick = {
                        expanded = false
                        onSelect(opt.key)
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (opt.iconRes != null) {
                            Image(
                                painter = painterResource(opt.iconRes),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)),
                            )
                        } else if (opt.vectorIcon != null) {
                            Icon(
                                imageVector = opt.vectorIcon,
                                contentDescription = null,
                                tint = if (isSelected) accentColor else colors.text2,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = opt.label,
                            color = if (isSelected) accentColor else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (opt.badgeCount != null) {
                            Text(
                                text = opt.badgeCount.toString(),
                                color = if (isSelected) accentColor else colors.text3,
                                fontFamily = WatermelonMono,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
