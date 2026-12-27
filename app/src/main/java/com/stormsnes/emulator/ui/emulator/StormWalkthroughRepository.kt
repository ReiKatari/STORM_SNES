package com.stormsnes.emulator.ui.emulator

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

data class WalkthroughChapter(
    val id: String,
    val stage: String,
    val title: String,
    val content: String,
    val bossTip: String,
    val wikiPage: String,
    val loaded: Boolean,
)

data class WalkthroughBoss(
    val name: String,
    val stage: String,
    val weakness: String,
    val tactics: String,
)

data class WalkthroughSecret(
    val id: String,
    val title: String,
    val location: String,
    val condition: String,
    val reward: String,
    val difficulty: String,
)

data class WalkthroughCode(
    val title: String,
    val code: String,
    val effect: String,
    val type: String,
)

data class WalkthroughManual(
    val title: String,
    val url: String,
    val category: String,
    val language: String,
)

data class WalkthroughMod(
    val title: String,
    val author: String,
    val description: String,
    val url: String,
)

data class WalkthroughMapStage(
    val stage: String,
    val title: String,
    val desc: String,
)

data class WalkthroughData(
    val success: Boolean,
    val sourceLabel: String,
    val cleanTitle: String,
    val summary: String,
    val tips: List<String>,
    val chapters: List<WalkthroughChapter>,
    val bosses: List<WalkthroughBoss>,
    val secrets: List<WalkthroughSecret>,
    val codes: List<WalkthroughCode>,
    val manuals: List<WalkthroughManual>,
    val mods: List<WalkthroughMod>,
    val maps: List<WalkthroughMapStage>,
    val retroachievementsUrl: String,
    val cached: Boolean = false,
    val offlineFallback: Boolean = false,
    val error: String = "",
)

data class WalkthroughPrefs(
    val opacity: Float = 0.88f,
    val fontSizeSp: Float = 13f,
    val blurEnabled: Boolean = true,
    val lastTab: String = "guide",
    val completedChapters: Set<String> = emptySet(),
    val foundSecrets: Set<String> = emptySet(),
)

object StormWalkthroughRepository {
    private const val SGW_BASE = "https://stormgamesworld.ru"
    private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val PREFS_NAME = "storm_walkthrough_prefs_v1"

    private val ROM_EXTENSIONS = listOf(
        ".nes", ".fds", ".unf", ".unif", ".sfc", ".smc", ".md", ".gen", ".bin", ".sms", ".gg",
        ".gb", ".gbc", ".gba", ".pce", ".cue", ".chd", ".iso", ".gdi", ".cdi", ".z64", ".n64",
        ".v64", ".rvz", ".gcm", ".wud", ".wux", ".rpx", ".wua", ".nds", ".3ds", ".cia", ".zip",
        ".7z", ".rar", ".tap", ".tzx", ".dsk", ".j64", ".jag", ".a26", ".a78", ".lnx", ".exe",
    )

    private val TAG_REGEX = Regex("""\([^)]*\)|\[[^\]]*]""")
    private val SPACE_REGEX = Regex("""\s+""")

    fun cleanRomTitle(raw: String): String {
        var s = raw.trim()
        val lc = s.lowercase()
        for (ext in ROM_EXTENSIONS) {
            if (lc.endsWith(ext) && s.length > ext.length) {
                s = s.substring(0, s.length - ext.length)
                break
            }
        }
        s = TAG_REGEX.replace(s, " ").replace('_', ' ')
        val collapsed = SPACE_REGEX.replace(s.trim(), " ")
        return if (collapsed.isEmpty()) raw.trim() else collapsed
    }

    private fun cacheKey(title: String, platform: String): String {
        val raw = "${platform.lowercase()}__${cleanRomTitle(title).lowercase()}"
        val md = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return md.joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun cacheFile(context: Context, title: String, platform: String): File {
        val dir = File(context.cacheDir, "storm_walkthrough")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${cacheKey(title, platform)}.json")
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGetText(urlStr: String, timeoutMs: Int): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "STORM-SNES/1.4.24")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.str(key: String): String = (this[key] as? String)?.trim().orEmpty()
    private fun Map<String, Any?>.bool(key: String, def: Boolean): Boolean = (this[key] as? Boolean) ?: def
    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = this[key] as? Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.arr(key: String): List<Any?> = (this[key] as? List<Any?>) ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    fun parseWalkthroughJson(
        walkthroughRaw: String,
        modsCatalogRaw: String? = null,
        aiGuideRaw: String? = null,
        fallbackTitle: String = "",
        cached: Boolean = false,
        offlineFallback: Boolean = false,
    ): WalkthroughData {
        return try {
            val root = StormMiniJson.parse(walkthroughRaw) as? Map<String, Any?>
                ?: throw IllegalArgumentException("Root is not JSON object")
            val gameObj = root.obj("game")
            val cleanTitle = root.str("cleanTitle")
                .ifBlank { gameObj?.str("title").orEmpty() }
                .ifBlank { cleanRomTitle(fallbackTitle) }
            val tips = root.arr("tips").mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val chapters = root.arr("chapters").mapIndexedNotNull { i, item ->
                val o = item as? Map<String, Any?> ?: return@mapIndexedNotNull null
                WalkthroughChapter(
                    id = o.str("id").ifBlank { i.toString() },
                    stage = o.str("stage"),
                    title = o.str("title").ifBlank { "Stage ${i + 1}" },
                    content = o.str("content"),
                    bossTip = o.str("bossTip"),
                    wikiPage = o.str("wikiPage"),
                    loaded = o.bool("loaded", true),
                )
            }
            val bosses = root.arr("bosses").mapIndexedNotNull { i, item ->
                val o = item as? Map<String, Any?> ?: return@mapIndexedNotNull null
                WalkthroughBoss(
                    name = o.str("name").ifBlank { "Boss ${i + 1}" },
                    stage = o.str("stage"),
                    weakness = o.str("weakness"),
                    tactics = o.str("tactics"),
                )
            }
            val secrets = root.arr("secrets").mapIndexedNotNull { i, item ->
                val o = item as? Map<String, Any?> ?: return@mapIndexedNotNull null
                WalkthroughSecret(
                    id = o.str("id").ifBlank { i.toString() },
                    title = o.str("title").ifBlank { "Secret ${i + 1}" },
                    location = o.str("location"),
                    condition = o.str("condition"),
                    reward = o.str("reward"),
                    difficulty = o.str("difficulty"),
                )
            }
            val codes = root.arr("codes").mapIndexedNotNull { i, item ->
                val o = item as? Map<String, Any?> ?: return@mapIndexedNotNull null
                WalkthroughCode(
                    title = o.str("title").ifBlank { "Code ${i + 1}" },
                    code = o.str("code"),
                    effect = o.str("effect"),
                    type = o.str("type"),
                )
            }
            val manuals = mutableListOf<WalkthroughManual>()
            val seenManualUrls = HashSet<String>()
            fun addManual(o: Map<String, Any?>) {
                val u = o.str("url")
                if (u.isNotEmpty() && !seenManualUrls.add(u)) return
                manuals.add(
                    WalkthroughManual(
                        title = o.str("title").ifBlank { "Manual" },
                        url = u,
                        category = o.str("category"),
                        language = o.str("language"),
                    )
                )
            }
            root.arr("manuals").forEach { (it as? Map<String, Any?>)?.let { o -> addManual(o) } }
            val mods = root.arr("mods").mapNotNull { item ->
                val o = item as? Map<String, Any?> ?: return@mapNotNull null
                WalkthroughMod(
                    title = o.str("title").ifBlank { o.str("name").ifBlank { "Mod" } },
                    author = o.str("author"),
                    description = o.str("description"),
                    url = o.str("url"),
                )
            }.toMutableList()
            var raUrl = root.str("retroachievementsUrl")

            if (!modsCatalogRaw.isNullOrBlank()) {
                runCatching {
                    val gRoot = StormMiniJson.parse(modsCatalogRaw) as? Map<String, Any?>
                    val items = gRoot?.arr("data")?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
                    val target = cleanTitle.lowercase()
                    val hit = items.firstOrNull {
                        it.str("title").lowercase() == target || it.str("finalTitle").lowercase() == target
                    } ?: items.firstOrNull()
                    hit?.let { h ->
                        h.arr("mods").forEach { mItem ->
                            val mo = mItem as? Map<String, Any?> ?: return@forEach
                            mods.add(
                                WalkthroughMod(
                                    title = mo.str("title").ifBlank { mo.str("name").ifBlank { "Mod" } },
                                    author = mo.str("author"),
                                    description = mo.str("description"),
                                    url = mo.str("url"),
                                )
                            )
                        }
                        h.arr("manuals").forEach { manItem ->
                            (manItem as? Map<String, Any?>)?.let { o -> addManual(o) }
                        }
                        if (raUrl.isBlank()) raUrl = h.str("retroachievementsUrl")
                    }
                }
            }
            val maps = root.arr("maps").mapNotNull { item ->
                val o = item as? Map<String, Any?> ?: return@mapNotNull null
                WalkthroughMapStage(stage = o.str("stage"), title = o.str("title"), desc = o.str("desc"))
            }.toMutableList()
            if (maps.isEmpty() && !aiGuideRaw.isNullOrBlank()) {
                runCatching {
                    val ai = StormMiniJson.parse(aiGuideRaw) as? Map<String, Any?>
                    ai?.arr("maps")?.forEach { item ->
                        val o = item as? Map<String, Any?> ?: return@forEach
                        maps.add(WalkthroughMapStage(stage = o.str("stage"), title = o.str("title"), desc = o.str("desc")))
                    }
                }
            }

            WalkthroughData(
                success = root.bool("success", true),
                sourceLabel = root.str("sourceLabel").ifBlank { "STORM GAMES WORLD" },
                cleanTitle = cleanTitle,
                summary = root.str("summary"),
                tips = tips,
                chapters = chapters,
                bosses = bosses,
                secrets = secrets,
                codes = codes,
                manuals = manuals,
                mods = mods,
                maps = maps,
                retroachievementsUrl = raUrl,
                cached = cached,
                offlineFallback = offlineFallback,
                error = root.str("error"),
            )
        } catch (t: Throwable) {
            WalkthroughData(
                success = false,
                sourceLabel = "STORM GAMES WORLD",
                cleanTitle = cleanRomTitle(fallbackTitle),
                summary = "",
                tips = emptyList(),
                chapters = emptyList(),
                bosses = emptyList(),
                secrets = emptyList(),
                codes = emptyList(),
                manuals = emptyList(),
                mods = emptyList(),
                maps = emptyList(),
                retroachievementsUrl = "",
                error = t.message ?: "Parse error",
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun mergeChapterIntoJson(baseJson: String, wikiPage: String, chapterContent: String): String {
        return runCatching {
            val root = (StormMiniJson.parse(baseJson) as? MutableMap<String, Any?>) ?: return baseJson
            val chs = root["chapters"] as? MutableList<Any?> ?: return baseJson
            for (item in chs) {
                val c = item as? MutableMap<String, Any?> ?: continue
                if (c["wikiPage"] == wikiPage) {
                    c["content"] = chapterContent
                    c["loaded"] = true
                    break
                }
            }
            StormMiniJson.stringify(root)
        }.getOrDefault(baseJson)
    }

    @Suppress("UNCHECKED_CAST")
    fun fetchWalkthrough(
        context: Context,
        rawTitle: String,
        platform: String,
        sgwPlatformId: Int? = null,
        forceRefresh: Boolean = false,
    ): Result<WalkthroughData> {
        val cleanTitle = cleanRomTitle(rawTitle)
        val cf = cacheFile(context, cleanTitle, platform)
        if (!forceRefresh && cf.isFile && (System.currentTimeMillis() - cf.lastModified()) < CACHE_TTL_MS) {
            runCatching {
                val cachedText = cf.readText(Charsets.UTF_8)
                return Result.success(
                    parseWalkthroughJson(cachedText, fallbackTitle = cleanTitle, cached = true)
                )
            }
        }
        val wtUrl = buildString {
            append("$SGW_BASE/api/games/walkthrough?title=${urlEncode(cleanTitle)}&platform=${urlEncode(platform)}")
            if (forceRefresh) append("&refresh=1")
        }
        val gamesUrl = if (sgwPlatformId != null && sgwPlatformId > 0) {
            "$SGW_BASE/api/games?search=${urlEncode(cleanTitle)}&platformId=$sgwPlatformId&limit=5"
        } else {
            "$SGW_BASE/api/games?search=${urlEncode(cleanTitle)}&limit=5"
        }
        val aiUrl = "$SGW_BASE/api/games/ai-guide?title=${urlEncode(cleanTitle)}&platform=${urlEncode(platform)}"

        return try {
            val wtRaw = httpGetText(wtUrl, 20000)
            val gamesRaw = runCatching { httpGetText(gamesUrl, 8000) }.getOrNull()
            val aiRaw = runCatching { httpGetText(aiUrl, 8000) }.getOrNull()
            val parsed = parseWalkthroughJson(wtRaw, gamesRaw, aiRaw, fallbackTitle = cleanTitle)
            runCatching {
                val merged = (StormMiniJson.parse(wtRaw) as? MutableMap<String, Any?>) ?: LinkedHashMap()
                merged["mods"] = parsed.mods.map { mapOf("title" to it.title, "author" to it.author, "description" to it.description, "url" to it.url) }
                merged["manuals"] = parsed.manuals.map { mapOf("title" to it.title, "url" to it.url, "category" to it.category, "language" to it.language) }
                merged["maps"] = parsed.maps.map { mapOf("stage" to it.stage, "title" to it.title, "desc" to it.desc) }
                if (parsed.retroachievementsUrl.isNotBlank()) merged["retroachievementsUrl"] = parsed.retroachievementsUrl
                cf.writeText(StormMiniJson.stringify(merged), Charsets.UTF_8)
            }
            Result.success(parsed)
        } catch (t: Throwable) {
            if (cf.isFile) {
                runCatching {
                    val stale = cf.readText(Charsets.UTF_8)
                    return Result.success(
                        parseWalkthroughJson(stale, fallbackTitle = cleanTitle, cached = true, offlineFallback = true)
                    )
                }
            }
            Result.failure(t)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun fetchChapter(
        context: Context,
        rawTitle: String,
        platform: String,
        wikiPage: String,
    ): Result<String> {
        val cleanTitle = cleanRomTitle(rawTitle)
        val url = "$SGW_BASE/api/games/walkthrough?chapterPage=${urlEncode(wikiPage)}&title=${urlEncode(cleanTitle)}&platform=${urlEncode(platform)}"
        return runCatching {
            val raw = httpGetText(url, 20000)
            val o = StormMiniJson.parse(raw) as? Map<String, Any?>
            val content = o?.str("content").orEmpty().ifBlank {
                o?.obj("chapter")?.str("content").orEmpty()
            }
            val cf = cacheFile(context, cleanTitle, platform)
            if (cf.isFile && content.isNotBlank()) {
                val updated = mergeChapterIntoJson(cf.readText(Charsets.UTF_8), wikiPage, content)
                cf.writeText(updated, Charsets.UTF_8)
            }
            content
        }
    }

    fun loadPrefs(context: Context, gameKey: String): WalkthroughPrefs {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val k = cacheKey(gameKey, "prefs")
        return WalkthroughPrefs(
            opacity = sp.getFloat("opacity", 0.88f).coerceIn(0.30f, 1.0f),
            fontSizeSp = sp.getFloat("font_size", 13f).coerceIn(11f, 18f),
            blurEnabled = sp.getBoolean("blur", true),
            lastTab = sp.getString("tab", "guide") ?: "guide",
            completedChapters = sp.getStringSet("ch_$k", emptySet())?.toSet() ?: emptySet(),
            foundSecrets = sp.getStringSet("sec_$k", emptySet())?.toSet() ?: emptySet(),
        )
    }

    fun savePrefs(context: Context, gameKey: String, prefs: WalkthroughPrefs) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val k = cacheKey(gameKey, "prefs")
        sp.edit()
            .putFloat("opacity", prefs.opacity)
            .putFloat("font_size", prefs.fontSizeSp)
            .putBoolean("blur", prefs.blurEnabled)
            .putString("tab", prefs.lastTab)
            .putStringSet("ch_$k", prefs.completedChapters)
            .putStringSet("sec_$k", prefs.foundSecrets)
            .apply()
    }
}
