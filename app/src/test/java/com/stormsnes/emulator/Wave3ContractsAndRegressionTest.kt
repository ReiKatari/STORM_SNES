package com.stormsnes.emulator

import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.emulator.overlay.STORM_FF_SPEED_PRESETS
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wave3ContractsAndRegressionTest {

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
    fun allEightFastForwardSpeedsExposedAndSanitized() {
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f), STORM_FF_SPEED_PRESETS)
        assertEquals("0.5x", formatFastForwardSpeedBadge(0.5f, "MAX"))
        assertEquals("MAX", formatFastForwardSpeedBadge(16.0f, "MAX"))
        assertEquals(
            0.5f,
            SnesPrefs.coreConfigState.value.copy(fastForwardMultiplier = 0.5f).fastForwardMultiplier,
            0.01f,
        )
    }

    @Test
    fun audioDspOboeAndJniSafetyContractsHold() {
        val root = resolveRepoRoot()
        val dsp = File(root, "core/src/storm_audio_dsp.cpp").readText(Charsets.UTF_8)
        assertTrue(dsp.contains("0.97f"))
        assertFalse(dsp.contains("mult > 4.0f"))
        val oboe = File(root, "core/jni/storm_oboe_audio.cpp").readText(Charsets.UTF_8)
        assertTrue(oboe.contains("android_audio_poll_xrun_recovery"))
        val va = File(root, "core/jni/storm_snes_jni_video.cpp").readText(Charsets.UTF_8)
        assertTrue(va.contains("android_audio_poll_xrun_recovery"))
        val jni = File(root, "core/jni/storm_snes_jni.cpp").readText(Charsets.UTF_8)
        assertTrue(jni.contains("ExceptionCheck"))
    }

    @Test
    fun snesLocCapAndUiWave3ContractsHold() {
        val root = resolveRepoRoot()
        val actLoc = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt").readLines(Charsets.UTF_8).size
        assertTrue("EmulatorActivity.kt must stay <= 545 LOC (was $actLoc)", actLoc <= 545)
        listOf("ui/emulator", "ui/library", "ui/settings").forEach { relDir ->
            File(root, "app/src/main/java/com/stormsnes/emulator/$relDir")
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name != "LayoutEditorActivity.kt" }
                .forEach { kt ->
                    val n = kt.readLines(Charsets.UTF_8).size
                    assertTrue("${kt.name} exceeds 560 LOC ($n)", n <= 560)
                }
        }
        val updLoc = File(root, "app/src/main/java/com/stormsnes/emulator/update/StormUpdateDialogs.kt").readLines(Charsets.UTF_8).size
        assertTrue("StormUpdateDialogs.kt must stay <= 545 LOC (was $updLoc)", updLoc <= 545)

        val autoSaveHelper = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/SnesAutoSaveHelper.kt").readText(Charsets.UTF_8)
        assertTrue(autoSaveHelper.contains("StormSnesTeardown"))
        assertTrue(autoSaveHelper.contains("autoLoadOnStart"))
        assertTrue(autoSaveHelper.contains("autoSaveOnExit"))
        val dockControls = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadPlatformDockControls.kt").readText(Charsets.UTF_8)
        assertTrue(dockControls.contains("position.coerceIn(0, 3)"))
        val wt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/StormWalkthroughOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(wt.contains("Alignment.TopCenter"))
        assertTrue(wt.contains("BackHandler"))
    }
}
