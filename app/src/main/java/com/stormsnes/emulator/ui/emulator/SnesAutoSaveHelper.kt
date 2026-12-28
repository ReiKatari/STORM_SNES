package com.stormsnes.emulator.ui.emulator

import android.content.Context
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.netplay.StormNetplayRelaySession
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import ru.stormgames.snes.NativeCore
import kotlin.concurrent.withLock

internal object SnesAutoSaveHelper {
    private const val AUTO_SAVE_SLOT = 0

    fun loadAutoStateOnStartLocked(context: Context, h: Long, rom: RomEntry, isHardcore: Boolean, freshStart: Boolean) {
        if (h == 0L || isHardcore || freshStart || !SnesPrefs.coreConfigState.value.autoLoadOnStart) return
        val file = RomRepository.getStateFile(context, rom, AUTO_SAVE_SLOT)
        if (file.isFile && file.length() > 0L) {
            runCatching { NativeCore.nativeLoadStateFile(h, file.absolutePath) }
        }
    }

    fun saveAutoStateSilentLocked(context: Context, h: Long, rom: RomEntry, isHardcore: Boolean) {
        if (h == 0L || isHardcore) return
        val file = RomRepository.getStateFile(context, rom, AUTO_SAVE_SLOT)
        runCatching { NativeCore.nativeSaveStateFile(h, file.absolutePath) }
    }

    fun saveAutoStateOnExit(context: Context, controller: EmulatorController) {
        val rom = controller.romEntry ?: return
        val isHardcore = controller.raBridge.raHardcoreActive.get()
        if (isHardcore || !SnesPrefs.coreConfigState.value.autoSaveOnExit) return
        controller.coreLock.withLock {
            saveAutoStateSilentLocked(context, controller.nativeHandle, rom, isHardcore)
        }
    }

    fun scheduleOffUiTeardown(
        context: Context,
        controller: EmulatorController,
        emuThread: Thread?,
        surfaceHost: EmulatorSurfaceHost,
        saveManager: EmulatorSaveStateManager,
        raBridge: EmulatorRaBridge,
        inputBridge: EmulatorInputBridge,
    ) {
        StormNetplayRelaySession.stop()
        surfaceHost.onDestroy()
        RetroAchievementsClient.currentCoreName = null
        raBridge.dispose()
        inputBridge.dispose()
        Thread({
            runCatching { emuThread?.join(4000L) }
            saveManager.flushSram()
            saveAutoStateOnExit(context, controller)
            controller.coreLock.withLock {
                val h = controller.nativeHandle
                if (h != 0L && (emuThread == null || !emuThread.isAlive)) {
                    NativeCore.nativeDestroy(h)
                    controller.nativeHandle = 0L
                    SnesOverlayExtras.activeNativeHandle = 0L
                }
            }
            saveManager.recycle()
        }, "StormSnesTeardown").start()
    }
}
