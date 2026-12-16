package com.stormsnes.emulator.ui.sgw

import androidx.annotation.DrawableRes
import com.stormsnes.emulator.R
import com.stormsnes.emulator.sgw.SgwGameEntry
import java.util.Locale

internal data class SgwSourceChoice(
    val kind: SgwStatusFilter,
    val teamName: String? = null,
)

@DrawableRes
internal fun sgwRegionIconRes(region: SgwRegionFilter): Int = when (region) {
    SgwRegionFilter.ALL -> R.drawable.ic_reg_all
    SgwRegionFilter.US -> R.drawable.ic_reg_usa
    SgwRegionFilter.EU -> R.drawable.ic_reg_eur
    SgwRegionFilter.JP -> R.drawable.ic_reg_jpn
    SgwRegionFilter.WW -> R.drawable.ic_reg_ww
    SgwRegionFilter.BRA -> R.drawable.ic_reg_bra
    SgwRegionFilter.KOR -> R.drawable.ic_reg_kor
}

@DrawableRes
internal fun sgwRegionCodeIconRes(code: String?): Int = when (code?.trim()?.uppercase(Locale.ROOT)) {
    "ALL", "" -> R.drawable.ic_reg_all
    "US", "USA", "U" -> R.drawable.ic_reg_usa
    "EU", "EUR", "EUROPE", "E" -> R.drawable.ic_reg_eur
    "JP", "JPN", "JAPAN", "J" -> R.drawable.ic_reg_jpn
    "BR", "BRA", "BRAZIL" -> R.drawable.ic_reg_bra
    "KR", "KOR", "KOREA" -> R.drawable.ic_reg_kor
    "WW", "WORLD", "W", "WLD" -> R.drawable.ic_reg_ww
    else -> R.drawable.ic_reg_ww
}

@DrawableRes
internal fun sgwSourceIconRes(status: SgwStatusFilter): Int = when (status) {
    SgwStatusFilter.ALL -> R.drawable.ic_src_all
    SgwStatusFilter.STORM_TEAM -> R.drawable.ic_src_storm_team
    SgwStatusFilter.TRANSLATIONS -> R.drawable.ic_cat_translations
    SgwStatusFilter.INSTALLED -> R.drawable.ic_src_installed
    SgwStatusFilter.OTHER_TEAM -> R.drawable.ic_src_other_team
}

@DrawableRes
internal fun sgwSourceChoiceIconRes(choice: SgwSourceChoice): Int =
    if (choice.kind == SgwStatusFilter.OTHER_TEAM || !choice.teamName.isNullOrBlank()) {
        R.drawable.ic_src_other_team
    } else {
        sgwSourceIconRes(choice.kind)
    }

internal fun collectOtherTranslationTeams(entries: List<SgwGameEntry>): List<String> {
    val seen = LinkedHashMap<String, String>()
    for (entry in entries) {
        if (entry.isStormTeam) continue
        val team = entry.translatorTeam?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        if (team.equals("STORM TEAM", ignoreCase = true)) continue
        val key = team.lowercase(Locale.ROOT)
        if (!seen.containsKey(key)) {
            seen[key] = team
        }
    }
    return seen.values.sortedBy { it.lowercase(Locale.ROOT) }
}
