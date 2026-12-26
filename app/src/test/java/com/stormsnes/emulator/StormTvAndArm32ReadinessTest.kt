package com.stormsnes.emulator

import android.content.res.Configuration
import com.stormsnes.emulator.data.StormAtomicFile
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormFolderPickerLogic
import com.stormsnes.emulator.ui.common.StormPickerMode
import com.stormsnes.emulator.ui.common.StormTvMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StormTvAndArm32ReadinessTest {

    private fun projectRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "app/build.gradle.kts").exists()) cwd else cwd.parentFile ?: cwd
    }

    @Test
    fun stormTvModeEvaluationMatchesAllTvCases() {
        assertTrue(StormTvMode.evaluate(Configuration.UI_MODE_TYPE_TELEVISION, hasLeanback = false, hasTouchscreen = true))
        assertTrue(StormTvMode.evaluate(Configuration.UI_MODE_TYPE_NORMAL, hasLeanback = true, hasTouchscreen = true))
        assertTrue(StormTvMode.evaluate(Configuration.UI_MODE_TYPE_NORMAL, hasLeanback = false, hasTouchscreen = false))
        assertFalse(StormTvMode.evaluate(Configuration.UI_MODE_TYPE_NORMAL, hasLeanback = false, hasTouchscreen = true))
    }

    @Test
    fun fpsCounterIsDisabledByDefaultOnAndroidAndWindows() {
        assertFalse("showFpsCounter must default to false", SnesCoreConfig().showFpsCounter)
        val winModels = File(projectRoot(), "windows/src/models.rs")
        assertTrue("Rust models.rs must exist", winModels.isFile)
        val txt = winModels.readText(Charsets.UTF_8)
        assertTrue("Windows skin3d_enabled must default to false", txt.contains("skin3d_enabled: false"))
    }

    @Test
    fun folderPickerListsAndFiltersDirectoriesAndFilesSafely() {
        val tempRoot = Files.createTempDirectory("storm_snes_tv_picker_test").toFile()
        try {
            val subDir = File(tempRoot, "Games").apply { mkdirs() }
            File(tempRoot, ".hidden").apply { mkdirs() }
            val sfcFile = File(tempRoot, "ChronoTrigger.sfc").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val txtFile = File(tempRoot, "readme.txt").apply { writeText("ignore") }

            val folderItems = StormFolderPickerLogic.listDirectoryChildren(tempRoot, StormPickerMode.FOLDER)
            assertEquals(listOf(subDir), folderItems)

            val fileItems = StormFolderPickerLogic.listDirectoryChildren(
                tempRoot,
                StormPickerMode.FILE,
                allowedExtensions = setOf("sfc", "smc", "msu"),
            )
            assertEquals(listOf(subDir, sfcFile), fileItems)
            assertFalse(fileItems.contains(txtFile))
            assertEquals(tempRoot, StormFolderPickerLogic.resolveParentDir(subDir))
            assertNull(StormFolderPickerLogic.resolveParentDir(File("/sdcard")))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun atomicFileWithCrc32DetectsTamperingAndLeavesNoTmpFile() {
        val tempRoot = Files.createTempDirectory("storm_snes_atomic_test").toFile()
        try {
            val target = File(tempRoot, "slot1.sav")
            val payload = ByteArray(256) { (it * 7 + 13).toByte() }
            assertTrue(StormAtomicFile.writeBytesWithCrc32(target, payload))
            assertFalse(File(tempRoot, "slot1.sav.tmp").exists())

            val loaded = StormAtomicFile.readBytesVerifyCrc32(target)
            assertArrayEquals(payload, loaded)

            val corrupted = target.readBytes().also { it[10] = (it[10].toInt() xor 0x3C).toByte() }
            target.writeBytes(corrupted)
            assertNull("Corrupted CRC32 save must fail closed", StormAtomicFile.readBytesVerifyCrc32(target))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun manifestGradleCmakeAndLocalesContainTvGles2AndArm32Hardening() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.software.leanback"))
        assertTrue(manifest.contains("android.intent.category.LEANBACK_LAUNCHER"))
        assertTrue(manifest.contains("""android:glEsVersion="0x00030000" android:required="false""""))
        assertTrue(manifest.contains("""android:glEsVersion="0x00020000" android:required="true""""))

        val gradle = File(root, "app/build.gradle.kts").readText()
        assertTrue(gradle.contains("arm64-v8a"))
        assertTrue(gradle.contains("armeabi-v7a"))
        assertFalse("x86_64 must be dropped from abiFilters", gradle.contains("\"x86_64\""))
        assertTrue(gradle.contains("ANDROID_ARM_NEON=TRUE"))
        assertTrue(gradle.contains("-fno-semantic-interposition"))
        assertTrue(gradle.contains("-Wl,-Bsymbolic-functions"))

        val cmake = File(root, "core/CMakeLists.txt").readText()
        assertTrue(cmake.contains("-march=armv8-a"))
        assertTrue(cmake.contains("-mtune=cortex-a76"))
        assertTrue(cmake.contains("_FILE_OFFSET_BITS=64"))
        assertTrue(cmake.contains("""CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a""""))

        assertTrue(File(root, "app/src/main/jniLibs/arm64-v8a/liblibrashader.so").exists())
        assertTrue(File(root, "app/src/main/jniLibs/armeabi-v7a/liblibrashader.so").exists())
        assertFalse(File(root, "app/src/main/jniLibs/x86_64").exists())

        val localeDirs = File(root, "app/src/main/res").listFiles { f -> f.isDirectory && f.name.startsWith("values") } ?: emptyArray()
        assertEquals(12, localeDirs.size)
        val expectedKeys = listOf(
            "tv_picker_title_folder", "tv_picker_title_file", "tv_picker_up", "tv_picker_select_folder",
            "tv_picker_system", "tv_picker_permission_hint", "tv_picker_empty_hint", "tv_picker_no_saf",
        )
        localeDirs.forEach { dir ->
            val v280 = File(dir, "strings_v280.xml")
            assertTrue("${dir.name}/strings_v280.xml missing", v280.isFile)
            val txt = v280.readText()
            expectedKeys.forEach { k -> assertTrue("${dir.name}/strings_v280.xml missing $k", txt.contains("name=\"$k\"")) }
        }
    }

    @Test
    fun newAndTvWiredKotlinFilesConformToLocBangAndDashRules() {
        val root = projectRoot()
        val inspectedRelPaths = listOf(
            "app/src/main/java/com/stormsnes/emulator/data/StormAtomicFile.kt",
            "app/src/main/java/com/stormsnes/emulator/vulkandriver/VulkanDriverSafeProbe.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/common/StormTvNavigation.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/common/StormFolderPickerDialog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/library/LibraryTvSupport.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/library/MainActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorTvSupport.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/sgw/StormGamesWorldActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/romdetails/RomDetailsActivity.kt",
        )
        val forbiddenDashes = setOf('\u2012', '\u2013', '\u2014', '\u2015')
        for (rel in inspectedRelPaths) {
            val f = File(root, rel)
            assertTrue("Missing $rel", f.exists())
            val lines = f.readLines()
            assertTrue("$rel exceeds 680 LOC (${lines.size})", lines.size <= 680)
            val txt = lines.joinToString("\n")
            val bangOp = "!" + "!"
            assertFalse("$rel must contain zero $bangOp", txt.contains(bangOp))
            assertFalse("$rel must contain zero forbidden dashes", txt.any { it in forbiddenDashes })
        }
    }
}
