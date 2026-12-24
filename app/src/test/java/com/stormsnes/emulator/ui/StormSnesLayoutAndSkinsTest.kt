package com.stormsnes.emulator.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.library.resolveRomRegionBadge
import com.stormsnes.emulator.ui.emulator.overlay.ButtonThemeManager
import com.stormsnes.emulator.ui.emulator.overlay.FastForwardRadialState
import com.stormsnes.emulator.ui.emulator.overlay.PlayfieldLayoutSolver
import com.stormsnes.emulator.ui.emulator.overlay.ResolvedControlRects
import com.stormsnes.emulator.ui.emulator.overlay.STORM_FF_SPEED_PRESETS
import com.stormsnes.emulator.ui.emulator.overlay.computeClampedRadialCenter
import com.stormsnes.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.ui.emulator.skin.computeGameViewportRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File

/**
 * Full SNES-family invariants across all 6 platforms (Android + Windows):
 * - >= 10 unique 3D console skins per all 6 platforms (>= 60 skins total)
 * - Zero touch overlay pairwise overlap & zero out-of-bounds in portrait and landscape
 * - Translate floating button defaults to false and zero "TR" button text
 * - Zero upstream core names (mGBA, SameBoy, PokeMini, Snes9x) in user-facing UI strings
 * - Zero forbidden dashes (U+2012..U+2015) across source/docs/resources and 0 "STORM" in THIRD_PARTY_LICENSES.md
 */
class StormSnesLayoutAndSkinsTest {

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

    private data class PlatformSpec(
        val name: String,
        val nativePlat: Int,
        val system: ConsoleSystem,
        val nativeW: Int,
        val nativeH: Int,
    )

    private val allPlatforms = listOf(
        PlatformSpec("SNES", NativeCore.PLATFORM_SNES, ConsoleSystem.SNES, 256, 224),
        PlatformSpec("Super Famicom", NativeCore.PLATFORM_SFC, ConsoleSystem.SFC, 256, 224),
        PlatformSpec("Satellaview", NativeCore.PLATFORM_SATELLAVIEW, ConsoleSystem.SATELLAVIEW, 256, 224),
        PlatformSpec("Sufami Turbo", NativeCore.PLATFORM_SUFAMI_TURBO, ConsoleSystem.SUFAMI_TURBO, 256, 224),
        PlatformSpec("NSS", NativeCore.PLATFORM_NSS, ConsoleSystem.NSS, 256, 224),
        PlatformSpec("MSU-1", NativeCore.PLATFORM_MSU1, ConsoleSystem.MSU1, 256, 224),
    )

    private fun collectActiveControlBoxes(
        system: ConsoleSystem,
        profile: SystemOverlayProfile,
        r: ResolvedControlRects,
    ): List<Pair<String, Rect>> {
        val isNss = system == ConsoleSystem.NSS
        val isSpecial = system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO
        val out = mutableListOf<Pair<String, Rect>>()

        fun circleBox(cx: Float, cy: Float, rad: Float): Rect =
            Rect(cx - rad, cy - rad, cx + rad, cy + rad)

        fun pillBox(cx: Float, cy: Float, w: Float, h: Float): Rect =
            Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)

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
        if (isSpecial) {
            out += "SPECIAL" to pillBox(r.specialCenter.x, r.specialCenter.y, r.specialW, r.specialH)
        }
        if (isNss) {
            out += "COIN" to pillBox(r.nssCoinCenter.x, r.nssCoinCenter.y, r.nssCoinW, r.nssCoinH)
            out += "1P" to pillBox(r.nss1pCenter.x, r.nss1pCenter.y, r.nss1pW, r.nss1pH)
        }
        if (profile.showMenuBtn) out += "MENU" to circleBox(r.menuCenter.x, r.menuCenter.y, r.menuRadius)
        if (profile.showRewindBtn) out += "REWIND" to circleBox(r.rewindCenter.x, r.rewindCenter.y, r.rewindRadius)
        if (profile.showFastForwardBtn) out += "FF" to circleBox(r.fastForwardCenter.x, r.fastForwardCenter.y, r.fastForwardRadius)
        if (profile.showQuickSaveBtn) out += "QSAVE" to circleBox(r.quickSaveCenter.x, r.quickSaveCenter.y, r.quickSaveRadius)
        if (profile.showQuickLoadBtn) out += "QLOAD" to circleBox(r.quickLoadCenter.x, r.quickLoadCenter.y, r.quickLoadRadius)
        if (profile.showScreenshotBtn) out += "SHOT" to circleBox(r.screenshotCenter.x, r.screenshotCenter.y, r.screenshotRadius)
        if (profile.showTranslateBtn) out += "TRANSLATE" to circleBox(r.translateCenter.x, r.translateCenter.y, r.translateRadius)

        return out
    }

    private fun rectsOverlap(a: Rect, b: Rect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun allSixPlatformsHaveAtLeastTenUnique3DSkinsOnAndroidAndWindows() {
        assertEquals(6, ConsoleSystem.entries.size)
        var totalNonNone = 0
        val seenKeys = mutableSetOf<String>()

        for (plat in allPlatforms) {
            val skins = SnesSkinId.forSystem(plat.system).filter { it != SnesSkinId.NONE }
            assertTrue("${plat.name} must have >= 10 Android skins (found ${skins.size})", skins.size >= 10)
            totalNonNone += skins.size
            skins.forEach { seenKeys += it.key }
        }
        assertTrue("Expected >= 60 unique Android skins total, got $totalNonNone", totalNonNone >= 60)
        assertEquals(totalNonNone, seenKeys.size)

        val repoRoot = resolveRepoRoot()
        val storeCs = File(repoRoot, "windows/src/StormSnes.Core/Configuration/SnesSettingsStore.cs").readText(Charsets.UTF_8)

        fun countEnumMembers(enumName: String): Int {
            val start = storeCs.indexOf("public enum $enumName")
            assertTrue("Missing enum $enumName", start >= 0)
            val openBrace = storeCs.indexOf('{', start)
            val closeBrace = storeCs.indexOf('}', openBrace)
            val body = storeCs.substring(openBrace + 1, closeBrace)
            return body.lines()
                .map { it.trim() }
                .count { line -> line.isNotEmpty() && !line.startsWith("//") && !line.startsWith("None") && line.contains('=') }
        }

        listOf(
            "SnesConsoleSkin",
            "SfcConsoleSkin",
            "BsxConsoleSkin",
            "SufamiConsoleSkin",
            "NssConsoleSkin",
            "Msu1ConsoleSkin",
        ).forEach { enumName ->
            val count = countEnumMembers(enumName)
            assertTrue("Windows $enumName must have >= 10 skins (found $count)", count >= 10)
        }
    }

    @Test
    fun translateButtonDefaultsToHiddenWithZeroTrTextOnBothPlatforms() {
        for (plat in allPlatforms) {
            assertFalse("Translate button must default to false for ${plat.name}", SnesPrefs.defaultOverlayFor(plat.system).showTranslateBtn)
        }
        val repoRoot = resolveRepoRoot()
        val overlayKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt").readText(Charsets.UTF_8)
        assertFalse("VirtualGamepadOverlay must not render literal \"TR\"", overlayKt.contains("\"TR\""))
        val physKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/PhysicalInputSetupContent.kt").readText(Charsets.UTF_8)
        assertFalse("PhysicalInputSetupContent must not use \"TR\" badge", physKt.contains("\"TR\""))
        val storeCs = File(repoRoot, "windows/src/StormSnes.Core/Configuration/SnesSettingsStore.cs").readText(Charsets.UTF_8)
        assertTrue("Windows SystemOverlayProfile must default ShowTranslateButton = false", storeCs.contains("ShowTranslateButton { get; set; } = false;"))
    }

    @Test
    fun portraitAndLandscapeTouchOverlaysHaveZeroOverlapsAndZeroOutOfBoundsForAllSixPlatforms() {
        val configurations = listOf(
            Triple("Portrait_1080x2400_NoInsets", 1080f to 2400f, floatArrayOf(0f, 0f, 0f, 0f)),
            Triple("Landscape_2400x1080_NoInsets", 2400f to 1080f, floatArrayOf(0f, 0f, 0f, 0f)),
            Triple("Portrait_1080x2400_WithCutout", 1080f to 2400f, floatArrayOf(0f, 96f, 0f, 48f)),
            Triple("Landscape_2400x1080_WithCutout", 2400f to 1080f, floatArrayOf(110f, 0f, 0f, 48f)),
        )
        val presets = listOf(
            OverlayLayoutPreset.CLASSIC_HANDHELD,
            OverlayLayoutPreset.WIDE_GRIP,
            OverlayLayoutPreset.COMPACT_MINIMAL,
            OverlayLayoutPreset.FLOATING_GLASS,
        )

        for (plat in allPlatforms) {
            val baseProfile = SnesPrefs.defaultOverlayFor(plat.system)
            for (preset in presets) {
                for (turboEnabled in listOf(false, true)) {
                    val profile = baseProfile.copy(layoutPreset = preset.key, showTurboButtons = turboEnabled)
                    for ((cfgName, dims, insets) in configurations) {
                        val (w, h) = dims
                        val (sL, sT, sR, sB) = insets
                        val rects = computeOverlayControlRects(w, h, plat.system, profile, sL, sT, sR, sB)
                        val boxes = collectActiveControlBoxes(plat.system, profile, rects)
                        assertTrue("Expected controls for ${plat.name}", boxes.isNotEmpty())

                        for ((name, box) in boxes) {
                            assertTrue("OOB left [${plat.name} $cfgName $preset $name]: $box", box.left >= sL && box.left >= 0f)
                            assertTrue("OOB top [${plat.name} $cfgName $preset $name]: $box", box.top >= sT && box.top >= 0f)
                            assertTrue("OOB right [${plat.name} $cfgName $preset $name]: $box", box.right <= w - sR && box.right <= w)
                            assertTrue("OOB bottom [${plat.name} $cfgName $preset $name]: $box", box.bottom <= h - sB && box.bottom <= h)
                        }

                        for (i in boxes.indices) {
                            for (j in i + 1 until boxes.size) {
                                val (n1, r1) = boxes[i]
                                val (n2, r2) = boxes[j]
                                // Face A/B/X/Y use circular touch hitboxes in diamond layout; verify circular non-overlap
                                val bothCircles = setOf("A", "B", "X", "Y", "TA", "TB").contains(n1) && setOf("A", "B", "X", "Y", "TA", "TB").contains(n2)
                                if (bothCircles) {
                                    val dx = r1.center.x - r2.center.x
                                    val dy = r1.center.y - r2.center.y
                                    val minD = r1.width * 0.5f + r2.width * 0.5f
                                    assertTrue("Circle overlap [${plat.name} $cfgName $preset]: $n1 vs $n2", dx * dx + dy * dy >= minD * minD - 1f)
                                } else {
                                    assertFalse("Control overlap [${plat.name} $cfgName $preset turbo=$turboEnabled]: $n1 $r1 vs $n2 $r2", rectsOverlap(r1, r2))
                                }
                            }
                        }

                        if (preset == OverlayLayoutPreset.CLASSIC_HANDHELD) {
                            for (screenPreset in listOf(0, 1)) {
                                val vp = computeGameViewportRect(
                                    containerW = w.toInt(),
                                    containerH = h.toInt(),
                                    system = plat.system,
                                    skinId = SnesSkinId.NONE,
                                    aspectMode = 0,
                                    nativeW = plat.nativeW,
                                    nativeH = plat.nativeH,
                                    customScreen = ScreenRectConfig(screenPreset = screenPreset),
                                    safeLeftPx = sL,
                                    safeTopPx = sT,
                                    safeRightPx = sR,
                                    safeBottomPx = sB,
                                )
                                for ((name, box) in boxes) {
                                    assertFalse("Viewport overlap [${plat.name} $cfgName screenPreset=$screenPreset]: $name $box vs $vp", rectsOverlap(box, vp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun zeroUpstreamCoreNamesInUiAndZeroForbiddenDashesAndCleanLicenses() {
        val repoRoot = resolveRepoRoot()
        val forbiddenCores = Regex("""\b(mGBA|SameBoy|PokeMini|Snes9x)\b""", RegexOption.IGNORE_CASE)
        val forbiddenDashes = listOf('\u2012', '\u2013', '\u2014', '\u2015')

        val resDir = File(repoRoot, "app/src/main/res")
        resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.forEach { dir ->
            dir.listFiles { f -> f.extension == "xml" }?.forEach { xmlFile ->
                val text = xmlFile.readText(Charsets.UTF_8)
                assertFalse("Upstream core mention in ${dir.name}/${xmlFile.name}", forbiddenCores.containsMatchIn(text))
                forbiddenDashes.forEach { d -> assertFalse("Forbidden dash U+${d.code.toString(16)} in ${dir.name}/${xmlFile.name}", text.contains(d)) }
            }
        }

        val locLines = File(repoRoot, "windows/src/StormSnes.Core/Localization/SnesLoc.cs").readLines(Charsets.UTF_8)
        val nonCreditLoc = locLines.filterNot { it.contains("\"AboutCreditsBody\"") }.joinToString("\n")
        assertFalse("Upstream core mention in non-credits SnesLoc.cs", forbiddenCores.containsMatchIn(nonCreditLoc))
        val locCs = locLines.joinToString("\n")
        forbiddenDashes.forEach { d -> assertFalse("Forbidden dash in SnesLoc.cs", locCs.contains(d)) }

        listOf("README.md", "RELEASE_NOTES.md", "THIRD_PARTY_LICENSES.md").forEach { docName ->
            val txt = File(repoRoot, docName).readText(Charsets.UTF_8)
            forbiddenDashes.forEach { d -> assertFalse("Forbidden dash in $docName", txt.contains(d)) }
        }

        val licensesTxt = File(repoRoot, "THIRD_PARTY_LICENSES.md").readText(Charsets.UTF_8)
        assertFalse("THIRD_PARTY_LICENSES.md must have 0 mentions of STORM", licensesTxt.contains("storm", ignoreCase = true))

        val rom = RomEntry("r1", "Chrono Trigger (USA).sfc", "CHRONO TRIGGER", NativeCore.PLATFORM_SNES, "", RomRepository.resolveNormalizedRomRegion("USA", "Chrono Trigger (USA).sfc"), 1L, "m1", 4194304L, NativeCore.HW_HIROM)
        assertEquals("USA", resolveRomRegionBadge(rom).second)
        assertEquals(13, ButtonThemeManager.STYLES.size)
    }

    @Test
    fun asymmetricCutoutLandscapeHasSymmetricWingsAndZeroOverlapInLeftHandedMode() {
        val w = 2340f
        val h = 1080f
        val sL = 115f
        val sT = 0f
        val sR = 0f
        val sB = 0f
        val density = 3f

        val layout = PlayfieldLayoutSolver.solve(
            containerW = w.toInt(),
            containerH = h.toInt(),
            nativeW = 256,
            nativeH = 224,
            skinId = SnesSkinId.NONE,
            aspectMode = 0,
            customScreen = null,
            safeLeftPx = sL,
            safeTopPx = sT,
            safeRightPx = sR,
            safeBottomPx = sB,
            densityPx = density,
        )
        assertTrue("Landscape 2340x1080 must have side wings", layout.hasSideWings)
        assertEquals("Left and right wings must have identical width", layout.leftWingRect.width, layout.rightWingRect.width, 0.5f)
        assertEquals("Game viewport must be dead-centered", w * 0.5f, layout.gameRect.center.x, 0.5f)

        for (plat in allPlatforms) {
            val base = SnesPrefs.defaultOverlayFor(plat.system)
            assertEquals("SNES layoutVersion must bump to 12 for ${plat.name}", 12, base.layoutVersion)
            assertFalse("Non-native turbo buttons must default off for ${plat.name}", base.showTurboButtons)
            for (swapped in listOf(false, true)) {
                for (scalePct in listOf(100, 140)) {
                    for (spacingPct in listOf(100, 180)) {
                        val profile = base.copy(
                            swapDpadAndStick = swapped,
                            scalePercent = scalePct,
                            abSpacingPercent = spacingPct,
                            showTurboButtons = true,
                        )
                        val rects = computeOverlayControlRects(
                            width = w,
                            height = h,
                            system = plat.system,
                            profile = profile,
                            safeLeftPx = sL,
                            safeTopPx = sT,
                            safeRightPx = sR,
                            safeBottomPx = sB,
                            densityPx = density,
                            playfieldLayout = layout,
                        )
                        val boxes = collectActiveControlBoxes(plat.system, profile, rects)
                        assertTrue("Controls must exist for ${plat.name}", boxes.isNotEmpty())

                        for ((name, box) in boxes) {
                            assertFalse(
                                "Viewport overlap [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct $name]: $box vs ${layout.gameRect}",
                                rectsOverlap(box, layout.gameRect),
                            )
                            assertTrue(
                                "OOB left [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct $name]: $box",
                                box.left >= sL,
                            )
                            assertTrue(
                                "OOB right [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct $name]: $box",
                                box.right <= w - sR,
                            )
                            assertTrue(
                                "OOB top [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct $name]: $box",
                                box.top >= sT,
                            )
                            assertTrue(
                                "OOB bottom [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct $name]: $box",
                                box.bottom <= h - sB,
                            )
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
                                    assertTrue(
                                        "Circle overlap [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct]: $n1 vs $n2",
                                        dx * dx + dy * dy >= minD * minD - 1f,
                                    )
                                } else {
                                    assertFalse(
                                        "Control overlap [${plat.name} swap=$swapped scale=$scalePct spacing=$spacingPct]: $n1 $r1 vs $n2 $r2",
                                        rectsOverlap(r1, r2),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun fastForwardRadialMenuPresetsClampingAndSectorsWorkAndFpsDefaultsOff() {
        assertFalse("showFpsCounter must default to false", SnesCoreConfig().showFpsCounter)
        assertEquals(listOf(1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 16.0f), STORM_FF_SPEED_PRESETS)
        assertEquals("1.5x", formatFastForwardSpeedBadge(1.5f))
        assertEquals("2x", formatFastForwardSpeedBadge(2.0f))
        assertEquals("6x", formatFastForwardSpeedBadge(6.0f))
        assertEquals("MAX", formatFastForwardSpeedBadge(16.0f))

        // Portrait & Landscape edge clamping must keep wheel strictly inside safe area
        val pCenter = computeClampedRadialCenter(Offset(20f, 2380f), 1080f, 2400f, 0f, 80f, 0f, 60f, 280f, 40f)
        assertTrue("Portrait clamped left", pCenter.x >= 320f)
        assertTrue("Portrait clamped bottom", pCenter.y <= 2400f - 60f - 320f)

        val lCenter = computeClampedRadialCenter(Offset(2390f, 30f), 2400f, 1080f, 100f, 0f, 40f, 40f, 260f, 40f)
        assertTrue("Landscape clamped right", lCenter.x <= 2400f - 40f - 300f)
        assertTrue("Landscape clamped top", lCenter.y >= 300f)

        // Sector resolution around clamped center
        val state = FastForwardRadialState()
        state.openAt(Offset(500f, 500f), Offset(500f, 500f))
        assertEquals(null, state.resolveSectorAt(Offset(500f, 500f), 260f, 88f))
        assertEquals(0, state.resolveSectorAt(Offset(500f, 320f), 260f, 88f)) // Top (1.5x)
        assertEquals(3, state.resolveSectorAt(Offset(500f, 680f), 260f, 88f)) // Bottom (4x)
    }
}
