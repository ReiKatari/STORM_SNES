package com.stormsnes.emulator.ui.emulator

import android.app.Activity
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.widget.Toast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.netplay.StormNetplayRelaySession
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.computeRewindStepsForTick
import com.stormsnes.emulator.ui.emulator.overlay.isFastForwardUnlimited
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

/**
 * Coordinates the native emulation thread, Choreographer VSync lock, Condition.await()
 * pause synchronization, dynamic Hi-Res resolution polling, and frame pacing.
 */
internal class EmulatorController(
    private val activity: Activity,
    private val activityScope: CoroutineScope,
    private val compilerModeResolver: (SnesCoreConfig) -> Int,
) {
    val coreLock = ReentrantLock()
    val pauseLock = ReentrantLock()
    val pauseCondition = pauseLock.newCondition()

    @Volatile var nativeHandle: Long = 0L; var romEntry: RomEntry? = null; var activeSystem: ConsoleSystem = ConsoleSystem.SNES
    @Volatile var perGameOverrides: PerGameRuntimeOverrides = PerGameRuntimeOverrides.EMPTY

    val isRunning = AtomicBoolean(false)
    val isPaused = AtomicBoolean(false)
    val fastForward = AtomicBoolean(false)
    val fastForwardActiveState = mutableStateOf(false)
    val slowMotion = AtomicBoolean(false)
    val rewindHeld = AtomicBoolean(false)
    val rewindActiveState = mutableStateOf(false)
    val isThermalThrottled = AtomicBoolean(false)
    val isBootCompleted = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    val fpsValueState = mutableIntStateOf(60)
    val activeCoreLabelState = mutableStateOf(NativeCore.CORE_BRAND_NAME)
    val isMsu1ActiveState = mutableStateOf(false)
    val showPauseMenuState = mutableStateOf(false)
    val statusToastState = mutableStateOf<String?>(null)
    var sessionStartMs = 0L

    @Volatile var turboRateHz: Int = 15
    @Volatile var isActivityResumed = false
    @Volatile var emuThread: Thread? = null

    private val framePacer = EmulatorFramePacer(
        activity = activity,
        isRunning = isRunning,
        isPaused = isPaused,
        fastForward = fastForward,
        isActivityResumedProvider = { isActivityResumed },
        surfaceHostProvider = { surfaceHost },
    )

    private lateinit var motionAndThermal: EmulatorMotionAndThermal
    lateinit var surfaceHost: EmulatorSurfaceHost
    lateinit var inputBridge: EmulatorInputBridge
    lateinit var saveManager: EmulatorSaveStateManager
    lateinit var netplayBridge: EmulatorNetplayBridge
    lateinit var raBridge: EmulatorRaBridge

    fun attachSubsystems(
        sensorListener: SensorEventListener,
        surfaceHost: EmulatorSurfaceHost,
        inputBridge: EmulatorInputBridge,
        saveManager: EmulatorSaveStateManager,
        netplayBridge: EmulatorNetplayBridge,
        raBridge: EmulatorRaBridge,
    ) {
        this.surfaceHost = surfaceHost
        this.inputBridge = inputBridge
        this.saveManager = saveManager
        this.netplayBridge = netplayBridge
        this.raBridge = raBridge
        motionAndThermal = EmulatorMotionAndThermal(activity, sensorListener, isThermalThrottled) { applyCoreConfig() }
    }

    fun showToast(msg: String) {
        activityScope.launch(Dispatchers.Main) {
            statusToastState.value = msg
            delay(1800)
            if (statusToastState.value == msg) statusToastState.value = null
        }
    }

    fun ensureChoreographerRunning() = framePacer.ensureChoreographerRunning()

    fun stopChoreographer() = framePacer.stopChoreographer()

    fun bootNativeCore(rom: RomEntry, freshStart: Boolean = false) {
        romEntry = rom; activeSystem = rom.consoleSystem; isBootCompleted.set(false)
        perGameOverrides = PerGameRuntimeOverrides.load(activity, rom)
        raBridge.seedBootHardcoreState()
        activityScope.launch(Dispatchers.IO) {
            val patchFile = saveManager.materializePatchToCache(rom)
            val cachedRom = saveManager.materializeRomToCache(rom)
            if (cachedRom == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(activity, activity.getString(R.string.toast_rom_read_error), Toast.LENGTH_LONG).show()
                    activity.finish()
                }
                return@launch
            }
            val h = NativeCore.nativeCreate()
            if (h == 0L) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(activity, activity.getString(R.string.toast_core_start_fail), Toast.LENGTH_LONG).show()
                    activity.finish()
                }
                return@launch
            }

            val raActiveHardcore = RetroAchievementsClient.isLoggedIn() && RetroAchievementsClient.isHardcore()
            raBridge.raHardcoreActive.set(raActiveHardcore)
            val outcome = coreLock.withLock {
                nativeHandle = h
                SnesOverlayExtras.activeNativeHandle = h
                EmulatorCoreConfigSync.bootLoadRomLocked(
                    h = h, rom = rom, cachedRom = cachedRom, patchFile = patchFile,
                    activeSystem = activeSystem, raActiveHardcore = raActiveHardcore,
                    isThermalThrottled = isThermalThrottled.get(), saveManager = saveManager,
                    surfaceHost = surfaceHost, compilerModeResolver = compilerModeResolver,
                    onTurboRateChanged = { turboRateHz = it },
                    onCoreNameUpdated = { activeCoreLabelState.value = it }, perGameOverrides = perGameOverrides,
                    onHandleReset = {
                        nativeHandle = 0L
                        SnesOverlayExtras.activeNativeHandle = 0L
                    },
                ).also { res ->
                    if (res.loadedRc == 0) SnesAutoSaveHelper.loadAutoStateOnStartLocked(activity, h, rom, raActiveHardcore, freshStart)
                }
            }
            if (outcome.loadedRc != 0) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(activity, activity.getString(R.string.toast_core_start_fail), Toast.LENGTH_LONG).show()
                    activity.finish()
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                raBridge.raHardcoreActiveState.value = raActiveHardcore
                surfaceHost.videoWidthState.intValue = outcome.videoW
                surfaceHost.videoHeightState.intValue = outcome.videoH
                activeCoreLabelState.value = outcome.coreName
                isBootCompleted.set(true)
                isMsu1ActiveState.value = outcome.msu1Active
            }
            sessionStartMs = System.currentTimeMillis()
            surfaceHost.syncPostProcessConfig()
            startEmulationLoop()
            raBridge.initSessionOnBoot(rom, cachedRom)
        }
    }

    private fun sleepUntilNs(targetNs: Long, thermalThrottle: Boolean) =
        framePacer.sleepUntilNs(targetNs, thermalThrottle)

    private fun awaitPausedIfNeeded(): Boolean {
        if (!isPaused.get() && nativeHandle != 0L) return false
        if (nativeHandle != 0L && surfaceHost.useVulkanState.value && surfaceHost.pendingVkRender.compareAndSet(true, false)) {
            surfaceHost.renderVulkanFrame()
        }
        pauseLock.withLock {
            if (isRunning.get() && (isPaused.get() || nativeHandle == 0L) &&
                !(surfaceHost.useVulkanState.value && surfaceHost.pendingVkRender.get())
            ) {
                runCatching { pauseCondition.await() }
            }
        }
        return true
    }

    fun startEmulationLoop() {
        isRunning.set(true)
        ensureChoreographerRunning()
        emuThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            val opt = SnesPrefs.getEffectiveOptimizationProfile()
            runCatching { NativeCore.nativeSetEmulationThreadTuning(opt != NativeCore.OPT_LITE, true) }
            var nextTickNs = System.nanoTime()
            var frameCounter = 0
            var fpsCount = 0
            var fpsLastMs = System.currentTimeMillis()
            var lastAutoSaveMs = fpsLastMs
            var wasRewinding = false
            var lastSpeedMult = 1.0f
            val whBuf = IntArray(2)
            var lastVideoW = surfaceHost.videoWidthState.intValue
            var lastVideoH = surfaceHost.videoHeightState.intValue
            val realtimeSkipper = EmulatorCoreConfigSync.RealtimeFrameSkipper()
            var ffFrameAccum = 0f
            var rewindStepAccum = 0f

            while (isRunning.get()) {
                if (awaitPausedIfNeeded()) {
                    nextTickNs = System.nanoTime()
                    realtimeSkipper.reset()
                    ffFrameAccum = 0f
                    rewindStepAccum = 0f
                    continue
                }
                val frameWorkStartNs = System.nanoTime()
                val ff = fastForward.get()
                val slow = slowMotion.get() && !ff
                val cfg = SnesPrefs.coreConfigState.value
                val ffUnlimited = ff && isFastForwardUnlimited(cfg.fastForwardMultiplier)
                val ffTargetMult = cfg.fastForwardMultiplier.coerceIn(0.5f, 6.0f)
                val mult = when {
                    !ff -> { ffFrameAccum = 0f; 1 }
                    ffUnlimited -> { ffFrameAccum = 0f; 16 }
                    ffTargetMult < 1.0f -> { ffFrameAccum = 0f; 1 }
                    else -> {
                        ffFrameAccum += ffTargetMult
                        val runNow = ffFrameAccum.toInt().coerceIn(1, 6)
                        ffFrameAccum -= runNow
                        runNow
                    }
                }

                if (rewindHeld.get() && !raBridge.raHardcoreActive.get()) {
                    if (!wasRewinding) {
                        wasRewinding = true
                        rewindStepAccum = 0f
                        NativeCore.nativeSetRewindActive(nativeHandle, true)
                        NativeCore.nativeAudioPause(shouldMuteAudio())
                    }
                    val (rwSteps, nextRwAccum) = computeRewindStepsForTick(rewindStepAccum, cfg.rewindSpeedMultiplier, cfg.rewindInterval)
                    rewindStepAccum = nextRwAccum
                    if (rwSteps > 0 && !stepRewindFramesLocked(rwSteps)) {
                        disableRewindCleanly(showEmptyToast = true)
                        continue
                    }
                    frameCounter++
                    val stepNs = surfaceHost.targetFrameDurationNs
                    val targetNs = nextTickNs + stepNs; val nowNs = System.nanoTime()
                    if (targetNs > nowNs) sleepUntilNs(targetNs.coerceAtMost(nowNs + stepNs), isThermalThrottled.get())
                    nextTickNs = System.nanoTime()
                    continue
                }
                if (wasRewinding) {
                    wasRewinding = false
                    rewindStepAccum = 0f
                    NativeCore.nativeSetRewindActive(nativeHandle, false)
                    NativeCore.nativeAudioPause(shouldMuteAudio())
                }

                val effSpeedMult = when {
                    ffUnlimited -> 16.0f
                    ff -> ffTargetMult
                    slow -> 0.5f
                    else -> 1.0f
                }
                if (effSpeedMult != lastSpeedMult) {
                    lastSpeedMult = effSpeedMult
                    coreLock.withLock { if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, effSpeedMult) }
                }

                val halfPeriod = (30 / turboRateHz.coerceIn(5, 30)).coerceAtLeast(1)
                val turboPulse = ((frameCounter / halfPeriod) % 2) == 0
                val frameVsyncSeq = framePacer.currentVsyncSeq()
                var dimChangedW = 0
                var dimChangedH = 0

                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        inputBridge.pushCombinedKeysForTick(turboPulse)
                        for (i in 0 until mult) NativeCore.nativeRunFrame(nativeHandle)
                        val fpsReported = NativeCore.nativeGetVideoInfo(nativeHandle, whBuf)
                        if (whBuf[0] > 0 && whBuf[1] > 0 && (whBuf[0] != lastVideoW || whBuf[1] != lastVideoH)) {
                            lastVideoW = whBuf[0]
                            lastVideoH = whBuf[1]
                            dimChangedW = whBuf[0]
                            dimChangedH = whBuf[1]
                        }
                        if (frameCounter % 60 == 0 && fpsReported > 0f) {
                            surfaceHost.updateNativeTimingFromFps(fpsReported)
                        }
                    }
                }
                if (dimChangedW > 0 && dimChangedH > 0) {
                    activityScope.launch(Dispatchers.Main) {
                        surfaceHost.videoWidthState.intValue = dimChangedW
                        surfaceHost.videoHeightState.intValue = dimChangedH
                    }
                }

                val skip = cfg.frameSkip.coerceIn(0, 4)
                val thermal = isThermalThrottled.get()
                val skipForRealtime = realtimeSkipper.skipNextFrame && !ff && skip == 0
                if (skipForRealtime) realtimeSkipper.skipNextFrame = false
                val shouldRender = !skipForRealtime && (skip == 0 || (frameCounter % (skip + 1)) == 0)
                val frameGenActive = cfg.frameGenerationEnabled && surfaceHost.displayRefreshHz >= 85f &&
                    !ff && !slow && !thermal && skip == 0 && !skipForRealtime
                if (shouldRender) {
                    surfaceHost.pendingVkRender.set(false)
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    surfaceHost.requestVideoRender()
                } else if (!skipForRealtime && surfaceHost.useVulkanState.value && surfaceHost.pendingVkRender.compareAndSet(true, false)) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    surfaceHost.renderVulkanFrame()
                } else if (!frameGenActive) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                }
                val frameWorkNs = System.nanoTime() - frameWorkStartNs
                realtimeSkipper.recordFrameWork(ff, skip, skipForRealtime, frameWorkNs, surfaceHost.targetFrameDurationNs, opt, thermal)

                frameCounter++
                fpsCount += mult
                val nowMs = System.currentTimeMillis()
                val elapsedMs = nowMs - fpsLastMs
                if (elapsedMs >= 500L) {
                    val measuredFps = ((fpsCount * 1000L) / elapsedMs).toInt().coerceAtLeast(0)
                    mainHandler.post { fpsValueState.intValue = measuredFps }
                    fpsCount = 0
                    fpsLastMs = nowMs
                }
                if (frameCounter % 30 == 0) netplayBridge.refreshStatusThrottled(nativeHandle)
                if (frameCounter % 300 == 0) saveManager.flushSramIfDirty()
                val periodicMin = cfg.periodicAutoSaveMin
                if (periodicMin > 0 && !raBridge.raHardcoreActive.get() && nowMs - lastAutoSaveMs >= periodicMin * 60_000L) {
                    lastAutoSaveMs = nowMs
                    coreLock.withLock { romEntry?.let { SnesAutoSaveHelper.saveAutoStateSilentLocked(activity, nativeHandle, it, raBridge.raHardcoreActive.get()) } }
                }
                nextTickNs = framePacer.paceNextFrame(nextTickNs, ffUnlimited, slow, thermal, frameGenActive, frameVsyncSeq, ff, ffTargetMult)
            }
        }, "StormSnesEmuThread").apply { start() }
    }

    private fun stepRewindFramesLocked(steps: Int): Boolean =
        stepControllerRewindFramesLocked(this, steps)

    fun disableRewindCleanly(showEmptyToast: Boolean = false) =
        disableControllerRewindCleanly(activity, this, activityScope, showEmptyToast)

    fun applyCoreConfig() {
        val rom = romEntry ?: return
        coreLock.withLock { if (nativeHandle != 0L) applyCoreConfigLocked(nativeHandle, rom) }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        surfaceHost.syncPostProcessConfig()
        surfaceHost.requestVideoRender()
    }

    fun applyCoreConfigLocked(h: Long, rom: RomEntry) = EmulatorCoreConfigSync.applyCoreConfigLocked(
        h, activeSystem, raBridge.raHardcoreActive.get(), isThermalThrottled.get(),
        saveManager, surfaceHost, compilerModeResolver, { turboRateHz = it }, { lbl -> mainHandler.post { activeCoreLabelState.value = lbl } },
        PerGameRuntimeOverrides.load(activity, rom).also { perGameOverrides = it },
    )

    fun applyCheats(cheats: List<CheatItem>) {
        if (raBridge.raHardcoreActive.get() || !perGameOverrides.areCheatsEnabled()) {
            coreLock.withLock { if (nativeHandle != 0L) NativeCore.nativeCheatsClear(nativeHandle) }
            if (raBridge.raHardcoreActive.get()) showToast(activity.getString(R.string.ra_hardcore_blocked_cheats))
            return
        }
        coreLock.withLock { if (nativeHandle != 0L) applyCheatsLocked(nativeHandle, cheats) }
    }

    fun applyCheatsLocked(h: Long, cheats: List<CheatItem>) =
        EmulatorCoreConfigSync.applyCheatsLocked(h, cheats)

    fun performRewindStep() {
        if (raBridge.raHardcoreActive.get()) {
            showToast(activity.getString(R.string.ra_hardcore_blocked_rewind))
            return
        }
        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.nativeFlushRewindAudio(nativeHandle)
                when (NativeCore.nativeRewindStep(nativeHandle)) {
                    NativeCore.STORM_ERR_HARDCORE_BLOCKED -> showToast(activity.getString(R.string.ra_hardcore_blocked_rewind))
                    0 -> { saveManager.rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle); surfaceHost.requestVideoRender() }
                    else -> showToast(activity.getString(R.string.toast_rewind_empty))
                }
            }
        }
    }

    fun frameAdvanceStep() {
        if (!isPaused.get()) setPaused(true)
        coreLock.withLock { EmulatorCoreConfigSync.runSingleFrameStepLocked(nativeHandle, surfaceHost) }
        saveManager.livePauseFrameState.value = saveManager.captureLiveFrameBitmap()
        surfaceHost.requestVideoRender()
    }

    fun resetRomLocked() {
        coreLock.withLock {
            val h = nativeHandle
            if (h != 0L) {
                NativeCore.nativeReset(h)
                NativeCore.raReset(h)
            }
        }
        raBridge.resetRaOnCoreReset(clearInCore = false)
        surfaceHost.requestVideoRender()
    }

    fun shouldMuteAudio(): Boolean = SnesPrefs.coreConfigState.value.let { cfg ->
        isPaused.get() || cfg.audioMuted || rewindHeld.get() || (fastForward.get() && cfg.muteAudioOnFastForward)
    }

    fun applyFastForwardState(enabled: Boolean): Float {
        if (enabled && rewindHeld.get()) disableRewindCleanly(showEmptyToast = false)
        fastForward.set(enabled)
        fastForwardActiveState.value = enabled
        if (enabled) slowMotion.set(false)
        val cfg = SnesPrefs.coreConfigState.value
        val mult = (if (enabled) cfg.fastForwardMultiplier else 1.0f).let {
            if (raBridge.raHardcoreActive.get()) it.coerceAtLeast(1.0f) else it
        }
        val nativeMult = when {
            !enabled -> 1.0f
            isFastForwardUnlimited(mult) -> 16.0f
            else -> mult.coerceIn(0.5f, 6.0f)
        }
        coreLock.withLock { if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, nativeMult) }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        return mult
    }

    fun updateFastForwardMultiplier(mult: Float) {
        SnesPrefs.updateCoreConfig { it.copy(fastForwardMultiplier = mult) }
        if (fastForward.get()) {
            applyFastForwardState(true)
        }
    }

    fun toggleSlowMotion() {
        val next = !slowMotion.get()
        slowMotion.set(next)
        if (next) {
            fastForward.set(false)
            fastForwardActiveState.value = false
        }
        val mult = if (next) 0.5f else 1.0f
        coreLock.withLock { if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, mult) }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        showToast(if (next) "0.5x" else "1.0x")
    }

    fun togglePauseMenu() = setPaused(!showPauseMenuState.value)

    fun setPaused(paused: Boolean, keepOverlayBitmap: Boolean = false) {
        if (paused && rewindHeld.get()) disableRewindCleanly(showEmptyToast = false)
        isPaused.set(paused)
        showPauseMenuState.value = paused
        NativeCore.nativeAudioPause(shouldMuteAudio())
        if (paused) {
            stopChoreographer()
            coreLock.withLock {
                if (nativeHandle != 0L) saveManager.rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
            }
            saveManager.livePauseFrameState.value = saveManager.captureLiveFrameBitmap()
            saveManager.flushSramIfDirty()
        } else {
            inputBridge.rebuildFastInputCache()
            if (!keepOverlayBitmap) saveManager.livePauseFrameState.value = null
            pauseLock.withLock { pauseCondition.signalAll() }
            ensureChoreographerRunning()
        }
    }

    fun onDepthModeChanged(dMode: Int) = motionAndThermal.onDepthModeChanged(dMode, isActivityResumed)
    fun onSensorChanged(event: SensorEvent?) = motionAndThermal.onSensorChanged(event, nativeHandle)

    fun onResume() {
        isActivityResumed = true
        inputBridge.rebuildFastInputCache()
        surfaceHost.onResume()
        motionAndThermal.registerThermal()
        raBridge.onResumeSync()
        applyCoreConfig()
        surfaceHost.requestVideoRender()
        if (!showPauseMenuState.value) {
            isPaused.set(false)
            pauseLock.withLock { pauseCondition.signalAll() }
            ensureChoreographerRunning()
            NativeCore.nativeAudioPause(shouldMuteAudio())
        }
        motionAndThermal.registerMotionSensorsIfNeeded()
    }

    fun onPause() {
        isActivityResumed = false
        if (rewindHeld.get()) disableRewindCleanly(showEmptyToast = false)
        isPaused.set(true)
        stopChoreographer()
        inputBridge.clearAllOnPause()
        NativeCore.nativeAudioPause(true)
        saveManager.flushSram()
        SnesAutoSaveHelper.saveAutoStateOnExit(activity, this)
        motionAndThermal.unregisterMotionSensors()
        motionAndThermal.unregisterThermal()
        surfaceHost.onPause()
    }

    fun onStop() = saveManager.flushSram()

    fun onDestroy() {
        stopChoreographer(); isRunning.set(false); isPaused.set(false); surfaceHost.pendingVkRender.set(false)
        pauseLock.withLock { pauseCondition.signalAll() }; framePacer.signalWake()
        val thread = emuThread; emuThread = null; thread?.interrupt()
        SnesAutoSaveHelper.scheduleOffUiTeardown(activity, this, thread, surfaceHost, saveManager, raBridge, inputBridge)
    }
}
