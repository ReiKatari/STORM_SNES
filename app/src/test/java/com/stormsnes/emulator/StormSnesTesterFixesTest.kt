package com.stormsnes.emulator

import com.stormsnes.emulator.ui.emulator.overlay.SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS
import com.stormsnes.emulator.ui.emulator.overlay.computeRewindStepsForTick
import com.stormsnes.emulator.vulkandriver.InstalledVulkanDriver
import com.stormsnes.emulator.vulkandriver.VulkanDriverManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StormSnesTesterFixesTest {

    @Test
    fun rewindSpeedScalesByRewindIntervalAndSupportsSlowHalfX() {
        var accum = 0f
        var stepsAt1xInt2 = 0
        repeat(60) {
            val (s, next) = computeRewindStepsForTick(accum, 1.0f, rewindInterval = 2)
            stepsAt1xInt2 += s
            accum = next
        }
        assertEquals("1.0x calibrated rewind with interval=2 must pop 15 snapshots/60 ticks", 15, stepsAt1xInt2)

        accum = 0f
        var stepsAtHalfXInt1 = 0
        repeat(60) {
            val (s, next) = computeRewindStepsForTick(accum, 0.5f, rewindInterval = 1)
            stepsAtHalfXInt1 += s
            accum = next
        }
        assertEquals("0.5x calibrated precision rewind with interval=1 must pop 12 snapshots/60 ticks (2.5x slower)", 12, stepsAtHalfXInt1)
        assertTrue("Double-tap radial window must be >= 420ms", SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS >= 420L)
    }

    @Test
    fun customVulkanDriverMetadataSurvivesRestartAndEnrichesFromDisk() {
        val tmpDir = Files.createTempDirectory("snes_vk_meta_test").toFile()
        try {
            val soFile = File(tmpDir, "libvulkan_mali.so").apply { writeBytes(ByteArray(32)) }
            File(tmpDir, "meta.json").writeText(
                """{"name":"MaliSX2 Driver","driverVersion":"2.4.1","author":"K11MCH1","description":"Mali Vulkan driver"}""",
                Charsets.UTF_8,
            )
            val resolved = VulkanDriverManager.findInstalledDriverByPath(soFile.absolutePath, emptyList())
            assertNotNull(resolved)
            val label = resolved?.formattedDetailedLabel().orEmpty()
            assertTrue("Expected version in label: $label", label.contains("2.4.1"))
            assertTrue("Expected author in label: $label", label.contains("K11MCH1"))

            val bare = InstalledVulkanDriver(
                id = "mali1",
                driverDir = tmpDir.absolutePath,
                soPath = soFile.absolutePath,
                soFileName = soFile.name,
                displayName = "MaliSX2",
                driverVersion = null,
                author = null,
            )
            val enriched = VulkanDriverManager.enrichDriverFromDisk(bare)
            assertEquals("2.4.1", enriched.driverVersion)
            assertEquals("K11MCH1", enriched.author)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun staticGuardsForThermalRaPingHardcoreAndGamepadDialogs() {
        val root = File(System.getProperty("user.dir") ?: ".").let {
            if (File(it, "app/src/main").isDirectory) it else it.parentFile
        }
        val raBridge = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorRaBridge.kt").readText()
        assertTrue("onResumeSync must guard against boot race", raBridge.contains("controller.isBootCompleted.get()"))
        assertTrue("raPingJob must catch network/IPC exceptions", raBridge.contains("sendPing") && raBridge.contains("runCatching"))

        val thermal = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorMotionAndThermal.kt").readText()
        assertTrue("Thermal listener must post to mainHandler", thermal.contains("mainHandler.post"))

        val adpf = File(root, "core/jni/storm_adpf.cpp").readText()
        assertTrue("ADPF report must be throttled", adpf.contains("tl_report_div"))

        val tvNav = File(root, "app/src/main/java/com/stormsnes/emulator/ui/common/StormTvNavigation.kt").readText()
        assertTrue("Dialog gamepad callback must exist", tvNav.contains("StormDialogGamepadInputEffect"))
        assertTrue("Gamepad TextField modifier must exist", tvNav.contains("fun Modifier.stormGamepadTextField"))
    }
}
