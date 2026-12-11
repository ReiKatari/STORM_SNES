package com.stormsnes.emulator.model

import java.util.Locale

object ArcadeTitleResolver {
    private val SHORTNAME_TO_TITLE: Map<String, String> = mapOf(
        "nss_actr" to "ActRaiser",
        "nss_adam" to "The Addams Family",
        "nss_aten" to "David Crane's Amazing Tennis",
        "nss_con3" to "Contra III: The Alien Wars",
        "nss_fzer" to "F-Zero",
        "nss_lwep" to "Lethal Weapon",
        "nss_ncaa" to "NCAA Basketball",
        "nss_rob3" to "Robocop 3",
        "nss_skin" to "Irem Skins Game",
        "nss_smw" to "Super Mario World",
        "nss_ssoc" to "Super Soccer",
        "nss_sten" to "Super Tennis",
    )

    fun resolveOrNull(fileNameOrStem: String): String? {
        val stem = fileNameOrStem.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
        if (stem.isBlank()) return null
        val low = stem.lowercase(Locale.ROOT)
        SHORTNAME_TO_TITLE[low]?.let { return it }
        val beforeTag = low.substringBefore('(').substringBefore('[').trim()
        if (beforeTag.isNotEmpty()) {
            SHORTNAME_TO_TITLE[beforeTag]?.let { return it }
        }
        return null
    }
}
