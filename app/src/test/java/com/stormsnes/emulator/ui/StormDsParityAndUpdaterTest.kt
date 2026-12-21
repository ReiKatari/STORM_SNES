package com.stormsnes.emulator.ui

import com.stormsnes.emulator.update.StormUpdateMirrorClient
import com.stormsnes.emulator.vulkandriver.DriverRepoCategory
import com.stormsnes.emulator.vulkandriver.VulkanDriverRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies 1:1 STORM DS parity invariants across Vulkan driver repositories,
 * STORM GAMES WORLD mirror sanitization, 10 Android locale resources, and Windows SnesLoc.
 */
class StormDsParityAndUpdaterTest {

    private val forbiddenDashes = listOf('\u2014', '\u2013', '\u2012', '\u2015')

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/src/main/res/values/strings.xml").isFile) {
                return cur
            }
            cur = cur.parentFile
        }
        error("Could not locate STORM SNES repository root from ${File(".").canonicalPath}")
    }

    private fun readKtDir(repoRoot: File, relDir: String): String {
        val dir = File(repoRoot, relDir)
        return (dir.listFiles { f -> f.isFile && f.extension == "kt" } ?: emptyArray())
            .sortedBy { it.name }
            .joinToString("\n") { it.readText(Charsets.UTF_8) }
    }

    @Test
    fun vulkanRepositoriesMatchStormDs15Catalog() {
        val repos = VulkanDriverRepository.ALL_REPOSITORIES
        assertEquals(15, repos.size)
        val ids = repos.map { it.id }.toSet()
        listOf(
            "storm_driver", "kimchi", "balemuni", "mrpurple", "weabchan",
            "whitebelyash", "crueter_8elite", "amaral", "winnative", "ak_turnip",
            "stevenmx_ci", "the412banner", "vauzi_710", "stevenmx_tools", "malisx2"
        ).forEach { expectedId ->
            assertTrue("Missing STORM DS repository $expectedId", expectedId in ids)
        }
        assertEquals(
            setOf(
                DriverRepoCategory.ALL,
                DriverRepoCategory.STORM,
                DriverRepoCategory.TURNIP,
                DriverRepoCategory.QUALCOMM_8XX,
                DriverRepoCategory.ADRENO_710,
            ),
            DriverRepoCategory.entries.toSet()
        )
    }

    @Test
    fun stormUpdateMirrorSanitizesUrlsCorrectly() {
        assertEquals(
            "https://stormgamesworld.ru/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk",
            StormUpdateMirrorClient.sanitizeSgwUrl("/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk")
        )
        assertEquals(
            "https://stormgamesworld.ru/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk",
            StormUpdateMirrorClient.sanitizeSgwUrl("https://0.0.0.0:4000/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk")
        )
        assertEquals(
            "https://stormgamesworld.ru/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk",
            StormUpdateMirrorClient.sanitizeSgwUrl("http://0.0.0.0:4000/uploads/programs/storm_snes/STORM_SNES_1.0.0.apk")
        )
        assertEquals(
            "https://stormgamesworld.ru/api/programs/releases?repo=STORM_SNES",
            StormUpdateMirrorClient.sanitizeSgwUrl("https://stormgamesworld.ru/api/programs/releases?repo=STORM_SNES")
        )
        assertEquals("", StormUpdateMirrorClient.sanitizeSgwUrl(""))
        assertEquals("", StormUpdateMirrorClient.sanitizeSgwUrl("null"))
    }

    @Test
    fun androidLocaleStringsContainCanonicalStormDsLabelsWithoutForbiddenDashes() {
        val repoRoot = resolveRepoRoot()
        val resRoot = File(repoRoot, "app/src/main/res")
        val valueDirs = resRoot.listFiles { f -> f.isDirectory && f.name.startsWith("values") }
            ?.sortedBy { it.name }
            ?: emptyList()
        assertEquals("Expected 12 Android locale values directories", 12, valueDirs.size)

        valueDirs.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            forbiddenDashes.forEach { ch ->
                assertFalse("Forbidden dash U+${ch.code.toString(16)} in ${dir.name}/strings.xml", xml.contains(ch))
            }
        }

        val ruXml = File(resRoot, "values-b+ru/strings.xml").readText(Charsets.UTF_8)
        listOf(
            "Пресет качества FSR",
            "Нативное сглаживание (100%)",
            "Супер качество (80%)",
            "Качество (67%)",
            "Баланс (59%)",
            "Производительность (50%)",
            "Ультра производительность (33%)",
            "Режим 3D-глубины",
            "Гироскопический 3D-параллакс (окно в глубину)",
            "Стереоскопический 3D-анаглиф (красный / голубой)",
            "Стереоскопический 3D горизонтальная стереопара (XR / VR)",
            "Центр драйверов Vulkan",
            "Для вашего ГПУ",
            "Системный драйвер ГПУ",
            "Очистить кэш шейдеров",
            "Что нового:",
            "Источник скачивания",
            "Обновить",
            "В фоновый режим",
        ).forEach { expected ->
            assertTrue("Missing canonical Russian STORM DS string '$expected' in values-b+ru", ruXml.contains(expected))
        }
    }

    @Test
    fun windowsLocalizationHasStormDsLabelsAndNoForbiddenDashes() {
        val repoRoot = resolveRepoRoot()
        val locFile = File(repoRoot, "windows/src/StormSnes.Core/Localization/SnesLoc.cs")
        val locText = locFile.readText(Charsets.UTF_8)
        forbiddenDashes.forEach { ch ->
            assertFalse("Forbidden dash U+${ch.code.toString(16)} in SnesLoc.cs", locText.contains(ch))
        }
        listOf(
            "Пресет качества FSR",
            "Режим 3D-глубины",
            "3D-параллакс (окно в глубину)",
            "ActionCancel",
            "UpdateOkBtn",
            "Depth3dSection",
        ).forEach { marker ->
            assertTrue("Missing '$marker' in SnesLoc.cs", locText.contains(marker))
        }
    }

    @Test
    fun v200ConsolesSkinsButtonStylesAndNativeKeysPresent() {
        val systems = com.stormsnes.emulator.model.ConsoleSystem.entries
        assertEquals(6, systems.size)
        systems.forEach { sys ->
            val skins = com.stormsnes.emulator.ui.emulator.skin.SnesSkinId.forSystem(sys)
            assertTrue("Expected >= 4 skins for $sys", skins.size >= 4)
        }
        assertTrue(com.stormsnes.emulator.ui.emulator.skin.SnesSkinId.entries.size >= 60)
        assertEquals(13, com.stormsnes.emulator.ui.emulator.overlay.ButtonThemeManager.STYLES.size)
        assertTrue(ru.stormgames.snes.NativeCore.KEY_X != 0)
        assertTrue(ru.stormgames.snes.NativeCore.KEY_Y != 0)
        assertTrue(ru.stormgames.snes.NativeCore.KEY_COIN != 0)
    }

    private fun readDirKotlinSources(repoRoot: File, relDir: String): String {
        val dir = File(repoRoot, relDir)
        return dir.listFiles { f -> f.isFile && f.extension == "kt" }
            ?.sortedBy { it.name }
            ?.joinToString("\n") { it.readText(Charsets.UTF_8) }
            .orEmpty()
    }

    @Test
    fun androidTopBarFollowsStormDsOrderWithoutSystemUpdate() {
        val repoRoot = resolveRepoRoot()
        val headerFile = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library/RomBrowserHeader.kt")
        val content = headerFile.readText(Charsets.UTF_8)
        val headerStart = content.indexOf("fun WatermelonLibraryHeader(")
        assertTrue("WatermelonLibraryHeader not found in RomBrowserHeader.kt", headerStart >= 0)
        val headerEnd = content.indexOf("internal fun LibrarySectionHeader(", startIndex = headerStart)
        assertTrue("End of WatermelonLibraryHeader not found", headerEnd > headerStart)
        val headerBody = content.substring(headerStart, headerEnd)

        val groupsIdx = headerBody.indexOf("Icons.Filled.Groups")
        val sgwIdx = headerBody.indexOf("Icons.Filled.CloudDownload")
        assertTrue("Icons.Filled.Groups missing in WatermelonLibraryHeader", groupsIdx >= 0)
        assertTrue("Icons.Filled.CloudDownload missing in WatermelonLibraryHeader", sgwIdx >= 0)
        assertTrue("Groups must precede CloudDownload in WatermelonLibraryHeader", groupsIdx < sgwIdx)
        assertFalse("SystemUpdate must not be in WatermelonLibraryHeader TopAppBar", headerBody.contains("SystemUpdate"))
        assertFalse("TopAppBar must not duplicate ViewList toggle", headerBody.contains("Icons.Filled.ViewList") || headerBody.contains("Icons.AutoMirrored.Filled.ViewList"))
        assertFalse("TopAppBar must not duplicate GridView toggle", headerBody.contains("Icons.Filled.GridView"))
        assertFalse("WatermelonLibraryHeader must not accept onToggleViewMode", headerBody.contains("onToggleViewMode"))

        val secStart = content.indexOf("internal fun LibrarySectionHeader(")
        assertTrue("LibrarySectionHeader not found", secStart >= 0)
        val secBody = content.substring(secStart)
        assertTrue("LibrarySectionHeader must host onToggleViewMode", secBody.contains("onToggleViewMode"))
        assertTrue("LibrarySectionHeader must render ViewList/GridView icon", secBody.contains("ViewList") && secBody.contains("Icons.Filled.GridView"))
    }

    @Test
    fun stormDsUiComponentsAndBottomBackBarDefaultExist() {
        val repoRoot = resolveRepoRoot()
        val components = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/common")
        val backBarStart = components.indexOf("fun StormBottomBackBar(")
        assertTrue("StormBottomBackBar not found", backBarStart >= 0)
        val backBarSig = components.substring(backBarStart, (backBarStart + 350).coerceAtMost(components.length))
        assertTrue("StormBottomBackBar must default to showDivider = false", backBarSig.contains("showDivider: Boolean = false"))

        listOf(
            "fun StormDsSwitch(",
            "fun StormDsPreferenceCard(",
            "fun StormDsDialogScaffold(",
        ).forEach { sig ->
            assertTrue("Missing $sig in ui/common", components.contains(sig))
        }

        val raUi = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/ra")
        listOf(
            "fun RetroAchievementsProfileCard(",
            "fun WatermelonAchievementCard(",
            "fun AchievementDetailOverlay(",
        ).forEach { sig ->
            assertTrue("Missing $sig in ui/ra", raUi.contains(sig))
        }

        val mpUi = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/MultiplayerDialog.kt")
            .readText(Charsets.UTF_8)
        assertTrue("Missing fun MultiplayerHubOverlay( in MultiplayerDialog.kt", mpUi.contains("fun MultiplayerHubOverlay("))
    }

    @Test
    fun windowsNavRailMatchesStormDsTabOrder() {
        val repoRoot = resolveRepoRoot()
        val navRail = File(repoRoot, "windows/src/StormSnes.UI/Views/Navigation/NavRailView.cs")
            .readText(Charsets.UTF_8)

        val expectedKinds = listOf(
            "NavSectionKind.Achievements",
            "NavSectionKind.Netplay",
            "NavSectionKind.Catalog",
            "NavSectionKind.SkinsAndOverlays",
            "NavSectionKind.Settings",
        )

        val addItemIndices = expectedKinds.map { kind ->
            navRail.indexOf("AddItem(").let {
                val pattern = Regex("""AddItem\([^,]+,\s*${Regex.escape(kind)}\b""")
                pattern.find(navRail)?.range?.first ?: -1
            }
        }
        assertTrue("Missing NavSectionKind in NavRailView AddItem calls: $addItemIndices", addItemIndices.all { it >= 0 })
        assertEquals("NavRailView AddItem order must match STORM DS", addItemIndices.sorted(), addItemIndices)

        val dockIndices = expectedKinds.map { kind ->
            val pattern = Regex("""AddDockBtn\([^,]+,\s*${Regex.escape(kind)}\b""")
            pattern.find(navRail)?.range?.first ?: -1
        }
        assertTrue("Missing NavSectionKind in NavRailView AddDockBtn calls: $dockIndices", dockIndices.all { it >= 0 })
        assertEquals("NavRailView AddDockBtn order must match STORM DS", dockIndices.sorted(), dockIndices)
    }

    @Test
    fun stormDs220DialogScaffoldsAndCanonicalNamesMatch() {
        val repoRoot = resolveRepoRoot()

        val components = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/common")
        assertTrue(components.contains(".fillMaxHeight(maxHeightFraction)"))
        assertTrue(components.contains("0.82f"))
        assertTrue(components.contains("Slider("))

        val updateDialogs = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/update")
        assertTrue(updateDialogs.contains("fun StormUpdateDialogCardShell("))

        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuOverlay.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/RamCheatFinderDialog.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/library/MainActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/romdetails/RomDetailsActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt",
        ).forEach { rel ->
            val src = File(repoRoot, rel).readText(Charsets.UTF_8)
            assertFalse("Legacy StormModalDialog found in $rel", src.contains("StormModalDialog("))
        }
        assertFalse(
            "Legacy StormModalDialog found in vulkandriver",
            readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/vulkandriver").contains("StormModalDialog("),
        )

        val ruXml = File(repoRoot, "app/src/main/res/values-b+ru/strings.xml").readText(Charsets.UTF_8)
        listOf(
            "Система и BIOS",
            "Видео и графика",
            "Звуковые настройки",
            "Управление и геймпады",
            "Папки и список игр",
            "Сохранения",
            "Основные",
            "О программе и благодарности",
            "Внутреннее разрешение",
            "%dx Нативное",
            "Графический рендерер",
            "Фильтрация текстур",
            "Резкость FSR 3.1 RCAS",
            "Включить звук",
            "Громкость",
            "Задержка звука",
            "Стиль карточек игр",
            "Тема оформления",
            "Акцентный цвет темы",
            "Язык приложения",
            "Источник загрузки обновлений по умолчанию",
        ).forEach { expected ->
            assertTrue("Missing RU canonical STORM DS label '$expected'", ruXml.contains(expected))
        }

        val enXml = File(repoRoot, "app/src/main/res/values/strings.xml").readText(Charsets.UTF_8)
        listOf(
            "Internal resolution",
            "%dx Native",
            "Enable sound",
            "Appearance and themes",
            "Library card style",
            "Accent color",
        ).forEach { expected ->
            assertTrue("Missing EN canonical STORM DS label '$expected'", enXml.contains(expected))
        }

        val gbcaLoc = File(repoRoot, "windows/src/StormSnes.Core/Localization/SnesLoc.cs").readText(Charsets.UTF_8)
        listOf(
            "Система и BIOS",
            "Видео и графика",
            "Звуковые настройки",
            "Управление и геймпады",
            "Основные",
            "О программе и благодарности",
            "Внутреннее разрешение:",
            "1x Нативное",
            "Графический рендерер:",
            "Фильтрация текстур:",
            "Резкость FSR RCAS:",
            "Тема оформления",
            "Акцентный цвет темы",
            "Язык приложения:",
        ).forEach { expected ->
            assertTrue("Missing Windows SnesLoc RU label '$expected'", gbcaLoc.contains(expected))
        }
    }

    @Test
    fun unifiedCoreSettingsResponsiveTopBarAndOptimizationsPresent() {
        val repoRoot = resolveRepoRoot()

        val defaultCfg = com.stormsnes.emulator.model.SnesCoreConfig()
        assertEquals(
            "Vulkan (1) must be the default graphics backend with safe OpenGL fallback",
            1,
            defaultCfg.graphicsBackend,
        )

        val browserSrc = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library")
        assertFalse("showMultiplayerInTopBar hiding must be removed", browserSrc.contains("showMultiplayerInTopBar"))
        assertTrue(browserSrc.contains(".weight(1f)"))
        assertTrue(browserSrc.contains("TextOverflow.Ellipsis"))
        assertFalse("menu_multiplayer must not be in ui/library", browserSrc.contains("menu_multiplayer"))
        assertTrue("LibrarySectionHeader must support inFolder", browserSrc.contains("inFolder: Boolean"))
        assertTrue("LibrarySectionHeader must use R.string.rom_games_count", browserSrc.contains("R.string.rom_games_count"))

        val headerSrc = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library/RomBrowserHeader.kt")
            .readText(Charsets.UTF_8)
        val overflowStart = headerSrc.indexOf("DropdownMenu(expanded = overflowOpen")
        val overflowEnd = headerSrc.indexOf("onClick = onOpenSettings", startIndex = overflowStart)
        assertTrue(overflowStart > 0 && overflowEnd > overflowStart)
        val overflowBody = headerSrc.substring(overflowStart, overflowEnd)
        assertFalse("add_rom_folder must not be in overflow menu", overflowBody.contains("R.string.add_rom_folder"))
        assertFalse("menu_multiplayer must not be in overflow menu", overflowBody.contains("R.string.menu_multiplayer"))
        val expectedOverflowOrder = listOf(
            "R.string.open_rom_file",
            "R.string.menu_random_rom",
            "R.string.refresh_library",
            "R.string.check_updates",
            "R.string.sgw_store_title",
            "R.string.menu_player_stats",
            "R.string.menu_report_problem",
        )
        val overflowIndices = expectedOverflowOrder.map { overflowBody.indexOf(it) }
        assertTrue("Missing overflow menu items: $overflowIndices", overflowIndices.all { it >= 0 })
        assertEquals("Overflow menu order must match STORM DS", overflowIndices.sorted(), overflowIndices)

        val settingsSrc = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings")
        assertTrue(settingsSrc.contains("controlsTabSystem"))
        assertTrue(settingsSrc.contains("vid_color_correction_title"))
        assertTrue(settingsSrc.contains("vid_hires_blend"))
        assertFalse(settingsSrc.contains("mp_show_topbar_title"))
        assertFalse(settingsSrc.contains("showGbCoreChoice"))
        assertFalse(settingsSrc.contains("showGbcCoreChoice"))
        assertFalse("Renderer choice must not contain OpenGL ES 3.2", settingsSrc.contains("\"OpenGL ES 3.2\""))
        assertFalse("Renderer choice must not contain Vulkan 1.1+", settingsSrc.contains("\"Vulkan 1.1+\""))
        assertTrue(settingsSrc.contains("\"OpenGL\"") && settingsSrc.contains("\"Vulkan\""))
        assertTrue(settingsSrc.contains("R.string.opt_lite_desc"))
        assertTrue(settingsSrc.contains("R.string.storm_compiler_mode_ultra_desc"))
        assertTrue(settingsSrc.contains("R.string.storm_compiler_mode_auto_desc"))

        val pauseSrc = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuOverlay.kt")
            .readText(Charsets.UTF_8)
        assertFalse(pauseSrc.contains("CoreEngineDialog"))

        val coreMentionRegex = Regex("""(mGBA|SameBoy|PokeMini)""", RegexOption.IGNORE_CASE)
        val xmlStrRegex = Regex("""<string\s+[^>]*name="([^"]+)"[^>]*>(.*?)</string>""")
        listOf(
            "app/src/main/res/values/strings.xml",
            "app/src/main/res/values-b+ru/strings.xml",
        ).forEach { rel ->
            File(repoRoot, rel).readLines(Charsets.UTF_8).forEachIndexed { idx, line ->
                val m = xmlStrRegex.find(line)
                if (m != null) {
                    val key = m.groupValues[1]
                    val value = m.groupValues[2]
                    assertFalse("Upstream core mention in $rel:${idx + 1} ($key): $value", coreMentionRegex.containsMatchIn(value))
                }
            }
        }
        val kvRegex = Regex("""\["([^"]+)"\]\s*=\s*"([^"]*)"""")
        File(repoRoot, "windows/src/StormSnes.Core/Localization/SnesLoc.cs")
            .readLines(Charsets.UTF_8)
            .forEachIndexed { idx, line ->
                val m = kvRegex.find(line)
                if (m != null) {
                    assertFalse(
                        "Upstream core mention in SnesLoc.cs:${idx + 1} (${m.groupValues[1]})",
                        coreMentionRegex.containsMatchIn(m.groupValues[2]),
                    )
                }
            }

        val internalHpp = File(repoRoot, "core/src/storm_internal.hpp").readText(Charsets.UTF_8)
        assertTrue("Missing RGB555 Color LUT optimization in storm_internal.hpp", internalHpp.contains("rgb555_lut"))
        assertTrue("Missing O(1) Rewind tail_idx_ optimization in storm_internal.hpp", internalHpp.contains("tail_idx_"))
        assertTrue("Missing lock-free std::atomic ring cursors in storm_internal.hpp", internalHpp.contains("std::atomic"))
    }

    @Test
    fun homeScreenFiltersBadgesAndWindowsParityMatchStormDs() {
        val repoRoot = resolveRepoRoot()

        val filtersSrc = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library/RomBrowserFilters.kt")
            .readText(Charsets.UTF_8)
        val fcStart = filtersSrc.indexOf("internal fun FilterChipsRow(")
        val fcEnd = filtersSrc.indexOf("internal fun ModFilterChipsRow(", startIndex = fcStart)
        assertTrue("FilterChipsRow not found", fcStart >= 0 && fcEnd > fcStart)
        val listBlockStart = filtersSrc.indexOf("listOf(", startIndex = fcStart)
        val listBlockEnd = filtersSrc.indexOf("val accentColor", startIndex = listBlockStart)
        val filterListBlock = filtersSrc.substring(listBlockStart, listBlockEnd)
        assertTrue("RUS_TRANSLATIONS must be wired in primary FilterChipsRow", filterListBlock.contains("RomFilter.RUS_TRANSLATIONS"))

        val romCardSrc = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library/RomGridCard.kt")
            .readText(Charsets.UTF_8)
        assertTrue("RomGridCard must use WW canonical fallback", romCardSrc.contains("\"WW\""))
        assertFalse("RomGridCard must not return WLD badge", romCardSrc.contains("to \"WLD\""))

        val sgwSrc = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/sgw")
        assertTrue(
            "SGW coverage pill must join type and % with space, not middle dot",
            sgwSrc.contains("listOfNotNull(typePart, progPart).joinToString(\" \")"),
        )

        val fcBody = filtersSrc.substring(fcStart, fcEnd)
        listOf("rom_filter_all", "rom_filter_favorites", "library_filter_recent", "library_filter_unplayed", "library_filter_has_saves", "library_filter_ra").forEach { token ->
            assertTrue("FilterChipsRow missing $token", fcBody.contains(token))
        }

        val ruXml = File(repoRoot, "app/src/main/res/values-b+ru/strings.xml").readText(Charsets.UTF_8)
        listOf(
            "Все игры",
            "Избранные",
            "Недавно играли",
            "Не запускались",
            "С сохранениями",
            "Игры с достижениями не найдены",
            "У вас пока нет избранных игр",
        ).forEach { expected ->
            assertTrue("Missing RU STORM DS home string '$expected'", ruXml.contains(expected))
        }

        val resRoot = File(repoRoot, "app/src/main/res")
        val xmlKeyRegex = Regex("""<string\s+name="([^"]+)"[^>]*>""")
        val localeDirs = resRoot.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.sortedBy { it.name } ?: emptyList()
        assertEquals(12, localeDirs.size)
        val keySets = localeDirs.associate { dir ->
            val keys = dir.listFiles { f -> f.isFile && f.name.startsWith("strings") && f.extension == "xml" }
                ?.sortedBy { it.name }
                ?.flatMap { f -> xmlKeyRegex.findAll(f.readText(Charsets.UTF_8)).map { it.groupValues[1] }.toList() }
                ?.toSet()
                ?: emptySet()
            dir.name to keys
        }
        val baseKeys = keySets.getValue("values")
        keySets.forEach { (dir, keys) ->
            assertEquals("Locale $dir string key mismatch", baseKeys, keys)
        }

        val bentoSrc = File(repoRoot, "windows/src/StormSnes.UI/Views/Bento/BentoWorkspaceView.cs")
            .readText(Charsets.UTF_8)
        assertTrue("Windows BentoWorkspaceView missing WithAchievements filter", bentoSrc.contains("WorkspaceFilterKind.WithAchievements"))
        assertTrue("Windows BentoWorkspaceView missing FilterWithAchievements loc key", bentoSrc.contains("FilterWithAchievements"))

        val androidExtractor = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/model/RomModTagExtractor.kt").readText(Charsets.UTF_8)
        val windowsExtractor = File(repoRoot, "windows/src/StormSnes.Core/Library/RomModTagExtractor.cs").readText(Charsets.UTF_8)
        assertTrue("Android RomModTagExtractor missing sfc|smc|swc extensions", androidExtractor.contains("sfc|smc|swc"))
        assertTrue("Windows RomModTagExtractor missing sfc|smc|swc extensions", windowsExtractor.contains("sfc|smc|swc"))
    }

    @Test
    fun stormCoreUnifiedBrandingCompilerAndSettingsDeduplicationPresent() {
        val repoRoot = resolveRepoRoot()

        val coreH = File(repoRoot, "core/include/storm_snes_core.h").readText(Charsets.UTF_8)
        assertTrue(coreH.contains("STORM_CORE_BRAND_NAME"))
        assertTrue(coreH.contains("\"STORM CORE\""))
        assertTrue(coreH.contains("\"STORM COMPILER\""))
        assertTrue(coreH.contains("StormSnesCompilerStats"))
        assertTrue(coreH.contains("storm_snes_set_compiler_config"))
        assertTrue(coreH.contains("storm_snes_get_compiler_stats"))

        val coreCpp = File(repoRoot, "core/src/storm_snes_core.cpp").readText(Charsets.UTF_8)
        assertTrue(coreCpp.contains("STORM_CORE_BRAND_NAME"))
        assertTrue(coreCpp.contains("fastmem()"))

        val compilerHpp = File(repoRoot, "core/src/storm_compiler.hpp").readText(Charsets.UTF_8)
        val compilerCpp = File(repoRoot, "core/src/storm_compiler.cpp").readText(Charsets.UTF_8)
        listOf("FastMemCache", "swizzle_rgba_to_bgra", "blend_ghosting_row", "diff_segment_64", "xor_update_segment_64").forEach { sym ->
            assertTrue("storm_compiler.hpp missing $sym", compilerHpp.contains(sym))
        }
        assertTrue("storm_compiler.cpp must implement NEON and SSE2 SIMD paths", compilerCpp.contains("arm_neon.h") && compilerCpp.contains("emmintrin.h"))

        val gles3Cpp = File(repoRoot, "core/jni/storm_gles3_renderer.cpp").readText(Charsets.UTF_8)
        assertTrue("storm_gles3_renderer.cpp missing PBO async upload", gles3Cpp.contains("upload_texture_pbo") && gles3Cpp.contains("GL_PIXEL_UNPACK_BUFFER"))

        assertEquals("STORM CORE", ru.stormgames.snes.NativeCore.CORE_BRAND_NAME)
        val defaultCfg = com.stormsnes.emulator.model.SnesCoreConfig()
        assertTrue("STORM COMPILER must be enabled by default", defaultCfg.enableStormCompiler)
        assertEquals(ru.stormgames.snes.NativeCore.COMPILER_AUTO, defaultCfg.stormCompilerMode)

        val settingsKt = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings")
        assertTrue(settingsKt.contains("enable_storm_compiler"))
        assertTrue(settingsKt.contains("SettingsChoiceKind.STORM_COMPILER_MODE"))
        assertTrue(settingsKt.contains("vid_cat_color_effects"))

        val emuKt = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator")
        assertTrue(emuKt.contains("NativeCore.nativeSetCompilerConfig"))
        assertTrue(emuKt.contains("NativeCore.CORE_BRAND_NAME"))

        val winBindings = File(repoRoot, "windows/src/StormSnes.Core/Native/NativeCoreBindings.cs").readText(Charsets.UTF_8)
        assertTrue(winBindings.contains("StormSnesCompilerStats"))
        assertTrue(winBindings.contains("storm_snes_set_compiler_config"))

        val winSession = File(repoRoot, "windows/src/StormSnes.Core/Engine/SnesEmulatorSession.cs").readText(Charsets.UTF_8)
        assertTrue(winSession.contains("\"STORM CORE\""))
        assertTrue(winSession.contains("storm_snes_set_compiler_config"))

        val bentoHw = File(repoRoot, "windows/src/StormSnes.UI/Views/Bento/BentoHardwareCard.cs").readText(Charsets.UTF_8)
        assertTrue(bentoHw.contains("STORM CORE"))
        assertTrue(bentoHw.contains("BentoCompilerPrefix"))
        assertFalse("BentoHardwareCard must not expose per-system PreferredCoreGb", bentoHw.contains("PreferredCoreGb"))

        val winSettings = File(repoRoot, "windows/src/StormSnes.UI/Views/Settings/SettingsView.cs").readText(Charsets.UTF_8)
        val coreStart = winSettings.indexOf("private void BuildCoreTab(")
        val romStart = winSettings.indexOf("private Border BuildRomFoldersCard(")
        val videoStart = winSettings.indexOf("private void BuildVideoTab(")
        val coversStart = winSettings.indexOf("private void BuildCoversBadgesTab(")
        val mpStart = winSettings.indexOf("private void BuildMultiplayerTab(")
        assertTrue(coreStart in 1 until romStart && romStart < videoStart && videoStart < coversStart && coversStart < mpStart)

        val coreBody = winSettings.substring(coreStart, romStart)
        val videoBody = winSettings.substring(videoStart, coversStart)
        val coversBody = winSettings.substring(coversStart, mpStart)

        assertTrue("BuildCoreTab must host STORM COMPILER", coreBody.contains("SetEnableStormCompiler"))
        assertTrue("BuildCoreTab must host CPU Overclock", coreBody.contains("SetCpuOverclockLabel"))
        assertTrue("BuildCoreTab must host Frame Skip", coreBody.contains("SetFrameSkipLabel"))
        assertFalse("BuildCoreTab must not host ROM Folders", coreBody.contains("BuildRomFoldersCard("))

        assertFalse("BuildVideoTab must not duplicate CPU Overclock", videoBody.contains("SetCpuOverclockLabel"))
        assertFalse("BuildVideoTab must not duplicate Frame Skip", videoBody.contains("SetFrameSkipLabel"))
        assertTrue("BuildCoversBadgesTab must host ROM Folders", coversBody.contains("BuildRomFoldersCard("))

        val forbiddenDashes = listOf("\u2014", "\u2013", "\u2012", "\u2015")
        listOf(
            "app/src/main/res/values/strings.xml",
            "app/src/main/res/values-b+ru/strings.xml",
            "windows/src/StormSnes.Core/Localization/SnesLoc.cs",
            "core/src/storm_compiler.hpp",
            "core/src/storm_compiler.cpp",
        ).forEach { rel ->
            val txt = File(repoRoot, rel).readText(Charsets.UTF_8)
            forbiddenDashes.forEach { d ->
                assertFalse("Forbidden dash $d in $rel", txt.contains(d))
            }
        }
    }

    @Test
    fun stormDsUiParitySingleViewToggleAndIconlessSettingsAndRaInvariants() {
        val repoRoot = resolveRepoRoot()

        val headerKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/library/RomBrowserHeader.kt")
            .readText(Charsets.UTF_8).replace("\r\n", "\n")
        val topHeaderStart = headerKt.indexOf("internal fun WatermelonLibraryHeader(")
        val topHeaderEnd = headerKt.indexOf("internal fun LibrarySectionHeader(", topHeaderStart + 1)
        assertTrue(topHeaderStart > 0 && topHeaderEnd > topHeaderStart)
        val topHeaderBody = headerKt.substring(topHeaderStart, topHeaderEnd)
        assertFalse("Top bar must not contain view mode toggle button", topHeaderBody.contains("onToggleViewMode"))
        assertFalse("Top bar must not show ViewModule/ViewList icons", topHeaderBody.contains("ViewModule") || topHeaderBody.contains("ViewList"))

        val secHeaderStart = headerKt.indexOf("internal fun LibrarySectionHeader(")
        assertTrue(secHeaderStart > 0)
        val secHeaderBody = headerKt.substring(secHeaderStart)
        assertTrue("LibrarySectionHeader must keep single view toggle right of Всего игр", secHeaderBody.contains("onToggleViewMode"))

        val settingsKt = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings")
            .replace("\r\n", "\n")
        assertFalse("Settings UI must not use GridSelectChip", settingsKt.contains("GridSelectChip"))
        assertFalse("Settings UI must not use BiosChip", settingsKt.contains("BiosChip"))
        assertFalse(
            "Settings UI must not wrap RetroAchievementsSettingsContent in extra padded Box/Column",
            settingsKt.contains("padding(horizontal = 16.dp)) { RetroAchievementsSettingsContent("),
        )
        val subPagesBody = listOf(
            "SettingsCoreBiosSection.kt",
            "SettingsVideoSection.kt",
            "SettingsAudioSection.kt",
            "SettingsOverlaySection.kt",
            "SettingsInputSection.kt",
            "SettingsNetworkRaSection.kt",
            "SettingsSystemSection.kt",
        ).joinToString("\n") { name ->
            File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/$name").readText(Charsets.UTF_8)
        }
        val iconMatches = Regex("""icon\s*=\s*Icons\.[^\s,)]+""").findAll(subPagesBody).map { it.value }.toList()
        assertEquals(
            "Sub-pages must have no leading icons except SAF folder picker and Refresh on check_updates",
            listOf("icon = Icons.Filled.Folder", "icon = Icons.Filled.Refresh"),
            iconMatches,
        )

        val raKt = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/ra")
            .replace("\r\n", "\n")
        val raSettingsStart = raKt.indexOf("fun RetroAchievementsSettingsContent(")
        val raSettingsEnd = raKt.indexOf("if (showLoginModal) {", raSettingsStart)
        assertTrue(raSettingsStart > 0 && raSettingsEnd > raSettingsStart)
        val raSettingsBody = raKt.substring(raSettingsStart, raSettingsEnd)
        assertFalse("RetroAchievementsSettingsContent must not pass leading icons", raSettingsBody.contains("icon = Icons."))
        assertTrue("RA integration must check logged-in state", raSettingsBody.contains("if (profile.connected)"))
        assertTrue("RA rich presence must hide in hardcore mode", raSettingsBody.contains("if (!hardcore)"))

        val romDetailsKt = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/romdetails")
        assertTrue(romDetailsKt.contains("ConfigSection("))
        assertTrue(romDetailsKt.contains("ConfigRow("))
        assertTrue(romDetailsKt.contains("ConfigToggleRow("))

        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/library/RomBrowserScreen.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt",
            "windows/src/StormSnes.UI/Views/Settings/SettingsView.cs",
            "windows/src/StormSnes.UI/Views/Emulation/EmulationPauseOverlay.cs",
            "windows/src/StormSnes.UI/Views/Bento/BentoWorkspaceView.cs",
        ).forEach { rel ->
            val txt = File(repoRoot, rel).readText(Charsets.UTF_8)
            forbiddenDashes.forEach { d ->
                assertFalse("Forbidden dash $d in $rel", txt.contains(d))
            }
        }
        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/ra",
            "app/src/main/java/com/stormsnes/emulator/ui/common",
            "app/src/main/java/com/stormsnes/emulator/ui/romdetails",
        ).forEach { relDir ->
            val txt = readKtDir(repoRoot, relDir)
            forbiddenDashes.forEach { d ->
                assertFalse("Forbidden dash $d in $relDir", txt.contains(d))
            }
        }
    }

    @Test
    fun stormDs240ParityRegionsUppercaseRendererAndVersionPresent() {
        val repoRoot = resolveRepoRoot()

        val gradle = File(repoRoot, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradle.contains("versionCode = 154"))
        assertTrue(gradle.contains("versionName = \"1.4.14\""))

        val coreHeader = File(repoRoot, "core/include/storm_snes_core.h").readText(Charsets.UTF_8)
        assertTrue(coreHeader.contains("#define STORM_SNES_VERSION_STRING \"1.4.14\""))

        val installerPs1 = File(repoRoot, "windows/Build_Installer.ps1").readText(Charsets.UTF_8)
        assertTrue(Regex("\\\$appVersion\\s*=\\s*\"\\d+\\.\\d+\\.\\d+\"").containsMatchIn(installerPs1))

        val gbcaLoc = File(repoRoot, "windows/src/StormSnes.Core/Localization/SnesLoc.cs").readText(Charsets.UTF_8)
        assertTrue(Regex("""public const string AppVersion\s*=\s*"\d+\.\d+\.\d+";""").containsMatchIn(gbcaLoc))
        listOf("USA", "EUR", "JPN", "RUS", "WW").forEach { code ->
            assertTrue("Missing canonical region $code in SnesLoc", gbcaLoc.contains("\"$code\""))
        }
        assertFalse(gbcaLoc.contains("STORM 3D boot splash"))
        assertFalse(gbcaLoc.contains("STORM themes"))
        assertFalse(gbcaLoc.contains("STORM-Designvorlagen"))

        val resRoot = File(repoRoot, "app/src/main/res")
        val stormLowerRe = Regex("""STORM [A-Za-zА-Яа-яЁё]*[a-zа-яё]""")
        resRoot.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            assertFalse(
                "Lowercase after 'STORM ' found in ${dir.name}/strings.xml",
                stormLowerRe.containsMatchIn(xml),
            )
            listOf("region_usa", "region_europe", "region_japan", "region_russia", "region_world").forEach { k ->
                assertFalse("Localized region name leaked in ${dir.name}/strings.xml for $k", Regex("""name="$k">(США|Европа|Япония|Россия|Europe|Japan|Russia|World)<""").containsMatchIn(xml))
            }
        }

        val skinView = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/skin/ConsoleSkinOverlayView.kt").readText(Charsets.UTF_8)
        assertTrue(skinView.contains("SNES_STORM_AURORA"))

        val winSkin = File(repoRoot, "windows/src/StormSnes.UI/Views/Emulation/SnesConsoleSkinRenderer.cs").readText(Charsets.UTF_8)
        assertTrue(winSkin.contains("STORM Aurora SFC"))

        val winOverlay = File(repoRoot, "windows/src/StormSnes.UI/Views/Emulation/SnesOverlayRenderer.cs").readText(Charsets.UTF_8)
        assertFalse(winOverlay.contains("STORM Neon"))
        assertTrue(winOverlay.contains("STORM NEON"))

        val updDialogs = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/update")
        assertTrue(updDialogs.contains("preferredSource: String = \"auto\""))

        val winSettings = File(repoRoot, "windows/src/StormSnes.UI/Views/Settings/SettingsView.cs").readText(Charsets.UTF_8)
        assertTrue(winSettings.contains("[\"OpenGL\", \"Vulkan\"]"))
        assertTrue(winSettings.contains("RendererApiInfoFormat"))
        assertTrue(winSettings.contains("CreateComboWithDesc("))
    }

    @Test
    fun stormDs250ParityAllSgwPlatformsAndCompactConfirmDialogs() {
        val repoRoot = resolveRepoRoot()

        val sgwModels = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/sgw/SgwModels.kt").readText(Charsets.UTF_8)
        listOf(
            "Super Nintendo Entertainment System",
            "Nintendo Super Famicom",
            "Nintendo Satellaview",
            "Bandai Sufami Turbo",
            "Nintendo Super System",
            "Super Nintendo Entertainment System (MSU-1)",
        ).forEach { name ->
            assertTrue("Missing SGW platform '$name' in SgwModels.kt", sgwModels.contains("\"$name\""))
        }
        listOf("197", "198", "583", "584", "522").forEach { id ->
            assertTrue("Missing SGW platformId $id in SgwModels.kt", sgwModels.contains(id))
        }
        listOf("Analogue Pocket", "GB Studio", "646", "847").forEach { removed ->
            assertFalse("Removed SGW platform '$removed' must not be in SgwModels.kt", sgwModels.contains(removed))
        }

        val sgwScreen = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/sgw")
        listOf("sgw_tab_snes", "sgw_tab_sfc", "sgw_tab_bsx", "sgw_tab_sufami", "sgw_tab_nss", "sgw_tab_msu1")
            .forEach { key ->
                assertTrue("Missing SGW tab string ref $key", sgwScreen.contains(key))
            }
        listOf("sgw_tab_pocket", "sgw_tab_gb_studio").forEach { removed ->
            assertFalse("Removed SGW tab ref $removed must not be in StormGamesWorldScreen.kt", sgwScreen.contains(removed))
        }

        val resRoot = File(repoRoot, "app/src/main/res")
        resRoot.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.forEach { dir ->
            val xml = File(dir, "strings_snes.xml").readText(Charsets.UTF_8)
            assertTrue("${dir.name}/strings_snes.xml missing sgw_tab_snes", xml.contains("name=\"sgw_tab_snes\""))
            assertFalse("${dir.name}/strings_snes.xml must not contain sgw_tab_pocket", xml.contains("sgw_tab_pocket"))
            assertFalse("${dir.name}/strings_snes.xml must not contain sgw_tab_gb_studio", xml.contains("sgw_tab_gb_studio"))
        }

        val winSgw = File(repoRoot, "windows/src/StormSnes.Core/Subsystems/SgwCatalogService.cs").readText(Charsets.UTF_8)
        assertTrue("Windows SgwCatalogService missing FallbackSnesPlatformId = 197", winSgw.contains("FallbackSnesPlatformId = 197"))
        listOf("FallbackPocketPlatformId", "FallbackGbStudioPlatformId", "Analogue Pocket").forEach { removed ->
            assertFalse("Windows SgwCatalogService must not contain $removed", winSgw.contains(removed))
        }

        val winCatalog = File(repoRoot, "windows/src/StormSnes.UI/Views/Sections/CatalogView.cs").readText(Charsets.UTF_8)
        listOf("Super Nintendo Entertainment System", "Nintendo Super Famicom", "Nintendo Satellaview", "Bandai Sufami Turbo", "Nintendo Super System", "Super Nintendo Entertainment System (MSU-1)")
            .forEach { fullName ->
                assertTrue("Windows CatalogView missing full name '$fullName'", winCatalog.contains(fullName))
            }
        listOf("Analogue Pocket", "GB Studio").forEach { removed ->
            assertFalse("Windows CatalogView must not contain '$removed'", winCatalog.contains(removed))
        }
        assertFalse("Windows CatalogView must not auto-hide PokemonMini chip", winCatalog.contains("CatalogFilterKind.Snes => hasPm"))

        val watermelonKt = readKtDir(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/common")
        assertTrue(watermelonKt.contains("fun StormDsCompactConfirmDialog("))
        assertTrue(watermelonKt.contains("fillHeight: Boolean = true"))

        val pauseKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuOverlay.kt").readText(Charsets.UTF_8)
        assertTrue("PauseMenuOverlay must use compact PauseConfirmationModal matching STORM DS", pauseKt.contains("PauseConfirmationModal("))

        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsScreen.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/library/MainActivity.kt",
            "app/src/main/java/com/stormsnes/emulator/ui/romdetails/RomDetailsActivity.kt",
        ).forEach { rel ->
            val src = File(repoRoot, rel).readText(Charsets.UTF_8)
            assertTrue("$rel must use StormDsCompactConfirmDialog for confirmations", src.contains("StormDsCompactConfirmDialog("))
        }
        listOf(
            "app/src/main/java/com/stormsnes/emulator/ui/romdetails",
            "app/src/main/java/com/stormsnes/emulator/vulkandriver",
            "app/src/main/java/com/stormsnes/emulator/ui/ra",
        ).forEach { relDir ->
            val src = readKtDir(repoRoot, relDir)
            assertTrue("$relDir must use StormDsCompactConfirmDialog for confirmations", src.contains("StormDsCompactConfirmDialog("))
        }
    }

    @Test
    fun stormDs260ParitySkinDefaultOffZeroOverlapEditorRightStickAndTurbo() {
        val repoRoot = resolveRepoRoot()

        val coreCfg = com.stormsnes.emulator.model.SnesCoreConfig()
        assertFalse("Android 3D console shell must be OFF by default", coreCfg.consoleSkinEnabled)
        assertEquals(15, coreCfg.turboRateHz)

        val phys = com.stormsnes.emulator.model.PhysicalAction.entries
        assertTrue(phys.contains(com.stormsnes.emulator.model.PhysicalAction.TURBO_A))
        assertTrue(phys.contains(com.stormsnes.emulator.model.PhysicalAction.TURBO_B))
        assertTrue(phys.contains(com.stormsnes.emulator.model.PhysicalAction.TURBO_L))
        assertTrue(phys.contains(com.stormsnes.emulator.model.PhysicalAction.TURBO_R))

        val winSettings = File(repoRoot, "windows/src/StormSnes.Core/Configuration/SnesSettingsStore.cs").readText(Charsets.UTF_8)
        assertTrue("Windows ConsoleSkinEnabled must default to false", winSettings.contains("public bool ConsoleSkinEnabled { get; set; } = false;"))

        val winGamepad = File(repoRoot, "windows/src/StormSnes.Core/Input/XInputGamepadService.cs").readText(Charsets.UTF_8)
        assertTrue("Windows gamepad service must poll sThumbRX/sThumbRY", winGamepad.contains("sThumbRX") && winGamepad.contains("sThumbRY"))
        assertTrue("Windows gamepad service must expose PollFullState", winGamepad.contains("PollFullState("))

        val layoutEditor = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/LayoutEditorActivity.kt").readText(Charsets.UTF_8)
        assertTrue("LayoutEditorActivity must isolate canvas with clipToBounds", layoutEditor.contains(".clipToBounds()"))
        assertTrue("LayoutEditorActivity must use StormDsDialogScaffold for screen settings modal", layoutEditor.contains("title = stringResource(R.string.layout_screen_btn)"))
        assertTrue("LayoutEditorActivity must render TA/TB turbo nodes", layoutEditor.contains("\"TA\"") && layoutEditor.contains("\"TB\""))

        val settingsKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/settings/SettingsActivity.kt").readText(Charsets.UTF_8)
        assertTrue("SettingsActivity must override dispatchGenericMotionEvent for right stick capture", settingsKt.contains("override fun dispatchGenericMotionEvent("))
        assertTrue("SettingsActivity must capture AXIS_Z/RZ/RX/RY", settingsKt.contains("MotionEvent.AXIS_Z") && settingsKt.contains("MotionEvent.AXIS_RZ") && settingsKt.contains("MotionEvent.AXIS_RX") && settingsKt.contains("MotionEvent.AXIS_RY"))

        val emuKt = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue("EmulatorActivity must evaluate GamepadAxisBinding axes", emuKt.contains("GamepadAxisBinding.isAxis("))
        assertTrue("EmulatorActivity must support continuous rewind from right stick/overlay", emuKt.contains("setRewindHeldState"))
        assertTrue("EmulatorActivity must support turbo autofire rate", emuKt.contains("turboRateHz"))
    }

    @Test
    fun stormDs270ParityOverlayTurboQuadAutoBezelsAndRetroArchGlsl() {
        val repoRoot = resolveRepoRoot()

        val landscape = com.stormsnes.emulator.model.OrientationControlsLayout.defaultLandscape()
        assertTrue("TA Y must be strictly above TB Y in landscape", landscape.turboAPos.yFraction < landscape.turboBPos.yFraction)
        assertTrue("Turbo buttons must sit left of face diamond in landscape", landscape.turboAPos.xFraction < landscape.btnYPos.xFraction)

        val portrait = com.stormsnes.emulator.model.OrientationControlsLayout.defaultPortrait()
        assertTrue("TA X should align directly over A X in portrait", kotlin.math.abs(portrait.turboAPos.xFraction - portrait.btnAPos.xFraction) < 0.01f)
        assertTrue("TB Y must sit clear above Y/B in portrait", portrait.turboBPos.yFraction < portrait.btnYPos.yFraction)
        assertTrue("TA Y must be strictly above A Y in portrait", portrait.turboAPos.yFraction < portrait.btnAPos.yFraction)

        val landscapeVp = com.stormsnes.emulator.ui.emulator.skin.computeGameViewportRect(
            containerW = 2400,
            containerH = 1080,
            system = com.stormsnes.emulator.model.ConsoleSystem.SNES,
            skinId = com.stormsnes.emulator.ui.emulator.skin.SnesSkinId.NONE,
            aspectMode = 0,
            nativeW = 256,
            nativeH = 224,
            customScreen = com.stormsnes.emulator.model.ScreenRectConfig(screenPreset = 0),
        )
        assertTrue("Landscape viewport trims height gently (80-92%) for unified spacious side wings", landscapeVp.height in 860f..1085f)
        assertTrue("Landscape viewport must leave side margins for D-Pad and bezels", landscapeVp.left >= 2400f * 0.12f)

        val portraitVp = com.stormsnes.emulator.ui.emulator.skin.computeGameViewportRect(
            containerW = 1080,
            containerH = 2400,
            system = com.stormsnes.emulator.model.ConsoleSystem.SNES,
            skinId = com.stormsnes.emulator.ui.emulator.skin.SnesSkinId.NONE,
            aspectMode = 0,
            nativeW = 256,
            nativeH = 224,
            customScreen = com.stormsnes.emulator.model.ScreenRectConfig(screenPreset = 0),
        )
        assertTrue("Portrait default viewport must sit in upper area clear of controls", portraitVp.top < 2400f * 0.18f && portraitVp.bottom < 2400f * 0.62f)

        val bezelStyles = com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle.entries
        assertTrue(bezelStyles.size >= 8)

        listOf("dot.glsl", "dot.slang", "dot.slangp", "lcd-grid-v2.slangp", "zfast-lcd.slangp", "crt-geom.slangp", "crt-lottes.slangp", "pixellate.slangp", "sabr-v3.slangp").forEach { f ->
            assertTrue("Android shader asset missing: $f", File(repoRoot, "app/src/main/assets/shaders/$f").isFile)
            assertTrue("Windows shader asset missing: $f", File(repoRoot, "windows/assets/shaders/$f").isFile)
        }

        val winSkia = File(repoRoot, "windows/src/StormSnes.UI/Views/Emulation/SkiaLcdViewportControl.cs").readText(Charsets.UTF_8)
        assertTrue("Windows viewport must invoke RetroArchSkslShaderEngine", winSkia.contains("RetroArchSkslShaderEngine.TryRenderPreset("))
    }

    @Test
    fun storm_snes_single_core_and_vulkan_portability_contracts_hold() {
        val repoRoot = resolveRepoRoot()
        val gradleText = File(repoRoot, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradleText.contains("versionName = \"1.4.14\""))
        assertTrue(gradleText.contains("targets(\"storm_snes_core\")"))

        val headerText = File(repoRoot, "core/include/storm_snes_core.h").readText(Charsets.UTF_8)
        assertTrue(headerText.contains("STORM_SNES_VERSION_STRING \"1.4.14\""))

        val compilerHpp = File(repoRoot, "core/src/storm_compiler.hpp").readText(Charsets.UTF_8)
        assertTrue(compilerHpp.contains("FASTMEM_SLOT_COUNT = 16"))
        assertTrue(compilerHpp.contains("StormSnesCompilerStats"))

        val compilerCpp = File(repoRoot, "core/src/storm_compiler.cpp").readText(Charsets.UTF_8)
        assertTrue(compilerCpp.contains("swizzle_rgba_to_bgra"))
        assertTrue(compilerCpp.contains("apply_rgb555_lut_row"))

        val vulkanCpp = listOf(
            "core/jni/storm_vk_internal.hpp",
            "core/jni/storm_vulkan_renderer.cpp",
            "core/jni/storm_vk_swapchain.cpp",
            "core/jni/storm_vk_pipelines.cpp",
            "core/jni/storm_vk_postprocess.cpp",
        ).joinToString("\n") { File(repoRoot, it).readText(Charsets.UTF_8) }
        assertTrue(vulkanCpp.contains("VK_MAKE_VERSION(1, 4, 0)") || vulkanCpp.contains("VK_MAKE_VERSION(1, 0, 0)"))
        assertTrue(vulkanCpp.contains("VK_KHR_portability_subset"))
        assertTrue(vulkanCpp.contains("VK_API_VERSION_1_0"))
        assertTrue(vulkanCpp.contains("is_srgb_swapchain_format"))
        assertTrue(vulkanCpp.contains("present_samp"))

        val modelsText = File(repoRoot, "app/src/main/java/com/stormsnes/emulator/model/SnesModels.kt").readText(Charsets.UTF_8)
        assertTrue(modelsText.contains("val keepHotkeysOnGamepad: Boolean = false"))
        val activityText = readDirKotlinSources(repoRoot, "app/src/main/java/com/stormsnes/emulator/ui/emulator")
        assertTrue(activityText.contains("hideGameplayControls = hideGameplayForGamepad"))
        assertTrue(activityText.contains("resolvePlayableSlangpPath"))

        val librashaderCpp = File(repoRoot, "core/jni/storm_librashader.cpp").readText(Charsets.UTF_8)
        assertTrue(librashaderCpp.contains("c_opt.use_dynamic_rendering = false"))

        val audioDspCpp = File(repoRoot, "core/src/storm_audio_dsp.cpp").readText(Charsets.UTF_8)
        assertTrue(audioDspCpp.contains("apply_wsola_stretch"))
        assertTrue(audioDspCpp.contains("flush_rewind_audio"))
        assertTrue(audioDspCpp.contains("set_rewind_active"))
        assertTrue(activityText.contains("nativeSetRewindActive"))
        assertTrue(activityText.contains("nativeFlushRewindAudio"))
    }
}
