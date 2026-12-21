@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.stormsnes.emulator.ui.common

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroArchShaderPreset
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import ru.stormgames.snes.NativeCore
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

@Composable
internal fun ShaderSearchAndImportRow(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = colors.text3, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.shader_search_hint),
                        color = colors.text3,
                        fontFamily = SpaceGrotesk,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontFamily = SpaceGrotesk, fontSize = 12.sp),
                    cursorBrush = SolidColor(colors.green),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.clear),
                    tint = colors.text3,
                    modifier = Modifier.size(16.dp).clickable { onSearchQueryChange("") },
                )
            }
        }

        Box(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                .clickable(onClick = onImportFile)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = colors.green, modifier = Modifier.size(14.dp))
                Text(".slangp", color = colors.text, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Box(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                .clickable(onClick = onImportFolder)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = colors.green, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.shader_import_folder), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ShaderCategoryChipStrip(
    activeCategory: ShaderGalleryCategory,
    onSelectCategory: (ShaderGalleryCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    FlowRow(
        modifier = modifier
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShaderGalleryCategory.entries.forEach { cat ->
            val selected = activeCategory == cat
            Box(
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) colors.greenDim else colors.surface2)
                    .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(8.dp))
                    .clickable { onSelectCategory(cat) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(cat.labelRes),
                    color = if (selected) colors.green else colors.text2,
                    fontFamily = SpaceGrotesk,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun ShaderGalleryEntriesList(
    entries: List<GalleryEntry>,
    stagedFilter: Int,
    stagedSlangpPath: String,
    isMaxPerformance: Boolean,
    compactCards: Boolean,
    onSelectBuiltinFilter: (Int) -> Unit,
    onSelectSlangpPreset: (RetroArchShaderPreset) -> Unit,
    modifier: Modifier = Modifier,
    selectedEntryId: String? = null,
) {
    val colors = watermelon
    val resolvedSelectedId = resolveSelectedGalleryEntryId(
        entries = entries,
        stagedFilter = stagedFilter,
        stagedSlangpPath = stagedSlangpPath,
        selectedEntryId = selectedEntryId,
    )
    if (entries.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .border(1.dp, colors.line, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.shader_gallery_empty), color = colors.text3, fontFamily = SpaceGrotesk, fontSize = 12.sp)
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (compactCards) 5.dp else 6.dp),
        ) {
            items(entries, key = { it.stableKey }) { entry ->
                when (entry) {
                    is GalleryEntry.BuiltinFilter -> {
                        val def = entry.def
                        val locked = def.mode == NativeCore.FILTER_FSR3 && isMaxPerformance
                        val selected = entry.entryId == resolvedSelectedId
                        ShaderGalleryItemRow(
                            title = stringResource(def.titleRes),
                            subtitle = stringResource(def.descRes),
                            badge = stringResource(R.string.shader_cat_builtin),
                            selected = selected,
                            locked = locked,
                            compact = compactCards,
                            onClick = { if (!locked) onSelectBuiltinFilter(def.mode) },
                        )
                    }
                    is GalleryEntry.SlangpPreset -> {
                        val p = entry.preset
                        val selected = entry.entryId == resolvedSelectedId
                        val badgeText = if (p.isBuiltIn) ".slangp" else stringResource(R.string.shader_cat_custom_short)
                        ShaderGalleryItemRow(
                            title = p.localizedName(),
                            subtitle = p.localizedDescription(),
                            badge = badgeText,
                            selected = selected,
                            locked = false,
                            compact = compactCards,
                            onClick = { onSelectSlangpPreset(p) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShaderGalleryItemRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    locked: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val colors = watermelon
    val rowSrc = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.greenDim else colors.surface2)
            .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(10.dp))
            .stormTvFocusRing(rowSrc, shape = RoundedCornerShape(10.dp))
            .clickable(interactionSource = rowSrc, indication = LocalIndication.current, enabled = !locked, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 9.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    color = when {
                        locked -> colors.text3
                        selected -> colors.green
                        else -> colors.text
                    },
                    fontFamily = SpaceGrotesk,
                    fontSize = if (compact) 12.5.sp else 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.bg)
                        .border(1.dp, colors.line, RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(badge, color = colors.text3, fontFamily = WatermelonMono, fontSize = 9.sp)
                }
            }
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
                Text(
                    text = subtitle,
                    color = colors.text2,
                    fontFamily = SpaceGrotesk,
                    fontSize = if (compact) 10.5.sp else 11.sp,
                    lineHeight = if (compact) 13.sp else 14.sp,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            locked -> Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.text3, modifier = Modifier.size(16.dp))
            selected -> Box(
                modifier = Modifier.size(20.dp).clip(CircleShape).background(colors.green),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
internal fun ShaderGalleryApplyButton(
    onApply: () -> Unit,
    buttonHeight: Int = 40,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.green)
            .clickable(onClick = onApply),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.apply),
            color = Color.Black,
            fontFamily = SpaceGrotesk,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun ShaderGalleryTopBar(
    subtitle: String,
    heightDp: Int = 46,
) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(colors.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.greenDim)
                .border(1.dp, colors.green.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.shader_gallery_title),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
