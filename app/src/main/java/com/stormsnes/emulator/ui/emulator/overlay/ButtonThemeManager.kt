package com.stormsnes.emulator.ui.emulator.overlay

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.R
import com.stormsnes.emulator.StormSnesApplication

data class SnesButtonStyle(
    val key: String,
    @StringRes val labelRes: Int,
    val dpadBgTop: Color,
    val dpadBgBottom: Color,
    val dpadBorder: Color,
    val btnATop: Color,
    val btnABottom: Color,
    val btnBTop: Color,
    val btnBBottom: Color,
    val btnXTop: Color = btnATop,
    val btnXBottom: Color = btnABottom,
    val btnYTop: Color = btnBTop,
    val btnYBottom: Color = btnBBottom,
    val shoulderTop: Color,
    val shoulderBottom: Color,
    val pillBg: Color,
    val labelColor: Color,
    val glow: Color,
) {
    fun localizedLabel(@Suppress("UNUSED_PARAMETER") context: Context): String =
        StormSnesApplication.appString(labelRes)

    @Composable
    fun localizedLabel(): String = stringResource(labelRes)

    /**
     * Ensures readable contrast on bright button caps such as Super Famicom Yellow B (#FACC15).
     */
    fun contrastLabelFor(topColor: Color): Color =
        if (topColor.luminance() > 0.48f) Color(0xFF111827) else labelColor
}

object ButtonThemeManager {
    val STYLES: List<SnesButtonStyle> = listOf(
        SnesButtonStyle(
            key = "snes_na_purple",
            labelRes = R.string.btn_style_snes_na_purple,
            dpadBgTop = Color(0xFF4B505E), dpadBgBottom = Color(0xFF23262F), dpadBorder = Color(0xFF94A3B8),
            btnATop = Color(0xFF7C3AED), btnABottom = Color(0xFF4C1D95),
            btnBTop = Color(0xFF7C3AED), btnBBottom = Color(0xFF4C1D95),
            btnXTop = Color(0xFFC4B5FD), btnXBottom = Color(0xFF8B5CF6),
            btnYTop = Color(0xFFC4B5FD), btnYBottom = Color(0xFF8B5CF6),
            shoulderTop = Color(0xFF94A3B8), shoulderBottom = Color(0xFF475569),
            pillBg = Color(0xFF475569), labelColor = Color(0xFFF8FAFC), glow = Color(0xFFA78BFA),
        ),
        SnesButtonStyle(
            key = "sfc_rainbow",
            labelRes = R.string.btn_style_sfc_rainbow,
            dpadBgTop = Color(0xFF474B57), dpadBgBottom = Color(0xFF20232B), dpadBorder = Color(0xFFCBD5E1),
            btnATop = Color(0xFFEF4444), btnABottom = Color(0xFF991B1B),
            btnBTop = Color(0xFFFACC15), btnBBottom = Color(0xFFCA8A04),
            btnXTop = Color(0xFF3B82F6), btnXBottom = Color(0xFF1E40AF),
            btnYTop = Color(0xFF22C55E), btnYBottom = Color(0xFF15803D),
            shoulderTop = Color(0xFFCBD5E1), shoulderBottom = Color(0xFF64748B),
            pillBg = Color(0xFF525661), labelColor = Color(0xFFF8FAFC), glow = Color(0xFF38BDF8),
        ),
        SnesButtonStyle(
            key = "bsx_broadcast",
            labelRes = R.string.btn_style_bsx_broadcast,
            dpadBgTop = Color(0xFF1E3A8A), dpadBgBottom = Color(0xFF0F172A), dpadBorder = Color(0xFF60A5FA),
            btnATop = Color(0xFF38BDF8), btnABottom = Color(0xFF0284C7),
            btnBTop = Color(0xFFFACC15), btnBBottom = Color(0xFFB45309),
            btnXTop = Color(0xFF60A5FA), btnXBottom = Color(0xFF1D4ED8),
            btnYTop = Color(0xFF34D399), btnYBottom = Color(0xFF047857),
            shoulderTop = Color(0xFF3B82F6), shoulderBottom = Color(0xFF1E3A8A),
            pillBg = Color(0xFF172554), labelColor = Color(0xFFEFF6FF), glow = Color(0xFF38BDF8),
        ),
        SnesButtonStyle(
            key = "sufami_cyan",
            labelRes = R.string.btn_style_sufami_cyan,
            dpadBgTop = Color(0xFF0891B2), dpadBgBottom = Color(0xFF164E63), dpadBorder = Color(0xFF67E8F9),
            btnATop = Color(0xFFEF4444), btnABottom = Color(0xFF991B1B),
            btnBTop = Color(0xFFFACC15), btnBBottom = Color(0xFFCA8A04),
            btnXTop = Color(0xFF22D3EE), btnXBottom = Color(0xFF0891B2),
            btnYTop = Color(0xFF4ADE80), btnYBottom = Color(0xFF15803D),
            shoulderTop = Color(0xFF22D3EE), shoulderBottom = Color(0xFF0E7490),
            pillBg = Color(0xFF155E75), labelColor = Color(0xFFECFEFF), glow = Color(0xFF22D3EE),
        ),
        SnesButtonStyle(
            key = "nss_arcade",
            labelRes = R.string.btn_style_nss_arcade,
            dpadBgTop = Color(0xFF27272A), dpadBgBottom = Color(0xFF111216), dpadBorder = Color(0xFFFACC15),
            btnATop = Color(0xFFEF4444), btnABottom = Color(0xFF991B1B),
            btnBTop = Color(0xFFFACC15), btnBBottom = Color(0xFFA16207),
            btnXTop = Color(0xFF3B82F6), btnXBottom = Color(0xFF1E3A8A),
            btnYTop = Color(0xFF22C55E), btnYBottom = Color(0xFF166534),
            shoulderTop = Color(0xFFDC2626), shoulderBottom = Color(0xFF7F1D1D),
            pillBg = Color(0xFF18181B), labelColor = Color(0xFFFEF9C3), glow = Color(0xFFFACC15),
        ),
        SnesButtonStyle(
            key = "msu1_symphony",
            labelRes = R.string.btn_style_msu1_symphony,
            dpadBgTop = Color(0xFF1E2028), dpadBgBottom = Color(0xFF0A0B0F), dpadBorder = Color(0xFF00E5FF),
            btnATop = Color(0xFF00E5FF), btnABottom = Color(0xFF0284C7),
            btnBTop = Color(0xFFA855F7), btnBBottom = Color(0xFF6B21A8),
            btnXTop = Color(0xFF38BDF8), btnXBottom = Color(0xFF1D4ED8),
            btnYTop = Color(0xFF34D399), btnYBottom = Color(0xFF047857),
            shoulderTop = Color(0xFF334155), shoulderBottom = Color(0xFF0F172A),
            pillBg = Color(0xFF161B26), labelColor = Color.White, glow = Color(0xFF00E5FF),
        ),
        SnesButtonStyle(
            key = "storm_neon",
            labelRes = R.string.btn_style_storm_neon,
            dpadBgTop = Color(0xFF151E2E), dpadBgBottom = Color(0xFF090D16), dpadBorder = Color(0xFF00E5FF),
            btnATop = Color(0xFF00E5FF), btnABottom = Color(0xFF0284C7),
            btnBTop = Color(0xFFA855F7), btnBBottom = Color(0xFF6B21A8),
            btnXTop = Color(0xFF38BDF8), btnXBottom = Color(0xFF0369A1),
            btnYTop = Color(0xFF2DD4BF), btnYBottom = Color(0xFF0F766E),
            shoulderTop = Color(0xFF1E293B), shoulderBottom = Color(0xFF0F172A),
            pillBg = Color(0xFF111827), labelColor = Color.White, glow = Color(0xFF00E5FF),
        ),
        SnesButtonStyle(
            key = "matte_dark",
            labelRes = R.string.btn_style_matte_dark,
            dpadBgTop = Color(0xFF27272A), dpadBgBottom = Color(0xFF18181B), dpadBorder = Color(0xFF52525B),
            btnATop = Color(0xFF3F3F46), btnABottom = Color(0xFF18181B),
            btnBTop = Color(0xFF3F3F46), btnBBottom = Color(0xFF18181B),
            btnXTop = Color(0xFF52525B), btnXBottom = Color(0xFF27272A),
            btnYTop = Color(0xFF52525B), btnYBottom = Color(0xFF27272A),
            shoulderTop = Color(0xFF27272A), shoulderBottom = Color(0xFF18181B),
            pillBg = Color(0xFF18181B), labelColor = Color(0xFFF4F4F5), glow = Color(0xFF71717A),
        ),
        SnesButtonStyle(
            key = "crystal_glass",
            labelRes = R.string.btn_style_crystal_glass,
            dpadBgTop = Color(0x99334155), dpadBgBottom = Color(0x660F172A), dpadBorder = Color(0xCCBAE6FD),
            btnATop = Color(0xAA7DD3FC), btnABottom = Color(0x880284C7),
            btnBTop = Color(0xAA7DD3FC), btnBBottom = Color(0x880284C7),
            btnXTop = Color(0xCCBAE6FD), btnXBottom = Color(0x990369A1),
            btnYTop = Color(0xCCBAE6FD), btnYBottom = Color(0x990369A1),
            shoulderTop = Color(0x99475569), shoulderBottom = Color(0x661E293B),
            pillBg = Color(0x881E293B), labelColor = Color(0xFFE0F2FE), glow = Color(0xFF7DD3FC),
        ),
        SnesButtonStyle(
            key = "cyberpunk",
            labelRes = R.string.btn_style_cyberpunk,
            dpadBgTop = Color(0xFF2E1065), dpadBgBottom = Color(0xFF090612), dpadBorder = Color(0xFFFF007F),
            btnATop = Color(0xFFFF007F), btnABottom = Color(0xFF881337),
            btnBTop = Color(0xFF22D3EE), btnBBottom = Color(0xFF0E7490),
            btnXTop = Color(0xFFA855F7), btnXBottom = Color(0xFF581C87),
            btnYTop = Color(0xFFFACC15), btnYBottom = Color(0xFFA16207),
            shoulderTop = Color(0xFF1E1B4B), shoulderBottom = Color(0xFF0F172A),
            pillBg = Color(0xFF1E1638), labelColor = Color(0xFFFDF2F8), glow = Color(0xFFFF007F),
        ),
        SnesButtonStyle(
            key = "sakura",
            labelRes = R.string.btn_style_sakura,
            dpadBgTop = Color(0xFFFBCFE8), dpadBgBottom = Color(0xFFEC4899), dpadBorder = Color(0xFFBE123C),
            btnATop = Color(0xFFFB7185), btnABottom = Color(0xFFBE123C),
            btnBTop = Color(0xFFF472B6), btnBBottom = Color(0xFF9D174D),
            btnXTop = Color(0xFFFCE7F3), btnXBottom = Color(0xFFDB2777),
            btnYTop = Color(0xFFF9A8D4), btnYBottom = Color(0xFFBE185D),
            shoulderTop = Color(0xFFF9A8D4), shoulderBottom = Color(0xFFDB2777),
            pillBg = Color(0xFF881337), labelColor = Color.White, glow = Color(0xFFF472B6),
        ),
        SnesButtonStyle(
            key = "amber_gold",
            labelRes = R.string.btn_style_amber_gold,
            dpadBgTop = Color(0xFF451A03), dpadBgBottom = Color(0xFF1C0A00), dpadBorder = Color(0xFFF59E0B),
            btnATop = Color(0xFFFBBF24), btnABottom = Color(0xFFB45309),
            btnBTop = Color(0xFFFB923C), btnBBottom = Color(0xFFC2410C),
            btnXTop = Color(0xFFFDE047), btnXBottom = Color(0xFFD97706),
            btnYTop = Color(0xFFF59E0B), btnYBottom = Color(0xFF92400E),
            shoulderTop = Color(0xFF78350F), shoulderBottom = Color(0xFF451A03),
            pillBg = Color(0xFF451A03), labelColor = Color(0xFFFFFBEB), glow = Color(0xFFF59E0B),
        ),
        SnesButtonStyle(
            key = "aurora_glass",
            labelRes = R.string.btn_style_aurora_glass,
            dpadBgTop = Color(0xAA0F172A), dpadBgBottom = Color(0x881E1B4B), dpadBorder = Color(0xFF2DD4BF),
            btnATop = Color(0xCC2DD4BF), btnABottom = Color(0xAA0D9488),
            btnBTop = Color(0xCCA855F7), btnBBottom = Color(0xAA6D28D9),
            btnXTop = Color(0xCC38BDF8), btnXBottom = Color(0xAA0284C7),
            btnYTop = Color(0xCC34D399), btnYBottom = Color(0xAA047857),
            shoulderTop = Color(0xAA1E293B), shoulderBottom = Color(0x880F172A),
            pillBg = Color(0x991E1B4B), labelColor = Color.White, glow = Color(0xFF2DD4BF),
        ),
    )

    fun resolve(key: String?): SnesButtonStyle =
        STYLES.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: STYLES[0]
}
