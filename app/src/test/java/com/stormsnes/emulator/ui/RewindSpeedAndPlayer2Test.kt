package com.stormsnes.emulator.ui

import android.view.KeyEvent
import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.ui.emulator.EmulatorInputBridge
import com.stormsnes.emulator.ui.emulator.overlay.STORM_RW_SPEED_PRESETS
import com.stormsnes.emulator.ui.emulator.overlay.VIS_1P
import com.stormsnes.emulator.ui.emulator.overlay.VIS_COIN
import com.stormsnes.emulator.ui.emulator.overlay.VIS_SELECT
import com.stormsnes.emulator.ui.emulator.overlay.VIS_SPECIAL
import com.stormsnes.emulator.ui.emulator.overlay.VIS_START
import com.stormsnes.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormsnes.emulator.ui.emulator.overlay.computeRewindStepsForTick
import com.stormsnes.emulator.ui.emulator.overlay.formatRewindSpeedBadge
import com.stormsnes.emulator.ui.emulator.overlay.nearestRewindPresetIndex
import com.stormsnes.emulator.ui.emulator.overlay.resolvePillHitAt
import com.stormsnes.emulator.ui.emulator.overlay.resolvePlatformLayoutMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File

class RewindSpeedAndPlayer2Test {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "app/build.gradle.kts").isFile && File(dir, "core/CMakeLists.txt").isFile) {
                return dir
            }
            dir = dir.parentFile ?: return@repeat
        }
        return File("""F:\STORM SNES""")
    }

    @Test
    fun rewindSpeedAccumulatorStepsAcrossAllPresets() {
        assertEquals(listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f), STORM_RW_SPEED_PRESETS)
        assertEquals("0.5x", formatRewindSpeedBadge(0.5f))
        assertEquals("1x", formatRewindSpeedBadge(1.0f))
        assertEquals("1.5x", formatRewindSpeedBadge(1.5f))
        assertEquals("2x", formatRewindSpeedBadge(2.0f))
        assertEquals("3x", formatRewindSpeedBadge(3.0f))
        assertEquals("4x", formatRewindSpeedBadge(4.0f))
        assertEquals(0, nearestRewindPresetIndex(0.2f))
        assertEquals(5, nearestRewindPresetIndex(9.0f))

        val expectedTotals = mapOf(
            0.5f to 5,
            1.0f to 10,
            1.5f to 15,
            2.0f to 20,
            3.0f to 30,
            4.0f to 40,
        )
        for ((speed, expectedSteps) in expectedTotals) {
            var accum = 0f
            var total = 0
            repeat(10) {
                val (steps, nextAccum) = computeRewindStepsForTick(accum, speed)
                total += steps
                accum = nextAccum
            }
            assertEquals("Total rewind steps over 10 ticks at ${speed}x", expectedSteps, total)
            assertEquals(0f, accum, 0.001f)
        }
    }

    @Test
    fun player2RoutingAndSimultaneousSlotMasksWork() {
        val p1 = EmulatorInputBridge.buildFastInputTable(slot = 0) { act ->
            when (act) {
                PhysicalAction.A -> KeyEvent.KEYCODE_BUTTON_A
                PhysicalAction.B -> KeyEvent.KEYCODE_BUTTON_B
                PhysicalAction.REWIND -> KeyEvent.KEYCODE_BUTTON_L2
                else -> 0
            }
        }
        val p2 = EmulatorInputBridge.buildFastInputTable(slot = 1) { act ->
            when (act) {
                PhysicalAction.A -> KeyEvent.KEYCODE_BUTTON_X
                PhysicalAction.START -> KeyEvent.KEYCODE_BUTTON_START
                PhysicalAction.REWIND -> KeyEvent.KEYCODE_BUTTON_R2
                else -> 0
            }
        }
        assertEquals(NativeCore.KEY_A, p1.keyMasks[KeyEvent.KEYCODE_BUTTON_A])
        assertEquals(NativeCore.KEY_B, p1.keyMasks[KeyEvent.KEYCODE_BUTTON_B])
        assertEquals(NativeCore.KEY_A, p2.keyMasks[KeyEvent.KEYCODE_BUTTON_X])
        assertEquals(NativeCore.KEY_START, p2.keyMasks[KeyEvent.KEYCODE_BUTTON_START])
        assertTrue("Slot 0 owns REWIND hotkey", p1.hotkeyActions.containsKey(KeyEvent.KEYCODE_BUTTON_L2))
        assertFalse("Slot 1 must ignore non-gameplay hotkeys", p2.hotkeyActions.containsKey(KeyEvent.KEYCODE_BUTTON_R2))

        val root = resolveRepoRoot()
        val bridgeKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorInputBridge.kt")
            .readText(Charsets.UTF_8)
        val ctrlKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorController.kt")
            .readText(Charsets.UTF_8)
        assertTrue("EmulatorInputBridge must route P2 via NativeCore.nativeSetPlayerKeys", bridgeKt.contains("NativeCore.nativeSetPlayerKeys("))
        assertTrue("EmulatorInputBridge must lock touch overlay to Port 0", bridgeKt.contains("val vTouchKey = if (s == 0) touchKeyMask.get() else 0"))
        assertTrue("EmulatorController must route P1/P2 via pushCombinedKeysForTick", ctrlKt.contains("inputBridge.pushCombinedKeysForTick("))
    }

    @Test
    fun perPlatformOverlayLayoutsIncludeOriginalAndNssSatellaviewSufamiButtons() {
        fun pillRect(cx: Float, cy: Float, w: Float, h: Float) =
            Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        fun overlaps(a: Rect, b: Rect) =
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

        for (sys in ConsoleSystem.entries) {
            val profile = SnesPrefs.defaultOverlayFor(sys)
            val meta = resolvePlatformLayoutMeta(sys, profile)
            assertTrue("$sys must show SELECT", meta.showSelectButton)
            assertTrue("$sys must show START", meta.showStartButton)
            assertTrue("$sys must show L/R shoulders", meta.showPlatActions)
            if (sys == ConsoleSystem.NSS) assertTrue(meta.showNssPills)
            if (sys == ConsoleSystem.SATELLAVIEW || sys == ConsoleSystem.SUFAMI_TURBO) assertTrue(meta.showSpecialPill)

            for ((w, h) in listOf(1080f to 2400f, 2400f to 1080f)) {
                val r = computeOverlayControlRects(w, h, sys, profile, densityPx = 3.0f)
                val selectHit = resolvePillHitAt(r.selectCenter, r, meta)
                assertEquals(NativeCore.KEY_SELECT, selectHit.coreMask)
                assertEquals(VIS_SELECT, selectHit.visualBit)

                val startHit = resolvePillHitAt(r.startCenter, r, meta)
                assertEquals(NativeCore.KEY_START, startHit.coreMask)
                assertEquals(VIS_START, startHit.visualBit)

                if (meta.showSpecialPill) {
                    val specHit = resolvePillHitAt(r.specialCenter, r, meta)
                    assertEquals(NativeCore.KEY_SELECT or NativeCore.KEY_START, specHit.coreMask)
                    assertEquals(VIS_SPECIAL, specHit.visualBit)
                }
                if (meta.showNssPills) {
                    val coinRect = pillRect(r.nssCoinCenter.x, r.nssCoinCenter.y, r.nssCoinW, r.nssCoinH)
                    val p1Rect = pillRect(r.nss1pCenter.x, r.nss1pCenter.y, r.nss1pW, r.nss1pH)
                    val selRect = pillRect(r.selectCenter.x, r.selectCenter.y, r.selectW, r.selectH)
                    val staRect = pillRect(r.startCenter.x, r.startCenter.y, r.startW, r.startH)
                    assertFalse("NSS COIN and 1P must not overlap ($w x $h)", overlaps(coinRect, p1Rect))
                    assertFalse("NSS COIN and SELECT must not overlap ($w x $h)", overlaps(coinRect, selRect))
                    assertFalse("NSS 1P and SELECT must not overlap ($w x $h)", overlaps(p1Rect, selRect))
                    assertFalse("NSS 1P and START must not overlap ($w x $h)", overlaps(p1Rect, staRect))
                    assertEquals(VIS_COIN, resolvePillHitAt(r.nssCoinCenter, r, meta).visualBit)
                    assertEquals(VIS_1P, resolvePillHitAt(r.nss1pCenter, r, meta).visualBit)
                }
            }
        }

        val root = resolveRepoRoot()
        val dockControls = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadPlatformDockControls.kt")
            .readText(Charsets.UTF_8)
        assertTrue("NSS 2P pill must map to KEY_NSS_2P", dockControls.contains("NativeCore.KEY_NSS_2P"))
        assertTrue("NSS SRV pill must map to KEY_NSS_SERVICE", dockControls.contains("NativeCore.KEY_NSS_SERVICE"))
    }
}
