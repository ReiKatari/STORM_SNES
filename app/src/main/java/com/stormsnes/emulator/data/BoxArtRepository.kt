package com.stormsnes.emulator.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.stormsnes.emulator.BuildConfig
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.sgw.SgwApiClient
import com.stormsnes.emulator.sgw.SgwCatalogRepository
import com.stormsnes.emulator.sgw.SgwGameEntry
import com.stormsnes.emulator.sgw.SgwPlatform
import com.stormsnes.emulator.sgw.SgwSmartDns
import com.stormsnes.emulator.sgw.SgwVersionMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Dual-source boxart repository (STORM DS parity):
 * 1. Libretro Thumbnails via Libretro Thumbnails (SNES / Satellaview / Sufami Turbo)
 *    with raw.githubusercontent.com primary + cdn.jsdelivr.net mirror fallback.
 * 2. RetroAchievements official boxart / title art via independent toggle.
 * 3. Custom user-selected cover image.
 *
 * All automatic cover sources default to OFF in SnesCoreConfig (matching STORM DS).
 */
object BoxArtRepository {
    private const val TAG = "BoxArtRepository"
    private val USER_AGENT: String
        get() = "STORM-SNES/${BuildConfig.VERSION_NAME.trim()} (Android)"
    private const val FUZZY_MATCH_THRESHOLD = 0.58
    private const val NEGATIVE_404_TTL_MS = 10L * 60L * 1000L

    private const val REPO_SNES = "Nintendo_-_Super_Nintendo_Entertainment_System"
    private const val REPO_SATELLAVIEW = "Nintendo_-_Satellaview"
    private const val REPO_SUFAMI_TURBO = "Nintendo_-_Sufami_Turbo"

    private data class IndexEntry(
        val fileName: String,
        val normalized: String,
        val tokens: Set<String>,
        val regionScore: Int,
        val regionTags: Set<String>,
        val isSecondaryRelease: Boolean,
    )

    private val client = OkHttpClient.Builder()
        .dns(SgwSmartDns)
        .protocols(listOf(Protocol.HTTP_1_1))
        .retryOnConnectionFailure(true)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val sgwDownloadSemaphore = Semaphore(6)

    private val indexMutexes = mapOf(
        ConsoleSystem.SNES to Mutex(),
        ConsoleSystem.SFC to Mutex(),
        ConsoleSystem.SATELLAVIEW to Mutex(),
        ConsoleSystem.SUFAMI_TURBO to Mutex(),
        ConsoleSystem.NSS to Mutex(),
        ConsoleSystem.MSU1 to Mutex(),
    )
    private val indexCache = ConcurrentHashMap<ConsoleSystem, List<IndexEntry>>()
    private val exactIndexMultiMap = ConcurrentHashMap<ConsoleSystem, Map<String, MutableList<IndexEntry>>>()
    private val tokenInvertedIndex = ConcurrentHashMap<ConsoleSystem, Map<String, List<IndexEntry>>>()
    private val inFlightFetches = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val failedUrl404 = ConcurrentHashMap<String, Long>()
    private val failedLibretro = ConcurrentHashMap<String, Long>()
    private val failedRa = ConcurrentHashMap<String, Long>()
    private val onlineIndexRefreshedAt = ConcurrentHashMap<ConsoleSystem, Long>()
    private val failedSgwFallback = ConcurrentHashMap<String, Long>()

    private fun libretroCacheDir(context: Context): File =
        File(context.filesDir, "boxart").apply { mkdirs() }

    private fun sgwCoverCacheDir(context: Context): File =
        File(context.cacheDir, "sgw_covers").apply { mkdirs() }

    private fun raCacheDir(context: Context): File =
        File(context.filesDir, "ra_boxart").apply { mkdirs() }

    private fun customDir(context: Context): File =
        File(StormUserStorage.resolveSubdir(context, "covers"), "custom").apply { mkdirs() }

    private fun downloadedIndexFile(context: Context, system: ConsoleSystem): File =
        File(libretroCacheDir(context), "gh_index_${system.name.lowercase()}_v3.txt")

    private fun coverKey(rom: RomEntry): String {
        val base = rom.md5.ifBlank { rom.crc32.toString(16) }.ifBlank { rom.fileName.hashCode().toString() }
        return "${rom.consoleSystem.name.lowercase()}_${base.replace(Regex("[^a-zA-Z0-9_-]"), "_")}"
    }

    private fun repoNameFor(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.SATELLAVIEW -> REPO_SATELLAVIEW
        ConsoleSystem.SUFAMI_TURBO -> REPO_SUFAMI_TURBO
        ConsoleSystem.SNES,
        ConsoleSystem.SFC,
        ConsoleSystem.NSS,
        ConsoleSystem.MSU1 -> REPO_SNES
    }

    private fun assetNameFor(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.SATELLAVIEW -> "boxart_index/satellaview.txt"
        ConsoleSystem.SUFAMI_TURBO -> "boxart_index/sufami_turbo.txt"
        ConsoleSystem.SNES,
        ConsoleSystem.SFC,
        ConsoleSystem.NSS,
        ConsoleSystem.MSU1 -> "boxart_index/snes.txt"
    }

    private fun buildImageUrls(system: ConsoleSystem, fileName: String, folder: String = "Named_Boxarts"): List<String> {
        val repo = repoNameFor(system)
        val libretroDir = encodePathSegment(repo.replace('_', ' '))
        val encoded = encodePathSegment(fileName)
        return listOf(
            "https://raw.githubusercontent.com/libretro-thumbnails/$repo/master/$folder/$encoded",
            "https://thumbnails.libretro.com/$libretroDir/$folder/$encoded",
            "https://cdn.jsdelivr.net/gh/libretro-thumbnails/$repo@master/$folder/$encoded",
            "https://fastly.jsdelivr.net/gh/libretro-thumbnails/$repo@master/$folder/$encoded",
        )
    }

    private fun encodePathSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8")
            .replace("+", "%20")
            .replace("%28", "(")
            .replace("%29", ")")
            .replace("%2C", ",")
            .replace("%27", "'")
    }

    /**
     * Maps SGW / No-Intro region tokens (including comma/slash-separated strings like "US, EU")
     * to canonical Libretro region tags: USA, EUROPE, JAPAN, AUSTRALIA, WORLD, RUSSIA.
     */
    internal fun mapRegionsToLibretro(regions: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in regions) {
            for (part in raw.split(Regex("[,/|]+"))) {
                when (part.trim().uppercase(Locale.ROOT)) {
                    "US", "USA", "U" -> out.add("USA")
                    "EU", "EUR", "EUROPE", "E",
                    "FRANCE", "GERMANY", "SPAIN", "ITALY", "NETHERLANDS", "SWEDEN", "UK" -> out.add("EUROPE")
                    "JP", "JPN", "JAPAN", "J" -> out.add("JAPAN")
                    "AU", "AUS", "AUSTRALIA" -> out.add("AUSTRALIA")
                    "WW", "WORLD", "W" -> out.add("WORLD")
                    "RU", "RUS", "RUSSIA" -> out.add("RUSSIA")
                }
            }
        }
        return out.toList()
    }

    suspend fun resolveCoverUrlForSgw(
        context: Context,
        title: String,
        platform: ConsoleSystem,
        regions: List<String>,
        explicitCoverUrl: String? = null,
    ): String? = withContext(Dispatchers.IO) {
        val validExplicit = explicitCoverUrl?.trim()?.takeIf { it.isNotBlank() }
        if (validExplicit != null) {
            return@withContext validExplicit
        }

        val normalizedRegions = mapRegionsToLibretro(regions)
        val candidates = buildSgwTitleVariants(title, normalizedRegions)
        if (candidates.isEmpty()) return@withContext null

        for (sys in systemsWithFallback(platform)) {
            val entries = ensureIndex(context, sys, forceRefresh = false)
            if (entries.isEmpty()) continue
            val match = findBestMatch(candidates, sys, entries, normalizedRegions)
            if (match != null) {
                return@withContext buildImageUrls(sys, match.fileName, "Named_Boxarts").first()
            }
        }
        null
    }

    suspend fun resolveCoverFileForSgw(
        context: Context,
        title: String,
        platform: ConsoleSystem,
        regions: List<String>,
        explicitCoverUrl: String? = null,
    ): File? = withContext(Dispatchers.IO) {
        val normalizedRegions = mapRegionsToLibretro(regions)
        val normTitle = normalize(title)
        val rawCacheKey = "${platform.name}_${normalizedRegions.joinToString("-")}_$normTitle"
        val hash = sha1Hex24(rawCacheKey)
        val outFile = File(sgwCoverCacheDir(context), "$hash.img")
        if (outFile.isFile && outFile.length() > 128L) {
            return@withContext outFile
        }

        sgwDownloadSemaphore.withPermit {
            if (outFile.isFile && outFile.length() > 128L) {
                return@withPermit outFile
            }

            val validExplicit = explicitCoverUrl?.trim()?.takeIf { it.isNotBlank() }
            if (validExplicit != null) {
                if (downloadImageToFile(validExplicit, outFile, httpClientOverride = SgwApiClient.imageHttpClient) != null) {
                    return@withPermit outFile
                }
            }

            val candidates = buildSgwTitleVariants(title, normalizedRegions)
            if (candidates.isEmpty()) return@withPermit null

            val folders = listOf("Named_Boxarts", "Named_Titles", "Named_Snaps")
            for (sys in systemsWithFallback(platform)) {
                val entries = ensureIndex(context, sys, forceRefresh = false)
                if (entries.isEmpty()) continue
                val match = findBestMatch(candidates, sys, entries, normalizedRegions)
                if (match != null) {
                    for (folder in folders) {
                        for (url in buildImageUrls(sys, match.fileName, folder)) {
                            if (downloadImageToFile(url, outFile) != null) {
                                return@withPermit outFile
                            }
                        }
                    }
                }
            }
            val cleanBase = sanitizeLibretroFileName(candidates.first())
            val probeNames = buildList {
                for (r in normalizedRegions) {
                    when (r) {
                        "USA" -> { add("$cleanBase (USA).png"); add("$cleanBase (USA, Europe).png") }
                        "EUROPE" -> add("$cleanBase (Europe).png")
                        "JAPAN" -> add("$cleanBase (Japan).png")
                        "AUSTRALIA" -> add("$cleanBase (Australia).png")
                        "WORLD" -> add("$cleanBase (World).png")
                    }
                }
                add("$cleanBase (USA, Europe).png")
                add("$cleanBase (USA).png")
                add("$cleanBase (Europe).png")
                add("$cleanBase (World).png")
                add("$cleanBase (Japan).png")
            }.distinct()
            for (sys in systemsWithFallback(platform)) {
                for (name in probeNames) {
                    for (url in buildImageUrls(sys, name, "Named_Boxarts")) {
                        if (downloadImageToFile(url, outFile) != null) {
                            return@withPermit outFile
                        }
                    }
                }
            }
            null
        }
    }

    private fun systemsWithFallback(platform: ConsoleSystem): List<ConsoleSystem> = when (platform) {
        ConsoleSystem.SATELLAVIEW -> listOf(ConsoleSystem.SATELLAVIEW, ConsoleSystem.SNES)
        ConsoleSystem.SUFAMI_TURBO -> listOf(ConsoleSystem.SUFAMI_TURBO, ConsoleSystem.SNES)
        ConsoleSystem.SFC,
        ConsoleSystem.NSS,
        ConsoleSystem.MSU1,
        ConsoleSystem.SNES -> listOf(ConsoleSystem.SNES)
    }

    /**
     * Returns the best available cached cover respecting user toggles:
     * Custom cover (if set) -> Libretro cover (if enabled) -> RA cover (if enabled).
     */
    fun getCachedBoxArtPath(
        context: Context,
        rom: RomEntry,
        allowLibretro: Boolean = true,
        allowRa: Boolean = false,
    ): String? {
        val key = coverKey(rom)
        val custom = File(customDir(context), "$key.png")
        if (custom.isFile && custom.length() > 128L) return custom.absolutePath

        if (allowLibretro) {
            val cached = File(libretroCacheDir(context), "$key.png")
            if (cached.isFile && cached.length() > 128L) return cached.absolutePath
        }
        if (allowRa) {
            val raCached = File(raCacheDir(context), "$key.png")
            if (raCached.isFile && raCached.length() > 128L) return raCached.absolutePath
        }
        return null
    }

    fun getCustomCoverFile(context: Context, rom: RomEntry): File =
        File(customDir(context), "${coverKey(rom)}.png")

    fun hasCustomCover(context: Context, rom: RomEntry): Boolean {
        val custom = getCustomCoverFile(context, rom)
        return custom.isFile && custom.length() > 128L
    }

    fun getCustomCoverPath(context: Context, rom: RomEntry): String? {
        val custom = getCustomCoverFile(context, rom)
        return if (custom.isFile && custom.length() > 128L) custom.absolutePath else null
    }

    fun clearCustomCover(context: Context, rom: RomEntry): Boolean {
        val custom = getCustomCoverFile(context, rom)
        return custom.exists() && custom.delete()
    }

    suspend fun saveCustomCover(context: Context, rom: RomEntry, uri: Uri): String? = withContext(Dispatchers.IO) {
        val key = coverKey(rom)
        val dir = customDir(context)
        val outFile = File(dir, "$key.png")
        val tmpFile = File(dir, "$key.tmp_${System.nanoTime()}")
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpFile).use { output -> input.copyTo(output) }
                }
            } else {
                var sample = 1
                val maxDim = maxOf(srcW, srcH)
                while (maxDim / sample > 1024) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: return@runCatching null
                val scaled = if (maxOf(decoded.width, decoded.height) > 1024) {
                    val ratio = 1024f / maxOf(decoded.width, decoded.height).toFloat()
                    val tw = (decoded.width * ratio).toInt().coerceAtLeast(1)
                    val th = (decoded.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
                try {
                    FileOutputStream(tmpFile).use { output ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 95, output)
                    }
                } finally {
                    if (!scaled.isRecycled) scaled.recycle()
                }
            }
            if (tmpFile.isFile && tmpFile.length() > 128L) {
                if (outFile.exists()) outFile.delete()
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
                outFile.absolutePath
            } else {
                null
            }
        }.also {
            if (tmpFile.exists()) runCatching { tmpFile.delete() }
        }.getOrNull()
    }

    fun clearAllCachedCovers(context: Context): Int {
        failedUrl404.clear()
        failedLibretro.clear()
        failedRa.clear()
        failedSgwFallback.clear()
        var removed = 0
        libretroCacheDir(context).listFiles()?.forEach { f ->
            if (f.name.endsWith(".png") && f.delete()) removed++
        }
        raCacheDir(context).listFiles()?.forEach { f ->
            if (f.name.endsWith(".png") && f.delete()) removed++
        }
        sgwCoverCacheDir(context).listFiles()?.forEach { f ->
            if (f.delete()) removed++
        }
        return removed
    }

    /**
     * Fetches cover art according to enabled sources (Libretro BoxArt and/or RetroAchievements BoxArt).
     */
    suspend fun fetchOrGetBoxArt(
        context: Context,
        rom: RomEntry,
        useLibretro: Boolean = true,
        useRa: Boolean = false,
        forceRefresh: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val key = coverKey(rom)
        if (rom.isCloudSgw) {
            if (!useLibretro && !useRa) return@withContext null
            return@withContext resolveCoverFileForSgw(
                context = context,
                title = rom.internalTitle.ifBlank { rom.displayTitle },
                platform = rom.consoleSystem,
                regions = listOf(rom.region),
                explicitCoverUrl = rom.sgwCoverUrl,
            )?.absolutePath
        }
        getCustomCoverPath(context, rom)?.let { return@withContext it }

        if (!useLibretro && !useRa) return@withContext null

        val fetchKey = "${key}_${if (useLibretro) 1 else 0}_${if (useRa) 1 else 0}"
        if (forceRefresh) {
            failedLibretro.remove(key)
            failedRa.remove(key)
            failedSgwFallback.remove(key)
        } else {
            getCachedBoxArtPath(context, rom, allowLibretro = useLibretro, allowRa = useRa)?.let {
                return@withContext it
            }
        }

        val mine = CompletableDeferred<String?>()
        val existing = inFlightFetches.putIfAbsent(fetchKey, mine)
        if (existing != null) {
            return@withContext existing.await()
        }

        try {
            val resolved: String? = when {
                useLibretro -> {
                    fetchLibretroBoxArt(context, rom, key, forceRefresh)
                        ?: (if (useRa) fetchRaBoxArt(context, rom, key, forceRefresh) else null)
                        ?: fetchSgwCoverFallback(context, rom, key, forceRefresh)
                }
                useRa -> {
                    fetchRaBoxArt(context, rom, key, forceRefresh)
                        ?: fetchSgwCoverFallback(context, rom, key, forceRefresh)
                }
                else -> null
            }
            mine.complete(resolved)
            resolved
        } catch (t: Throwable) {
            mine.complete(null)
            if (t is CancellationException) throw t
            null
        } finally {
            inFlightFetches.remove(fetchKey, mine)
        }
    }

    private fun extractPreferredRegionsForRom(rom: RomEntry): List<String> {
        val extracted = SgwVersionMatcher.extractRegionsFromRom(rom.gameCode, rom.fileName, rom.displayTitle)
        val mappedExtracted = mapRegionsToLibretro(extracted)
        if (mappedExtracted.isNotEmpty()) {
            return mappedExtracted
        }
        val fromRomField = mapRegionsToLibretro(listOf(rom.region))
        return fromRomField.filter { it != "WORLD" }
    }

    private suspend fun fetchLibretroBoxArt(
        context: Context,
        rom: RomEntry,
        key: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            val lastFail = failedLibretro[key]
            if (lastFail != null && (System.currentTimeMillis() - lastFail) < 2L * 60 * 1000) {
                return null
            }
        }

        val systemsToTry = systemsWithFallback(rom.consoleSystem)
        val preferredRegions = extractPreferredRegionsForRom(rom)
        val candidates = buildCandidates(rom, preferredRegions)
        val outFile = File(libretroCacheDir(context), "$key.png")

        val folders = listOf("Named_Boxarts", "Named_Titles", "Named_Snaps")
        for (sys in systemsToTry) {
            val entries = ensureIndex(context, sys, forceRefresh)
            if (entries.isNotEmpty()) {
                val match = findBestMatch(candidates, sys, entries, preferredRegions)
                if (match != null) {
                    for (folder in folders) {
                        for (url in buildImageUrls(sys, match.fileName, folder)) {
                            val saved = downloadImageToFile(url, outFile)
                            if (saved != null) return saved
                        }
                    }
                }
            }
        }

        // Online Libretro thumbnails index refresh fallback when local boxart_index doesn't have a match
        if (!forceRefresh) {
            val now = System.currentTimeMillis()
            for (sys in systemsToTry) {
                val lastOnlineAt = onlineIndexRefreshedAt[sys]
                if (lastOnlineAt != null && (now - lastOnlineAt) < 30L * 60 * 1000) continue
                onlineIndexRefreshedAt[sys] = now
                val onlineEntries = ensureIndex(context, sys, forceRefresh = true)
                if (onlineEntries.isNotEmpty()) {
                    val match = findBestMatch(candidates, sys, onlineEntries, preferredRegions)
                    if (match != null) {
                        for (folder in folders) {
                            for (url in buildImageUrls(sys, match.fileName, folder)) {
                                val saved = downloadImageToFile(url, outFile)
                                if (saved != null) return saved
                            }
                        }
                    }
                }
            }
        }

        for (sys in systemsToTry) {
            for (name in directProbeNames(rom, preferredRegions).take(4)) {
                val sanitized = sanitizeLibretroFileName(name)
                val primaryUrl = buildImageUrls(sys, "$sanitized.png", "Named_Boxarts").first()
                val saved = downloadImageToFile(primaryUrl, outFile)
                if (saved != null) return saved
            }
        }

        failedLibretro[key] = System.currentTimeMillis()
        return null
    }

    private suspend fun fetchSgwCoverFallback(
        context: Context,
        rom: RomEntry,
        key: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            val lastFail = failedSgwFallback[key]
            if (lastFail != null && (System.currentTimeMillis() - lastFail) < 5L * 60 * 1000) {
                return null
            }
        }
        val snapshot = SgwCatalogRepository.ensureCatalogForCoverFallback()
        val allEntries = (snapshot.allMainGames + snapshot.translations)
            .filter { !it.coverUrl.isNullOrBlank() }
        if (allEntries.isEmpty()) return null

        val meta = SnesPrefs.getSgwInstalledMeta()[rom.uriString]
        val romPlatform = SgwPlatform.fromNativePlatform(rom.platform)
        val compatible = allEntries.filter { it.platform == romPlatform || it.platform.matchesPlatform(romPlatform) }
        val pool = if (compatible.isNotEmpty()) compatible else allEntries

        var bestEntry: SgwGameEntry? = null
        if (meta != null && meta.gameId > 0) {
            bestEntry = pool.firstOrNull { it.id == meta.gameId }
        }
        if (bestEntry == null) {
            val romMd5 = rom.md5.trim().lowercase(Locale.ROOT)
            val romCrc = rom.crc32.takeIf { it != 0L }?.let { "%08x".format(it) }.orEmpty()
            if (romMd5.isNotBlank() || romCrc.isNotBlank()) {
                bestEntry = pool.firstOrNull { entry ->
                    (romMd5.isNotBlank() && entry.md5?.trim()?.lowercase(Locale.ROOT) == romMd5) ||
                        (romCrc.isNotBlank() && entry.crc?.trim()?.lowercase(Locale.ROOT)?.trimStart('0')?.padStart(8, '0') == romCrc)
                }
            }
        }
        if (bestEntry == null) {
            val titleKeys = listOf(
                rom.fileName,
                rom.displayTitle,
                rom.cleanTitleBeforeYear,
                rom.internalTitle,
            ).map { SgwVersionMatcher.normalizeTitle(it) }
                .filter { it.length >= 2 }
                .distinct()
            val preferredRegs = extractPreferredRegionsForRom(rom)
            val candidates = pool.filter { entry ->
                val eNorm = entry.normalizedTitle.ifBlank { SgwVersionMatcher.normalizeTitle(entry.title) }
                eNorm.isNotBlank() && titleKeys.any { it == eNorm }
            }
            bestEntry = if (candidates.size <= 1) {
                candidates.firstOrNull()
            } else {
                candidates.maxByOrNull { entry ->
                    val entryRegs = mapRegionsToLibretro(entry.regions)
                    val regScore = when {
                        preferredRegs.isNotEmpty() && entryRegs.any { it in preferredRegs } -> 10
                        "WORLD" in entryRegs -> 4
                        else -> 0
                    }
                    regScore + (if (entry.platform == romPlatform) 5 else 0)
                }
            }
        }

        val url = bestEntry?.coverUrl?.trim()?.takeIf { it.isNotBlank() } ?: run {
            failedSgwFallback[key] = System.currentTimeMillis()
            return null
        }
        val outFile = File(libretroCacheDir(context), "$key.png")
        val saved = downloadImageToFile(url, outFile, httpClientOverride = SgwApiClient.imageHttpClient)
        if (saved == null) {
            failedSgwFallback[key] = System.currentTimeMillis()
        }
        return saved
    }

    private suspend fun fetchRaBoxArt(
        context: Context,
        rom: RomEntry,
        key: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            val lastFail = failedRa[key]
            if (lastFail != null && (System.currentTimeMillis() - lastFail) < 5L * 60 * 1000) {
                return null
            }
        }
        val hash = rom.md5.trim().lowercase(Locale.ROOT)
        if (hash.length != 32) return null

        val outFile = File(raCacheDir(context), "$key.png")
        val artUrl = RetroAchievementsClient.resolveGameBoxArtUrl(context, hash) ?: run {
            failedRa[key] = System.currentTimeMillis()
            return null
        }
        val saved = downloadImageToFile(artUrl, outFile)
        if (saved == null) {
            failedRa[key] = System.currentTimeMillis()
        }
        return saved
    }

    private suspend fun ensureIndex(
        context: Context,
        system: ConsoleSystem,
        forceRefresh: Boolean,
    ): List<IndexEntry> {
        if (!forceRefresh) {
            indexCache[system]?.let { if (it.isNotEmpty()) return it }
        }
        val mutex = indexMutexes[system] ?: return emptyList()
        return mutex.withLock {
            if (!forceRefresh) {
                indexCache[system]?.let { if (it.isNotEmpty()) return@withLock it }
            }

            val liveFile = downloadedIndexFile(context, system)
            if (forceRefresh) {
                fetchGithubTreeIndex(system)?.let { txt ->
                    runCatching { liveFile.writeText(txt) }
                    return@withLock parseIndex(system, txt)
                }
            }

            val assetText = runCatching {
                context.assets.open(assetNameFor(system)).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.onFailure { Log.w(TAG, "Bundled index missing for $system: ${it.message}") }.getOrNull()

            val liveText = if (liveFile.isFile && liveFile.length() > 64L) {
                runCatching { liveFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
            } else null

            if (!liveText.isNullOrBlank()) {
                return@withLock parseIndex(system, liveText)
            }
            if (!assetText.isNullOrBlank()) {
                return@withLock parseIndex(system, assetText)
            }

            fetchGithubTreeIndex(system)?.let { txt ->
                runCatching { liveFile.writeText(txt) }
                return@withLock parseIndex(system, txt)
            }

            emptyList()
        }
    }

    private fun fetchGithubTreeIndex(system: ConsoleSystem): String? {
        val repo = repoNameFor(system)
        val url = "https://api.github.com/repos/libretro-thumbnails/$repo/git/trees/master?recursive=1"
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val arr = JSONObject(body).optJSONArray("tree") ?: return@use null
                val names = ArrayList<String>(arr.length() / 2)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val p = obj.optString("path")
                    if (p.startsWith("Named_Boxarts/") && p.endsWith(".png")) {
                        names.add(p.removePrefix("Named_Boxarts/"))
                    }
                }
                val minCount = if (system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO) 5 else 50
                if (names.size < minCount) null else names.sorted().joinToString("\n")
            }
        }.onFailure { Log.w(TAG, "GitHub tree fetch failed for $system: ${it.message}") }.getOrNull()
    }

    private fun parseIndex(system: ConsoleSystem, raw: String): List<IndexEntry> {
        val exactMulti = HashMap<String, MutableList<IndexEntry>>(4096)
        val inverted = HashMap<String, MutableList<IndexEntry>>(8192)
        val entries = ArrayList<IndexEntry>(4096)
        val parenGroupRegex = Regex("""\(([^)]+)\)""")

        raw.lineSequence().forEach { line ->
            val fileName = line.trim()
            if (fileName.isEmpty() || !fileName.endsWith(".png", ignoreCase = true)) return@forEach

            val regionTags = LinkedHashSet<String>()
            for (m in parenGroupRegex.findAll(fileName)) {
                val inner = m.groupValues[1]
                for (token in inner.split(Regex("""[,/]+"""))) {
                    when (token.trim().uppercase(Locale.ROOT)) {
                        "USA" -> regionTags.add("USA")
                        "EUROPE" -> regionTags.add("EUROPE")
                        "JAPAN" -> regionTags.add("JAPAN")
                        "AUSTRALIA" -> regionTags.add("AUSTRALIA")
                        "WORLD" -> regionTags.add("WORLD")
                    }
                }
            }

            val regionScore = when {
                fileName.contains("(USA, Europe", ignoreCase = true) -> 5
                "USA" in regionTags -> 4
                "WORLD" in regionTags -> 3
                "EUROPE" in regionTags -> 2
                "AUSTRALIA" in regionTags -> 2
                "JAPAN" in regionTags -> 1
                else -> 0
            }
            val isSecondary = fileName.contains("(Virtual Console", ignoreCase = true) ||
                fileName.contains("(Beta", ignoreCase = true) ||
                fileName.contains("(Proto", ignoreCase = true) ||
                fileName.contains("(Sample", ignoreCase = true) ||
                fileName.contains("(Demo", ignoreCase = true)

            val clean = fileName.removeSuffix(".png").substringBefore(" (").substringBefore(" [")
            val norm = normalize(clean)
            if (norm.isNotEmpty()) {
                val toks = norm.split(' ').filter { it.isNotEmpty() }.toSet()
                val entry = IndexEntry(
                    fileName = fileName,
                    normalized = norm,
                    tokens = toks,
                    regionScore = regionScore,
                    regionTags = regionTags,
                    isSecondaryRelease = isSecondary,
                )
                entries.add(entry)
                exactMulti.getOrPut(norm) { ArrayList(2) }.add(entry)
                for (tok in toks) {
                    if (tok.length >= 2) {
                        inverted.getOrPut(tok) { ArrayList(4) }.add(entry)
                    }
                }
            }
        }

        exactIndexMultiMap[system] = exactMulti
        tokenInvertedIndex[system] = inverted
        indexCache[system] = entries
        return entries
    }

    private fun regionMatchRank(entry: IndexEntry, preferredRegions: List<String>): Int {
        if (preferredRegions.isEmpty()) return 0
        if ("RUSSIA" in preferredRegions &&
            preferredRegions.none { it == "USA" || it == "EUROPE" || it == "JAPAN" || it == "AUSTRALIA" }
        ) {
            return when {
                "USA" in entry.regionTags -> 3
                "EUROPE" in entry.regionTags -> 2
                "WORLD" in entry.regionTags -> 1
                else -> 0
            }
        }
        val primary = preferredRegions.first()
        return when {
            entry.regionTags.size == 1 && entry.regionTags.first() == primary -> 5
            preferredRegions.all { it in entry.regionTags } -> 4
            entry.regionTags.any { it in preferredRegions } -> 3
            "WORLD" in entry.regionTags -> 2
            "WORLD" in preferredRegions -> 1
            else -> 0
        }
    }

    private fun compareEntriesByRegion(a: IndexEntry, b: IndexEntry, preferredRegions: List<String>): Int {
        val rankCmp = regionMatchRank(a, preferredRegions).compareTo(regionMatchRank(b, preferredRegions))
        if (rankCmp != 0) return rankCmp
        val primaryReleaseCmp = (!a.isSecondaryRelease).compareTo(!b.isSecondaryRelease)
        if (primaryReleaseCmp != 0) return primaryReleaseCmp
        return a.regionScore.compareTo(b.regionScore)
    }

    private fun findBestMatch(
        candidates: List<String>,
        system: ConsoleSystem,
        entries: List<IndexEntry>,
        preferredRegions: List<String> = emptyList(),
    ): IndexEntry? {
        val exactMap = exactIndexMultiMap[system] ?: emptyMap()

        // Pass 1: O(1) exact normalized title lookup ranking strictly by regionMatchRank first, then regionScore
        for (c in candidates) {
            val norm = normalize(c)
            if (norm.isEmpty()) continue
            val variants = exactMap[norm]
            if (!variants.isNullOrEmpty()) {
                return variants.maxWithOrNull { a, b -> compareEntriesByRegion(a, b, preferredRegions) }
            }
        }

        // Pass 2: Inverted-token lookup + zero-Set-allocation Jaccard + containment scoring (threshold >= 0.58)
        val inverted = tokenInvertedIndex[system]
        var best: IndexEntry? = null
        var bestComposite = 0.0
        var bestTitleScore = 0.0
        for (c in candidates) {
            val norm = normalize(c)
            if (norm.length < 2) continue
            val tokens = norm.split(' ').filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue
            val tokenSet = tokens.toSet()

            val hitCounts = HashMap<IndexEntry, Int>(64)
            if (inverted != null) {
                for (tok in tokenSet) {
                    val bucket = inverted[tok] ?: continue
                    for (e in bucket) {
                        hitCounts[e] = (hitCounts[e] ?: 0) + 1
                    }
                }
            } else {
                for (e in entries) {
                    var count = 0
                    for (tok in tokenSet) {
                        if (tok in e.tokens) count++
                    }
                    if (count > 0) hitCounts[e] = count
                }
            }

            for ((e, interCount) in hitCounts) {
                val inter = interCount.toDouble()
                val union = (tokenSet.size + e.tokens.size - interCount).toDouble().coerceAtLeast(1.0)
                val jaccard = inter / union
                val contain = inter / minOf(tokenSet.size, e.tokens.size).toDouble()
                var titleScore = jaccard * 0.72 + contain * 0.28
                if (e.normalized.startsWith(norm) || norm.startsWith(e.normalized)) {
                    titleScore += 0.08
                }
                val regRank = regionMatchRank(e, preferredRegions)
                val composite = titleScore +
                    regRank * 0.05 +
                    (if (!e.isSecondaryRelease) 0.01 else 0.0) +
                    e.regionScore * 0.002

                if (composite > bestComposite) {
                    bestComposite = composite
                    bestTitleScore = titleScore
                    best = e
                }
            }
        }
        return if (bestTitleScore >= FUZZY_MATCH_THRESHOLD) best else null
    }

    private suspend fun downloadImageToFile(
        url: String,
        outFile: File,
        httpClientOverride: OkHttpClient? = null,
    ): String? {
        val last404 = failedUrl404[url]
        if (last404 != null && (System.currentTimeMillis() - last404) < NEGATIVE_404_TTL_MS) {
            return null
        }
        val parent = outFile.parentFile ?: return null
        parent.mkdirs()
        val host = runCatching { URI(url).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        val ua = if (host == "retroachievements.org" || host.endsWith(".retroachievements.org")) {
            RetroAchievementsClient.buildUserAgent()
        } else {
            USER_AGENT
        }
        val activeClient = httpClientOverride ?: if (
            host == "stormgamesworld.ru" || host.endsWith(".stormgamesworld.ru")
        ) {
            SgwApiClient.imageHttpClient
        } else {
            client
        }

        for (attempt in 0 until 3) {
            if (attempt > 0) {
                delay(150L * attempt)
            }
            val tmpFile = File(parent, "${outFile.name}.tmp_${System.nanoTime()}")
            var shouldRetry = false
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .build()
                activeClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    if (!resp.isSuccessful) {
                        if (code == 404 || code == 410) {
                            failedUrl404[url] = System.currentTimeMillis()
                        }
                        shouldRetry = code == 408 || code == 429 || code in 500..599
                        if (code == 429) {
                            val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 10L)
                            if (retryAfterSec != null) delay(retryAfterSec * 1000L)
                        }
                        return@use
                    }
                    val bytes = resp.body?.bytes() ?: return@use
                    if (!isValidImageBytes(bytes)) return@use
                    FileOutputStream(tmpFile, false).use {
                        it.write(bytes)
                        it.flush()
                    }
                    if (outFile.exists() && !outFile.delete()) {
                        return@use
                    }
                    if (!tmpFile.renameTo(outFile)) {
                        tmpFile.copyTo(outFile, overwrite = true)
                    }
                    if (outFile.isFile && outFile.length() > 128L) {
                        return outFile.absolutePath
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                shouldRetry = true
            } finally {
                if (tmpFile.exists()) {
                    runCatching { tmpFile.delete() }
                }
            }
            if (!shouldRetry) {
                break
            }
        }
        return null
    }

    private fun isValidImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 256) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isWebp = bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte()
        return isPng || isJpg || isWebp
    }

    private val japanRomajiAliases: Map<String, List<String>> = mapOf(
        "chrono trigger" to listOf("chrono trigger"),
        "final fantasy ii" to listOf("final fantasy iv"),
        "final fantasy 2" to listOf("final fantasy iv"),
        "final fantasy iii" to listOf("final fantasy vi"),
        "final fantasy 3" to listOf("final fantasy vi"),
        "final fantasy mystic quest" to listOf("mystic quest legend", "final fantasy usa mystic quest"),
        "earthbound" to listOf("mother 2 gyiyg no gyakushuu"),
        "secret of mana" to listOf("seiken densetsu 2"),
        "trials of mana" to listOf("seiken densetsu 3"),
        "secret of evermore" to listOf("secret of evermore"),
        "the legend of zelda a link to the past" to listOf("zelda no densetsu kamigami no triforce"),
        "legend of zelda a link to the past" to listOf("zelda no densetsu kamigami no triforce"),
        "super mario world" to listOf("super mario world super mario bros 4"),
        "super mario world 2 yoshis island" to listOf("super mario yoshis island"),
        "yoshis island" to listOf("super mario yoshis island"),
        "super mario rpg legend of the seven stars" to listOf("super mario rpg"),
        "super mario kart" to listOf("super mario kart"),
        "super metroid" to listOf("super metroid"),
        "star fox" to listOf("star fox", "star wing"),
        "mega man x" to listOf("rockman x"),
        "mega man x2" to listOf("rockman x2"),
        "mega man x3" to listOf("rockman x3"),
        "mega man 7" to listOf("rockman 7 shukumei no taiketsu"),
        "mega man and bass" to listOf("rockman and forte"),
        "super castlevania iv" to listOf("akumajou dracula"),
        "super castlevania 4" to listOf("akumajou dracula"),
        "castlevania dracula x" to listOf("akumajou dracula xx"),
        "contra iii the alien wars" to listOf("contra spirits"),
        "contra 3 the alien wars" to listOf("contra spirits"),
        "super ghouls n ghosts" to listOf("chou makaimura"),
        "demon s crest" to listOf("demons blazon makaimura monshou hen"),
        "demons crest" to listOf("demons blazon makaimura monshou hen"),
        "actraiser" to listOf("actraiser"),
        "illusion of gaia" to listOf("gaia gensouki"),
        "terranigma" to listOf("tenchi souzou"),
        "soul blazer" to listOf("soul blader"),
        "breath of fire" to listOf("breath of fire ryuu no senshi"),
        "breath of fire ii" to listOf("breath of fire ii shimei no ko"),
        "breath of fire 2" to listOf("breath of fire ii shimei no ko"),
        "lufia and the fortress of doom" to listOf("estpolis denki"),
        "lufia ii rise of the sinistrals" to listOf("estpolis denki ii"),
        "dragon quest iii" to listOf("dragon quest iii soshite densetsu e"),
        "dragon quest v" to listOf("dragon quest v tenkuu no hanayome"),
        "dragon quest vi" to listOf("dragon quest vi maboroshi no daichi"),
        "tales of phantasia" to listOf("tales of phantasia"),
        "star ocean" to listOf("star ocean"),
        "live a live" to listOf("live a live"),
        "bahamut lagoon" to listOf("bahamut lagoon"),
        "front mission" to listOf("front mission"),
        "front mission gun hazard" to listOf("front mission series gun hazard"),
        "tactics ogre let us cling together" to listOf("tactics ogre"),
        "ogre battle the march of the black queen" to listOf("densetsu no ogre battle"),
        "fire emblem genealogy of the holy war" to listOf("fire emblem seisen no keifu"),
        "fire emblem thracia 776" to listOf("fire emblem thracia 776"),
        "fire emblem mystery of the emblem" to listOf("fire emblem monshou no nazo"),
        "der langrisser" to listOf("der langrisser"),
        "shin megami tensei" to listOf("shin megami tensei"),
        "shin megami tensei ii" to listOf("shin megami tensei ii"),
        "pocky and rocky" to listOf("kiki kaikai nazo no kuro manteau"),
        "pocky and rocky 2" to listOf("kiki kaikai tsukiyo soushi"),
        "kirby super star" to listOf("hoshi no kirby super deluxe"),
        "kirbys dream land 3" to listOf("hoshi no kirby 3"),
        "donkey kong country" to listOf("super donkey kong"),
        "donkey kong country 2 diddys kong quest" to listOf("super donkey kong 2 dixie and diddy"),
        "donkey kong country 3 dixie kongs double trouble" to listOf("super donkey kong 3 nazo no kremis shima"),
        "clock tower" to listOf("clock tower"),
        "radikal biker" to listOf("radikal bikers"),
        "radical dreamers" to listOf("bs radical dreamers nusumenai houseki"),
        "f zero" to listOf("f zero"),
        "bs f zero grand prix 2" to listOf("bs f zero grand prix 2"),
        "satellaview" to listOf("bs x sore wa namae o nusumareta machi no monogatari"),
        "harvest moon" to listOf("bokujou monogatari"),
        "shadowrun" to listOf("shadowrun"),
    )

    private fun buildSgwTitleVariants(
        title: String,
        preferredRegions: List<String> = emptyList(),
    ): List<String> {
        val raw = title.trim()
        if (raw.isEmpty()) return emptyList()
        val stripped = raw
            .replace(Regex("""\[[^\]]*\]"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val res = LinkedHashSet<String>()
        if ("JAPAN" in preferredRegions) {
            val lookupKeys = listOf(normalize(stripped), normalize(raw)).filter { it.isNotBlank() }.distinct()
            for (key in lookupKeys) {
                japanRomajiAliases[key]?.forEach(res::add)
            }
        }
        if (stripped.isNotBlank()) {
            res.add(stripped)
            if (stripped.startsWith("The ", ignoreCase = true)) {
                val tail = stripped.drop(4)
                val colonIdx = tail.indexOf(':')
                if (colonIdx > 0) {
                    val mainPart = tail.substring(0, colonIdx).trim()
                    val subPart = tail.substring(colonIdx + 1).trim()
                    res.add("$mainPart, The - $subPart")
                }
                res.add("$tail, The")
            }
            if (stripped.contains(":")) {
                res.add(stripped.replace(": ", " - ").replace(":", " -"))
            }
            if (stripped.contains(" - ")) {
                res.add(stripped.substringBefore(" - ").trim())
            }
            val noVer = stripped.replace(
                Regex("""\b(v\d[\d.]*|rev\s*\d+|rus|eng|mod|m\.\s*rus|hack|patched|snes|sfc|shvc|msu-?1|nss|bs-?x|sufami)\b""", RegexOption.IGNORE_CASE),
                " ",
            ).replace(Regex("""\s+"""), " ").trim()
            if (noVer.isNotBlank()) res.add(noVer)
        }
        res.add(raw)
        if (raw.contains(":")) {
            res.add(raw.replace(": ", " - ").replace(":", " -"))
        }
        return res.filter { it.isNotBlank() }
    }

    private fun buildCandidates(
        rom: RomEntry,
        preferredRegions: List<String> = emptyList(),
    ): List<String> {
        val raw = rom.fileName.substringBeforeLast('.')
        val res = LinkedHashSet<String>(buildSgwTitleVariants(raw, preferredRegions))
        if (rom.internalTitle.isNotBlank() && rom.internalTitle.length >= 3) {
            res.add(rom.internalTitle.trim())
        }
        return res.toList()
    }

    private fun directProbeNames(rom: RomEntry, preferredRegions: List<String>): List<String> {
        val raw = rom.fileName.substringBeforeLast('.').trim()
        val clean = raw.replace(Regex("""\[[^\]]*\]"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(":", " -")
        val out = LinkedHashSet<String>()
        out.add(raw)
        for (reg in preferredRegions) {
            when (reg) {
                "USA" -> {
                    out.add("$clean (USA)")
                    out.add("$clean (USA, Europe)")
                }
                "EUROPE" -> out.add("$clean (Europe)")
                "JAPAN" -> out.add("$clean (Japan)")
                "AUSTRALIA" -> out.add("$clean (Australia)")
                "WORLD" -> out.add("$clean (World)")
            }
        }
        out.add("$clean (USA, Europe)")
        out.add("$clean (USA)")
        out.add("$clean (Europe)")
        out.add("$clean (World)")
        out.add("$clean (Japan)")
        return out.filter { it.isNotBlank() }
    }

    private fun sanitizeLibretroFileName(name: String): String {
        val sb = StringBuilder(name.length)
        for (c in name) {
            sb.append(if (c in "&*/:`<>?\\|") '_' else c)
        }
        return sb.toString().trim()
    }

    private fun sha1Hex24(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{M}+"""), "")
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace("'", "")
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""\b(19\d\d|20\d\d)\b"""), " ")
            .replace(Regex("""\biii\b"""), "3")
            .replace(Regex("""\bii\b"""), "2")
            .replace(Regex("""\biv\b"""), "4")
            .replace(Regex("""\bvi\b"""), "6")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), " ")
    }
}
