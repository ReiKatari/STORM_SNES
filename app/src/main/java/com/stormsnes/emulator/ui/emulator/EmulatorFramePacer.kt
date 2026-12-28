package com.stormsnes.emulator.ui.emulator

import android.app.Activity
import android.view.Choreographer
import ru.stormgames.snes.NativeCore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Owns Choreographer VSync synchronization and frame-rate pacing for the emulation thread.
 */
internal class EmulatorFramePacer(
    private val activity: Activity,
    private val isRunning: AtomicBoolean,
    private val isPaused: AtomicBoolean,
    private val fastForward: AtomicBoolean,
    private val isActivityResumedProvider: () -> Boolean,
    private val surfaceHostProvider: () -> EmulatorSurfaceHost,
) {
    private val vsyncLock = ReentrantLock()
    private val vsyncCondition = vsyncLock.newCondition()
    private val vsyncSeq = AtomicLong(0L)
    private val lastVsyncNs = AtomicLong(0L)
    @Volatile private var choreographerActive = false

    private val vsyncCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            lastVsyncNs.set(frameTimeNanos)
            vsyncSeq.incrementAndGet()
            vsyncLock.withLock { vsyncCondition.signalAll() }
            if (choreographerActive && isRunning.get() && !isPaused.get()) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                choreographerActive = false
            }
        }
    }

    fun currentVsyncSeq(): Long = vsyncSeq.get()

    fun ensureChoreographerRunning() {
        if (choreographerActive || !isActivityResumedProvider() || !isRunning.get() || isPaused.get()) return
        activity.runOnUiThread {
            if (!choreographerActive && isActivityResumedProvider() && isRunning.get() && !isPaused.get()) {
                choreographerActive = true
                Choreographer.getInstance().postFrameCallback(vsyncCallback)
            }
        }
    }

    fun stopChoreographer() {
        choreographerActive = false
        activity.runOnUiThread { runCatching { Choreographer.getInstance().removeFrameCallback(vsyncCallback) } }
    }

    fun signalWake() {
        vsyncLock.withLock { vsyncCondition.signalAll() }
    }

    fun sleepUntilNs(targetNs: Long, thermalThrottle: Boolean) =
        EmulatorCoreConfigSync.sleepUntilNs(targetNs, thermalThrottle, isRunning, isPaused)

    private fun awaitNextChoreographerVsync(prevSeq: Long) {
        ensureChoreographerRunning()
        vsyncLock.withLock {
            val deadlineNs = System.nanoTime() + 22_000_000L
            while (isRunning.get() && !isPaused.get() && vsyncSeq.get() == prevSeq) {
                val rem = deadlineNs - System.nanoTime()
                if (rem <= 0L) break
                runCatching { vsyncCondition.await(rem, TimeUnit.NANOSECONDS) }
            }
        }
    }

    fun paceNextFrame(
        prevTickNs: Long,
        ffUnlimited: Boolean,
        slow: Boolean,
        thermalThrottle: Boolean,
        frameGenActive: Boolean,
        frameVsyncSeq: Long,
        ffActive: Boolean = false,
        ffSpeedMult: Float = 1.0f,
    ): Long {
        if (ffUnlimited) {
            NativeCore.nativeSetFrameGenAlpha(0.0f)
            return System.nanoTime()
        }
        val surfaceHost = surfaceHostProvider()
        val baseStepNs = surfaceHost.targetFrameDurationNs
        val isSlowStep = slow || (ffActive && ffSpeedMult < 0.99f)
        val stepNs = if (isSlowStep) (baseStepNs.toDouble() / (if (ffActive) ffSpeedMult.coerceIn(0.25f, 0.99f) else 0.5f)).toLong() else baseStepNs
        val resumed = isActivityResumedProvider()
        if (!ffActive && !surfaceHost.useVulkanState.value && !slow && !thermalThrottle && !frameGenActive && surfaceHost.displayRefreshHz in 58f..62f &&
            stepNs in 16_000_000L..17_500_000L && resumed
        ) {
            awaitNextChoreographerVsync(frameVsyncSeq)
            val vblankNs = lastVsyncNs.get()
            return if (vblankNs > 0L) vblankNs else System.nanoTime()
        }
        val nextTickNs = EmulatorCoreConfigSync.computePacedTickNs(prevTickNs, stepNs, lastVsyncNs.get(), resumed)
        val rem = nextTickNs - System.nanoTime()
        if (rem > 0L) {
            if (frameGenActive) {
                sleepUntilNs(nextTickNs - (stepNs / 2L), thermalThrottle)
                if (isRunning.get() && !isPaused.get() && !fastForward.get()) {
                    NativeCore.nativeSetFrameGenAlpha(0.5f)
                    surfaceHost.requestVideoRender()
                }
            }
            sleepUntilNs(nextTickNs, thermalThrottle)
        }
        return nextTickNs
    }
}
