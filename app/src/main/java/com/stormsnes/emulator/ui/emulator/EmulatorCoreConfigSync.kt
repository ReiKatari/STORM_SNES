package com.stormsnes.emulator.ui.emulator

import android.os.Process
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import ru.stormgames.snes.NativeCore
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

internal data class BootLoadOutcome(
    val loadedRc: Int,
    val videoW: Int,
    val videoH: Int,
    val coreName: String,
    val msu1Active: Boolean,
)

/**
 * Applies [SnesCoreConfig], upscale/compiler/ADPF tuning, boot ROM loading, and active cheats
 * to an open native core handle while the core lock is held.
 */
internal object EmulatorCoreConfigSync {
    val is32BitRuntime: Boolean by lazy {
        !runCatching { Process.is64Bit() }.getOrDefault(true)
    }

    internal class RealtimeFrameSkipper {
        var consecutiveSlowFrames = 0
        var skipNextFrame = false

        fun reset() {
            consecutiveSlowFrames = 0
            skipNextFrame = false
        }

        fun recordFrameWork(
            ff: Boolean,
            skip: Int,
            skippedThisFrame: Boolean,
            frameWorkNs: Long,
            stepNs: Long,
            opt: Int,
            thermal: Boolean,
        ) {
            val slowDeviceEligible = is32BitRuntime || opt == NativeCore.OPT_LITE || thermal
            if (!ff && skip == 0 && !skippedThisFrame && slowDeviceEligible && frameWorkNs > (stepNs * 135L) / 100L) {
                if (++consecutiveSlowFrames >= 2) {
                    skipNextFrame = true
                    consecutiveSlowFrames = 0
                }
            } else {
                consecutiveSlowFrames = 0
            }
        }
    }

    fun computePacedTickNs(
        prevTickNs: Long,
        stepNs: Long,
        vblankNs: Long,
        isActivityResumed: Boolean,
    ): Long {
        val nowNs = System.nanoTime()
        val maxLagNs = stepNs * 2L
        var nextTickNs = (prevTickNs + stepNs).coerceIn(nowNs - maxLagNs, nowNs + maxLagNs)
        if (isActivityResumed && vblankNs > 0L && stepNs > 0L) {
            val phaseDiff = (nextTickNs - vblankNs) % stepNs
            if (phaseDiff in 1L..(stepNs / 6L)) {
                nextTickNs -= phaseDiff / 2L
            }
        }
        return nextTickNs
    }

    fun sleepUntilNs(targetNs: Long, thermalThrottle: Boolean, isRunning: AtomicBoolean, isPaused: AtomicBoolean) {
        var remainingNs = targetNs - System.nanoTime()
        if (remainingNs <= 0L) return
        if (thermalThrottle) {
            LockSupport.parkNanos(remainingNs)
            return
        }
        if (remainingNs > 2_000_000L) LockSupport.parkNanos(remainingNs - 1_500_000L)
        while (isRunning.get() && !isPaused.get()) {
            remainingNs = targetNs - System.nanoTime()
            if (remainingNs <= 0L) break
            if (remainingNs <= 400_000L && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                Thread.onSpinWait()
            } else {
                Thread.yield()
            }
        }
    }

    fun stepRewindAndSyncDims(
        nativeHandle: Long,
        saveManager: EmulatorSaveStateManager,
        surfaceHost: EmulatorSurfaceHost,
    ): Boolean {
        if (nativeHandle == 0L) return false
        NativeCore.nativeFlushRewindAudio(nativeHandle)
        if (NativeCore.nativeRewindStep(nativeHandle) == 0) {
            saveManager.rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
            return true
        }
        return false
    }

    fun runSingleFrameStepLocked(nativeHandle: Long, surfaceHost: EmulatorSurfaceHost) {
        if (nativeHandle == 0L) return
        NativeCore.nativeRunFrame(nativeHandle)
        val wh = IntArray(2)
        NativeCore.nativeGetVideoInfo(nativeHandle, wh)
        if (wh[0] > 0 && wh[1] > 0) {
            surfaceHost.videoWidthState.intValue = wh[0]
            surfaceHost.videoHeightState.intValue = wh[1]
        }
    }

    fun bootLoadRomLocked(
        h: Long,
        rom: RomEntry,
        cachedRom: File,
        patchFile: File?,
        activeSystem: ConsoleSystem,
        raActiveHardcore: Boolean,
        isThermalThrottled: Boolean,
        saveManager: EmulatorSaveStateManager,
        surfaceHost: EmulatorSurfaceHost,
        compilerModeResolver: (SnesCoreConfig) -> Int,
        onTurboRateChanged: (Int) -> Unit,
        onCoreNameUpdated: (String) -> Unit,
        onHandleReset: () -> Unit,
        perGameOverrides: PerGameRuntimeOverrides = PerGameRuntimeOverrides.EMPTY,
    ): BootLoadOutcome {
        applyCoreConfigLocked(
            h = h,
            activeSystem = activeSystem,
            isHardcore = raActiveHardcore,
            isThermalThrottled = isThermalThrottled,
            saveManager = saveManager,
            surfaceHost = surfaceHost,
            compilerModeResolver = compilerModeResolver,
            onTurboRateChanged = onTurboRateChanged,
            onCoreNameUpdated = onCoreNameUpdated,
            perGameOverrides = perGameOverrides,
        )
        val rc = NativeCore.nativeLoadRomFile(h, cachedRom.absolutePath)
        if (rc != 0) {
            NativeCore.nativeDestroy(h)
            onHandleReset()
            return BootLoadOutcome(rc, 256, 224, NativeCore.CORE_BRAND_NAME, false)
        }
        saveManager.loadSramAndPatchLocked(h, rom, patchFile)
        val wh = IntArray(2)
        surfaceHost.updateNativeTimingFromFps(NativeCore.nativeGetVideoInfo(h, wh))
        val newW = if (wh[0] > 0) wh[0] else 256
        val newH = if (wh[1] > 0) wh[1] else 224
        var resolvedCore = NativeCore.CORE_BRAND_NAME
        var msu1Active = rom.hasMsu1 || rom.consoleSystem == ConsoleSystem.MSU1 ||
            runCatching { NativeCore.nativeIsMsu1Active(h) }.getOrDefault(false)
        NativeCore.getRomInfo(h)?.let { info ->
            resolvedCore = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
            RetroAchievementsClient.currentCoreName = resolvedCore
            msu1Active = msu1Active || info.hasMsu1
        }
        NativeCore.setHardcoreMode(h, raActiveHardcore)
        if (raActiveHardcore || !perGameOverrides.areCheatsEnabled()) NativeCore.nativeCheatsClear(h)
        else applyCheatsLocked(h, SnesPrefs.getCheatsForRom(RomRepository.getRomStorageKey(rom)))
        NativeCore.nativeAudioStart(h)
        val initCfg = perGameOverrides.applyCoreConfig(SnesPrefs.coreConfigState.value)
        runCatching { NativeCore.nativeSetAudioLatencyMs(h, initCfg.audioLatencyMs.coerceIn(6, 250)) }
        runCatching { NativeCore.nativeSetAudioStereoPanorama(h, initCfg.audioStereoPanorama.coerceIn(0, 12)) }
        if (initCfg.audioMuted) NativeCore.nativeAudioPause(true)
        return BootLoadOutcome(0, newW, newH, resolvedCore, msu1Active)
    }

    fun applyCoreConfigLocked(
        h: Long,
        activeSystem: ConsoleSystem,
        isHardcore: Boolean,
        isThermalThrottled: Boolean,
        saveManager: EmulatorSaveStateManager,
        surfaceHost: EmulatorSurfaceHost,
        compilerModeResolver: (SnesCoreConfig) -> Int,
        onTurboRateChanged: (Int) -> Unit,
        onCoreNameUpdated: (String) -> Unit,
        perGameOverrides: PerGameRuntimeOverrides = PerGameRuntimeOverrides.EMPTY,
    ) {
        val cfg = perGameOverrides.applyCoreConfig(SnesPrefs.coreConfigState.value)
        onTurboRateChanged(cfg.turboRateHz.coerceIn(5, 30))

        val effHiresBlend = if (isThermalThrottled) NativeCore.HIRES_BLEND_OFF else cfg.hiresBlend
        val effSfxOc = if (isHardcore) 100 else cfg.superfxOverclockPct
        val effOverclock = if (isHardcore) 100 else cfg.cpuOverclockPct
        val effRunAhead = if (isThermalThrottled) 0 else cfg.runAheadFrames
        val effRewind = if (isHardcore) false else (cfg.rewindEnabled || SnesPrefs.getKeyCodeForAction(PhysicalAction.REWIND) != 0)
        val effRewindMb = if (is32BitRuntime) cfg.rewindBufferMb.coerceIn(1, 16) else cfg.rewindBufferMb
        val effScale = if (isThermalThrottled) 1 else cfg.resolutionScale
        val effUpscale = if (isThermalThrottled) NativeCore.UPSCALE_NONE else cfg.upscaleMode
        val effFilter = perGameOverrides.applyFilter(SnesPrefs.overlayStateFor(activeSystem).value.shaderOverlay)
        val resolvedSlotB = saveManager.resolvePathOrMaterializeSync(cfg.sufamiSlotBPath)

        NativeCore.nativeSetConfig(
            h, cfg.regionOverride, cfg.overscanCrop, effHiresBlend, effSfxOc,
            cfg.reduceSlowdown, cfg.colorCorrectionMode, effFilter, cfg.audioHighpassMode,
            cfg.audioInterpMode, cfg.channelVolumes.toFloatArray(), cfg.masterVolume, cfg.msu1Volume,
            effRunAhead, effRewind, effRewindMb, cfg.rewindInterval,
            cfg.dynamicRateControl, cfg.drcMaxSkew, cfg.bsxBiosPath, cfg.sufamiBiosPath, resolvedSlotB,
        )
        NativeCore.nativeSetUpscale(h, effScale, effUpscale)
        NativeCore.nativeSetMsu1Volume(h, cfg.msu1Volume)
        runCatching {
            NativeCore.nativeSetPeripheralDevice(
                h,
                SnesOverlayExtras.toNativeExpansionDevice(SnesOverlayExtras.peripheralModeState.intValue),
            )
            NativeCore.nativeNssSetDip(h, SnesOverlayExtras.nssDipMaskState.intValue)
        }
        NativeCore.nativeSetPerformance(h, effOverclock, cfg.frameSkip)
        val opt = SnesPrefs.getEffectiveOptimizationProfile()
        NativeCore.nativeSetOptimizationProfile(h, opt)
        NativeCore.nativeSetCompilerConfig(h, cfg.enableStormCompiler, perGameOverrides.applyCompiler(compilerModeResolver(cfg)))
        runCatching { NativeCore.nativeSetEmulationThreadTuning(opt != NativeCore.OPT_LITE, true) }
        runCatching { NativeCore.nativeSetAudioLatencyMs(h, cfg.audioLatencyMs.coerceIn(6, 250)) }
        runCatching { NativeCore.nativeSetAudioStereoPanorama(h, cfg.audioStereoPanorama.coerceIn(0, 12)) }

        val wh = IntArray(2)
        surfaceHost.updateNativeTimingFromFps(NativeCore.nativeGetVideoInfo(h, wh))
        if (wh[0] > 0 && wh[1] > 0) {
            surfaceHost.videoWidthState.intValue = wh[0]
            surfaceHost.videoHeightState.intValue = wh[1]
        }
        NativeCore.getRomInfo(h)?.let { info ->
            val coreName = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
            onCoreNameUpdated(coreName)
            RetroAchievementsClient.currentCoreName = coreName
        }
    }

    fun applyCheatsLocked(h: Long, cheats: List<CheatItem>) {
        NativeCore.nativeCheatsClear(h)
        cheats.forEach { if (it.enabled) NativeCore.nativeCheatAdd(h, it.name, it.code, true) }
    }
}
