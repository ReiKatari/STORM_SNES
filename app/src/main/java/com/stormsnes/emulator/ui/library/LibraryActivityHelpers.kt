package com.stormsnes.emulator.ui.library

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.MutableState
import com.stormsnes.emulator.data.RaGameSession
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.update.DualMirrorUpdateBundle
import com.stormsnes.emulator.update.StormUpdateInfoMode
import com.stormsnes.emulator.update.StormUpdateMirrorClient
import com.stormsnes.emulator.update.UpdateCheckResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore

internal object LibraryActivityHelpers {

    fun openRomAchievements(
        context: Context,
        scope: CoroutineScope,
        rom: RomEntry,
        raGameDialogRomState: MutableState<RomEntry?>,
        raGameSessionState: MutableState<RaGameSession?>,
        raGameLoadingState: MutableState<Boolean>,
    ) {
        raGameDialogRomState.value = rom
        raGameSessionState.value = null
        if (SnesPrefs.getRaUsername().isBlank() || SnesPrefs.getRaToken().isBlank()) {
            raGameLoadingState.value = false
            return
        }
        raGameLoadingState.value = true
        scope.launch {
            val hash = withContext(Dispatchers.IO) {
                val uri = runCatching { Uri.parse(rom.uriString) }.getOrNull() ?: return@withContext rom.md5
                val f = RomRepository.materializeUriToCache(context, uri, "ra_lookup")
                val computed = f?.let { NativeCore.nativeComputeRaHash(it.absolutePath, rom.platform) }
                f?.delete()
                computed ?: rom.md5
            }
            raGameSessionState.value = RetroAchievementsClient.lookupGameSession(hash)
            raGameLoadingState.value = false
        }
    }

    fun runManualUpdateCheck(
        scope: CoroutineScope,
        latestUpdateState: MutableState<DualMirrorUpdateBundle?>,
        showUpdateDialogState: MutableState<Boolean>,
        updateInfoDialogState: MutableState<Pair<StormUpdateInfoMode, String?>?>,
    ) {
        scope.launch {
            val cfg = SnesPrefs.coreConfigState.value
            when (
                val res = StormUpdateMirrorClient.checkLatestUpdateDetailed(
                    preferredSource = cfg.updateSourcePref,
                    updateChannel = "stable",
                )
            ) {
                is UpdateCheckResult.Available -> {
                    latestUpdateState.value = res.bundle
                    showUpdateDialogState.value = true
                }
                is UpdateCheckResult.UpToDate -> {
                    updateInfoDialogState.value = StormUpdateInfoMode.UP_TO_DATE to null
                }
                is UpdateCheckResult.Error -> {
                    updateInfoDialogState.value = StormUpdateInfoMode.ERROR to res.message
                }
            }
        }
    }

    fun checkUpdatesOnLaunch(
        scope: CoroutineScope,
        latestUpdateState: MutableState<DualMirrorUpdateBundle?>,
        showUpdateDialogState: MutableState<Boolean>,
    ) {
        val cfg = SnesPrefs.coreConfigState.value
        if (!cfg.autoCheckUpdates) return
        scope.launch {
            val res = StormUpdateMirrorClient.checkLatestUpdate(
                preferredSource = cfg.updateSourcePref,
                updateChannel = "stable",
            )
            if (res != null && res.primary.version != SnesPrefs.getSkippedUpdateVersion()) {
                latestUpdateState.value = res
                showUpdateDialogState.value = true
            }
        }
    }
}
