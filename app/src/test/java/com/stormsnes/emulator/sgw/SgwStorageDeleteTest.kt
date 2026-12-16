package com.stormsnes.emulator.sgw

import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RomDeleteResult
import com.stormsnes.emulator.data.RomDeletionHelper
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.ui.sgw.SgwStoreTab
import com.stormsnes.emulator.ui.sgw.sgwStoreTabIconRes
import com.stormsnes.emulator.utils.RemovableStorageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.snes.NativeCore
import java.io.File
import java.nio.file.Files

class SgwStorageDeleteTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/src/main/res/values/strings.xml").isFile) return cur
            cur = cur.parentFile
        }
        error("Could not locate STORM SNES repository root")
    }

    private fun makeRom(
        uriString: String,
        fileName: String,
        internalTitle: String,
        platform: Int = NativeCore.PLATFORM_SNES,
        md5: String = "",
        romSize: Long = 1024L,
        isCloudSgw: Boolean = false,
        sgwGameId: Int = 0,
    ) = RomEntry(
        uriString = uriString,
        fileName = fileName,
        internalTitle = internalTitle,
        platform = platform,
        gameCode = "",
        region = "USA",
        crc32 = 0L,
        md5 = md5,
        romSize = romSize,
        hwFlags = 0,
        isCloudSgw = isCloudSgw,
        sgwGameId = sgwGameId,
    )

    @Test
    fun sgwPlatformIconResolutionAndAssetsExistOnAndroidAndWindows() {
        val root = resolveRepoRoot()
        val androidDir = File(root, "app/src/main/res/drawable-nodpi")
        val winDir = File(root, "windows/src/StormSnes.UI/Assets/Icons/Dropdowns")

        val expected = mapOf(
            SgwStoreTab.ALL to (R.drawable.ic_plat_all to "ic_plat_all.png"),
            SgwStoreTab.SNES to (R.drawable.ic_plat_snes to "ic_plat_snes.png"),
            SgwStoreTab.SFC to (R.drawable.ic_plat_sfc to "ic_plat_sfc.png"),
            SgwStoreTab.SATELLAVIEW to (R.drawable.ic_plat_satellaview to "ic_plat_satellaview.png"),
            SgwStoreTab.SUFAMI_TURBO to (R.drawable.ic_plat_sufami_turbo to "ic_plat_sufami_turbo.png"),
            SgwStoreTab.NSS to (R.drawable.ic_plat_nss to "ic_plat_nss.png"),
            SgwStoreTab.MSU1 to (R.drawable.ic_plat_msu1 to "ic_plat_msu1.png"),
            SgwStoreTab.TRANSLATIONS to (R.drawable.ic_cat_translations to "ic_cat_translations.png"),
        )
        expected.forEach { (tab, pair) ->
            val (expectedRes, fileName) = pair
            assertEquals("Unexpected icon res for $tab", expectedRes, sgwStoreTabIconRes(tab))
            assertTrue("Missing Android icon $fileName", File(androidDir, fileName).isFile)
            assertTrue("Missing Windows icon $fileName", File(winDir, fileName).isFile)
        }
        assertNull(sgwStoreTabIconRes(SgwStoreTab.UPDATES))

        val catalogWin = File(root, "windows/src/StormSnes.UI/Views/Sections/CatalogView.cs").readText(Charsets.UTF_8)
        assertTrue(catalogWin.contains("StormDropdownIcons.Load(") || catalogWin.contains("StormDropdownIcons.ItemTemplate"))
        listOf("ic_plat_all.png", "ic_plat_snes.png", "ic_plat_sfc.png", "ic_plat_satellaview.png", "ic_plat_sufami_turbo.png", "ic_plat_nss.png", "ic_plat_msu1.png")
            .forEach { icon -> assertTrue("CatalogView.cs missing $icon", catalogWin.contains(icon)) }
    }

    @Test
    fun deleteHelperDeletesLocalRomAndBlocksCloudSgw() {
        val tempDir = Files.createTempDirectory("storm_snes_del_test").toFile()
        try {
            val romFile = File(tempDir, "ChronoTrigger.sfc").apply { writeBytes(ByteArray(2048) { 0x42 }) }
            val localRom = makeRom(
                uriString = romFile.toURI().toString(),
                fileName = romFile.name,
                internalTitle = "Chrono Trigger",
            )
            val res = RomDeletionHelper.deleteLocalFileEntry(localRom)
            assertTrue("Expected Success deleting local ROM, got $res", res is RomDeleteResult.Success)
            assertFalse("Local ROM file must be removed from disk", romFile.exists())

            val cloudRom = makeRom(
                uriString = "sgw://snes/77/1",
                fileName = "SuperMetroid.sfc",
                internalTitle = "Super Metroid",
                isCloudSgw = true,
                sgwGameId = 77,
            )
            val cloudRes = RomDeletionHelper.deleteLocalFileEntry(cloudRom)
            assertTrue("Cloud SGW entry deletion must be blocked", cloudRes is RomDeleteResult.Failed)
        } finally {
            tempDir.deleteRecursively()
        }

        val root = resolveRepoRoot()
        val cardCs = File(root, "windows/src/StormSnes.UI/Views/Bento/BentoRomCard.cs").readText(Charsets.UTF_8)
        val tableCs = File(root, "windows/src/StormSnes.UI/Views/Bento/CollectorTableView.cs").readText(Charsets.UTF_8)
        assertTrue(cardCs.contains("new ContextMenu()"))
        assertTrue(cardCs.contains("!rom.IsCloudSgw"))
        assertTrue(tableCs.contains("BentoRomCard.ShowRomContextMenu"))
    }

    @Test
    fun removableStorageHandlesNullUuidAndPreservesUnreachableFolders() {
        val fromMedia = RemovableStorageHelper.resolveEffectiveUuid(
            rawUuid = null,
            mediaStoreVolumeName = "usb_otg_exfat",
            description = "USB Drive",
            path = "/storage/USB1",
        )
        assertEquals("usb_otg_exfat", fromMedia)

        val fromPath = RemovableStorageHelper.resolveEffectiveUuid(
            rawUuid = null,
            mediaStoreVolumeName = null,
            description = "USB Storage",
            path = "/storage/USB_OTG_01",
        )
        assertEquals("USB_OTG_01", fromPath)

        val synthetic = RemovableStorageHelper.resolveEffectiveUuid(
            rawUuid = null,
            mediaStoreVolumeName = null,
            description = "External USB OTG",
            path = null,
        )
        assertTrue("Synthetic key must be non-blank", synthetic.startsWith("otg_"))

        val unreachableSaf = listOf("content://com.android.externalstorage.documents/tree/ABCD-1234%3ASNES")
        val safChild = "content://com.android.externalstorage.documents/tree/ABCD-1234%3ASNES/document/ABCD-1234%3ASNES%2FZelda.sfc"
        val otherSaf = "content://com.android.externalstorage.documents/tree/primary%3ASNES/document/primary%3ASNES%2FMario.sfc"
        assertTrue(RomRepository.belongsToUnreachableFolder(safChild, unreachableSaf))
        assertFalse(RomRepository.belongsToUnreachableFolder(otherSaf, unreachableSaf))

        val unreachableFile = listOf("file:///storage/USB1/ROMS")
        assertTrue(RomRepository.belongsToUnreachableFolder("file:///storage/USB1/ROMS/Sub/EarthBound.sfc", unreachableFile))
        assertFalse(RomRepository.belongsToUnreachableFolder("file:///storage/emulated/0/ROMS/EarthBound.sfc", unreachableFile))

        val root = resolveRepoRoot()
        val libCs = File(root, "windows/src/StormSnes.Core/Library/SnesRomLibrary.cs").readText(Charsets.UTF_8)
        assertTrue(libCs.contains("EnumerationOptions"))
        assertTrue(libCs.contains("FileAttributes.System | FileAttributes.Hidden"))
        assertTrue(libCs.contains("IsPathUnderAnyDirectory"))
    }

    @Test
    fun sgwDirectPlayMergesCloudCatalogAndEvictsLruStreamCache() {
        val localMario = makeRom(
            uriString = "file:///roms/SuperMarioWorld.sfc",
            fileName = "Super Mario World (USA).sfc",
            internalTitle = "Super Mario World",
            md5 = "11111111111111111111111111111111",
        )
        val installedMeta = mapOf(
            localMario.uriString to SgwInstalledMeta(
                uriString = localMario.uriString,
                gameId = 10,
                platform = SgwPlatform.SNES,
                version = "1.0",
                md5 = localMario.md5,
            ),
        )
        val snapshot = SgwCatalogSnapshot(
            snesGames = listOf(
                SgwGameEntry(
                    id = 10,
                    title = "Super Mario World",
                    normalizedTitle = "super mario world",
                    platform = SgwPlatform.SNES,
                    version = "1.0",
                    releaseYear = 1990,
                    fileSizeBytes = 524_288L,
                    coverUrl = "https://stormgamesworld.ru/covers/10.png",
                    downloadUrl = "https://stormgamesworld.ru/api/games/10/download",
                    fallbackDownloadUrl = null,
                    sourceKind = SgwSourceKind.MAIN_CATALOG,
                ),
            ),
            translations = listOf(
                SgwGameEntry(
                    id = 20,
                    title = "Chrono Trigger",
                    normalizedTitle = "chrono trigger",
                    platform = SgwPlatform.SNES,
                    version = "1.0",
                    releaseYear = 1995,
                    fileSizeBytes = 4_194_304L,
                    coverUrl = "https://stormgamesworld.ru/covers/20.png",
                    downloadUrl = "https://stormgamesworld.ru/api/games/20/download",
                    fallbackDownloadUrl = null,
                    sourceKind = SgwSourceKind.TRANSLATION,
                    hasTranslation = true,
                    translatorTeam = "STORM TEAM",
                    translationReleaseId = 5,
                    isStormTeam = true,
                    regions = listOf("RUS"),
                ),
            ),
        )

        val disabled = SgwDirectPlayManager.mergeWithCloudEntries(
            localRoms = listOf(localMario),
            snapshot = snapshot,
            installedMetaByUri = installedMeta,
            enabled = false,
        )
        assertEquals(1, disabled.size)

        val enabled = SgwDirectPlayManager.mergeWithCloudEntries(
            localRoms = listOf(localMario),
            snapshot = snapshot,
            installedMetaByUri = installedMeta,
            enabled = true,
        )
        assertEquals("Installed SGW game must deduplicate; only unmatched cloud game 20 added", 2, enabled.size)
        val cloud = enabled.firstOrNull { it.isCloudSgw }
        assertNotNull(cloud)
        assertEquals(20, cloud!!.sgwGameId)
        assertEquals(5, cloud.sgwReleaseId)
        assertTrue(cloud.sgwIsStormTeam)
        assertEquals("STORM TEAM", cloud.sgwTranslator)

        val cacheRoot = Files.createTempDirectory("storm_snes_lru_test").toFile()
        try {
            val oldDir = File(cacheRoot, "1_100_0").apply { mkdirs() }
            File(oldDir, "old.sfc").writeBytes(ByteArray(600))
            oldDir.setLastModified(1_000_000L)

            val midDir = File(cacheRoot, "1_101_0").apply { mkdirs() }
            File(midDir, "mid.sfc").writeBytes(ByteArray(600))
            midDir.setLastModified(2_000_000L)

            val keepDir = File(cacheRoot, "1_102_0").apply { mkdirs() }
            File(keepDir, "new.sfc").writeBytes(ByteArray(600))
            keepDir.setLastModified(3_000_000L)

            SgwDirectPlayManager.evictLruIfNeeded(cacheRoot, maxBytes = 1000L, protectedDirName = keepDir.name)
            assertFalse("Oldest stream cache entry must be evicted", oldDir.exists())
            assertFalse("Second oldest stream cache entry must be evicted", midDir.exists())
            assertTrue("Protected stream cache directory must survive eviction", keepDir.exists())
        } finally {
            cacheRoot.deleteRecursively()
        }
    }
}
