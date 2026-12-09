package com.stormsnes.emulator.ui

import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.data.GbcaPrefs
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.library.resolveRomRegionBadge
import com.stormsnes.emulator.ui.emulator.overlay.ButtonThemeManager
import com.stormsnes.emulator.ui.emulator.overlay.ResolvedControlRects
import com.stormsnes.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormsnes.emulator.ui.emulator.skin.GbcaSkinId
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
            val skins = GbcaSkinId.forSystem(plat.system).filter { it != GbcaSkinId.NONE }
            assertTrue("${plat.name} must have >= 10 Android skins (found ${skins.size})", skins.size >= 10)
            totalNonNone += skins.size
            skins.forEach { seenKeys += it.key }
        }
        assertTrue("Expected >= 60 unique Android skins total, got $totalNonNone", totalNonNone >= 60)
        assertEquals(totalNonNone, seenKeys.size)

        val repoRoot = resolveRepoRoot()
        val storeCs = File(repoRoot, "windows/src/StormSnes.Core/Configuration/GbcaSettingsStore.cs").readText(Charsets.UTF_8)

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
            assertFalse("Translate button must default to false for ${plat.name}", GbcaPrefs.defaultOverlayFor(plat.system).showTranslateBtn)
        }
        val repoRoot = resolveRepoRoot()
        val overlayKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt").readText(Charsets.UTF_8)
        assertFalse("VirtualGamepadOverlay must not render literal \"TR\"", overlayKt.contains("\"TR\""))
        val physKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/PhysicalInputSetupContent.kt").readText(Charsets.UTF_8)
        assertFalse("PhysicalInputSetupContent must not use \"TR\" badge", physKt.contains("\"TR\""))
        val storeCs = File(repoRoot, "windows/src/StormSnes.Core/Configuration/GbcaSettingsStore.cs").readText(Charsets.UTF_8)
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
            val baseProfile = GbcaPrefs.defaultOverlayFor(plat.system)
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
                                    skinId = GbcaSkinId.NONE,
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

        val locCs = File(repoRoot, "windows/src/StormSnes.Core/Localization/GbcaLoc.cs").readText(Charsets.UTF_8)
        assertFalse("Upstream core mention in GbcaLoc.cs", forbiddenCores.containsMatchIn(locCs))
        forbiddenDashes.forEach { d -> assertFalse("Forbidden dash in GbcaLoc.cs", locCs.contains(d)) }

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
}
