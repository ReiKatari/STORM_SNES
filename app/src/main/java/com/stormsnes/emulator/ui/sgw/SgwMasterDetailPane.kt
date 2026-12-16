package com.stormsnes.emulator.ui.sgw

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import com.stormsnes.emulator.sgw.SgwDownloadProgress
import com.stormsnes.emulator.sgw.SgwEntryStatus
import com.stormsnes.emulator.sgw.SgwGameEntry
import com.stormsnes.emulator.sgw.SgwUpdateCandidate
import com.stormsnes.emulator.ui.common.StormPillPalette
import java.io.File

@Composable
internal fun SgwMasterDetailContent(
    filteredAndSortedItems: List<SgwDisplayItem>,
    selectedItem: SgwDisplayItem?,
    selectedItemKey: String?,
    highlightedRomUri: String?,
    downloadProgress: SgwDownloadProgress?,
    isBusy: Boolean,
    pills: StormPillPalette,
    imageLoader: ImageLoader,
    coverFilesByKey: Map<String, File?>,
    listState: LazyListState,
    firstCardFocus: FocusRequester,
    onResolveCover: (SgwGameEntry) -> Unit,
    onSelectItem: (String?) -> Unit,
    onDownloadEntry: (SgwGameEntry) -> Unit,
    onUpdateRom: (SgwUpdateCandidate) -> Unit,
    onCancelDownload: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSplitLandscape = maxWidth >= 680.dp
        if (isSplitLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(filteredAndSortedItems, key = { _, item -> item.key }) { idx, item ->
                        val isHighlighted = !highlightedRomUri.isNullOrBlank() &&
                            item.updateCandidate?.localRom?.uriString == highlightedRomUri
                        SgwGameCard(
                            entry = item.entry,
                            installStatus = item.installStatus,
                            updateCandidate = item.updateCandidate,
                            isSelected = selectedItemKey == item.key,
                            highlighted = isHighlighted,
                            downloadingThis = downloadProgress?.entryId == item.entry.id,
                            busy = isBusy,
                            pills = pills,
                            imageLoader = imageLoader,
                            coverFile = coverFilesByKey[item.entry.entryKey],
                            onResolveCover = { onResolveCover(item.entry) },
                            onSelect = { onSelectItem(item.key) },
                            onActionClick = {
                                if (item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE) {
                                    item.updateCandidate?.let(onUpdateRom)
                                } else if (item.installStatus == SgwEntryStatus.NOT_INSTALLED) {
                                    onDownloadEntry(item.entry)
                                }
                            },
                            modifier = if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier,
                        )
                    }
                }

                if (selectedItem != null) {
                    SgwSelectedDetailsCard(
                        item = selectedItem,
                        isBusy = isBusy,
                        downloadProgress = downloadProgress,
                        pills = pills,
                        imageLoader = imageLoader,
                        coverFile = coverFilesByKey[selectedItem.entry.entryKey],
                        onResolveCover = { onResolveCover(selectedItem.entry) },
                        showCloseButton = false,
                        onClose = { onSelectItem(null) },
                        onDownloadEntry = onDownloadEntry,
                        onUpdateRom = onUpdateRom,
                        onCancelDownload = onCancelDownload,
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .padding(bottom = 10.dp),
                    )
                } else {
                    SgwDetailsPlaceholderCard(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .padding(bottom = 10.dp),
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = selectedItem != null) {
                    selectedItem?.let { sel ->
                        SgwSelectedDetailsCard(
                            item = sel,
                            isBusy = isBusy,
                            downloadProgress = downloadProgress,
                            pills = pills,
                            imageLoader = imageLoader,
                            coverFile = coverFilesByKey[sel.entry.entryKey],
                            onResolveCover = { onResolveCover(sel.entry) },
                            showCloseButton = true,
                            onClose = { onSelectItem(null) },
                            onDownloadEntry = onDownloadEntry,
                            onUpdateRom = onUpdateRom,
                            onCancelDownload = onCancelDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .heightIn(max = 290.dp),
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(filteredAndSortedItems, key = { _, item -> item.key }) { idx, item ->
                        val isHighlighted = !highlightedRomUri.isNullOrBlank() &&
                            item.updateCandidate?.localRom?.uriString == highlightedRomUri
                        SgwGameCard(
                            entry = item.entry,
                            installStatus = item.installStatus,
                            updateCandidate = item.updateCandidate,
                            isSelected = selectedItemKey == item.key,
                            highlighted = isHighlighted,
                            downloadingThis = downloadProgress?.entryId == item.entry.id,
                            busy = isBusy,
                            pills = pills,
                            imageLoader = imageLoader,
                            coverFile = coverFilesByKey[item.entry.entryKey],
                            onResolveCover = { onResolveCover(item.entry) },
                            onSelect = {
                                onSelectItem(if (selectedItemKey == item.key) null else item.key)
                            },
                            onActionClick = {
                                if (item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE) {
                                    item.updateCandidate?.let(onUpdateRom)
                                } else if (item.installStatus == SgwEntryStatus.NOT_INSTALLED) {
                                    onDownloadEntry(item.entry)
                                }
                            },
                            modifier = if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier,
                        )
                    }
                }
            }
        }
    }
}
