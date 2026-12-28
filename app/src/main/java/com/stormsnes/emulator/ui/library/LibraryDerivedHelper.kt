package com.stormsnes.emulator.ui.library

import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.RomModTagExtractor
import com.stormsnes.emulator.sgw.SgwCatalogRepository
import com.stormsnes.emulator.sgw.SgwDirectPlayManager
import com.stormsnes.emulator.sgw.SgwInstalledMeta

internal fun mergeSnesCloudEntries(
    local: List<RomEntry>,
    meta: Map<String, SgwInstalledMeta>,
): List<RomEntry> {
    val merged = SgwDirectPlayManager.mergeWithCloudEntries(
        localRoms = local,
        snapshot = SgwCatalogRepository.snapshot.value,
        installedMetaByUri = meta,
        enabled = SnesPrefs.coreConfigState.value.sgwDirectPlayEnabled,
    )
    val cloudFavs = SnesPrefs.getCloudSgwFavorites()
    return if (cloudFavs.isEmpty()) merged else merged.map {
        if (it.isCloudSgw && it.uriString in cloudFavs) it.copy(isFavorite = true) else it
    }
}

internal fun computeDerivedLibraryUiState(state: LibraryUiState): LibraryUiState {
    val useHeaderTitle = SnesPrefs.coreConfigState.value.romDisplayNameMode == 1
    val continuePlaying = state.roms
        .filter { it.lastPlayedEpochMs > 0L || it.totalPlaySeconds > 0L }
        .sortedWith(
            compareByDescending<RomEntry> { it.lastPlayedEpochMs }
                .thenByDescending { it.totalPlaySeconds },
        )
        .take(12)
    val (modOptions, modCount) = RomModTagExtractor.collectAvailableModOptions(state.roms)
    val filtered = filterAndSortRoms(
        roms = state.roms,
        filter = state.filter,
        modFilter = state.modFilter,
        sortMode = state.sortMode,
        sortAscending = state.sortAscending,
        searchQuery = state.searchQuery,
        confirmedRaHashes = state.confirmedRaHashes,
        romsWithSaves = state.romsWithSaves,
        installedMetaByUri = state.installedMetaByUri,
        useHeaderTitle = useHeaderTitle,
    )
    return state.copy(
        filteredRoms = filtered,
        continuePlayingRoms = continuePlaying,
        availableModOptions = modOptions,
        totalModRomsCount = modCount,
    )
}
