package com.stormsnes.emulator.sgw

import android.net.Uri
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import kotlinx.serialization.Serializable
import ru.stormgames.snes.NativeCore

enum class SgwPlatform(
    val platformId: Int,
    val label: String,
    val linkedGroup: String,
    val queryApi: Boolean = true,
) {
    SNES(197, "Super Nintendo Entertainment System", "snes_family"),
    SFC(198, "Nintendo Super Famicom", "snes_family"),
    SATELLAVIEW(583, "Nintendo Satellaview", "satellaview"),
    SUFAMI_TURBO(584, "Bandai Sufami Turbo", "sufami_turbo"),
    NSS(522, "Nintendo Super System", "nss"),
    MSU1(0, "Super Nintendo Entertainment System (MSU-1)", "snes_msu1", queryApi = false);

    fun matchesFilter(entry: SgwGameEntry): Boolean =
        entry.platform == this || entry.platform.linkedGroup == linkedGroup

    fun matchesPlatform(other: SgwPlatform): Boolean =
        other == this || other.linkedGroup == linkedGroup

    fun toConsoleSystem(): ConsoleSystem = when (this) {
        SNES -> ConsoleSystem.SNES
        SFC -> ConsoleSystem.SFC
        SATELLAVIEW -> ConsoleSystem.SATELLAVIEW
        SUFAMI_TURBO -> ConsoleSystem.SUFAMI_TURBO
        NSS -> ConsoleSystem.NSS
        MSU1 -> ConsoleSystem.MSU1
    }

    companion object {
        fun matchesFilter(filterPlatform: SgwPlatform?, entry: SgwGameEntry): Boolean =
            filterPlatform == null || filterPlatform.matchesFilter(entry)

        fun fromPlatformId(id: Int): SgwPlatform? = if (id <= 0) null else entries.firstOrNull { it.platformId == id }

        fun fromConsoleSystem(system: ConsoleSystem): SgwPlatform = when (system) {
            ConsoleSystem.SNES -> SNES
            ConsoleSystem.SFC -> SFC
            ConsoleSystem.SATELLAVIEW -> SATELLAVIEW
            ConsoleSystem.SUFAMI_TURBO -> SUFAMI_TURBO
            ConsoleSystem.NSS -> NSS
            ConsoleSystem.MSU1 -> MSU1
        }

        fun fromNativePlatform(platform: Int): SgwPlatform = when (platform) {
            NativeCore.PLATFORM_SFC -> SFC
            NativeCore.PLATFORM_SATELLAVIEW -> SATELLAVIEW
            NativeCore.PLATFORM_SUFAMI_TURBO -> SUFAMI_TURBO
            NativeCore.PLATFORM_NSS -> NSS
            NativeCore.PLATFORM_MSU1 -> MSU1
            else -> SNES
        }
    }
}

enum class SgwSourceKind {
    MAIN_CATALOG,
    TRANSLATION,
}

enum class SgwEntryStatus {
    NOT_INSTALLED,
    INSTALLED,
    UPDATE_AVAILABLE,
}

data class SgwTranslationRelease(
    val id: Int,
    val gameId: Int,
    val version: String,
    val translatorTeam: String,
    val notes: String,
    val fileUrl: String,
    val fileSizeBytes: Long,
    val updatedAt: String,
    val translationType: String? = null,
    val progress: Int? = null,
    val fileName: String? = null,
)

data class SgwGameEntry(
    val id: Int,
    val title: String,
    val normalizedTitle: String,
    val platform: SgwPlatform,
    val version: String,
    val releaseYear: Int?,
    val fileSizeBytes: Long,
    val coverUrl: String?,
    val downloadUrl: String,
    val fallbackDownloadUrl: String?,
    val sourceKind: SgwSourceKind,
    val hasTranslation: Boolean = false,
    val translatorTeam: String? = null,
    val translationReleaseId: Int? = null,
    val isStormTeam: Boolean = false,
    val regions: List<String> = emptyList(),
    val codeName: String? = null,
    val serialId: String? = null,
    val translationVersion: String? = null,
    val translationType: String? = null,
    val translationProgress: Int? = null,
    val translationNotes: String? = null,
    val fallbackDownloadUrls: List<String> = emptyList(),
    val md5: String? = null,
    val crc: String? = null,
    val fileName: String? = null,
    val gameVersion: String? = null,
    val chdSha1: String? = null,
) {
    val entryKey: String
        get() = "${platform.name}_${sourceKind.name}_${id}_${translationReleaseId ?: 0}"
}

data class SgwUpdateCandidate(
    val localRom: RomEntry,
    val localVersion: String?,
    val remoteEntry: SgwGameEntry,
    val updateReason: SgwUpdateReason,
)

enum class SgwUpdateReason {
    NEWER_VERSION,
    RUSSIAN_TRANSLATION_AVAILABLE,
    TRANSLATION_UPDATE,
}

data class SgwCatalogSnapshot(
    val snesGames: List<SgwGameEntry> = emptyList(),
    val sfcGames: List<SgwGameEntry> = emptyList(),
    val satellaviewGames: List<SgwGameEntry> = emptyList(),
    val sufamiTurboGames: List<SgwGameEntry> = emptyList(),
    val nssGames: List<SgwGameEntry> = emptyList(),
    val msu1Games: List<SgwGameEntry> = emptyList(),
    val translations: List<SgwGameEntry> = emptyList(),
    val updates: List<SgwUpdateCandidate> = emptyList(),
    val fetchedAtEpochMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val allMainGames: List<SgwGameEntry>
        get() = snesGames + sfcGames + satellaviewGames + sufamiTurboGames + nssGames + msu1Games
}

data class SgwDownloadProgress(
    val entryId: Int,
    val title: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val statusText: String,
    val isCompleted: Boolean = false,
    val isError: Boolean = false,
)

data class SgwReplaceResult(
    val success: Boolean,
    val newRomUri: Uri? = null,
    val newFileName: String? = null,
    val migratedSavesCount: Int = 0,
    val migratedStatesCount: Int = 0,
    val errorMessage: String? = null,
    val httpStatusCode: Int? = null,
)

@Serializable
data class SgwInstalledMeta(
    val uriString: String = "",
    val gameId: Int = 0,
    val releaseId: Int = 0,
    val platform: SgwPlatform? = null,
    val version: String = "",
    val translationVersion: String? = null,
    val internalBuild: Int = 0,
    val md5: String? = null,
    val crc32: String? = null,
    val isRussian: Boolean = false,
    val isTranslated: Boolean = false,
    val isStormTeam: Boolean = false,
    val translatorTeam: String? = null,
    val fileName: String = "",
    val regions: List<String> = emptyList(),
    val installedAtEpochMs: Long = 0L,
)
