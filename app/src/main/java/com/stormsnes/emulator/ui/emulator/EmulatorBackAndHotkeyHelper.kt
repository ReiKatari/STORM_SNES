package com.stormsnes.emulator.ui.emulator

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateOf
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.AppOrientation
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import com.stormsnes.emulator.ui.theme.AppOrientationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.stormgames.snes.NativeCore
import kotlin.concurrent.withLock

internal class EmulatorModalState {
    val showSkinPicker = mutableStateOf(false)
    val showOverlayPicker = mutableStateOf(false)
    val showRamFinder = mutableStateOf(false)
    val showMultiplayer = mutableStateOf(false)
    val showRaAccount = mutableStateOf(false)
    val showTvPatchPicker = mutableStateOf(false)
    val showTvSufamiPicker = mutableStateOf(false)

    fun hasOpenModalOverlay(raBridge: EmulatorRaBridge?): Boolean =
        showTvPatchPicker.value ||
            showTvSufamiPicker.value ||
            showSkinPicker.value ||
            showOverlayPicker.value ||
            showRamFinder.value ||
            showMultiplayer.value ||
            showRaAccount.value ||
            (raBridge != null && raBridge.showSwitchToHardcoreDialogState.value)

    fun dismissTopModalOverlay(raBridge: EmulatorRaBridge?): Boolean {
        return when {
            showTvPatchPicker.value -> { showTvPatchPicker.value = false; true }
            showTvSufamiPicker.value -> { showTvSufamiPicker.value = false; true }
            showSkinPicker.value -> { showSkinPicker.value = false; true }
            showOverlayPicker.value -> { showOverlayPicker.value = false; true }
            showRamFinder.value -> { showRamFinder.value = false; true }
            showMultiplayer.value -> { showMultiplayer.value = false; true }
            showRaAccount.value -> { showRaAccount.value = false; true }
            raBridge != null && raBridge.showSwitchToHardcoreDialogState.value -> {
                raBridge.showSwitchToHardcoreDialogState.value = false
                SnesPrefs.setRaHardcore(false)
                true
            }
            else -> false
        }
    }

    fun handleSystemBackPressed(
        controller: EmulatorController?,
        inputBridge: EmulatorInputBridge?,
        raBridge: EmulatorRaBridge?,
    ) {
        if (dismissTopModalOverlay(raBridge)) return
        if (controller == null) return
        if (controller.showPauseMenuState.value) {
            inputBridge?.rebuildFastInputCache()
            controller.setPaused(false, keepOverlayBitmap = showOverlayPicker.value)
        } else {
            controller.setPaused(true)
        }
    }
}

internal fun toggleEmulatorOrientationLock(activity: AppCompatActivity) {
    val next = when (SnesPrefs.getAppOrientation()) {
        AppOrientation.PORTRAIT -> AppOrientation.LANDSCAPE
        AppOrientation.LANDSCAPE -> AppOrientation.AUTO
        else -> AppOrientation.LANDSCAPE
    }
    SnesPrefs.setAppOrientation(next)
    AppOrientationManager.applyToActivity(activity)
}

internal fun setEmulatorFastForwardActiveState(
    activity: AppCompatActivity,
    controller: EmulatorController,
    enabled: Boolean,
) {
    if (controller.fastForward.get() == enabled) return
    val mult = controller.applyFastForwardState(enabled)
    val speedLabel = formatFastForwardSpeedBadge(mult, activity.getString(R.string.ff_speed_unlimited))
    controller.showToast(if (enabled) activity.getString(R.string.toast_ff_on_str_fmt, speedLabel) else activity.getString(R.string.toast_ff_off))
}

internal fun setEmulatorRewindActiveState(
    activity: AppCompatActivity,
    controller: EmulatorController,
    raBridge: EmulatorRaBridge,
    active: Boolean,
) {
    if (active) {
        if (raBridge.raHardcoreActive.get()) {
            controller.disableRewindCleanly(showEmptyToast = false)
            controller.showToast(activity.getString(R.string.ra_hardcore_blocked_rewind))
            return
        }
        if (!SnesPrefs.coreConfigState.value.rewindEnabled) {
            SnesPrefs.updateCoreConfig { it.copy(rewindEnabled = true) }
            controller.applyCoreConfig()
        }
        val h = controller.nativeHandle
        if (h != 0L && NativeCore.nativeRewindAvailableFrames(h) <= 0) {
            controller.disableRewindCleanly(showEmptyToast = true)
            return
        }
        if (controller.fastForward.get()) {
            controller.applyFastForwardState(false)
        }
    }
    controller.rewindHeld.set(active)
    controller.rewindActiveState.value = active
    val h = controller.nativeHandle
    if (h != 0L) NativeCore.nativeSetRewindActive(h, active)
    NativeCore.nativeAudioPause(controller.shouldMuteAudio())
}

internal fun stepControllerRewindFramesLocked(controller: EmulatorController, steps: Int): Boolean {
    if (steps <= 0) return true
    var bufferHasFrames = true
    val didRewind = controller.coreLock.withLock {
        var stepped = false
        for (i in 0 until steps) {
            if (EmulatorCoreConfigSync.stepRewindAndSyncDims(controller.nativeHandle, controller.saveManager, controller.surfaceHost)) {
                stepped = true
            } else {
                bufferHasFrames = false
                break
            }
        }
        if (controller.nativeHandle != 0L && NativeCore.nativeRewindAvailableFrames(controller.nativeHandle) <= 0) {
            bufferHasFrames = false
        }
        stepped
    }
    if (didRewind) controller.surfaceHost.requestVideoRender()
    return didRewind && bufferHasFrames
}

internal fun disableControllerRewindCleanly(
    activity: android.app.Activity,
    controller: EmulatorController,
    scope: kotlinx.coroutines.CoroutineScope,
    showEmptyToast: Boolean,
) {
    val wasActive = controller.rewindHeld.getAndSet(false) || controller.rewindActiveState.value
    scope.launch(Dispatchers.Main) { controller.rewindActiveState.value = false }
    controller.coreLock.withLock {
        if (controller.nativeHandle != 0L) NativeCore.nativeSetRewindActive(controller.nativeHandle, false)
    }
    NativeCore.nativeAudioPause(controller.shouldMuteAudio())
    if (showEmptyToast && wasActive) controller.showToast(activity.getString(R.string.toast_rewind_empty))
}
