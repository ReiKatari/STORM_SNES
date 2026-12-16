package com.stormsnes.emulator.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.emulator.overlay.EditorElement
import com.stormsnes.emulator.ui.emulator.overlay.GridSnapMode
import com.stormsnes.emulator.ui.emulator.overlay.GuideKind
import com.stormsnes.emulator.ui.emulator.overlay.LayoutEditorSnapEngine
import com.stormsnes.emulator.ui.emulator.overlay.PlayfieldLayoutSolver
import com.stormsnes.emulator.ui.emulator.overlay.SnapSibling
import com.stormsnes.emulator.ui.emulator.overlay.VIS_SELECT
import com.stormsnes.emulator.ui.emulator.overlay.VIS_SPECIAL
import com.stormsnes.emulator.ui.emulator.overlay.VIS_START
import com.stormsnes.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormsnes.emulator.ui.emulator.overlay.isInsideFloatingStickZone
import com.stormsnes.emulator.ui.emulator.overlay.resolveNonDpadHitAt
import com.stormsnes.emulator.ui.emulator.overlay.resolvePillHitAt
import com.stormsnes.emulator.ui.emulator.overlay.resolvePlatformLayoutMeta
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.vulkandriver.VulkanDriverRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File

class OverlayStudioAndDriver13Test {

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
    fun specialAndSelectHaveAtLeast10DpGapAndNeverTriggerSimultaneously() {
        val density = 3.0f
        for (sys in listOf(ConsoleSystem.SUFAMI_TURBO, ConsoleSystem.SATELLAVIEW)) {
            val profile = SnesPrefs.defaultOverlayFor(sys)
            val meta = resolvePlatformLayoutMeta(sys, profile)
            for ((w, h) in listOf(2400f to 1080f, 1080f to 2400f)) {
                val rects = computeOverlayControlRects(w, h, sys, profile, densityPx = density)
                if (w > h) {
                    val gapPx = (rects.selectCenter.y - rects.selectH * 0.5f) -
                        (rects.specialCenter.y + rects.specialH * 0.5f)
                    assertTrue(
                        "Landscape gap between SPECIAL and SELECT must be >= 10dp for $sys (was ${gapPx / density}dp)",
                        gapPx >= 10f * density - 0.5f,
                    )
                }

                val hitSpecial = resolvePillHitAt(rects.specialCenter, rects, meta)
                assertEquals(NativeCore.KEY_SELECT or NativeCore.KEY_START, hitSpecial.coreMask)
                assertEquals(VIS_SPECIAL, hitSpecial.visualBit)
                assertNotEquals(VIS_SELECT, hitSpecial.visualBit)

                val hitSelect = resolvePillHitAt(rects.selectCenter, rects, meta)
                assertEquals(NativeCore.KEY_SELECT, hitSelect.coreMask)
                assertEquals(VIS_SELECT, hitSelect.visualBit)
                assertNotEquals(VIS_SPECIAL, hitSelect.visualBit)

                val hitStart = resolveNonDpadHitAt(rects.startCenter, rects, profile, meta)
                assertEquals(NativeCore.KEY_START, hitStart.coreMask)
                assertEquals(VIS_START, hitStart.visualBit)

                // Midpoint between SPECIAL and SELECT in landscape must never resolve to both
                if (w > h) {
                    val midY = (rects.specialCenter.y + rects.selectCenter.y) * 0.5f
                    val midHit = resolvePillHitAt(Offset(rects.selectCenter.x, midY), rects, meta)
                    assertEquals(0, midHit.visualBit)
                }
            }
        }
    }

    @Test
    fun msu1BadgeRemovedFromQuickDockBar() {
        val root = resolveRepoRoot()
        val dockKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadDockBar.kt")
            .readText(Charsets.UTF_8)
        assertFalse("GamepadDockBar must not render DockCompactBadge(\"MSU-1\"", dockKt.contains("DockCompactBadge(\"MSU-1\""))
        assertFalse(
            "statusBadgesPresent must not include isMsu1Active",
            dockKt.contains("statusBadgesPresent = showFpsBadge || !raMeasuredText.isNullOrBlank() || isMsu1Active"),
        )
        val popupKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadPlatformDockControls.kt")
            .readText(Charsets.UTF_8)
        assertTrue("System popup should still keep MSU-1 status badge", popupKt.contains("MSU-1"))
    }

    @Test
    fun layoutEditorSnapEngineGridGuidesAndMirrorSymmetryWork() {
        assertEquals(GridSnapMode.PCT_4, GridSnapMode.OFF.cycleNext())
        assertEquals(GridSnapMode.PCT_5, GridSnapMode.PCT_4.cycleNext())
        assertEquals(GridSnapMode.PCT_8, GridSnapMode.PCT_5.cycleNext())
        assertEquals(GridSnapMode.PCT_2, GridSnapMode.PCT_8.cycleNext())
        assertEquals(GridSnapMode.OFF, GridSnapMode.PCT_2.cycleNext())

        assertEquals(0.40f, LayoutEditorSnapEngine.snapToGrid(0.415f, GridSnapMode.PCT_4, 0.03f, 0.97f), 0.001f)
        assertEquals(0.42f, LayoutEditorSnapEngine.snapToGrid(0.415f, GridSnapMode.PCT_2, 0.03f, 0.97f), 0.001f)

        val siblings = listOf(
            SnapSibling(EditorElement.SHOULDER_R, xFraction = 0.85f, yFraction = 0.30f, halfWFrac = 0.04f, halfHFrac = 0.03f),
        )
        // Test mirror X guide + Y align guide with SHOULDER_R (mirror of 0.85 is 0.15)
        val snap = LayoutEditorSnapEngine.computeMagneticSnap(
            rawX = 0.153f,
            rawY = 0.302f,
            halfWFrac = 0.04f,
            halfHFrac = 0.03f,
            siblings = siblings,
            safeW = 2400f,
            safeH = 1080f,
            densityPx = 3f,
            gridMode = GridSnapMode.PCT_4,
            gameRectFrac = Rect(0.25f, 0.0f, 0.75f, 1.0f),
        )
        assertEquals(0.15f, snap.xFraction, 0.001f)
        assertEquals(0.30f, snap.yFraction, 0.001f)
        assertTrue(snap.guides.any { it.isVertical && it.kind == GuideKind.MIRROR_SYMMETRY })
        assertTrue(snap.guides.any { !it.isVertical && it.kind == GuideKind.SIBLING_ALIGN })

        // Test gameRect zero-overlap magnet on left edge (0.25 - 0.04 = 0.21)
        val edgeSnap = LayoutEditorSnapEngine.computeMagneticSnap(
            rawX = 0.212f,
            rawY = 0.503f,
            halfWFrac = 0.04f,
            halfHFrac = 0.03f,
            siblings = emptyList(),
            safeW = 2400f,
            safeH = 1080f,
            densityPx = 3f,
            gridMode = GridSnapMode.OFF,
            gameRectFrac = Rect(0.25f, 0.0f, 0.75f, 1.0f),
        )
        assertEquals(0.21f, edgeSnap.xFraction, 0.001f)
        assertEquals(0.50f, edgeSnap.yFraction, 0.001f)
        assertTrue(edgeSnap.guides.any { it.kind == GuideKind.EDGE_MAGNET })
        assertTrue(edgeSnap.guides.any { it.kind == GuideKind.CENTER_SYMMETRY })

        // Mirror L <-> R symmetry
        val baseCtrl = OrientationControlsLayout.defaultLandscape(ConsoleSystem.SNES)
        val mirrored = LayoutEditorSnapEngine.applyMirrorSymmetry(
            baseCtrl,
            EditorElement.SHOULDER_L,
            CustomControlPos(0.12f, 0.28f, 1.15f),
        )
        assertEquals(0.12f, mirrored.lPos.xFraction, 0.001f)
        assertEquals(0.88f, mirrored.rPos.xFraction, 0.001f)
        assertEquals(0.28f, mirrored.rPos.yFraction, 0.001f)
        assertEquals(1.15f, mirrored.rPos.scale, 0.001f)
    }

    @Test
    fun leftControlModesAndFloatingStickZonesWork() {
        val legacyStick = SystemOverlayProfile(useAnalogStick = true, leftControlMode = 0)
        assertEquals(1, legacyStick.effectiveLeftControlMode())

        val dpadProfile = SystemOverlayProfile(useAnalogStick = false, leftControlMode = 0)
        assertEquals(0, dpadProfile.effectiveLeftControlMode())

        val floatingProfile = SystemOverlayProfile(useAnalogStick = true, leftControlMode = 2)
        assertEquals(2, floatingProfile.effectiveLeftControlMode())

        val portrait = PlayfieldLayoutSolver.solve(
            containerW = 1080,
            containerH = 2400,
            nativeW = 256,
            nativeH = 224,
            skinId = SnesSkinId.NONE,
            aspectMode = 0,
            densityPx = 3f,
        )
        assertTrue(isInsideFloatingStickZone(Offset(250f, portrait.dockBarRect.bottom + 80f), portrait, swapDpadAndStick = false))
        assertFalse("Portrait touch inside dock bar must not activate floating stick", isInsideFloatingStickZone(Offset(250f, portrait.dockBarRect.top + 10f), portrait, swapDpadAndStick = false))
        assertFalse("Right half must not activate left floating stick when not swapped", isInsideFloatingStickZone(Offset(800f, portrait.dockBarRect.bottom + 80f), portrait, swapDpadAndStick = false))
        assertTrue("Right half activates floating stick in left-handed mode", isInsideFloatingStickZone(Offset(800f, portrait.dockBarRect.bottom + 80f), portrait, swapDpadAndStick = true))
    }

    @Test
    fun vulkanDriver13AndCoreConfigFlowReactivity() {
        assertEquals("13.0.0", VulkanDriverRepository.LATEST_STORM_DRIVER_VERSION)
        assertTrue(VulkanDriverRepository.STORM_DRIVER_MIRRORS.any { it.contains("STORM_DRIVER_13.0.0.zip") })
        val customMirrors = VulkanDriverRepository.stormDriverMirrorsFor("v13.1.0", "STORM_DRIVER_13.1.0.zip")
        assertTrue(customMirrors.any { it.contains("releases/download/13.1.0/STORM_DRIVER_13.1.0.zip") })

        val stormSpec = VulkanDriverRepository.ALL_REPOSITORIES.first { it.id == "storm_driver" }
        val json = """
            [
              {"id": 1, "tag_name": "12.0.0", "name": "STORM DRIVER 12.0.0", "published_at": "2026-10-01T00:00:00Z", "body": "old", "assets": [{"name": "STORM_DRIVER_12.0.0.zip", "browser_download_url": "https://example.com/12.zip", "size": 100}]},
              {"id": 2, "tag_name": "13.0.0", "name": "STORM DRIVER 13.0.0", "published_at": "2026-09-01T00:00:00Z", "body": "new", "assets": [{"name": "STORM_DRIVER_13.0.0.zip", "browser_download_url": "https://example.com/13.zip", "size": 200}]}
            ]
        """.trimIndent()
        val parsed = VulkanDriverRepository.parseReleasesJson(stormSpec, json, isOfflineFallback = false)
        assertEquals(2, parsed.size)
        assertEquals("13.0.0", parsed[0].tagName)
        assertTrue(parsed[0].assets[0].mirrorUrls.any { it.contains("STORM_DRIVER_13.0.0.zip") })

        // Verify SnesPrefs exposes reactive coreConfigFlow and SettingsViewModel binds directly to it
        val root = resolveRepoRoot()
        val vmTxt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsViewModel.kt").readText(Charsets.UTF_8)
        assertTrue(vmTxt.contains("SnesPrefs.coreConfigFlow"))
        assertFalse(SnesPrefs.coreConfigFlow.value.equals(null))
    }

    @Test
    fun noDuplicateShaderFilterCardsAndZeroForbiddenCodePatterns() {
        val root = resolveRepoRoot()
        val videoKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsVideoSection.kt").readText(Charsets.UTF_8)
        val searchKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsSearchDialog.kt").readText(Charsets.UTF_8)
        assertFalse("SettingsVideoSection must not have duplicate vid_builtin_filter card", videoKt.contains("vid_builtin_filter"))
        assertFalse("SettingsSearchDialog must not have duplicate vid_builtin_filter entry", searchKt.contains("vid_builtin_filter"))

        val filesToCheck = listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadDockBar.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadPlatformLayouts.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadTouchDispatcher.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorSnapEngine.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorRulersAndGuides.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorInspectorBar.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorComponents.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/OverlayPickerDialog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/OverlayPickerTabs.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/OverlayHotkeySettingsSection.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsOverlaySection.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsVideoSection.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsSearchDialog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsViewModel.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsScreen.kt",
            "app/src/main/java/com/stormsnes/emulator/vulkandriver/VulkanDriverRepository.kt",
            "app/src/main/java/com/stormsnes/emulator/vulkandriver/VulkanDriverManagerSheet.kt",
        )
        val forbiddenDashes = listOf('\u2012', '\u2013', '\u2014', '\u2015')
        val doubleBang = "!" + "!"
        for (rel in filesToCheck) {
            val f = File(root, rel)
            val txt = f.readText(Charsets.UTF_8)
            assertFalse("Kotlin double-bang found in $rel", txt.contains(doubleBang))
            forbiddenDashes.forEach { d ->
                assertFalse("Forbidden dash U+${d.code.toString(16)} found in $rel", txt.contains(d))
            }
        }
    }
}
