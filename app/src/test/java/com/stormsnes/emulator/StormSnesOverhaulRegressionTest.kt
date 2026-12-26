package com.stormsnes.emulator

import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.emulator.overlay.PlayfieldLayoutSolver
import com.stormsnes.emulator.ui.emulator.overlay.ResolvedControlRects
import com.stormsnes.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StormSnesOverhaulRegressionTest {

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

    private fun collectBoxes(
        system: ConsoleSystem,
        profile: SystemOverlayProfile,
        r: ResolvedControlRects,
    ): List<Pair<String, Rect>> {
        val out = mutableListOf<Pair<String, Rect>>()
        fun circleBox(cx: Float, cy: Float, rad: Float) = Rect(cx - rad, cy - rad, cx + rad, cy + rad)
        fun pillBox(cx: Float, cy: Float, w: Float, h: Float) = Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        if (profile.showDpad) out += "DPAD" to circleBox(r.dpadCenter.x, r.dpadCenter.y, r.dpadRadius)
        if (profile.showABButtons) {
            out += "A" to circleBox(r.btnACenter.x, r.btnACenter.y, r.btnARadius)
            out += "B" to circleBox(r.btnBCenter.x, r.btnBCenter.y, r.btnBRadius)
            out += "X" to circleBox(r.btnXCenter.x, r.btnXCenter.y, r.btnXRadius)
            out += "Y" to circleBox(r.btnYCenter.x, r.btnYCenter.y, r.btnYRadius)
        }
        if (profile.showTurboButtons) {
            out += "TA" to circleBox(r.turboACenter.x, r.turboACenter.y, r.turboARadius)
            out += "TB" to circleBox(r.turboBCenter.x, r.turboBCenter.y, r.turboBRadius)
        }
        if (profile.showStartSelect) {
            out += "SELECT" to pillBox(r.selectCenter.x, r.selectCenter.y, r.selectW, r.selectH)
            out += "START" to pillBox(r.startCenter.x, r.startCenter.y, r.startW, r.startH)
        }
        if (profile.showShoulders) {
            out += "L" to pillBox(r.shoulderLCenter.x, r.shoulderLCenter.y, r.shoulderLW, r.shoulderLH)
            out += "R" to pillBox(r.shoulderRCenter.x, r.shoulderRCenter.y, r.shoulderRW, r.shoulderRH)
        }
        if (system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO) {
            out += "SPECIAL" to pillBox(r.specialCenter.x, r.specialCenter.y, r.specialW, r.specialH)
        }
        if (system == ConsoleSystem.NSS) {
            out += "COIN" to pillBox(r.nssCoinCenter.x, r.nssCoinCenter.y, r.nssCoinW, r.nssCoinH)
            out += "1P" to pillBox(r.nss1pCenter.x, r.nss1pCenter.y, r.nss1pW, r.nss1pH)
        }
        if (profile.showMenuBtn) out += "MENU" to circleBox(r.menuCenter.x, r.menuCenter.y, r.menuRadius)
        if (profile.showRewindBtn) out += "REWIND" to circleBox(r.rewindCenter.x, r.rewindCenter.y, r.rewindRadius)
        if (profile.showFastForwardBtn) out += "FF" to circleBox(r.fastForwardCenter.x, r.fastForwardCenter.y, r.fastForwardRadius)
        if (profile.showQuickSaveBtn) out += "QSAVE" to circleBox(r.quickSaveCenter.x, r.quickSaveCenter.y, r.quickSaveRadius)
        if (profile.showQuickLoadBtn) out += "QLOAD" to circleBox(r.quickLoadCenter.x, r.quickLoadCenter.y, r.quickLoadRadius)
        if (profile.showScreenshotBtn) out += "SHOT" to circleBox(r.screenshotCenter.x, r.screenshotCenter.y, r.screenshotRadius)
        return out
    }

    private fun rectsOverlap(a: Rect, b: Rect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun snes005_053_zeroLegacyHandheldFontsShadersAndIdentifiersInMain() {
        val repoRoot = resolveRepoRoot()
        val mainDir = File(repoRoot, "app/src/main")
        val forbiddenTextExts = setOf("kt", "java", "xml", "slang", "slangp", "glsl", "txt", "json")
        val legacyShaderRegex = Regex("""(gba-color-ags101|lcd-3ds|lcd-gba-grid|saturn-)""")
        val legacyTokenRegex = Regex("""(fusion_pixel_|240x160|AGS-101|GbcaPrefs)""")

        mainDir.walkTopDown().filter { it.isFile }.forEach { f ->
            val name = f.name
            assertFalse("Forbidden font asset $name", name.startsWith("fusion_pixel_") && name.endsWith(".ttf"))
            assertFalse("Forbidden non-SNES shader asset $name", legacyShaderRegex.containsMatchIn(name))
            if (f.extension.lowercase() in forbiddenTextExts) {
                val txt = f.readText(Charsets.UTF_8)
                assertFalse("Forbidden non-SNES shader ref in ${f.relativeTo(repoRoot)}", legacyShaderRegex.containsMatchIn(txt))
                assertFalse("Forbidden legacy token in ${f.relativeTo(repoRoot)}", legacyTokenRegex.containsMatchIn(txt))
            }
        }
    }

    @Test
    fun snes008_buildGradleAndBaselineProfileContracts() {
        val repoRoot = resolveRepoRoot()
        val gradle = File(repoRoot, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradle.contains("checkReleaseBuilds = true"))
        assertTrue(gradle.contains("abortOnError = true"))
        assertTrue(gradle.contains("useLegacyPackaging = false"))
        assertTrue(gradle.contains("versionName = \"1.4.23\""))
        assertTrue(gradle.contains("versionCode = 163"))
        val cargoToml = File(repoRoot, "windows/Cargo.toml").readText(Charsets.UTF_8)
        assertTrue(cargoToml.contains("version = \"1.4.23\""))

        val baselineProf = File(repoRoot, "app/src/main/baseline-prof.txt")
        assertTrue("baseline-prof.txt must exist", baselineProf.isFile && baselineProf.length() > 0L)
    }

    @Test
    fun snes012_msu1CompanionsExcludedFromRomListAndNativeApiWired() {
        val repoRoot = resolveRepoRoot()
        val romRepo = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/data/RomRepository.kt").readText(Charsets.UTF_8)
        assertTrue("RomRepository must exclude .msu/.pcm companion files", romRepo.contains(".msu") && romRepo.contains(".pcm"))
        assertFalse("SUPPORTED_ROM_EXTENSIONS must not treat .pcm as ROM", romRepo.contains("\"pcm\""))

        val nativeCore = File(repoRoot, "app/src/main/java/ru/stormgames/snes/NativeCore.kt").readText(Charsets.UTF_8)
        assertTrue(nativeCore.contains("external fun nativeIsMsu1Active("))
        assertTrue(nativeCore.contains("external fun nativeSetMsu1Volume("))

        val syncKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorCoreConfigSync.kt").readText(Charsets.UTF_8)
        assertTrue("EmulatorCoreConfigSync must wire nativeIsMsu1Active", syncKt.contains("NativeCore.nativeIsMsu1Active("))
        assertTrue("EmulatorCoreConfigSync must wire nativeSetMsu1Volume", syncKt.contains("NativeCore.nativeSetMsu1Volume("))
    }

    @Test
    fun snes015_084_zeroSgbRomsAndAll11SnesBiosAssetsAndPrefsApiWired() {
        val repoRoot = resolveRepoRoot()
        val mainDir = File(repoRoot, "app/src/main")
        mainDir.walkTopDown().filter { it.isFile }.forEach { f ->
            assertFalse("SGB1.sfc must not exist", f.name.equals("SGB1.sfc", ignoreCase = true))
            assertFalse("SGB2.sfc must not exist", f.name.equals("SGB2.sfc", ignoreCase = true))
            if (f.extension.lowercase() in setOf("kt", "xml")) {
                val txt = f.readText(Charsets.UTF_8)
                assertFalse("SGB1.sfc ref in ${f.name}", txt.contains("SGB1.sfc"))
                assertFalse("SGB2.sfc ref in ${f.name}", txt.contains("SGB2.sfc"))
            }
        }

        val biosDir = File(repoRoot, "app/src/main/assets/bios")
        val expectedBios = listOf(
            "BS-X.bin", "cx4.rom", "dsp1.rom", "dsp1b.rom", "dsp2.rom",
            "dsp3.rom", "dsp4.rom", "st010.rom", "st011.rom", "st018.rom", "STBIOS.bin",
        )
        expectedBios.forEach { name ->
            val f = File(biosDir, name)
            assertTrue("Missing built-in Snes9x BIOS asset $name", f.isFile && f.length() > 0L)
        }

        val prefsKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/data/SnesPrefs.kt").readText(Charsets.UTF_8)
        assertTrue(prefsKt.contains("fun getBiosStatuses("))
        assertTrue(prefsKt.contains("fun importCustomBios("))
        assertTrue(prefsKt.contains("fun resetBiosToBuiltIn("))

        val settingsVmKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsViewModel.kt").readText(Charsets.UTF_8)
        assertTrue(settingsVmKt.contains("SnesPrefs.getBiosStatuses("))
        assertTrue(settingsVmKt.contains("SnesPrefs.importCustomBios("))
        assertTrue(settingsVmKt.contains("SnesPrefs.resetBiosToBuiltIn("))
    }

    @Test
    fun snes043_shaderGalleryAndPreviewRendererUseSnes256x224AndFullscreen() {
        val repoRoot = resolveRepoRoot()
        val rendererKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/common/ShaderPreviewRenderer.kt").readText(Charsets.UTF_8)
        assertTrue(rendererKt.contains("val w = 256"))
        assertTrue(rendererKt.contains("val h = 224"))
        assertTrue(rendererKt.contains("NativeCore.nativeRenderSlangPresetPreview("))
        assertTrue(rendererKt.contains("NativeCore.nativeReleaseSlangPreviewer()"))

        val galleryKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/common/StormShaderGalleryDialog.kt").readText(Charsets.UTF_8)
        assertTrue(galleryKt.contains("usePlatformDefaultWidth = false"))
        assertTrue(galleryKt.contains(".fillMaxSize()"))
    }

    @Test
    fun snes056_modularArchitectureFilesExistAndStayCompact() {
        val repoRoot = resolveRepoRoot()
        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/library/LibraryViewModel.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsViewModel.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorController.kt",
            "core/jni/storm_vk_swapchain.cpp",
            "core/src/storm_snes_input.cpp",
        ).forEach { rel ->
            assertTrue("Missing modular file $rel", File(repoRoot, rel).isFile)
        }

        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/library",
            "app/src/main/java/com/stormsnes/emulator/ui/settings",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator",
        ).forEach { relDir ->
            File(repoRoot, relDir).walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name != "LayoutEditorActivity.kt" }
                .forEach { kt ->
                    val lines = kt.readLines(Charsets.UTF_8).size
                    assertTrue("${kt.name} exceeds 560 LOC ($lines)", lines <= 560)
                }
        }
    }

    @Test
    fun snes067_070_leftHandedModeMirrorsControlsCleanlyWithoutOverlapOrOob() {
        val configurations = listOf(
            Triple("Portrait_1080x2400", 1080f to 2400f, floatArrayOf(0f, 96f, 0f, 48f)),
            Triple("Landscape_2400x1080", 2400f to 1080f, floatArrayOf(110f, 0f, 0f, 48f)),
        )
        val presets = listOf(
            OverlayLayoutPreset.CLASSIC_HANDHELD,
            OverlayLayoutPreset.WIDE_GRIP,
            OverlayLayoutPreset.COMPACT_MINIMAL,
            OverlayLayoutPreset.FLOATING_GLASS,
        )

        for (sys in ConsoleSystem.entries) {
            val base = SnesPrefs.defaultOverlayFor(sys)
            for (preset in presets) {
                for ((cfgName, dims, insets) in configurations) {
                    val (w, h) = dims
                    val (sL, sT, sR, sB) = insets
                    val normalProfile = base.copy(layoutPreset = preset.key, showTurboButtons = true, swapDpadAndStick = false)
                    val leftProfile = normalProfile.copy(swapDpadAndStick = true)

                    val playfield = PlayfieldLayoutSolver.solve(
                        containerW = w.toInt(),
                        containerH = h.toInt(),
                        nativeW = 256,
                        nativeH = 224,
                        skinId = SnesSkinId.NONE,
                        aspectMode = 0,
                        safeLeftPx = sL,
                        safeTopPx = sT,
                        safeRightPx = sR,
                        safeBottomPx = sB,
                    )
                    val normalRects = computeOverlayControlRects(w, h, sys, normalProfile, sL, sT, sR, sB, playfieldLayout = playfield)
                    val leftRects = computeOverlayControlRects(w, h, sys, leftProfile, sL, sT, sR, sB, playfieldLayout = playfield)

                    val axisSum = if (playfield.isLandscape && playfield.hasSideWings) {
                        playfield.leftWingRect.left + playfield.rightWingRect.right
                    } else {
                        sL + (w - sR)
                    }
                    assertEquals(
                        "D-Pad X must mirror cleanly [$sys $cfgName $preset]",
                        axisSum,
                        normalRects.dpadCenter.x + leftRects.dpadCenter.x,
                        1.5f,
                    )
                    assertEquals(
                        "A button X must mirror cleanly [$sys $cfgName $preset]",
                        axisSum,
                        normalRects.btnACenter.x + leftRects.btnACenter.x,
                        1.5f,
                    )
                    assertTrue(
                        "Left-handed D-Pad must sit right of face buttons [$sys $cfgName $preset]",
                        leftRects.dpadCenter.x > leftRects.btnACenter.x && normalRects.dpadCenter.x < normalRects.btnACenter.x,
                    )

                    val boxes = collectBoxes(sys, leftProfile, leftRects)
                    for ((name, box) in boxes) {
                        assertTrue("Left-handed OOB left [$sys $cfgName $preset $name]: $box", box.left >= sL && box.left >= 0f)
                        assertTrue("Left-handed OOB top [$sys $cfgName $preset $name]: $box", box.top >= sT && box.top >= 0f)
                        assertTrue("Left-handed OOB right [$sys $cfgName $preset $name]: $box", box.right <= w - sR && box.right <= w)
                        assertTrue("Left-handed OOB bottom [$sys $cfgName $preset $name]: $box", box.bottom <= h - sB && box.bottom <= h)
                    }
                    for (i in boxes.indices) {
                        for (j in i + 1 until boxes.size) {
                            val (n1, r1) = boxes[i]
                            val (n2, r2) = boxes[j]
                            val bothCircles = setOf("A", "B", "X", "Y", "TA", "TB").contains(n1) && setOf("A", "B", "X", "Y", "TA", "TB").contains(n2)
                            if (bothCircles) {
                                val dx = r1.center.x - r2.center.x
                                val dy = r1.center.y - r2.center.y
                                val minD = r1.width * 0.5f + r2.width * 0.5f
                                assertTrue("Left-handed circle overlap [$sys $cfgName $preset]: $n1 vs $n2", dx * dx + dy * dy >= minD * minD - 1f)
                            } else {
                                assertFalse("Left-handed overlap [$sys $cfgName $preset]: $n1 $r1 vs $n2 $r2", rectsOverlap(r1, r2))
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun snes072_pauseMenuHas8SdspChannelsMsu1VolumeAndDecoupledTilt() {
        val repoRoot = resolveRepoRoot()
        val vaTab = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuVideoAudioTab.kt").readText(Charsets.UTF_8)
        assertTrue(vaTab.contains("snes_apu_ch_"))
        assertTrue(vaTab.contains("msu1Volume"))

        val hwTab = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuHardwareTab.kt").readText(Charsets.UTF_8)
        assertTrue(hwTab.contains("msu1Volume"))
        assertTrue(hwTab.contains("R.string.hw_tilt"))
        assertTrue(hwTab.contains("SnesOverlayExtras.setMotionTiltEnabled("))
        val tiltIdx = hwTab.indexOf("R.string.hw_tilt")
        val tiltBlock = hwTab.substring(tiltIdx, (tiltIdx + 240).coerceAtMost(hwTab.length))
        assertFalse("sensor_tilt must not toggle hiresBlend", tiltBlock.contains("hiresBlend"))
    }

    @Test
    fun snes075_creditsPolicyNoBetaNoBezelDrawTextAndRaAcross12Locales() {
        val repoRoot = resolveRepoRoot()
        val sysSec = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsSystemSection.kt").readText(Charsets.UTF_8)
        val creditsStart = sysSec.indexOf("val creditsList = listOf(")
        assertTrue("creditsList not found in SettingsSystemSection.kt", creditsStart >= 0)
        val creditsEnd = sysSec.indexOf("creditsList.forEach", creditsStart)
        assertTrue("creditsList.forEach not found", creditsEnd > creditsStart)
        val creditsBlock = sysSec.substring(creditsStart, creditsEnd)
        assertFalse("creditsList must not mention STORM CORE", creditsBlock.contains("STORM CORE"))
        assertFalse("creditsList must not mention STORM COMPILER", creditsBlock.contains("STORM COMPILER"))
        assertTrue("creditsList must credit Snes9x", creditsBlock.contains("\"Snes9x\""))
        assertTrue("creditsList must credit Duimon-Mega-Bezel", creditsBlock.contains("Duimon-Mega-Bezel"))
        assertTrue("creditsList must credit rcheevos", creditsBlock.contains("\"rcheevos\""))

        val settingsDir = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings")
        settingsDir.listFiles { f -> f.isFile && f.extension == "kt" }?.forEach { f ->
            assertFalse("Beta channel must not be wired in ${f.name}", f.readText(Charsets.UTF_8).contains("update_channel_beta"))
        }

        val resDir = File(repoRoot, "app/src/main/res")
        val localeDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") } ?: emptyArray()
        assertEquals(12, localeDirs.size)
        localeDirs.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            assertTrue("${dir.name}/strings.xml missing full RetroAchievements string", xml.contains(">RetroAchievements<"))
        }

        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/skin/ConsoleBezelOverlayView.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/skin/ConsoleSkinOverlayView.kt",
        ).forEach { rel ->
            val src = File(repoRoot, rel).readText(Charsets.UTF_8)
            assertFalse("$rel must not use drawText(", src.contains("drawText("))
        }
    }
}
