package com.stormsnes.emulator.ui

import android.view.KeyEvent
import android.view.MotionEvent
import com.stormsnes.emulator.model.GamepadAxisBinding
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.ui.emulator.EmulatorInputBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File

class GamepadHotkeyAndBackTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "app/build.gradle.kts").isFile) return dir
            dir = dir.parentFile ?: return@repeat
        }
        return File("""F:\STORM SNES""")
    }

    @Test
    fun axisBindingEncodingAndBaselineDeltaCaptureWorkForTriggersAndSticks() {
        val rsRight = GamepadAxisBinding.encode(MotionEvent.AXIS_Z, true)
        assertTrue(GamepadAxisBinding.isAxis(rsRight))
        assertEquals(MotionEvent.AXIS_Z, GamepadAxisBinding.axisCode(rsRight))
        assertTrue(GamepadAxisBinding.isPositive(rsRight))
        assertEquals("RS ->", GamepadAxisBinding.formatAxisChip(rsRight))

        val lt = GamepadAxisBinding.encode(MotionEvent.AXIS_LTRIGGER, true)
        assertEquals("LT", GamepadAxisBinding.formatAxisChip(lt))

        // Controller whose LTRIGGER rests at -1.0f must not misfire on first ACTION_MOVE
        GamepadAxisBinding.resetCaptureBaselines()
        val resting = mapOf(
            MotionEvent.AXIS_Z to 0.02f,
            MotionEvent.AXIS_LTRIGGER to -1.0f,
            MotionEvent.AXIS_RTRIGGER to -1.0f,
        )
        assertNull(GamepadAxisBinding.detectCapturedAxis(deviceId = 7, axisValues = resting, threshold = 0.50f))

        // Small jitter (< 0.50f delta) must not trigger
        val smallJitter = mapOf(
            MotionEvent.AXIS_Z to 0.25f,
            MotionEvent.AXIS_LTRIGGER to -0.60f,
        )
        assertNull(GamepadAxisBinding.detectCapturedAxis(deviceId = 7, axisValues = smallJitter, threshold = 0.50f))

        // Deflecting Right Stick Right by >= 0.50f captures AXIS_Z +
        val deflectRsRight = mapOf(
            MotionEvent.AXIS_Z to 0.65f,
            MotionEvent.AXIS_LTRIGGER to -1.0f,
        )
        assertEquals(rsRight, GamepadAxisBinding.detectCapturedAxis(deviceId = 7, axisValues = deflectRsRight, threshold = 0.50f))

        // Resetting baselines allows capturing trigger from -1.0f -> -0.35f (delta = +0.65f >= 0.50f)
        GamepadAxisBinding.resetCaptureBaselines()
        assertNull(GamepadAxisBinding.detectCapturedAxis(deviceId = 7, axisValues = resting, threshold = 0.50f))
        val pressLt = mapOf(
            MotionEvent.AXIS_Z to 0.0f,
            MotionEvent.AXIS_LTRIGGER to -0.35f,
        )
        assertEquals(lt, GamepadAxisBinding.detectCapturedAxis(deviceId = 7, axisValues = pressLt, threshold = 0.50f))
    }

    @Test
    fun axisHysteresisEdgeLatchNormalizedTriggerAndHoldRewindWorkAcrossAllHotkeys() {
        assertEquals(0.0f, GamepadAxisBinding.normalizeAxisValue(MotionEvent.AXIS_LTRIGGER, -1.0f, -1.0f, 1.0f), 0.001f)
        assertEquals(0.5f, GamepadAxisBinding.normalizeAxisValue(MotionEvent.AXIS_LTRIGGER, 0.0f, -1.0f, 1.0f), 0.001f)
        assertEquals(1.0f, GamepadAxisBinding.normalizeAxisValue(MotionEvent.AXIS_LTRIGGER, 1.0f, -1.0f, 1.0f), 0.001f)

        val table = EmulatorInputBridge.buildFastInputTable(slot = 0) { act ->
            when (act) {
                PhysicalAction.REWIND -> GamepadAxisBinding.encode(MotionEvent.AXIS_Z, true)
                PhysicalAction.HOLD_FAST_FORWARD -> GamepadAxisBinding.encode(MotionEvent.AXIS_LTRIGGER, true)
                PhysicalAction.QUICK_SAVE -> GamepadAxisBinding.encode(MotionEvent.AXIS_RZ, false)
                else -> 0
            }
        }
        val activeHotkeys = BooleanArray(PhysicalAction.entries.size)
        val events = ArrayList<Pair<PhysicalAction, Boolean>>()
        var rewindHeld = false

        fun step(z: Float, ltNorm: Float, rz: Float) {
            EmulatorInputBridge.evaluateAxisBindings(
                table = table,
                slotHotkeys = activeHotkeys,
                axisValueProvider = { axis ->
                    when (axis) {
                        MotionEvent.AXIS_Z -> z
                        MotionEvent.AXIS_LTRIGGER -> ltNorm
                        MotionEvent.AXIS_RZ -> rz
                        else -> 0f
                    }
                },
                onHotkeyChanged = { act, pressed ->
                    events.add(act to pressed)
                    if (act == PhysicalAction.REWIND) rewindHeld = pressed
                },
            )
        }

        step(0.10f, 0.0f, 0.0f)
        assertTrue(events.isEmpty())
        assertFalse(rewindHeld)

        // Activate at >= 0.45f
        step(0.50f, 0.0f, 0.0f)
        assertEquals(listOf(PhysicalAction.REWIND to true), events)
        assertTrue(rewindHeld)

        // Hold with minor jitter at 0.35f (>= 0.30f release threshold): must stay held with zero extra events
        events.clear()
        step(0.35f, 0.0f, 0.0f)
        assertTrue(events.isEmpty())
        assertTrue(rewindHeld)

        // Release below 0.30f -> emits false once
        step(0.25f, 0.46f, -0.50f)
        assertFalse(rewindHeld)
        assertEquals(
            listOf(
                PhysicalAction.REWIND to false,
                PhysicalAction.HOLD_FAST_FORWARD to true,
                PhysicalAction.QUICK_SAVE to true,
            ),
            events,
        )
    }

    @Test
    fun multiPlayerPortTablesRemainIndependentAndIgnoreNonP1Hotkeys() {
        val p1 = EmulatorInputBridge.buildFastInputTable(slot = 0) { act ->
            when (act) {
                PhysicalAction.A -> KeyEvent.KEYCODE_BUTTON_A
                PhysicalAction.REWIND -> GamepadAxisBinding.encode(MotionEvent.AXIS_Z, true)
                else -> 0
            }
        }
        val p2 = EmulatorInputBridge.buildFastInputTable(slot = 1) { act ->
            when (act) {
                PhysicalAction.A -> KeyEvent.KEYCODE_BUTTON_X
                PhysicalAction.REWIND -> GamepadAxisBinding.encode(MotionEvent.AXIS_Z, true)
                else -> 0
            }
        }
        assertEquals(NativeCore.KEY_A, p1.keyMasks[KeyEvent.KEYCODE_BUTTON_A])
        assertNull(p1.keyMasks[KeyEvent.KEYCODE_BUTTON_X])
        assertEquals(NativeCore.KEY_A, p2.keyMasks[KeyEvent.KEYCODE_BUTTON_X])
        assertNull(p2.keyMasks[KeyEvent.KEYCODE_BUTTON_A])
        assertTrue(p1.axisActionOrdinals.contains(PhysicalAction.REWIND.ordinal))
        assertFalse(p2.axisActionOrdinals.contains(PhysicalAction.REWIND.ordinal))
    }

    @Test
    fun emulatorAndSettingsActivitiesEnforceBackPauseAndImmediateCacheRefresh() {
        val repoRoot = resolveRepoRoot()
        val emuKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("onBackPressedDispatcher.addCallback("))
        assertTrue(emuKt.contains("handleSystemBackPressed()"))
        assertTrue(emuKt.contains("inputBridge.rebuildFastInputCache()"))
        assertTrue(emuKt.contains("inputBridge.onGenericMotionEvent(event)"))

        val settingsKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt").readText(Charsets.UTF_8)
        assertTrue(settingsKt.contains("GamepadAxisBinding.resetCaptureBaselines()"))
        assertTrue(settingsKt.contains("GamepadAxisBinding.detectCapturedAxis("))
        assertNotNull(PhysicalAction.entries.firstOrNull { it == PhysicalAction.PAUSE_TOGGLE })
    }
}
