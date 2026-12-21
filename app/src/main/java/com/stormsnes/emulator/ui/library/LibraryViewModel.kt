package com.stormsnes.emulator.ui.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stormsnes.emulator.data.BoxArtRepository
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.RomDeleteResult
import com.stormsnes.emulator.data.RomDeletionHelper
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.RomFilter
import com.stormsnes.emulator.model.RomModFilter
import com.stormsnes.emulator.model.RomModFilterOption
import com.stormsnes.emulator.model.RomModTagExtractor
import com.stormsnes.emulator.model.RomSortMode
import com.stormsnes.emulator.model.RomViewMode
import com.stormsnes.emulator.sgw.SgwCatalogRepository
import com.stormsnes.emulator.sgw.SgwDirectPlayManager
import com.stormsnes.emulator.sgw.SgwInstalledMeta
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.stormsnes.emulator.utils.RemovableStorageHelper
import com.stormsnes.emulator.utils.StorageVolumeDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore
import java.util.concurrent.ConcurrentHashMap

data class LibraryUiState(
    val roms: List<RomEntry> = emptyList(),
    val filteredRoms: List<RomEntry> = emptyList(),
    val continuePlayingRoms: List<RomEntry> = emptyList(),
    val quickResumeHasSave: Boolean = false,
    val quickResumeSaveTimestampMs: Long? = null,
    val boxArtMap: Map<String, String> = emptyMap(),
    val installedMetaByUri: Map<String, SgwInstalledMeta> = emptyMap(),
    val romsWithSaves: Set<String> = emptySet(),
    val confirmedRaHashes: Set<String> = emptySet(),
    val availableModOptions: List<RomModFilterOption> = emptyList(),
    val totalModRomsCount: Int = 0,
    val filter: RomFilter = RomFilter.ALL,
    val modFilter: RomModFilter = RomModFilter.NONE,
    val sortMode: RomSortMode = RomSortMode.TITLE,
    val sortAscending: Boolean = true,
    val viewMode: RomViewMode = RomViewMode.LIST,
    val searchQuery: String = "",
    val isScanning: Boolean = false,
    val hasNearbyRooms: Boolean = false,
    val storageVolumes: List<StorageVolumeDescriptor> = emptyList(),
)

class LibraryViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var initialized = false
    private val scanMutex = Mutex()
    private var scanJob: Job? = null
    private var coverLoadJob: Job? = null
    private var sgwUpdateCheckJob: Job? = null
    private var raBadgeJob: Job? = null
    private var savesIndexJob: Job? = null

    init {
        viewModelScope.launch {
            SnesPrefs.cachedRomsFlow.collect { cached ->
                if (!_uiState.value.isScanning && cached.isNotEmpty()) {
                    applyRomsUpdate(cached)
                }
            }
        }
        viewModelScope.launch {
            SnesPrefs.sgwInstalledMetaFlow.collect { meta ->
                _uiState.update { cur ->
                    recomputeDerived(cur.copy(installedMetaByUri = meta))
                }
            }
        }
        viewModelScope.launch {
            SnesPrefs.coreConfigFlow.map { it.sgwDirectPlayEnabled }.distinctUntilChanged().collect { enabled ->
                if (enabled && SgwCatalogRepository.snapshot.value.allMainGames.isEmpty()) {
                    SgwCatalogRepository.refreshCatalog(localRomsOnly(), forceRefresh = false)
                }
                applyRomsUpdate(localRomsOnly())
            }
        }
        viewModelScope.launch {
            SgwCatalogRepository.snapshot.collect {
                if (SnesPrefs.coreConfigState.value.sgwDirectPlayEnabled) applyRomsUpdate(localRomsOnly())
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val found = withContext(Dispatchers.IO) {
                    runCatching { NativeCore.nativeNetplayDiscoverLan(250)?.any { it.isNotBlank() } == true }.getOrDefault(false)
                }
                if (_uiState.value.hasNearbyRooms != found) {
                    _uiState.update { it.copy(hasNearbyRooms = found) }
                }
                delay(8000L)
            }
        }
    }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val initialFilter = RomFilter.ALL
        val initialSort = SnesPrefs.getRomSortMode()
        val initialAsc = initialSort == RomSortMode.TITLE || initialSort == RomSortMode.PLATFORM
        val initialView = SnesPrefs.getRomViewMode()
        val initialRoms = SnesPrefs.cachedRomsFlow.value
        val initialMeta = SnesPrefs.sgwInstalledMetaFlow.value
        val volumes = RemovableStorageHelper.listStorageVolumes(context)
        _uiState.update { cur ->
            recomputeDerived(
                cur.copy(
                    roms = mergeCloudIfEnabled(initialRoms, initialMeta),
                    installedMetaByUri = initialMeta,
                    filter = initialFilter,
                    sortMode = initialSort,
                    sortAscending = initialAsc,
                    viewMode = initialView,
                    storageVolumes = volumes,
                ),
            )
        }
    }

    fun refreshStorageVolumes(context: Context) {
        val volumes = RemovableStorageHelper.listStorageVolumes(context)
        _uiState.update { it.copy(storageVolumes = volumes) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { cur -> recomputeDerived(cur.copy(searchQuery = query)) }
    }

    fun setFilter(filter: RomFilter) {
        SnesPrefs.setRomFilter(filter)
        _uiState.update { cur ->
            val nextMod = if (filter == RomFilter.ALL) RomModFilter.NONE else cur.modFilter
            recomputeDerived(cur.copy(filter = filter, modFilter = nextMod))
        }
    }

    fun toggleModFilter(selection: RomModFilter) {
        _uiState.update { cur ->
            val next = if (cur.modFilter == selection) RomModFilter.NONE else selection
            recomputeDerived(cur.copy(modFilter = next))
        }
    }

    fun toggleSort(mode: RomSortMode) {
        _uiState.update { cur ->
            val nextAsc: Boolean
            val nextMode: RomSortMode
            if (mode == cur.sortMode) {
                nextMode = cur.sortMode
                nextAsc = !cur.sortAscending
            } else {
                nextMode = mode
                nextAsc = mode == RomSortMode.TITLE || mode == RomSortMode.PLATFORM
                SnesPrefs.setRomSortMode(mode)
            }
            recomputeDerived(cur.copy(sortMode = nextMode, sortAscending = nextAsc))
        }
    }

    fun toggleViewMode() {
        _uiState.update { cur ->
            val next = if (cur.viewMode == RomViewMode.GRID) RomViewMode.LIST else RomViewMode.GRID
            SnesPrefs.setRomViewMode(next)
            cur.copy(viewMode = next)
        }
    }

    fun refreshDerivedForDisplayMode() {
        _uiState.update { cur -> recomputeDerived(cur) }
    }

    fun toggleFavorite(rom: RomEntry) {
        if (rom.isCloudSgw) {
            SnesPrefs.toggleCloudSgwFavorite(rom.uriString)
            applyRomsUpdate(localRomsOnly())
            return
        }
        val updated = localRomsOnly().map {
            if (it.uriString == rom.uriString) it.copy(isFavorite = !it.isFavorite) else it
        }
        applyRomsUpdate(updated)
        SnesPrefs.saveCachedRoms(updated)
    }

    fun deleteRom(context: Context, rom: RomEntry, onResult: (RomDeleteResult) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { RomDeletionHelper.deleteLocalRom(context, rom) }
            if (res is RomDeleteResult.Success) {
                val remaining = localRomsOnly().filterNot { it.uriString == rom.uriString }
                val freshMeta = SnesPrefs.getSgwInstalledMeta()
                _uiState.update { cur ->
                    recomputeDerived(cur.copy(roms = mergeCloudIfEnabled(remaining, freshMeta), installedMetaByUri = freshMeta))
                }
                checkSgwGameUpdates(remaining)
            }
            onResult(res)
        }
    }

    fun linkSoftPatch(rom: RomEntry, uri: Uri) {
        val updated = _uiState.value.roms.map {
            if (it.uriString == rom.uriString) it.copy(softPatchUri = uri.toString()) else it
        }
        applyRomsUpdate(updated)
        SnesPrefs.saveCachedRoms(updated)
    }

    fun markRomHasSave(uriString: String) {
        _uiState.update { cur ->
            recomputeDerived(cur.copy(romsWithSaves = cur.romsWithSaves + uriString))
        }
    }

    fun saveCustomCover(context: Context, rom: RomEntry, uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val saved = BoxArtRepository.saveCustomCover(context, rom, uri)
            if (saved != null) {
                _uiState.update { cur ->
                    cur.copy(boxArtMap = cur.boxArtMap + (rom.uriString to saved))
                }
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun clearCustomCover(context: Context, rom: RomEntry, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) {
                BoxArtRepository.clearCustomCover(context, rom)
            }
            val cfg = SnesPrefs.coreConfigState.value
            val fallback = withContext(Dispatchers.IO) {
                BoxArtRepository.getCachedBoxArtPath(
                    context,
                    rom,
                    allowLibretro = cfg.showLibretroCovers,
                    allowRa = cfg.showRaCovers,
                )
            }
            _uiState.update { cur ->
                val nextMap = if (fallback != null) {
                    cur.boxArtMap + (rom.uriString to fallback)
                } else {
                    cur.boxArtMap - rom.uriString
                }
                cur.copy(boxArtMap = nextMap)
            }
            onResult(removed)
        }
    }

    fun rescanLibrary(context: Context, forceRescan: Boolean = false) {
        if (!forceRescan && (scanJob?.isActive == true || scanMutex.isLocked)) return
        if (!RomRepository.hasAnyScanSource(context)) {
            scanJob?.cancel()
            SnesPrefs.saveCachedRoms(emptyList())
            SnesPrefs.saveSgwInstalledMetaMap(emptyMap())
            _uiState.update { cur ->
                recomputeDerived(
                    cur.copy(
                        roms = mergeCloudIfEnabled(emptyList(), emptyMap()),
                        installedMetaByUri = emptyMap(),
                        isScanning = false,
                    ),
                )
            }
            sgwUpdateCheckJob?.cancel()
            sgwUpdateCheckJob = viewModelScope.launch { SgwCatalogRepository.recomputeUpdates(emptyList()) }
            return
        }
        if (forceRescan) {
            scanJob?.cancel()
        }
        val appContext = context.applicationContext
        scanJob = viewModelScope.launch {
            scanMutex.withLock {
                _uiState.update { it.copy(isScanning = true) }
                try {
                    val scanned = RomRepository.scanFolders(appContext, forceRescan = forceRescan)
                    withContext(Dispatchers.IO) {
                        if (scanned.isNotEmpty()) SnesPrefs.pruneMissingCachedRoms(appContext)
                    }
                    val meta = SnesPrefs.getSgwInstalledMeta()
                    _uiState.update { cur ->
                        recomputeDerived(cur.copy(roms = mergeCloudIfEnabled(scanned, meta), installedMetaByUri = meta, isScanning = false))
                    }
                    checkSgwGameUpdates(scanned)
                } catch (e: Throwable) {
                    _uiState.update { it.copy(isScanning = false) }
                    if (e is kotlinx.coroutines.CancellationException) throw e
                }
            }
        }
    }

    fun onResumeRefresh(context: Context) {
        val meta = SnesPrefs.getSgwInstalledMeta()
        _uiState.update { cur -> recomputeDerived(cur.copy(installedMetaByUri = meta)) }
        if (SnesPrefs.consumeRomFoldersDirty()) {
            if (!RomRepository.hasAnyScanSource(context)) {
                SnesPrefs.saveCachedRoms(emptyList())
                SnesPrefs.saveSgwInstalledMetaMap(emptyMap())
                _uiState.update { cur ->
                    recomputeDerived(cur.copy(roms = emptyList(), installedMetaByUri = emptyMap()))
                }
                sgwUpdateCheckJob?.cancel()
                sgwUpdateCheckJob = viewModelScope.launch { SgwCatalogRepository.recomputeUpdates(emptyList()) }
            } else {
                rescanLibrary(context, forceRescan = true)
            }
            return
        }
        if (scanJob?.isActive == true || scanMutex.isLocked) return
        val cachedInitial = SnesPrefs.getCachedRoms()
        applyRomsUpdate(cachedInitial)
        val appContext = context.applicationContext
        sgwUpdateCheckJob?.cancel()
        sgwUpdateCheckJob = viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                SnesPrefs.pruneMissingCachedRoms(appContext)
            }
            val freshMeta = SnesPrefs.getSgwInstalledMeta()
            _uiState.update { cur ->
                recomputeDerived(cur.copy(roms = mergeCloudIfEnabled(cached, freshMeta), installedMetaByUri = freshMeta))
            }
            val cfg = SnesPrefs.coreConfigState.value
            preloadCovers(appContext, cached, cfg.showLibretroCovers, cfg.showRaCovers)
            if (cfg.autoCheckGameUpdates && cached.isNotEmpty()) {
                if (SgwCatalogRepository.snapshot.value.fetchedAtEpochMs == 0L) {
                    SgwCatalogRepository.refreshCatalog(cached, forceRefresh = false)
                } else {
                    SgwCatalogRepository.recomputeUpdates(cached)
                }
            } else if (cfg.autoCheckGameUpdates) {
                SgwCatalogRepository.recomputeUpdates(emptyList())
            }
        }
    }

    fun refreshCovers(context: Context, useLibretro: Boolean, useRa: Boolean, coverCacheGen: Int) {
        if (coverCacheGen > 0) {
            _uiState.update { it.copy(boxArtMap = emptyMap()) }
        }
        preloadCovers(context, _uiState.value.roms, useLibretro, useRa)
    }

    fun refreshSavesIndex(context: Context) {
        val state = _uiState.value
        val roms = state.roms
        val continueRoms = state.continuePlayingRoms
        savesIndexJob?.cancel()
        savesIndexJob = viewModelScope.launch {
            val (savedUris, qrHasSave, qrTimestamp) = withContext(Dispatchers.IO) {
                indexRomSaves(context, roms, continueRoms)
            }
            _uiState.update { cur ->
                recomputeDerived(
                    cur.copy(
                        romsWithSaves = savedUris,
                        quickResumeHasSave = qrHasSave,
                        quickResumeSaveTimestampMs = qrTimestamp,
                    ),
                )
            }
        }
    }

    fun verifyRaBadgesIfNeeded(showRaBadge: Boolean) {
        val state = _uiState.value
        val roms = state.roms
        if ((!showRaBadge && state.filter != RomFilter.RETRO_ACHIEVEMENTS) || roms.isEmpty()) return
        raBadgeJob?.cancel()
        raBadgeJob = viewModelScope.launch {
            val (initialConfirmed, toCheck) = withContext(Dispatchers.IO) {
                val cached = SnesPrefs.getCachedRaGameIds()
                val confirmed = HashSet<String>()
                for ((hash, id) in cached) {
                    if (id > 0) confirmed.add(hash)
                }
                val missing = roms.map { it.md5.trim().lowercase() }
                    .filter { it.length == 32 && !cached.containsKey(it) }
                    .distinct()
                confirmed.toSet() to missing
            }
            _uiState.update { cur -> recomputeDerived(cur.copy(confirmedRaHashes = initialConfirmed)) }
            if (toCheck.isEmpty()) return@launch

            val sem = Semaphore(4)
            val newlyConfirmed = ConcurrentHashMap.newKeySet<String>()
            coroutineScope {
                toCheck.forEach { hash ->
                    launch(Dispatchers.IO) {
                        sem.withPermit {
                            if (RetroAchievementsClient.verifyRomHasAchievements(hash)) {
                                newlyConfirmed.add(hash)
                            }
                        }
                    }
                }
            }
            if (newlyConfirmed.isNotEmpty()) {
                _uiState.update { cur ->
                    recomputeDerived(cur.copy(confirmedRaHashes = initialConfirmed + newlyConfirmed))
                }
            }
        }
    }

    private fun checkSgwGameUpdates(roms: List<RomEntry>) {
        if (!SnesPrefs.coreConfigState.value.autoCheckGameUpdates) return
        sgwUpdateCheckJob?.cancel()
        sgwUpdateCheckJob = viewModelScope.launch {
            if (roms.isEmpty()) {
                SgwCatalogRepository.recomputeUpdates(emptyList())
            } else {
                SgwCatalogRepository.refreshCatalog(roms, forceRefresh = false)
            }
        }
    }

    private fun preloadCovers(context: Context, roms: List<RomEntry>, useLibretro: Boolean, useRa: Boolean) {
        coverLoadJob?.cancel()
        if (roms.isEmpty()) {
            _uiState.update { it.copy(boxArtMap = emptyMap()) }
            return
        }
        coverLoadJob = viewModelScope.launch {
            val (cachedMap, pending) = withContext(Dispatchers.IO) {
                val found = HashMap<String, String>(roms.size)
                val toFetch = ArrayList<RomEntry>()
                for (rom in roms) {
                    val cached = BoxArtRepository.getCachedBoxArtPath(
                        context,
                        rom,
                        allowLibretro = useLibretro,
                        allowRa = useRa,
                    )
                    if (cached != null) {
                        found[rom.uriString] = cached
                    } else if (useLibretro || useRa) {
                        toFetch.add(rom)
                    }
                }
                found to toFetch
            }
            val activeUris = roms.mapTo(HashSet(roms.size)) { it.uriString }
            _uiState.update { cur ->
                val pruned = cur.boxArtMap.filterKeys { it in activeUris }
                cur.copy(boxArtMap = pruned + cachedMap)
            }
            if (pending.isEmpty()) return@launch

            val semaphore = Semaphore(6)
            coroutineScope {
                pending.forEach { rom ->
                    launch(Dispatchers.IO) {
                        semaphore.withPermit {
                            val fetched = BoxArtRepository.fetchOrGetBoxArt(
                                context,
                                rom,
                                useLibretro = useLibretro,
                                useRa = useRa,
                            )
                            if (fetched != null) {
                                withContext(Dispatchers.Main) {
                                    _uiState.update { cur ->
                                        cur.copy(boxArtMap = cur.boxArtMap + (rom.uriString to fetched))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun localRomsOnly(): List<RomEntry> = _uiState.value.roms.filterNot { it.isCloudSgw }

    private fun mergeCloudIfEnabled(local: List<RomEntry>, meta: Map<String, SgwInstalledMeta>): List<RomEntry> {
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

    private fun applyRomsUpdate(roms: List<RomEntry>) {
        _uiState.update { cur -> recomputeDerived(cur.copy(roms = mergeCloudIfEnabled(roms, cur.installedMetaByUri))) }
    }

    private fun recomputeDerived(state: LibraryUiState): LibraryUiState {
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
}
