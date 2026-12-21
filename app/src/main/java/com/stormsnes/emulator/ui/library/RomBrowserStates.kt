package com.stormsnes.emulator.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.RomFilter
import com.stormsnes.emulator.model.RomModFilter
import com.stormsnes.emulator.model.RomViewMode
import com.stormsnes.emulator.sgw.SgwInstalledMeta
import com.stormsnes.emulator.sgw.SgwUpdateCandidate
import com.stormsnes.emulator.ui.common.StormRequestInitialFocus
import com.stormsnes.emulator.ui.common.WatermelonMark
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.watermelon
import com.stormsnes.emulator.utils.StorageVolumeDescriptor
import com.stormsnes.emulator.utils.StorageVolumeKind

@OptIn(ExperimentalMaterialApi::class)
@Composable
internal fun LibraryItemsArea(
    roms: List<RomEntry>,
    storageVolumes: List<StorageVolumeDescriptor> = emptyList(),
    onPickStorageVolume: (StorageVolumeDescriptor) -> Unit = {},
    boxArtMap: Map<String, String>,
    installedMetaByUri: Map<String, SgwInstalledMeta>,
    confirmedRaHashes: Set<String>,
    gameUpdatesMap: Map<String, SgwUpdateCandidate>,
    filter: RomFilter,
    modFilter: RomModFilter,
    viewMode: RomViewMode,
    gridState: LazyGridState,
    listState: LazyListState,
    showAlphabetBar: Boolean,
    alphabetIndex: Map<Char, Int>,
    isScanning: Boolean,
    hasActiveSearchOrFilter: Boolean,
    hasConfiguredFolders: Boolean = false,
    onRefresh: () -> Unit,
    onLaunchRom: (RomEntry) -> Unit,
    onLongPressRom: (RomEntry) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenDetailsRom: (RomEntry) -> Unit,
    onUpdateRomFromSgw: (SgwUpdateCandidate) -> Unit,
    onAddFolder: () -> Unit,
    onOpenSingleFile: () -> Unit,
    onOpenCatalog: (Boolean) -> Unit,
    onJumpToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    var activeHoverChar by remember { mutableStateOf<Char?>(null) }
    val refreshState = rememberPullRefreshState(
        refreshing = isScanning,
        onRefresh = onRefresh,
    )

    Box(modifier = modifier.pullRefresh(refreshState)) {
        if (roms.isEmpty()) {
            if (hasActiveSearchOrFilter) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(color = colors.red)
                    } else {
                        val emptyMsg = when {
                            modFilter != RomModFilter.NONE -> stringResource(R.string.rom_filter_mod_empty)
                            filter == RomFilter.FAVORITES -> stringResource(R.string.rom_no_favorites)
                            filter == RomFilter.RETRO_ACHIEVEMENTS -> stringResource(R.string.rom_filter_retro_achievements_empty)
                            else -> stringResource(R.string.no_roms_found)
                        }
                        Text(
                            text = emptyMsg,
                            color = colors.text2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (isScanning) {
                ScanningLibraryCard()
            } else if (hasConfiguredFolders) {
                EmptyConfiguredLibraryCard(
                    onRefresh = onRefresh,
                    onAddFolder = onAddFolder,
                )
            } else {
                EmptyLibraryOnboarding(
                    isScanning = false,
                    onAddFolder = onAddFolder,
                    onOpenSingleFile = onOpenSingleFile,
                    onOpenCatalog = { onOpenCatalog(false) },
                    storageVolumes = storageVolumes,
                    onPickStorageVolume = onPickStorageVolume,
                )
            }
        } else {
            val listBottomPadding = if (filter == RomFilter.FAVORITES) 96.dp else 32.dp
            val firstCardFocus = remember { FocusRequester() }
            StormRequestInitialFocus(firstCardFocus, roms.firstOrNull()?.uriString)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val paneCols = (((maxWidth.value - 32f + 11f) / (104f + 11f))).toInt().coerceAtLeast(1)
                val lastPaneRowStart = ((roms.size - 1) / paneCols) * paneCols
                if (lastPaneRowStart >= 0) {
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(180)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )) togetherWith fadeOut(animationSpec = tween(130))
                },
                label = "view_mode",
            ) { mode ->
                when (mode) {
                    RomViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = if (showAlphabetBar) 28.dp else 16.dp,
                                top = 0.dp,
                                bottom = listBottomPadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            verticalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            itemsIndexed(roms, key = { _, rom -> rom.uriString }) { idx, rom ->
                                val upd = gameUpdatesMap[rom.uriString]
                                val cardMod = (if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier)
                                RomGridCard(
                                    rom = rom,
                                    boxArtPath = boxArtMap[rom.uriString],
                                    installedMeta = installedMetaByUri[rom.uriString],
                                    hasRaAchievements = rom.md5.lowercase() in confirmedRaHashes,
                                    gameUpdate = upd,
                                    onSgwBadgeClick = upd?.let { cand -> { onUpdateRomFromSgw(cand) } },
                                    onClick = { onLaunchRom(rom) },
                                    onLongPress = { onLongPressRom(rom) },
                                    modifier = cardMod,
                                )
                            }
                        }
                    }
                    RomViewMode.LIST -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 0.dp,
                                end = if (showAlphabetBar) 28.dp else 0.dp,
                                top = 0.dp,
                                bottom = listBottomPadding,
                            ),
                        ) {
                            itemsIndexed(roms, key = { _, rom -> rom.uriString }) { idx, rom ->
                                val upd = gameUpdatesMap[rom.uriString]
                                val rowMod = (if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier)
                                RomListRow(
                                    rom = rom,
                                    boxArtPath = boxArtMap[rom.uriString],
                                    installedMeta = installedMetaByUri[rom.uriString],
                                    hasRaAchievements = rom.md5.lowercase() in confirmedRaHashes,
                                    gameUpdate = upd,
                                    onSgwBadgeClick = upd?.let { cand -> { onUpdateRomFromSgw(cand) } },
                                    onClick = { onLaunchRom(rom) },
                                    onLongPress = { onLongPressRom(rom) },
                                    onOpenDetails = { onLongPressRom(rom) },
                                    modifier = rowMod,
                                )
                            }
                        }
                    }
                }
                }
            }
            }
        }

        PullRefreshIndicator(
            refreshing = isScanning,
            state = refreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = colors.surface,
            contentColor = colors.red,
        )

        if (showAlphabetBar) {
            val activeFirstVis by remember(viewMode) {
                derivedStateOf {
                    when (viewMode) {
                        RomViewMode.GRID -> gridState.firstVisibleItemIndex
                        RomViewMode.LIST -> listState.firstVisibleItemIndex
                    }
                }
            }
            val activeLetter by remember(alphabetIndex, viewMode) {
                derivedStateOf { letterForIndex(alphabetIndex, activeFirstVis) }
            }
            AlphabetIndexBar(
                alphabetIndex = alphabetIndex,
                activeLetter = activeLetter,
                onLetterTouched = { idx, _ -> onJumpToIndex(idx) },
                onHoverCharChanged = { activeHoverChar = it },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 8.dp, bottom = 12.dp, end = 2.dp),
            )
        }

        activeHoverChar?.let { ch ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(96.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(colors.red),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ch.toString(),
                    color = Color.White,
                    fontFamily = SpaceGrotesk,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun ScanningLibraryCard() {
    val colors = watermelon
    Box(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface.copy(alpha = 0.88f))
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            CircularProgressIndicator(color = colors.green)
            Text(
                text = stringResource(R.string.scanning_library),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun EmptyConfiguredLibraryCard(
    onRefresh: () -> Unit,
    onAddFolder: () -> Unit,
) {
    val colors = watermelon
    Box(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface.copy(alpha = 0.88f))
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .padding(horizontal = 22.dp, vertical = 22.dp),
        ) {
            Text(
                text = stringResource(R.string.no_roms_found),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            val rescanSrc = remember { MutableInteractionSource() }
            val addSrc = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.green)
                        .stormTvFocusRing(rescanSrc, RoundedCornerShape(12.dp))
                        .clickable(interactionSource = rescanSrc, indication = null, onClick = onRefresh)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.library_rescan_action),
                        color = Color(0xFF05060A),
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .stormTvFocusRing(addSrc, RoundedCornerShape(12.dp))
                        .clickable(interactionSource = addSrc, indication = null, onClick = onAddFolder)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.add_rom_folder),
                        color = colors.text,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun EmptyLibraryOnboarding(
    isScanning: Boolean,
    onAddFolder: () -> Unit,
    onOpenSingleFile: () -> Unit,
    onOpenCatalog: () -> Unit,
    storageVolumes: List<StorageVolumeDescriptor> = emptyList(),
    onPickStorageVolume: (StorageVolumeDescriptor) -> Unit = {},
) {
    val colors = watermelon
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 500.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface.copy(alpha = 0.88f))
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .padding(horizontal = 22.dp, vertical = 22.dp),
        ) {
            WatermelonMark(height = 70.dp)
            Text(
                text = if (isScanning) stringResource(R.string.scanning_library) else stringResource(R.string.empty_library_title),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.empty_library_desc),
                color = colors.text2,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
            val addBtnFocus = remember { FocusRequester() }
            StormRequestInitialFocus(addBtnFocus)
            val addSrc = remember { MutableInteractionSource() }
            val singleSrc = remember { MutableInteractionSource() }
            val catSrc = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.green)
                        .focusRequester(addBtnFocus)
                        .stormTvFocusRing(addSrc, RoundedCornerShape(12.dp))
                        .clickable(interactionSource = addSrc, indication = null, onClick = onAddFolder)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.add_rom_folder),
                        color = Color(0xFF05060A),
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .stormTvFocusRing(singleSrc, RoundedCornerShape(12.dp))
                        .clickable(interactionSource = singleSrc, indication = null, onClick = onOpenSingleFile)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.open_rom_file), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.green.copy(alpha = 0.14f))
                    .border(1.dp, colors.green.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .stormTvFocusRing(catSrc, RoundedCornerShape(12.dp))
                    .clickable(interactionSource = catSrc, indication = null, onClick = onOpenCatalog)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = colors.green, modifier = Modifier.size(17.dp))
                    Text(stringResource(R.string.sgw_open_catalog_cta), color = colors.green, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
            if (storageVolumes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    storageVolumes.forEach { vol ->
                        val volLabel = when (vol.kind) {
                            StorageVolumeKind.INTERNAL -> stringResource(R.string.storage_volume_internal)
                            StorageVolumeKind.MICRO_SD -> stringResource(R.string.storage_volume_microsd)
                            StorageVolumeKind.USB_OTG -> stringResource(R.string.storage_volume_usb)
                        }
                        val volSrc = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface2)
                                .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                                .stormTvFocusRing(volSrc, RoundedCornerShape(10.dp))
                                .clickable(interactionSource = volSrc, indication = null) { onPickStorageVolume(vol) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(volLabel, color = colors.text2, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
