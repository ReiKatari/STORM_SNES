package com.stormsnes.emulator.model

import java.util.Locale

data class RomModTags(
    val modTags: List<String>,
    val versionTag: String?,
)

object RomModTagExtractor {
    private val EXTENSION_REGEX = Regex("""(?i)\.(sfc|smc|swc|fig|mgd|bs|st|msu|zip|7z|rar)$""")
    private val BRACKET_GROUP_REGEX = Regex("""\[([^\]]+)]|\(([^)]+)\)""")
    private val UNICODE_DASH_REGEX = Regex("""[\u2010-\u2015\u2212]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    private val MOD_PREFIX_REGEX = Regex("""(?i)^MOD(?:\s*[-:_/]\s*(.+)|\s+(.+))?$""")
    private val MOD_SUFFIX_REGEX = Regex("""(?i)^(.+?)\s*[-:_/]\s*MOD$""")

    private val TRAILING_VERSION_REGEX = Regex("""(?i)(?:\s+(?:v|ver|rev)\.?\s*\d+(?:\.\d+)*|\s+\d+\.\d+(?:\.\d+)*)$""")
    private val M_SPACING_REGEX = Regex("""(?i)\bM\.(\p{L})""")
    private val RUSSIAN_MOD_REGEX = Regex("""(?i)(?:^|[\s.\-_/])(?:RUS|RU|RUSSIAN)(?:$|[\s.\-_/])""")
    private val ASCII_LOWER_OR_UPPER_REGEX = Regex("""[a-zA-Z]""")

    private val VERSION_REGEX = Regex("""(?i)^v(?:er(?:sion)?)?[.\s_-]*(\d+(?:\.\d+)*[a-z]?)$""")
    private val REV_REGEX = Regex("""(?i)^rev[.\s_-]*([a-z0-9]+)$""")

    fun extract(fileName: String): RomModTags {
        val tags = extractModTags(fileName)
        var version: String? = null
        val withoutExt = EXTENSION_REGEX.replace(fileName.trim(), "")
        for (match in BRACKET_GROUP_REGEX.findAll(withoutExt)) {
            val t = (match.groupValues[1].ifEmpty { match.groupValues[2] }).trim()
            val vm = VERSION_REGEX.matchEntire(t)
            if (vm != null && version == null) version = vm.groupValues[1]
            val rm = REV_REGEX.matchEntire(t)
            if (rm != null && version == null) version = "Rev ${rm.groupValues[1].uppercase(Locale.ROOT)}"
        }
        return RomModTags(tags.take(2), version)
    }

    fun extractModTags(vararg sources: String?): List<String> {
        val deduped = LinkedHashMap<String, String>()
        for (rawSource in sources) {
            val cleaned = rawSource?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val withoutExt = EXTENSION_REGEX.replace(cleaned, "")
            for (match in BRACKET_GROUP_REGEX.findAll(withoutExt)) {
                val inner = (match.groupValues[1].ifEmpty { match.groupValues[2] })
                    .let { UNICODE_DASH_REGEX.replace(it, "-") }
                    .let { WHITESPACE_REGEX.replace(it, " ") }
                    .trim()
                if (inner.isEmpty()) continue

                val tag = parseGroupToModTag(inner) ?: continue
                val key = tag.uppercase(Locale.ROOT)
                if (!deduped.containsKey(key)) {
                    deduped[key] = tag
                }
            }
        }
        return deduped.values.toList()
    }

    private fun parseGroupToModTag(inner: String): String? {
        val prefixMatch = MOD_PREFIX_REGEX.matchEntire(inner)
        val rawPart: String? = if (prefixMatch != null) {
            val part = prefixMatch.groupValues[1].ifEmpty { prefixMatch.groupValues[2] }.trim()
            if (part.isEmpty()) {
                return "MOD"
            }
            part
        } else {
            val suffixMatch = MOD_SUFFIX_REGEX.matchEntire(inner) ?: return null
            suffixMatch.groupValues[1].trim()
        }

        if (rawPart.isNullOrBlank()) return "MOD"

        val withoutVersion = TRAILING_VERSION_REGEX.replace(rawPart, "")
            .trim()
            .trim('-', ':', '_', '/', '.')
            .trim()

        if (withoutVersion.isEmpty()) return "MOD"

        val mSpaced = M_SPACING_REGEX.replace(withoutVersion) { m ->
            "M. ${m.groupValues[1]}"
        }
        val normalized = normalizeCasePreservingMixed(mSpaced)
        return if (normalized.isEmpty()) "MOD" else "MOD - $normalized"
    }

    private fun normalizeCasePreservingMixed(value: String): String {
        val hasLetters = ASCII_LOWER_OR_UPPER_REGEX.containsMatchIn(value)
        if (!hasLetters) return value
        val hasLower = value.any { it.isLetter() && it.isLowerCase() }
        val hasUpper = value.any { it.isLetter() && it.isUpperCase() }
        return if (hasLower && hasUpper) value else value.uppercase(Locale.ROOT)
    }

    fun extractModTags(rom: RomEntry): List<String> =
        extractModTags(rom.fileName, rom.displayTitle, rom.internalTitle)

    fun primaryModTag(rom: RomEntry): String? {
        val tags = extractModTags(rom)
        if (tags.isEmpty()) return null
        return tags.firstOrNull { isRussianModTag(it) } ?: tags.first()
    }

    fun isRussianModTag(tag: String): Boolean =
        RUSSIAN_MOD_REGEX.containsMatchIn(tag)

    fun sortModFilterOptions(counts: Map<String, Int>): List<RomModFilterOption> {
        return counts.entries
            .filter { it.key.isNotBlank() && it.value > 0 }
            .map { RomModFilterOption(tag = it.key, count = it.value) }
            .sortedWith(
                Comparator { a, b ->
                    val pa = modPriority(a.tag)
                    val pb = modPriority(b.tag)
                    if (pa != pb) return@Comparator pa.compareTo(pb)
                    val countCmp = b.count.compareTo(a.count)
                    if (countCmp != 0) return@Comparator countCmp
                    a.tag.lowercase(Locale.ROOT).compareTo(b.tag.lowercase(Locale.ROOT))
                },
            )
    }

    private fun modPriority(tag: String): Int {
        val upper = tag.uppercase(Locale.ROOT)
        return when {
            upper == "MOD - M. RUS" -> 0
            upper == "MOD - RUS" -> 1
            isRussianModTag(tag) -> 2
            else -> 3
        }
    }

    fun matchesModFilter(tags: List<String>, modFilter: RomModFilter): Boolean = when (modFilter) {
        RomModFilter.NONE -> true
        RomModFilter.ANY_MOD -> tags.isNotEmpty()
        is RomModFilter.SPECIFIC -> tags.any { it.equals(modFilter.tag, ignoreCase = true) }
    }

    fun matchesModFilter(rom: RomEntry, modFilter: RomModFilter): Boolean =
        matchesModFilter(extractModTags(rom), modFilter)

    fun collectAvailableModOptions(roms: Collection<RomEntry>): Pair<List<RomModFilterOption>, Int> {
        val modCounts = LinkedHashMap<String, Int>()
        var totalModRomsCount = 0
        for (rom in roms) {
            val tags = extractModTags(rom)
            if (tags.isNotEmpty()) {
                totalModRomsCount++
                for (tag in tags) {
                    modCounts[tag] = (modCounts[tag] ?: 0) + 1
                }
            }
        }
        return sortModFilterOptions(modCounts) to totalModRomsCount
    }
}
