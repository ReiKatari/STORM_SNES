package com.stormsnes.emulator.ui

import androidx.compose.ui.geometry.Offset
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroArchShaderPreset
import com.stormsnes.emulator.data.ShaderRepository
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.sgw.SgwGameEntry
import com.stormsnes.emulator.sgw.SgwPlatform
import com.stormsnes.emulator.sgw.SgwSourceKind
import com.stormsnes.emulator.ui.common.BUILTIN_DISPLAY_FILTERS
import com.stormsnes.emulator.ui.common.GalleryEntry
import com.stormsnes.emulator.ui.common.resolveSelectedGalleryEntryId
import com.stormsnes.emulator.ui.emulator.overlay.SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS
import com.stormsnes.emulator.ui.emulator.overlay.SPEED_HOTKEY_HOLD_THRESHOLD_MS
import com.stormsnes.emulator.ui.emulator.overlay.SpeedHotkeyGestureStateMachine
import com.stormsnes.emulator.ui.sgw.SgwRegionFilter
import com.stormsnes.emulator.ui.sgw.SgwSourceChoice
import com.stormsnes.emulator.ui.sgw.SgwStatusFilter
import com.stormsnes.emulator.ui.sgw.collectOtherTranslationTeams
import com.stormsnes.emulator.ui.sgw.sgwRegionCodeIconRes
import com.stormsnes.emulator.ui.sgw.sgwRegionIconRes
import com.stormsnes.emulator.ui.sgw.sgwSourceChoiceIconRes
import com.stormsnes.emulator.ui.sgw.sgwSourceIconRes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File

class Rules25To27ContractTest {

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
    fun rule25_all11SgwIconsDeployedAndWiredAndroidAndWindows() {
        val root = resolveRepoRoot()
        val expectedIcons = listOf(
            "ic_reg_all.png", "ic_reg_usa.png", "ic_reg_eur.png", "ic_reg_jpn.png",
            "ic_reg_ww.png", "ic_reg_bra.png", "ic_reg_kor.png",
            "ic_src_all.png", "ic_src_storm_team.png", "ic_src_installed.png", "ic_src_other_team.png",
        )
        expectedIcons.forEach { icon ->
            assertTrue("Android icon missing: $icon", File(root, "app/src/main/res/drawable-nodpi/$icon").isFile)
        }
        assertTrue("Windows icon.png missing", File(root, "windows/assets/icon.png").isFile)

        assertEquals(R.drawable.ic_reg_all, sgwRegionIconRes(SgwRegionFilter.ALL))
        assertEquals(R.drawable.ic_reg_usa, sgwRegionIconRes(SgwRegionFilter.US))
        assertEquals(R.drawable.ic_reg_eur, sgwRegionIconRes(SgwRegionFilter.EU))
        assertEquals(R.drawable.ic_reg_jpn, sgwRegionIconRes(SgwRegionFilter.JP))
        assertEquals(R.drawable.ic_reg_ww, sgwRegionIconRes(SgwRegionFilter.WW))
        assertEquals(R.drawable.ic_reg_bra, sgwRegionIconRes(SgwRegionFilter.BRA))
        assertEquals(R.drawable.ic_reg_kor, sgwRegionIconRes(SgwRegionFilter.KOR))
        assertEquals(R.drawable.ic_reg_ww, sgwRegionCodeIconRes("UNKNOWN_REG"))

        assertEquals(R.drawable.ic_src_all, sgwSourceIconRes(SgwStatusFilter.ALL))
        assertEquals(R.drawable.ic_src_storm_team, sgwSourceIconRes(SgwStatusFilter.STORM_TEAM))
        assertEquals(R.drawable.ic_cat_translations, sgwSourceIconRes(SgwStatusFilter.TRANSLATIONS))
        assertEquals(R.drawable.ic_src_installed, sgwSourceIconRes(SgwStatusFilter.INSTALLED))
        assertEquals(R.drawable.ic_src_other_team, sgwSourceIconRes(SgwStatusFilter.OTHER_TEAM))
        assertEquals(
            R.drawable.ic_src_other_team,
            sgwSourceChoiceIconRes(SgwSourceChoice(SgwStatusFilter.OTHER_TEAM, "Chief-Net")),
        )

        val sampleEntries = listOf(
            SgwGameEntry(1, "Game A", "game a", SgwPlatform.SNES, "1.0", 1994, 1000L, null, "", null, SgwSourceKind.TRANSLATION, true, "STORM TEAM", 1, true),
            SgwGameEntry(2, "Game B", "game b", SgwPlatform.SNES, "1.0", 1995, 1000L, null, "", null, SgwSourceKind.TRANSLATION, true, "Chief-Net", 2, false),
            SgwGameEntry(3, "Game C", "game c", SgwPlatform.SNES, "1.0", 1996, 1000L, null, "", null, SgwSourceKind.TRANSLATION, true, "Magic Team", 3, false),
        )
        assertEquals(listOf("Chief-Net", "Magic Team"), collectOtherTranslationTeams(sampleEntries))

        val sgwFiltersKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/sgw/SgwHeaderAndFilters.kt").readText(Charsets.UTF_8)
        assertTrue(sgwFiltersKt.contains("selectedIconRes = sgwSourceChoiceIconRes("))
        assertTrue(sgwFiltersKt.contains("selectedIconRes = sgwRegionIconRes("))

        val winAppJs = File(root, "windows/ui/app.js").readText(Charsets.UTF_8)
        assertTrue(winAppJs.contains("const ICON = {"))
        assertTrue(winAppJs.contains("sgwPlatform"))
        assertTrue(winAppJs.contains("sgwLang"))
        val winSgw = File(root, "windows/src/sgw.rs").readText(Charsets.UTF_8)
        assertTrue(winSgw.contains("https://stormgamesworld.ru"))
    }

    @Test
    fun rule26_shaderCatalogDeduplicatedAndStrictSingleSelection() {
        val root = resolveRepoRoot()
        val catJsonText = File(root, "app/src/main/assets/shaders/shaders_catalog.json").readText(Charsets.UTF_8)
        val arr = Json.parseToJsonElement(catJsonText).jsonArray
        val ids = HashSet<String>()
        val paths = HashSet<String>()
        for (el in arr) {
            val o = el.jsonObject
            val id = o["id"]?.jsonPrimitive?.content ?: ""
            val p = (o["presetPath"]?.jsonPrimitive?.content ?: "").lowercase()
            assertTrue("Duplicate shader id in catalog: $id", ids.add(id))
            assertTrue("Duplicate shader presetPath in catalog: $p", paths.add(p))
        }
        assertFalse("Duplicate dot_glsl alias must be removed", ids.contains("dot_glsl"))
        assertFalse("Duplicate ds_builtin_lcd alias must be removed", ids.contains("ds_builtin_lcd"))
        assertFalse("Duplicate ds_builtin_hq4x alias must be removed", ids.contains("ds_builtin_hq4x"))
        assertFalse("Duplicate ds_builtin_scanlines alias must be removed", ids.contains("ds_builtin_scanlines"))

        val rawDupes = listOf(
            RetroArchShaderPreset("dot_glsl", "Dot Matrix", "", "/s/handheld/dot.slangp", true),
            RetroArchShaderPreset("dot_matrix_slang", "Dot Matrix (RA)", "", "/s/dot.slangp", true),
            RetroArchShaderPreset("ra_lcd3x", "LCD3x", "", "/s/handheld/lcd3x.slangp", true),
            RetroArchShaderPreset("storm_lcd3x_sharp", "LCD3x Sharp", "", "/s/lcd3x-sharp.slangp", true),
            RetroArchShaderPreset("ra_hq2x", "hq2x", "", "/s/edge-smoothing/hqx/hq2x.slangp", true),
            RetroArchShaderPreset("ds_builtin_hq4x", "hq4x", "", "/s/edge-smoothing/hqx/hq2x.slangp", true),
        )
        val deduped = ShaderRepository.deduplicatePresets(rawDupes)
        assertEquals(3, deduped.size)

        val entries = BUILTIN_DISPLAY_FILTERS.map { GalleryEntry.BuiltinFilter(it) } +
            deduped.map { GalleryEntry.SlangpPreset(it) }
        val selId = resolveSelectedGalleryEntryId(entries, NativeCore.FILTER_NEAREST, "/s/handheld/lcd3x.slangp")
        assertNotNull(selId)
        val matchedCount = entries.count { it.entryId == selId }
        assertEquals("Exactly one row may be selected", 1, matchedCount)

        val winShadersJs = File(root, "windows/ui/shaders.js").readText(Charsets.UTF_8)
        assertTrue(winShadersJs.contains("sharp_bilinear"))
        assertTrue(winShadersJs.contains("crt_royale"))
        assertTrue(winShadersJs.contains("lcd_grid"))
        val winModels = File(root, "windows/src/models.rs").readText(Charsets.UTF_8)
        assertTrue(winModels.contains("video_shader"))
    }

    @Test
    fun rule27_unifiedSpeedHotkeyGesturesTapToggleHoldMomentaryDoubleTapWheel() {
        assertEquals(260L, SPEED_HOTKEY_HOLD_THRESHOLD_MS)
        assertEquals(450L, SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS)

        var active = false
        var wheelOpens = 0
        val sm = SpeedHotkeyGestureStateMachine(
            isCurrentlyActive = { active },
            onSetActiveState = { active = it },
            onRestoreActiveState = { active = it },
            onOpenRadialWheel = { wheelOpens++ },
        )

        // 1. Short tap (< 260ms) toggles ON, then second slow tap toggles OFF
        assertFalse(sm.onDown(1000L, Offset.Zero))
        sm.onUp(1120L)
        assertTrue("Short tap must toggle ON", active)
        assertEquals(0, wheelOpens)

        assertFalse(sm.onDown(1600L, Offset.Zero))
        sm.onUp(1700L)
        assertFalse("Second short tap must toggle OFF", active)
        assertEquals(0, wheelOpens)

        // 2. Press and hold (>= 260ms) activates momentarily and turns OFF on release without opening wheel
        assertFalse(sm.onDown(2300L, Offset.Zero))
        assertTrue(sm.onHoldTimeout())
        assertTrue("Hold must activate momentarily", active)
        sm.onUp(2700L)
        assertFalse("Hold release must deactivate", active)
        assertEquals("Hold must never open radial wheel", 0, wheelOpens)

        // 3. Fast double-tap (<= 280ms) restores pre-tap state (OFF -> stays OFF) and opens radial wheel
        assertFalse(sm.onDown(3000L, Offset.Zero))
        sm.onUp(3060L)
        assertTrue(active)
        assertTrue("Fast double-tap must open radial wheel", sm.onDown(3220L, Offset(10f, 20f)))
        sm.onUp(3450L)
        assertFalse("Double-tap must restore pre-tap OFF state", active)
        assertEquals(1, wheelOpens)

        // 4. Fast double-tap when initially ON restores pre-tap ON state cleanly
        active = true
        assertFalse(sm.onDown(4000L, Offset.Zero))
        sm.onUp(4050L)
        assertFalse(active)
        assertTrue(sm.onDown(4200L, Offset.Zero))
        sm.onUp(4260L)
        assertTrue("Double-tap must restore pre-tap ON state", active)
        assertEquals(2, wheelOpens)
    }

    @Test
    fun version145_noForbiddenDashes_andUiFilesRespectLocCap() {
        val root = resolveRepoRoot()
        val gradle = File(root, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradle.contains("versionName = \"1.4.22\""))
        assertTrue(gradle.contains("versionCode = 162"))
        val cargoToml = File(root, "windows/Cargo.toml").readText(Charsets.UTF_8)
        assertTrue(cargoToml.contains("version = \"1.4.22\""))
        assertTrue(SnesCoreConfig().hideTouchOnGamepad)

        val forbiddenDashes = listOf('\u2012', '\u2013', '\u2014', '\u2015')
        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/library/MainActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorController.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorBackAndHotkeyHelper.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuOverlay.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/sgw/SgwHeaderAndFilters.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/sgw/SgwFilterIcons.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/sgw/SgwMasterDetailPane.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/sgw/StormGamesWorldScreen.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/SpeedHotkeyGestureController.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadDockBar.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadTouchDispatcher.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadPlatformDockControls.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/common/StormShaderGalleryDialog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/common/StormShaderGalleryCatalog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/common/StormShaderGalleryComponents.kt",
        ).forEach { rel ->
            val kt = File(root, rel)
            val txt = kt.readText(Charsets.UTF_8)
            val lines = kt.readLines(Charsets.UTF_8).size
            assertTrue("${kt.name} exceeds 550 LOC ($lines)", lines <= 550)
            forbiddenDashes.forEach { d ->
                assertFalse("Forbidden dash U+${d.code.toString(16)} in ${kt.name}", txt.contains(d))
            }
        }
    }
}
