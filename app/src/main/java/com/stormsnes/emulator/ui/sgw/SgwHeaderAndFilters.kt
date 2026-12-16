package com.stormsnes.emulator.ui.sgw

import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.sgw.SgwCatalogSnapshot
import com.stormsnes.emulator.sgw.SgwDownloadProgress
import com.stormsnes.emulator.sgw.SgwEntryStatus
import com.stormsnes.emulator.sgw.SgwGameEntry
import com.stormsnes.emulator.sgw.SgwUpdateCandidate
import com.stormsnes.emulator.ui.common.StormBottomBackBar
import com.stormsnes.emulator.ui.common.StormDropdownOption
import com.stormsnes.emulator.ui.common.StormIconFilterDropdown
import com.stormsnes.emulator.ui.common.StormPillPalette
import com.stormsnes.emulator.ui.common.WatermelonRowSeparator
import com.stormsnes.emulator.ui.common.bouncingClickable
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.theme.Manrope
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

internal enum class SgwStatusFilter(val labelRes: Int?) {
    ALL(R.string.sgw_filter_all),
    STORM_TEAM(null),
    TRANSLATIONS(R.string.sgw_filter_translations),
    INSTALLED(R.string.sgw_filter_installed),
    OTHER_TEAM(null),
}

internal enum class SgwRegionFilter(val code: String?) {
    ALL(null),
    US("US"),
    EU("EU"),
    JP("JP"),
    WW("WW"),
    BRA("BR"),
    KOR("KR"),
}

internal enum class SgwSortMode(val labelRes: Int) {
    NAME_ASC(R.string.sgw_sort_name_asc),
    NAME_DESC(R.string.sgw_sort_name_desc),
    UPDATES_FIRST(R.string.sgw_sort_updates_first),
    INSTALLED_FIRST(R.string.sgw_sort_installed_first),
    TRANSLATIONS_FIRST(R.string.sgw_sort_translations_first),
    SIZE_DESC(R.string.sgw_sort_size_desc),
    SIZE_ASC(R.string.sgw_sort_size_asc),
}

internal data class SgwDisplayItem(
    val key: String,
    val entry: SgwGameEntry,
    val installStatus: SgwEntryStatus,
    val updateCandidate: SgwUpdateCandidate?,
)


@DrawableRes
internal fun sgwStoreTabIconRes(tab: SgwStoreTab): Int? = when (tab) {
    SgwStoreTab.ALL -> R.drawable.ic_plat_all
    SgwStoreTab.SNES -> R.drawable.ic_plat_snes
    SgwStoreTab.SFC -> R.drawable.ic_plat_sfc
    SgwStoreTab.SATELLAVIEW -> R.drawable.ic_plat_satellaview
    SgwStoreTab.SUFAMI_TURBO -> R.drawable.ic_plat_sufami_turbo
    SgwStoreTab.NSS -> R.drawable.ic_plat_nss
    SgwStoreTab.MSU1 -> R.drawable.ic_plat_msu1
    SgwStoreTab.TRANSLATIONS -> R.drawable.ic_cat_translations
    SgwStoreTab.UPDATES -> null
}

@Composable
internal fun SgwFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    @DrawableRes iconRes: Int? = null,
) {
    val colors = watermelon
    val chipSrc = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.greenDim else colors.surface)
            .border(
                1.dp,
                if (selected) colors.green else colors.line,
                RoundedCornerShape(16.dp),
            )
            .stormTvFocusRing(chipSrc, shape = RoundedCornerShape(16.dp))
            .clickable(interactionSource = chipSrc, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)),
                )
            }
            Text(
                text = label,
                color = if (selected) colors.green else colors.text2,
                fontFamily = Manrope,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
        }
    }
}


@Composable
internal fun SgwTopHeaderBar(
    snapshot: SgwCatalogSnapshot,
    totalCatalogCount: Int,
    downloadProgress: SgwDownloadProgress?,
    isLoading: Boolean,
    refreshRotation: Float,
    onRefresh: () -> Unit,
) {
    val colors = watermelon
    Column(
    modifier = Modifier
        .fillMaxWidth()
        .background(colors.surface)
        .stormTopSystemBarPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .stormHorizontalSafePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sgw_store_title),
                    color = colors.text,
                    fontFamily = Manrope,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitleText = when {
                    downloadProgress != null -> {
                        val pct = if (downloadProgress.totalBytes > 0L) {
                            ((downloadProgress.downloadedBytes * 100L) / downloadProgress.totalBytes)
                                .toInt().coerceIn(0, 100)
                        } else null
                        if (pct != null) {
                            "${downloadProgress.statusText}: $pct% (${downloadProgress.title})"
                        } else {
                            "${downloadProgress.statusText}: ${downloadProgress.title}"
                        }
                    }
                    totalCatalogCount > 0 -> stringResource(
                        R.string.sgw_catalog_count_summary,
                        totalCatalogCount,
                        snapshot.snesGames.size,
                        snapshot.sfcGames.size,
                        snapshot.satellaviewGames.size + snapshot.sufamiTurboGames.size + snapshot.nssGames.size + snapshot.msu1Games.size,
                    )
                    else -> stringResource(R.string.sgw_store_subtitle)
                }
                Text(
                    text = subtitleText,
                    color = if (downloadProgress != null) colors.green else colors.text2,
                    fontFamily = Manrope,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            val refreshSrc = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                    .stormTvFocusRing(refreshSrc, shape = RoundedCornerShape(10.dp))
                    .bouncingClickable(enabled = !isLoading, interactionSource = refreshSrc, onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.retry),
                    tint = if (isLoading) colors.green else colors.text,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = if (isLoading) refreshRotation else 0f },
                )
            }
        }
        WatermelonRowSeparator()
    }

}

@Composable
internal fun SgwSearchAndFilterSection(
    snapshot: SgwCatalogSnapshot,
    allCatalogCount: Int,
    selectedTab: SgwStoreTab,
    searchQuery: String,
    sourceChoice: SgwSourceChoice,
    otherTeams: List<String>,
    regionFilter: SgwRegionFilter,
    pills: StormPillPalette,
    onSearchChange: (String) -> Unit,
    onSelectTab: (SgwStoreTab) -> Unit,
    onSelectSource: (SgwSourceChoice) -> Unit,
    onSelectRegion: (SgwRegionFilter) -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = colors.green,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (searchQuery.isEmpty()) {
                Text(
                    text = stringResource(R.string.sgw_search_hint),
                    color = colors.text3,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.text, fontSize = 13.sp),
                cursorBrush = SolidColor(colors.green),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (searchQuery.isNotEmpty()) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = colors.text3,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onSearchChange("") },
            )
        }
    }

    // Platform & Section Dropdown with Live Counts and bespoke ic_plat_*.png icons
    val tabOptions = listOf(
        Triple(SgwStoreTab.ALL, stringResource(R.string.platform_all), allCatalogCount),
        Triple(SgwStoreTab.SNES, stringResource(R.string.sgw_tab_snes), snapshot.snesGames.size),
        Triple(SgwStoreTab.SFC, stringResource(R.string.sgw_tab_sfc), snapshot.sfcGames.size),
        Triple(SgwStoreTab.SATELLAVIEW, stringResource(R.string.sgw_tab_bsx), snapshot.satellaviewGames.size),
        Triple(SgwStoreTab.SUFAMI_TURBO, stringResource(R.string.sgw_tab_sufami), snapshot.sufamiTurboGames.size),
        Triple(SgwStoreTab.NSS, stringResource(R.string.sgw_tab_nss), snapshot.nssGames.size),
        Triple(SgwStoreTab.MSU1, stringResource(R.string.sgw_tab_msu1), snapshot.msu1Games.size),
        Triple(SgwStoreTab.TRANSLATIONS, stringResource(R.string.sgw_tab_translations), snapshot.translations.size),
        Triple(SgwStoreTab.UPDATES, stringResource(R.string.sgw_tab_updates, snapshot.updates.size), snapshot.updates.size),
    )
    val activeTabEntry = tabOptions.firstOrNull { it.first == selectedTab } ?: tabOptions.first()
    StormIconFilterDropdown(
        selectedKey = selectedTab,
        selectedLabel = activeTabEntry.second,
        selectedIconRes = sgwStoreTabIconRes(selectedTab),
        selectedBadgeCount = activeTabEntry.third,
        highlighted = selectedTab != SgwStoreTab.ALL,
        options = tabOptions.map { (tab, label, cnt) ->
            StormDropdownOption(
                key = tab,
                label = label,
                iconRes = sgwStoreTabIconRes(tab),
                badgeCount = cnt,
            )
        },
        onSelect = onSelectTab,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    )

    // Source/Team & Region Dropdowns with bespoke Rule 25 icons
    val allStatusLabel = "${stringResource(R.string.sgw_filter_status_label)}: ${stringResource(R.string.sgw_filter_all)}"
    val baseSources = listOf(
        SgwSourceChoice(SgwStatusFilter.ALL) to allStatusLabel,
        SgwSourceChoice(SgwStatusFilter.STORM_TEAM) to "STORM TEAM",
        SgwSourceChoice(SgwStatusFilter.TRANSLATIONS) to stringResource(R.string.sgw_filter_translations),
        SgwSourceChoice(SgwStatusFilter.INSTALLED) to stringResource(R.string.sgw_filter_installed),
    )
    val teamSources = otherTeams.map { team -> SgwSourceChoice(SgwStatusFilter.OTHER_TEAM, team) to team }
    val sourcePairs = baseSources + teamSources
    val selectedSourceLabel = sourcePairs.firstOrNull { it.first == sourceChoice }?.second ?: sourceChoice.teamName ?: allStatusLabel
    val regionLabels = SgwRegionFilter.entries.associateWith { reg ->
        when (reg) {
            SgwRegionFilter.ALL -> "${stringResource(R.string.sgw_filter_region_label)}: ${stringResource(R.string.sgw_filter_region_all)}"
            SgwRegionFilter.US -> stringResource(R.string.region_usa)
            SgwRegionFilter.EU -> stringResource(R.string.region_europe)
            SgwRegionFilter.JP -> stringResource(R.string.region_japan)
            SgwRegionFilter.WW -> stringResource(R.string.region_world)
            SgwRegionFilter.BRA -> "BRA"
            SgwRegionFilter.KOR -> "KOR"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StormIconFilterDropdown(
            selectedKey = sourceChoice,
            selectedLabel = selectedSourceLabel,
            selectedIconRes = sgwSourceChoiceIconRes(sourceChoice),
            highlighted = sourceChoice.kind != SgwStatusFilter.ALL,
            options = sourcePairs.map { (key, lbl) -> StormDropdownOption(key, lbl, iconRes = sgwSourceChoiceIconRes(key)) },
            onSelect = onSelectSource,
            modifier = Modifier.weight(1f),
        )
        StormIconFilterDropdown(
            selectedKey = regionFilter,
            selectedLabel = regionLabels[regionFilter] ?: stringResource(R.string.sgw_filter_region_all),
            selectedIconRes = sgwRegionIconRes(regionFilter),
            highlighted = regionFilter != SgwRegionFilter.ALL,
            options = SgwRegionFilter.entries.map { reg -> StormDropdownOption(reg, regionLabels[reg] ?: reg.name, iconRes = sgwRegionIconRes(reg)) },
            onSelect = onSelectRegion,
            modifier = Modifier.weight(1f),
        )
    }

}

@Composable
internal fun SgwBottomSortBar(
    sortMode: SgwSortMode,
    hasActiveFilter: Boolean,
    shownCount: Int,
    totalCount: Int,
    onOpenSortDialog: () -> Unit,
    onResetFilters: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = watermelon
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface),
    ) {
        WatermelonRowSeparator()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .stormHorizontalSafePadding()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sortSrc = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                    .stormTvFocusRing(sortSrc, shape = RoundedCornerShape(8.dp))
                    .clickable(interactionSource = sortSrc, indication = LocalIndication.current) { onOpenSortDialog() }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.FilterList,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(sortMode.labelRes),
                    color = colors.green,
                    fontFamily = Manrope,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }

            if (hasActiveFilter) {
                val resetSrc = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                        .stormTvFocusRing(resetSrc, shape = RoundedCornerShape(8.dp))
                        .clickable(interactionSource = resetSrc, indication = LocalIndication.current, onClick = onResetFilters)
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sgw_reset_filters),
                        color = colors.text2,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = stringResource(
                    R.string.sgw_shown_count_fmt,
                    shownCount,
                    totalCount,
                ),
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        StormBottomBackBar(
            onBack = onBack,
            backgroundColor = colors.bg,
            showDivider = true,
            applyNavigationBarPadding = true,
        )
    }

}
