package com.stormsnes.emulator.ui.library

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.update.DualMirrorUpdateBundle
import com.stormsnes.emulator.update.StormUpdateDialog
import com.stormsnes.emulator.update.StormUpdateInfoDialog
import com.stormsnes.emulator.update.StormUpdateInfoMode
import com.stormsnes.emulator.update.StormUpdateMirrorClient
import com.stormsnes.emulator.update.StormUpdateProgressDialog
import com.stormsnes.emulator.update.StormUpdateSession
import com.stormsnes.emulator.update.UpdateDownloadState

@Composable
internal fun LibraryUpdateDialogsHost(
    activity: Activity,
    updateRes: DualMirrorUpdateBundle?,
    activeProgressVersion: String?,
    showUpdateDialog: Boolean,
    updateInfoDialog: Pair<StormUpdateInfoMode, String?>?,
    onActiveProgressVersionChange: (String?) -> Unit,
    onShowUpdateDialogChange: (Boolean) -> Unit,
    onUpdateInfoDialogChange: (Pair<StormUpdateInfoMode, String?>?) -> Unit,
    onRetryManualCheck: () -> Unit,
) {
    val sessionDownloadState by StormUpdateSession.state.collectAsState()
    val sessionBackgrounded by StormUpdateSession.isBackgrounded.collectAsState()
    val showProgModal = activeProgressVersion != null &&
        !sessionBackgrounded &&
        sessionDownloadState !is UpdateDownloadState.Idle

    if (showProgModal) {
        StormUpdateProgressDialog(
            version = activeProgressVersion ?: updateRes?.primary?.version.orEmpty(),
            downloadState = sessionDownloadState,
            onMoveToBackground = { StormUpdateSession.moveToBackground() },
            onCancelDownload = {
                StormUpdateSession.cancelDownload()
                onActiveProgressVersionChange(null)
            },
            onInstallApk = { apk ->
                StormUpdateMirrorClient.installApkWithPermissionCheck(activity, apk)
            },
        )
    } else if (showUpdateDialog && updateRes != null) {
        StormUpdateDialog(
            release = updateRes.primary,
            stormRelease = updateRes.stormRelease,
            githubRelease = updateRes.githubRelease,
            preferredSource = SnesPrefs.coreConfigState.value.updateSourcePref,
            downloadState = sessionDownloadState,
            onStartDownload = { selectedRel ->
                onActiveProgressVersionChange(selectedRel.version)
                onShowUpdateDialogChange(false)
                StormUpdateSession.startDownload(activity, updateRes, selectedRel)
            },
            onInstallApk = { apk ->
                StormUpdateMirrorClient.installApkWithPermissionCheck(activity, apk)
            },
            onSkipVersion = {
                SnesPrefs.setSkippedUpdateVersion(updateRes.primary.version)
                onShowUpdateDialogChange(false)
            },
            onDismiss = { onShowUpdateDialogChange(false) },
        )
    }

    updateInfoDialog?.let { (infoMode, infoMsg) ->
        StormUpdateInfoDialog(
            mode = infoMode,
            message = infoMsg,
            onRetry = if (infoMode == StormUpdateInfoMode.ERROR) onRetryManualCheck else null,
            onDismiss = { onUpdateInfoDialogChange(null) },
        )
    }
}
