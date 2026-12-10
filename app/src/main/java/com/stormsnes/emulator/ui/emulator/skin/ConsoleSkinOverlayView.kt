package com.stormsnes.emulator.ui.emulator.skin

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.R
import com.stormsnes.emulator.StormSnesApplication
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.ScreenRectConfig


enum class GbcaSkinId(
    val key: String,
    val system: ConsoleSystem?,
    @StringRes val labelRes: Int,
) {
    NONE("none", null, R.string.skin_none),

    // ==================== SNES (10 authentic 3D models) ====================
    SNES_NA_PURPLE("snes_na_purple", ConsoleSystem.SNES, R.string.skin_snes_na_purple),
    SNES_JR("snes_jr", ConsoleSystem.SNES, R.string.skin_snes_jr),
    SNES_SMOKED_CRYSTAL("snes_smoked_crystal", ConsoleSystem.SNES, R.string.skin_snes_smoked_crystal),
    SNES_STEALTH_CARBON("snes_stealth_carbon", ConsoleSystem.SNES, R.string.skin_snes_stealth_carbon),
    SNES_GOLD_TRIFORCE("snes_gold_triforce", ConsoleSystem.SNES, R.string.skin_snes_gold_triforce),
    SNES_SUPER_SCOPE_NEON("snes_super_scope_neon", ConsoleSystem.SNES, R.string.skin_snes_super_scope_neon),
    SNES_ATOMIC_AMETHYST("snes_atomic_amethyst", ConsoleSystem.SNES, R.string.skin_snes_atomic_amethyst),
    SNES_CRIMSON_METROID("snes_crimson_metroid", ConsoleSystem.SNES, R.string.skin_snes_crimson_metroid),
    SNES_ARCTIC_WHITE("snes_arctic_white", ConsoleSystem.SNES, R.string.skin_snes_arctic_white),
    SNES_STORM_AURORA("snes_storm_aurora", ConsoleSystem.SNES, R.string.skin_snes_storm_aurora),

    // ==================== SUPER FAMICOM (10 authentic 3D models) ====================
    SFC_CONCAVE_RAINBOW("sfc_concave_rainbow", ConsoleSystem.SFC, R.string.skin_sfc_concave_rainbow),
    SFC_JR_SHVC("sfc_jr_shvc", ConsoleSystem.SFC, R.string.skin_sfc_jr_shvc),
    SFC_SMOKED_CRYSTAL("sfc_smoked_crystal", ConsoleSystem.SFC, R.string.skin_sfc_smoked_crystal),
    SFC_STEALTH_CARBON("sfc_stealth_carbon", ConsoleSystem.SFC, R.string.skin_sfc_stealth_carbon),
    SFC_GOLD_TRIFORCE("sfc_gold_triforce", ConsoleSystem.SFC, R.string.skin_sfc_gold_triforce),
    SFC_SUPER_SCOPE_NEON("sfc_super_scope_neon", ConsoleSystem.SFC, R.string.skin_sfc_super_scope_neon),
    SFC_SAKURA_ROSE("sfc_sakura_rose", ConsoleSystem.SFC, R.string.skin_sfc_sakura_rose),
    SFC_EMERALD_CRONO("sfc_emerald_crono", ConsoleSystem.SFC, R.string.skin_sfc_emerald_crono),
    SFC_OBSIDIAN_BLACK("sfc_obsidian_black", ConsoleSystem.SFC, R.string.skin_sfc_obsidian_black),
    SFC_STORM_AURORA("sfc_storm_aurora", ConsoleSystem.SFC, R.string.skin_sfc_storm_aurora),

    // ==================== SATELLAVIEW (10 authentic 3D models) ====================
    BSX_BASE_UNIT("bsx_base_unit", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_base_unit),
    BSX_BROADCAST_SILVER("bsx_broadcast_silver", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_broadcast_silver),
    BSX_SMOKED_CRYSTAL("bsx_smoked_crystal", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_smoked_crystal),
    BSX_STEALTH_CARBON("bsx_stealth_carbon", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_stealth_carbon),
    BSX_GOLD_TRIFORCE("bsx_gold_triforce", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_gold_triforce),
    BSX_SUPER_SCOPE_NEON("bsx_super_scope_neon", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_super_scope_neon),
    BSX_COBALT_ORBIT("bsx_cobalt_orbit", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_cobalt_orbit),
    BSX_INDIGO_NIGHT("bsx_indigo_night", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_indigo_night),
    BSX_PEARL_WHITE("bsx_pearl_white", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_pearl_white),
    BSX_STORM_AURORA("bsx_storm_aurora", ConsoleSystem.SATELLAVIEW, R.string.skin_bsx_storm_aurora),

    // ==================== SUFAMI TURBO (10 authentic 3D models) ====================
    SUFAMI_TWIN_SLOT("sufami_twin_slot", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_twin_slot),
    SUFAMI_BANDAI_CYAN("sufami_bandai_cyan", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_bandai_cyan),
    SUFAMI_SMOKED_CRYSTAL("sufami_smoked_crystal", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_smoked_crystal),
    SUFAMI_STEALTH_CARBON("sufami_stealth_carbon", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_stealth_carbon),
    SUFAMI_GOLD_TRIFORCE("sufami_gold_triforce", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_gold_triforce),
    SUFAMI_SUPER_SCOPE_NEON("sufami_super_scope_neon", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_super_scope_neon),
    SUFAMI_ULTRAMAN_RED("sufami_ultraman_red", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_ultraman_red),
    SUFAMI_GUNDAM_RX("sufami_gundam_rx", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_gundam_rx),
    SUFAMI_CLEAR_GLACIER("sufami_clear_glacier", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_clear_glacier),
    SUFAMI_STORM_AURORA("sufami_storm_aurora", ConsoleSystem.SUFAMI_TURBO, R.string.skin_sufami_storm_aurora),

    // ==================== NINTENDO SUPER SYSTEM (10 authentic 3D models) ====================
    NSS_ARCADE_CABINET("nss_arcade_cabinet", ConsoleSystem.NSS, R.string.skin_nss_arcade_cabinet),
    NSS_RED_TENT("nss_red_tent", ConsoleSystem.NSS, R.string.skin_nss_red_tent),
    NSS_SMOKED_CRYSTAL("nss_smoked_crystal", ConsoleSystem.NSS, R.string.skin_nss_smoked_crystal),
    NSS_STEALTH_CARBON("nss_stealth_carbon", ConsoleSystem.NSS, R.string.skin_nss_stealth_carbon),
    NSS_GOLD_TRIFORCE("nss_gold_triforce", ConsoleSystem.NSS, R.string.skin_nss_gold_triforce),
    NSS_SUPER_SCOPE_NEON("nss_super_scope_neon", ConsoleSystem.NSS, R.string.skin_nss_super_scope_neon),
    NSS_CRT_SLATE("nss_crt_slate", ConsoleSystem.NSS, R.string.skin_nss_crt_slate),
    NSS_COBALT_COIN("nss_cobalt_coin", ConsoleSystem.NSS, R.string.skin_nss_cobalt_coin),
    NSS_AMBER_MARQUEE("nss_amber_marquee", ConsoleSystem.NSS, R.string.skin_nss_amber_marquee),
    NSS_STORM_AURORA("nss_storm_aurora", ConsoleSystem.NSS, R.string.skin_nss_storm_aurora),

    // ==================== SNES MSU-1 / ENHANCED (10 authentic 3D models) ====================
    MSU1_SYMPHONY_BLACK("msu1_symphony_black", ConsoleSystem.MSU1, R.string.skin_msu1_symphony_black),
    MSU1_CD_SILVER("msu1_cd_silver", ConsoleSystem.MSU1, R.string.skin_msu1_cd_silver),
    MSU1_SMOKED_CRYSTAL("msu1_smoked_crystal", ConsoleSystem.MSU1, R.string.skin_msu1_smoked_crystal),
    MSU1_STEALTH_CARBON("msu1_stealth_carbon", ConsoleSystem.MSU1, R.string.skin_msu1_stealth_carbon),
    MSU1_GOLD_TRIFORCE("msu1_gold_triforce", ConsoleSystem.MSU1, R.string.skin_msu1_gold_triforce),
    MSU1_SUPER_SCOPE_NEON("msu1_super_scope_neon", ConsoleSystem.MSU1, R.string.skin_msu1_super_scope_neon),
    MSU1_PURPLE_HI_FI("msu1_purple_hi_fi", ConsoleSystem.MSU1, R.string.skin_msu1_purple_hi_fi),
    MSU1_TITANIUM_DAC("msu1_titanium_dac", ConsoleSystem.MSU1, R.string.skin_msu1_titanium_dac),
    MSU1_CRIMSON_VINYL("msu1_crimson_vinyl", ConsoleSystem.MSU1, R.string.skin_msu1_crimson_vinyl),
    MSU1_STORM_AURORA("msu1_storm_aurora", ConsoleSystem.MSU1, R.string.skin_msu1_storm_aurora);

    fun localizedLabel(@Suppress("UNUSED_PARAMETER") context: Context): String =
        StormSnesApplication.appString(labelRes)

    @Composable
    fun localizedLabel(): String = stringResource(labelRes)

    companion object {
        fun forSystem(system: ConsoleSystem): List<GbcaSkinId> =
            entries.filter { it.system == system } + listOf(NONE)

        fun fromKey(key: String?, system: ConsoleSystem): GbcaSkinId {
            val found = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
            if (found == NONE) return NONE
            if (found != null && found.system == system) return found
            return when (system) {
                ConsoleSystem.SNES -> SNES_NA_PURPLE
                ConsoleSystem.SFC -> SFC_CONCAVE_RAINBOW
                ConsoleSystem.SATELLAVIEW -> BSX_BASE_UNIT
                ConsoleSystem.SUFAMI_TURBO -> SUFAMI_TWIN_SLOT
                ConsoleSystem.NSS -> NSS_ARCADE_CABINET
                ConsoleSystem.MSU1 -> MSU1_SYMPHONY_BLACK
            }
        }
    }
}

private enum class HardwareShellForm {
    SNES_NA,
    SFC_RAINBOW,
    SNES_JR,
    SATELLAVIEW,
    SUFAMI_TURBO,
    NSS_ARCADE,
    MSU1_HIFI,
    AURORA,
}

private data class SkinColors(
    val bodyTop: Color,
    val bodyBottom: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val accent: Color,
    val secondaryTrim: Color,
    val brandText: Color,
    val powerLed: Color,
    val form: HardwareShellForm,
    val translucent: Boolean = false,
    val metallic: Boolean = false,
    val title: String,
    val isDark: Boolean = true,
)

private fun resolvePalette(id: GbcaSkinId): SkinColors = when (id) {
    // SNES (10)
    GbcaSkinId.SNES_NA_PURPLE -> SkinColors(Color(0xFFD5D3CE), Color(0xFFA7A49E), Color(0xFF6D28D9), Color(0xFF231F2C), Color(0xFF7C3AED), Color(0xFFC4B5FD), Color(0xFFDDD6FE), Color(0xFFFF2442), HardwareShellForm.SNES_NA, false, false, "SUPER NINTENDO", false)
    GbcaSkinId.SNES_JR -> SkinColors(Color(0xFFDCDAD5), Color(0xFFB3B0AA), Color(0xFF6366F1), Color(0xFF1F212B), Color(0xFF8B5CF6), Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFFFF2442), HardwareShellForm.SNES_JR, false, false, "SNES COMPACT", false)
    GbcaSkinId.SNES_SMOKED_CRYSTAL -> SkinColors(Color(0xFF3A4150), Color(0xFF1D222D), Color(0xFF7C3AED), Color(0xFF12151E), Color(0xFFA78BFA), Color(0xFF64748B), Color(0xFFE2E8F0), Color(0xFF38BDF8), HardwareShellForm.SNES_NA, true, false, "SUPER NINTENDO CRYSTAL", true)
    GbcaSkinId.SNES_STEALTH_CARBON -> SkinColors(Color(0xFF22252D), Color(0xFF0E1015), Color(0xFF475569), Color(0xFF0B0D12), Color(0xFF38BDF8), Color(0xFF334155), Color(0xFFF1F5F9), Color(0xFF38BDF8), HardwareShellForm.SNES_NA, false, true, "SNES CARBON", true)
    GbcaSkinId.SNES_GOLD_TRIFORCE -> SkinColors(Color(0xFFF2C94C), Color(0xFF9E7011), Color(0xFFB45309), Color(0xFF1D1609), Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.SNES_NA, false, true, "TRIFORCE EDITION", false)
    GbcaSkinId.SNES_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1F2430), Color(0xFF10131C), Color(0xFFFF4D6D), Color(0xFF0F1219), Color(0xFF00F5D4), Color(0xFFFF4D6D), Color(0xFFFFE4E6), Color(0xFF00F5D4), HardwareShellForm.SNES_NA, false, false, "SUPER SCOPE NEON", true)
    GbcaSkinId.SNES_ATOMIC_AMETHYST -> SkinColors(Color(0xFF7E57C2), Color(0xFF4527A0), Color(0xFFB39DDB), Color(0xFF181128), Color(0xFFD1C4E9), Color(0xFF5E35B1), Color(0xFFEDE7F6), Color(0xFFFF2442), HardwareShellForm.SNES_JR, true, false, "SUPER NINTENDO", true)
    GbcaSkinId.SNES_CRIMSON_METROID -> SkinColors(Color(0xFF991B1B), Color(0xFF450A0A), Color(0xFFF59E0B), Color(0xFF1A0D0B), Color(0xFF22C55E), Color(0xFFEA580C), Color(0xFFFEF2F2), Color(0xFF22C55E), HardwareShellForm.SNES_NA, false, true, "SNES CRIMSON", true)
    GbcaSkinId.SNES_ARCTIC_WHITE -> SkinColors(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.SNES_JR, false, false, "SUPER NINTENDO ICE", false)
    GbcaSkinId.SNES_STORM_AURORA, GbcaSkinId.NONE -> SkinColors(Color(0xFF0D1429), Color(0xFF050814), Color(0xFF00E5FF), Color(0xFF070B16), Color(0xFF00E5FF), Color(0xFF7C3AED), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM SNES AURORA", true)

    // SUPER FAMICOM (10)
    GbcaSkinId.SFC_CONCAVE_RAINBOW -> SkinColors(Color(0xFFD6D4CE), Color(0xFFA9A7A0), Color(0xFF525661), Color(0xFF1E2028), Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFFF8FAFC), Color(0xFFFF2442), HardwareShellForm.SFC_RAINBOW, false, false, "SUPER FAMICOM", false)
    GbcaSkinId.SFC_JR_SHVC -> SkinColors(Color(0xFFE0DFDA), Color(0xFFB5B4AE), Color(0xFF5E626E), Color(0xFF22252D), Color(0xFF3B82F6), Color(0xFFEF4444), Color(0xFFF8FAFC), Color(0xFFFF2442), HardwareShellForm.SNES_JR, false, false, "SUPER FAMICOM Jr.", false)
    GbcaSkinId.SFC_SMOKED_CRYSTAL -> SkinColors(Color(0xFF3E4656), Color(0xFF1D222D), Color(0xFF94A3B8), Color(0xFF11151E), Color(0xFFFACC15), Color(0xFF3B82F6), Color(0xFFF1F5F9), Color(0xFF22C55E), HardwareShellForm.SFC_RAINBOW, true, false, "SUPER FAMICOM", true)
    GbcaSkinId.SFC_STEALTH_CARBON -> SkinColors(Color(0xFF23262E), Color(0xFF0E1016), Color(0xFF475569), Color(0xFF0A0C10), Color(0xFFEF4444), Color(0xFF38BDF8), Color(0xFFE2E8F0), Color(0xFFFF2442), HardwareShellForm.SFC_RAINBOW, false, true, "SUPER FAMICOM", true)
    GbcaSkinId.SFC_GOLD_TRIFORCE -> SkinColors(Color(0xFFF6D365), Color(0xFFA87716), Color(0xFFD97706), Color(0xFF1F1608), Color(0xFFFEF08A), Color(0xFF22C55E), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.SFC_RAINBOW, false, true, "SUPER FAMICOM GOLD", false)
    GbcaSkinId.SFC_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1E2230), Color(0xFF0D1019), Color(0xFF00F5D4), Color(0xFF0E111A), Color(0xFFFF2E93), Color(0xFF00F5D4), Color(0xFFFCE7F3), Color(0xFF00F5D4), HardwareShellForm.SFC_RAINBOW, false, false, "SUPER FAMICOM NEON", true)
    GbcaSkinId.SFC_SAKURA_ROSE -> SkinColors(Color(0xFFFBCFE8), Color(0xFFF472B6), Color(0xFFBE185D), Color(0xFF2A1220), Color(0xFFFDF2F8), Color(0xFFDB2777), Color(0xFFFDF2F8), Color(0xFFFB7185), HardwareShellForm.SFC_RAINBOW, false, false, "SUPER FAMICOM SAKURA", false)
    GbcaSkinId.SFC_EMERALD_CRONO -> SkinColors(Color(0xFF10B981), Color(0xFF065F46), Color(0xFF34D399), Color(0xFF0C1F19), Color(0xFFA7F3D0), Color(0xFF059669), Color(0xFFECFDF5), Color(0xFF34D399), HardwareShellForm.SFC_RAINBOW, true, false, "SUPER FAMICOM", true)
    GbcaSkinId.SFC_OBSIDIAN_BLACK -> SkinColors(Color(0xFF191B22), Color(0xFF090A0E), Color(0xFF52525B), Color(0xFF0B0C10), Color(0xFFA855F7), Color(0xFF3B82F6), Color(0xFFF4F4F5), Color(0xFF38BDF8), HardwareShellForm.SFC_RAINBOW, false, true, "SUPER FAMICOM PRO", true)
    GbcaSkinId.SFC_STORM_AURORA -> SkinColors(Color(0xFF140D29), Color(0xFF060412), Color(0xFFA855F7), Color(0xFF090614), Color(0xFFA855F7), Color(0xFF00E5FF), Color(0xFFF3E8FF), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM SFC AURORA", true)

    // SATELLAVIEW (10)
    GbcaSkinId.BSX_BASE_UNIT -> SkinColors(Color(0xFF2E3548), Color(0xFF181C28), Color(0xFF60A5FA), Color(0xFF101521), Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFFE0F2FE), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, false, false, "SATELLAVIEW BS-X", true)
    GbcaSkinId.BSX_BROADCAST_SILVER -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF3B82F6), Color(0xFF141C2B), Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.SATELLAVIEW, false, true, "BS-X BROADCAST", false)
    GbcaSkinId.BSX_SMOKED_CRYSTAL -> SkinColors(Color(0xFF354054), Color(0xFF1A202C), Color(0xFF38BDF8), Color(0xFF0F141E), Color(0xFF7DD3FC), Color(0xFF0284C7), Color(0xFFE0F2FE), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, true, false, "BS-X CRYSTAL", true)
    GbcaSkinId.BSX_STEALTH_CARBON -> SkinColors(Color(0xFF20242E), Color(0xFF0D0F14), Color(0xFF38BDF8), Color(0xFF090B10), Color(0xFF38BDF8), Color(0xFF0F172A), Color(0xFFE2E8F0), Color(0xFF00E5FF), HardwareShellForm.SATELLAVIEW, false, true, "BS-X CARBON", true)
    GbcaSkinId.BSX_GOLD_TRIFORCE -> SkinColors(Color(0xFFF4CE5C), Color(0xFF9E6E10), Color(0xFFFACC15), Color(0xFF1B1508), Color(0xFFFEF08A), Color(0xFFB45309), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, false, true, "BS-X GOLD EDITION", false)
    GbcaSkinId.BSX_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF181D2C), Color(0xFF0B0E17), Color(0xFF00F5D4), Color(0xFF0C1018), Color(0xFFFF2E93), Color(0xFF00F5D4), Color(0xFFECFEFF), Color(0xFF00F5D4), HardwareShellForm.SATELLAVIEW, false, false, "BS-X NEON UPLINK", true)
    GbcaSkinId.BSX_COBALT_ORBIT -> SkinColors(Color(0xFF1D4ED8), Color(0xFF172554), Color(0xFF93C5FD), Color(0xFF0D1429), Color(0xFF60A5FA), Color(0xFF2563EB), Color(0xFFDBEAFE), Color(0xFF38BDF8), HardwareShellForm.SATELLAVIEW, false, true, "BS-X ORBIT", true)
    GbcaSkinId.BSX_INDIGO_NIGHT -> SkinColors(Color(0xFF312E81), Color(0xFF1E1B4B), Color(0xFF818CF8), Color(0xFF11102A), Color(0xFFA5B4FC), Color(0xFF4F46E5), Color(0xFFE0E7FF), Color(0xFF34D399), HardwareShellForm.SATELLAVIEW, true, false, "BS-X TELEMETRY", true)
    GbcaSkinId.BSX_PEARL_WHITE -> SkinColors(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFF3B82F6), Color(0xFF1E293B), Color(0xFF38BDF8), Color(0xFF64748B), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, false, true, "BS-X PEARL", false)
    GbcaSkinId.BSX_STORM_AURORA -> SkinColors(Color(0xFF0A1629), Color(0xFF040914), Color(0xFF00E5FF), Color(0xFF070C17), Color(0xFF00E5FF), Color(0xFF38BDF8), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM BS-X AURORA", true)

    // SUFAMI TURBO (10)
    GbcaSkinId.SUFAMI_TWIN_SLOT -> SkinColors(Color(0xFF06B6D4), Color(0xFF0E7490), Color(0xFFEF4444), Color(0xFF111C24), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFFECFEFF), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, false, false, "SUFAMI TURBO", true)
    GbcaSkinId.SUFAMI_BANDAI_CYAN -> SkinColors(Color(0xFF22D3EE), Color(0xFF0891B2), Color(0xFFF8FAFC), Color(0xFF102028), Color(0xFFFDE047), Color(0xFFEF4444), Color(0xFFF0FDFA), Color(0xFF34D399), HardwareShellForm.SUFAMI_TURBO, false, false, "SUFAMI TWIN-SLOT", false)
    GbcaSkinId.SUFAMI_SMOKED_CRYSTAL -> SkinColors(Color(0xFF334155), Color(0xFF18202B), Color(0xFF22D3EE), Color(0xFF0E141C), Color(0xFF67E8F9), Color(0xFF0891B2), Color(0xFFE0F2FE), Color(0xFF22D3EE), HardwareShellForm.SUFAMI_TURBO, true, false, "SUFAMI CRYSTAL", true)
    GbcaSkinId.SUFAMI_STEALTH_CARBON -> SkinColors(Color(0xFF1E222A), Color(0xFF0C0E13), Color(0xFF06B6D4), Color(0xFF090B0F), Color(0xFF22D3EE), Color(0xFFEF4444), Color(0xFFE2E8F0), Color(0xFF22D3EE), HardwareShellForm.SUFAMI_TURBO, false, true, "SUFAMI CARBON", true)
    GbcaSkinId.SUFAMI_GOLD_TRIFORCE -> SkinColors(Color(0xFFF59E0B), Color(0xFF92400E), Color(0xFFFDE047), Color(0xFF1A1208), Color(0xFFFEF08A), Color(0xFFB45309), Color(0xFFFEF3C7), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, false, true, "SUFAMI GOLD", false)
    GbcaSkinId.SUFAMI_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1A162B), Color(0xFF0A0814), Color(0xFFFF2E93), Color(0xFF0E0B18), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFFFCE7F3), Color(0xFF00F5D4), HardwareShellForm.SUFAMI_TURBO, false, false, "SUFAMI NEON", true)
    GbcaSkinId.SUFAMI_ULTRAMAN_RED -> SkinColors(Color(0xFFDC2626), Color(0xFF7F1D1D), Color(0xFFE2E8F0), Color(0xFF1B1012), Color(0xFFFACC15), Color(0xFFCBD5E1), Color(0xFFFEF2F2), Color(0xFFFACC15), HardwareShellForm.SUFAMI_TURBO, false, true, "SUFAMI CRIMSON", true)
    GbcaSkinId.SUFAMI_GUNDAM_RX -> SkinColors(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF2563EB), Color(0xFF182032), Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, false, false, "SUFAMI RX-78", false)
    GbcaSkinId.SUFAMI_CLEAR_GLACIER -> SkinColors(Color(0xFFA5F3FC), Color(0xFF38BDF8), Color(0xFF0E7490), Color(0xFF0F212B), Color(0xFFE0F2FE), Color(0xFF0284C7), Color(0xFFECFEFF), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, true, false, "SUFAMI GLACIER", false)
    GbcaSkinId.SUFAMI_STORM_AURORA -> SkinColors(Color(0xFF0D1829), Color(0xFF040914), Color(0xFF22D3EE), Color(0xFF080E1A), Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFECFEFF), Color(0xFF22D3EE), HardwareShellForm.AURORA, false, false, "STORM SUFAMI", true)

    // NINTENDO SUPER SYSTEM (10)
    GbcaSkinId.NSS_ARCADE_CABINET -> SkinColors(Color(0xFF2B303C), Color(0xFF14171F), Color(0xFFEF4444), Color(0xFF0C0E13), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFFFEF2F2), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, false, false, "NINTENDO SUPER SYSTEM", true)
    GbcaSkinId.NSS_RED_TENT -> SkinColors(Color(0xFFB91C1C), Color(0xFF690D0D), Color(0xFFFACC15), Color(0xFF190B0C), Color(0xFFFEF08A), Color(0xFF991B1B), Color(0xFFFEF2F2), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, false, true, "NSS ARCADE RED", true)
    GbcaSkinId.NSS_SMOKED_CRYSTAL -> SkinColors(Color(0xFF343B48), Color(0xFF171B22), Color(0xFF94A3B8), Color(0xFF0E1015), Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFFE2E8F0), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE, true, false, "NSS CRYSTAL", true)
    GbcaSkinId.NSS_STEALTH_CARBON -> SkinColors(Color(0xFF1F2229), Color(0xFF0C0D12), Color(0xFFF59E0B), Color(0xFF090A0E), Color(0xFFFBBF24), Color(0xFF334155), Color(0xFFF8FAFC), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE, false, true, "NSS CARBON", true)
    GbcaSkinId.NSS_GOLD_TRIFORCE -> SkinColors(Color(0xFFEAB308), Color(0xFF854D0E), Color(0xFFFEF08A), Color(0xFF171207), Color(0xFFFEF9C3), Color(0xFFB45309), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, false, true, "NSS CHAMPIONSHIP", false)
    GbcaSkinId.NSS_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF191529), Color(0xFF090712), Color(0xFFFF2E93), Color(0xFF0D0A16), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFFFCE7F3), Color(0xFF00F5D4), HardwareShellForm.NSS_ARCADE, false, false, "NSS NEON CABINET", true)
    GbcaSkinId.NSS_CRT_SLATE -> SkinColors(Color(0xFF475569), Color(0xFF1E293B), Color(0xFFCBD5E1), Color(0xFF0F172A), Color(0xFF38BDF8), Color(0xFF64748B), Color(0xFFF1F5F9), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, false, false, "NSS CRT GRAPHITE", true)
    GbcaSkinId.NSS_COBALT_COIN -> SkinColors(Color(0xFF1E40AF), Color(0xFF172554), Color(0xFF60A5FA), Color(0xFF0C142B), Color(0xFFFACC15), Color(0xFF2563EB), Color(0xFFDBEAFE), Color(0xFFFACC15), HardwareShellForm.NSS_ARCADE, false, true, "NSS COIN-OP BLUE", true)
    GbcaSkinId.NSS_AMBER_MARQUEE -> SkinColors(Color(0xFF432818), Color(0xFF1C1009), Color(0xFFF59E0B), Color(0xFF140C07), Color(0xFFFBBF24), Color(0xFFD97706), Color(0xFFFEF3C7), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE, false, false, "NSS MARQUEE", true)
    GbcaSkinId.NSS_STORM_AURORA -> SkinColors(Color(0xFF101329), Color(0xFF050612), Color(0xFFF59E0B), Color(0xFF080A14), Color(0xFF00E5FF), Color(0xFFF59E0B), Color(0xFFFEF3C7), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM NSS AURORA", true)

    // MSU-1 / ENHANCED (10)
    GbcaSkinId.MSU1_SYMPHONY_BLACK -> SkinColors(Color(0xFF1E2028), Color(0xFF0A0B0F), Color(0xFF00E5FF), Color(0xFF08090D), Color(0xFF00E5FF), Color(0xFFA855F7), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 CD-AUDIO", true)
    GbcaSkinId.MSU1_CD_SILVER -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF18202C), Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 STUDIO SILVER", false)
    GbcaSkinId.MSU1_SMOKED_CRYSTAL -> SkinColors(Color(0xFF323949), Color(0xFF171B24), Color(0xFFA855F7), Color(0xFF0D1017), Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFF3E8FF), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, true, false, "MSU-1 CRYSTAL", true)
    GbcaSkinId.MSU1_STEALTH_CARBON -> SkinColors(Color(0xFF1B1E26), Color(0xFF090B0E), Color(0xFF00F5D4), Color(0xFF07090C), Color(0xFF00F5D4), Color(0xFF334155), Color(0xFFE2E8F0), Color(0xFF00F5D4), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 CARBON", true)
    GbcaSkinId.MSU1_GOLD_TRIFORCE -> SkinColors(Color(0xFFF5D061), Color(0xFF9C6D14), Color(0xFFFEF08A), Color(0xFF191408), Color(0xFFFEF9C3), Color(0xFFB45309), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 ORCHESTRA", false)
    GbcaSkinId.MSU1_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1A122B), Color(0xFF090612), Color(0xFFFF2E93), Color(0xFF0C0815), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFFFCE7F3), Color(0xFF00F5D4), HardwareShellForm.MSU1_HIFI, false, false, "MSU-1 NEON DECK", true)
    GbcaSkinId.MSU1_PURPLE_HI_FI -> SkinColors(Color(0xFF5B21B6), Color(0xFF2E1065), Color(0xFFC4B5FD), Color(0xFF150B2E), Color(0xFFA78BFA), Color(0xFF7C3AED), Color(0xFFF5F3FF), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 ROYAL HI-FI", true)
    GbcaSkinId.MSU1_TITANIUM_DAC -> SkinColors(Color(0xFF64748B), Color(0xFF334155), Color(0xFFCBD5E1), Color(0xFF161D29), Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 TITANIUM DAC", true)
    GbcaSkinId.MSU1_CRIMSON_VINYL -> SkinColors(Color(0xFF881337), Color(0xFF4C0519), Color(0xFFFB7185), Color(0xFF19080E), Color(0xFFFDA4AF), Color(0xFFE11D48), Color(0xFFFFF1F2), Color(0xFFFB7185), HardwareShellForm.MSU1_HIFI, false, true, "MSU-1 VINYL", true)
    GbcaSkinId.MSU1_STORM_AURORA -> SkinColors(Color(0xFF0D1429), Color(0xFF050814), Color(0xFF00E5FF), Color(0xFF070B16), Color(0xFF00E5FF), Color(0xFFA855F7), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM MSU-1 AURORA", true)
}

fun computeGameViewportRect(
    containerW: Int,
    containerH: Int,
    @Suppress("UNUSED_PARAMETER") system: ConsoleSystem,
    skinId: GbcaSkinId,
    aspectMode: Int,
    nativeW: Int,
    nativeH: Int,
    customScreen: ScreenRectConfig? = null,
    safeLeftPx: Float = 0f,
    safeTopPx: Float = 0f,
    safeRightPx: Float = 0f,
    safeBottomPx: Float = 0f,
): Rect {
    val rotated = customScreen != null && (customScreen.rotationDeg == 90 || customScreen.rotationDeg == 270)
    val srcW = (if (rotated) nativeH else nativeW).coerceAtLeast(64).toFloat()
    val srcH = (if (rotated) nativeW else nativeH).coerceAtLeast(64).toFloat()
    val srcAspect = srcW / srcH
    val cw = (containerW.toFloat() - safeLeftPx - safeRightPx).coerceAtLeast(64f)
    val ch = (containerH.toFloat() - safeTopPx - safeBottomPx).coerceAtLeast(64f)
    val originX = safeLeftPx
    val originY = safeTopPx
    val isLandscape = containerW > containerH

    if (customScreen != null && (customScreen.useCustom || customScreen.screenPreset == 4)) {
        val boxW = cw * customScreen.widthFraction.coerceIn(0.20f, 1.0f)
        val boxH = ch * customScreen.heightFraction.coerceIn(0.20f, 1.0f)
        var targetW: Float
        var targetH: Float
        when (customScreen.aspectMode) {
            2, 3 -> {
                targetW = boxW
                targetH = boxH
            }
            1 -> {
                val intScale = minOf((boxW / srcW).toInt(), (boxH / srcH).toInt()).coerceAtLeast(1)
                targetW = srcW * intScale
                targetH = srcH * intScale
            }
            else -> {
                if (boxW / boxH > srcAspect) {
                    targetH = boxH
                    targetW = targetH * srcAspect
                } else {
                    targetW = boxW
                    targetH = targetW / srcAspect
                }
            }
        }
        val cx = cw * customScreen.centerX.coerceIn(0.05f, 0.95f)
        val cy = ch * customScreen.centerY.coerceIn(0.05f, 0.95f)
        val left = originX + (cx - targetW / 2f).coerceIn(0f, (cw - targetW).coerceAtLeast(0f))
        val top = originY + (cy - targetH / 2f).coerceIn(0f, (ch - targetH).coerceAtLeast(0f))
        return Rect(left, top, left + targetW, top + targetH)
    }

    val preset = customScreen?.screenPreset ?: 0
    val effAspect = customScreen?.aspectMode ?: aspectMode

    if (preset == 2 || (skinId == GbcaSkinId.NONE && effAspect == 2)) {
        return Rect(0f, 0f, containerW.toFloat().coerceAtLeast(1f), containerH.toFloat().coerceAtLeast(1f))
    }

    if (preset == 1) {
        val maxFitW = if (isLandscape) containerW.toFloat().coerceAtLeast(64f) else cw * 0.96f
        val maxFitH = if (isLandscape) containerH.toFloat().coerceAtLeast(64f) else ch * 0.44f
        var targetW: Float
        var targetH: Float
        if (maxFitW / maxFitH > srcAspect) {
            targetH = maxFitH
            targetW = targetH * srcAspect
        } else {
            targetW = maxFitW
            targetH = targetW / srcAspect
        }
        if (effAspect == 1) {
            val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
            targetW = srcW * intScale
            targetH = srcH * intScale
        }
        val left = if (isLandscape) (containerW.toFloat() - targetW) / 2f else originX + (cw - targetW) / 2f
        val top = if (isLandscape) (containerH.toFloat() - targetH) / 2f else originY + (ch * 0.105f).coerceAtMost((ch - targetH) / 2f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    if (skinId == GbcaSkinId.NONE) {
        val availW = if (isLandscape) containerW.toFloat().coerceAtLeast(64f) else cw * 0.94f
        val availH = if (isLandscape) containerH.toFloat().coerceAtLeast(64f) else ch * 0.43f
        var targetW: Float
        var targetH: Float
        if (availW / availH > srcAspect) {
            targetH = availH
            targetW = targetH * srcAspect
        } else {
            targetW = availW
            targetH = targetW / srcAspect
        }
        if (effAspect == 1) {
            val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
            targetW = srcW * intScale
            targetH = srcH * intScale
        }
        val left = if (isLandscape) (containerW.toFloat() - targetW) / 2f else originX + (cw - targetW) / 2f
        val top = if (isLandscape) (containerH.toFloat() - targetH) / 2f else originY + (ch * 0.095f).coerceAtLeast(24f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    if (preset == 3) {
        val maxIntW = cw * (if (isLandscape) 0.64f else 0.94f)
        val maxIntH = ch * (if (isLandscape) 0.88f else 0.45f)
        val intScale = minOf((maxIntW / srcW).toInt(), (maxIntH / srcH).toInt()).coerceAtLeast(1)
        val targetW = srcW * intScale
        val targetH = srcH * intScale
        val left = originX + (cw - targetW) / 2f
        val top = originY + if (isLandscape) (ch - targetH) / 2f else (ch * 0.115f).coerceAtLeast(24f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    val availW = cw * (if (isLandscape) 0.58f else 0.78f)
    val availH = ch * (if (isLandscape) 0.74f else 0.41f)
    var targetW: Float
    var targetH: Float
    if (availW / availH > srcAspect) {
        targetH = availH
        targetW = targetH * srcAspect
    } else {
        targetW = availW
        targetH = targetW / srcAspect
    }
    if (effAspect == 1) {
        val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
        targetW = srcW * intScale
        targetH = srcH * intScale
    }
    val left = originX + (cw - targetW) / 2f
    val top = originY + if (isLandscape) (ch - targetH) / 2f else (ch * 0.125f).coerceAtLeast(28f)
    return Rect(left, top, left + targetW, top + targetH)
}

@Composable
fun ConsoleSkinOverlayView(
    skinId: GbcaSkinId,
    screenRect: Rect,
    dimmingPercent: Int = 100,
    modifier: Modifier = Modifier,
) {
    if (skinId == GbcaSkinId.NONE) return
    val palette = remember(skinId) { resolvePalette(skinId) }
    val dimFactor = (dimmingPercent.coerceIn(30, 100) / 100f)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wInt = constraints.maxWidth
        val hInt = constraints.maxHeight
        if (wInt <= 1 || hInt <= 1) return@BoxWithConstraints

        var cachedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var renderedW by remember { mutableIntStateOf(0) }
        var renderedH by remember { mutableIntStateOf(0) }

        LaunchedEffect(wInt, hInt, skinId, screenRect, dimmingPercent) {
            if (renderedW != 0 && (renderedW != wInt || renderedH != hInt)) {
                kotlinx.coroutines.delay(45L)
            }
            val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val imageBitmap = ImageBitmap(wInt, hInt, ImageBitmapConfig.Argb8888)
                val offscreenCanvas = ComposeCanvas(imageBitmap)
                val drawScope = CanvasDrawScope()
                drawScope.draw(
                    density = density,
                    layoutDirection = layoutDirection,
                    canvas = offscreenCanvas,
                    size = Size(wInt.toFloat(), hInt.toFloat()),
                ) {
                    val w = size.width
                    val h = size.height
                    val holePath = Path().apply {
                        addRoundRect(RoundRect(rect = screenRect, cornerRadius = CornerRadius(6f, 6f)))
                    }
                    clipPath(holePath, clipOp = ClipOp.Difference) {
                        drawAuthenticHardwareChassis(w, h, screenRect, skinId, palette, dimFactor)
                    }
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.85f),
                        topLeft = Offset(screenRect.left - 2.5f, screenRect.top - 2.5f),
                        size = Size(screenRect.width + 5f, screenRect.height + 5f),
                        cornerRadius = CornerRadius(8f, 8f),
                        style = Stroke(width = 3.5f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f * dimFactor),
                        topLeft = Offset(screenRect.left - 4f, screenRect.top - 4f),
                        size = Size(screenRect.width + 8f, screenRect.height + 8f),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 1.2f),
                    )
                }
                imageBitmap.prepareToDraw()
                imageBitmap
            }
            cachedBitmap = built
            renderedW = wInt
            renderedH = hInt
        }

        val activeBmp = cachedBitmap
        if (activeBmp != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dw = size.width.roundToInt().coerceAtLeast(1)
                val dh = size.height.roundToInt().coerceAtLeast(1)
                if (activeBmp.width == dw && activeBmp.height == dh) {
                    drawImage(activeBmp)
                } else {
                    drawImage(activeBmp, dstSize = IntSize(dw, dh))
                }
            }
        }
    }
}

private fun DrawScope.drawAuthenticHardwareChassis(
    w: Float,
    h: Float,
    screenRect: Rect,
    @Suppress("UNUSED_PARAMETER") skinId: GbcaSkinId,
    p: SkinColors,
    dim: Float,
) {
    val topCol = p.bodyTop.scaleRgb(dim)
    val botCol = p.bodyBottom.scaleRgb(dim)

    drawRect(
        brush = Brush.verticalGradient(listOf(topCol, botCol)),
        size = Size(w, h),
    )
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (p.metallic) 0.28f else 0.14f) * dim),
                Color.Transparent,
                Color.Black.copy(alpha = 0.24f),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        size = Size(w, h),
    )

    if (p.metallic) {
        val bandCount = 26
        for (i in 0 until bandCount) {
            val y = (h / bandCount) * i
            val alpha = if (i % 3 == 0) 0.055f else 0.025f
            drawLine(
                color = Color.White.copy(alpha = alpha * dim),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.4f,
            )
        }
    }

    if (p.translucent) {
        drawTranslucentPcbInternals(w, h, screenRect, p, dim)
    }

    val edgeInset = (minOf(w, h) * 0.018f).coerceIn(4f, 12f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.32f * dim), Color.Black.copy(alpha = 0.36f)),
        ),
        topLeft = Offset(edgeInset, edgeInset),
        size = Size(w - edgeInset * 2f, h - edgeInset * 2f),
        cornerRadius = CornerRadius(24f, 24f),
        style = Stroke(width = 2.4f),
    )

    val padX = (screenRect.width * 0.095f).coerceIn(14f, 44f)
    val padTop = (screenRect.height * 0.11f).coerceIn(14f, 36f)
    val padBot = (screenRect.height * 0.16f).coerceIn(18f, 50f)
    val bezelRect = Rect(
        left = (screenRect.left - padX).coerceAtLeast(6f),
        top = (screenRect.top - padTop).coerceAtLeast(6f),
        right = (screenRect.right + padX).coerceAtMost(w - 6f),
        bottom = (screenRect.bottom + padBot).coerceAtMost(h - 6f),
    )

    when (p.form) {
        HardwareShellForm.SNES_NA -> drawSnesNaBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SFC_RAINBOW -> drawSfcRainbowBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SNES_JR -> drawSnesJrBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SATELLAVIEW -> drawSatellaviewBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.SUFAMI_TURBO -> drawSufamiTurboBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.NSS_ARCADE -> drawNssArcadeBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.MSU1_HIFI -> drawMsu1HiFiBodySculpting(w, h, bezelRect, p, dim)
        HardwareShellForm.AURORA -> drawAuroraPlasmaAccents(w, h, bezelRect, p, dim)
    }

    val lensRadius = when (p.form) {
        HardwareShellForm.SNES_NA, HardwareShellForm.NSS_ARCADE -> 12f
        HardwareShellForm.SFC_RAINBOW, HardwareShellForm.SNES_JR -> 22f
        else -> 16f
    }
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(bezelRect.left - 2f, bezelRect.top - 1f),
        size = Size(bezelRect.width + 4f, bezelRect.height + 5f),
        cornerRadius = CornerRadius(lensRadius + 2f, lensRadius + 2f),
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(p.bezelInner.scaleRgb(dim * 1.15f), p.bezelInner.scaleRgb(dim * 0.85f)),
            startY = bezelRect.top,
            endY = bezelRect.bottom,
        ),
        topLeft = Offset(bezelRect.left, bezelRect.top),
        size = Size(bezelRect.width, bezelRect.height),
        cornerRadius = CornerRadius(lensRadius, lensRadius),
    )
    val glintPath = Path().apply {
        moveTo(bezelRect.left + lensRadius, bezelRect.top)
        lineTo(bezelRect.left + bezelRect.width * 0.45f, bezelRect.top)
        lineTo(bezelRect.left + bezelRect.width * 0.16f, bezelRect.bottom)
        lineTo(bezelRect.left, bezelRect.bottom - lensRadius)
        close()
    }
    drawPath(glintPath, color = Color.White.copy(alpha = 0.045f * dim))

    when (p.form) {
        HardwareShellForm.AURORA, HardwareShellForm.MSU1_HIFI -> drawRoundRect(
            brush = Brush.horizontalGradient(listOf(p.accent.copy(alpha = 0.9f * dim), p.secondaryTrim.copy(alpha = 0.9f * dim))),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 3f),
        )
        HardwareShellForm.SNES_NA -> drawRoundRect(
            color = p.bezelOuter.copy(alpha = 0.82f * dim),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 2.8f),
        )
        else -> drawRoundRect(
            color = p.bezelOuter.copy(alpha = 0.68f * dim),
            topLeft = Offset(bezelRect.left, bezelRect.top),
            size = Size(bezelRect.width, bezelRect.height),
            cornerRadius = CornerRadius(lensRadius, lensRadius),
            style = Stroke(width = 2.2f),
        )
    }

    drawSnesLensDetails(bezelRect, screenRect, padX, padTop, padBot, p, dim)
}

private fun DrawScope.drawTranslucentPcbInternals(
    w: Float,
    h: Float,
    screenRect: Rect,
    @Suppress("UNUSED_PARAMETER") p: SkinColors,
    dim: Float,
) {
    val traceCol = Color(0xFFD4AF37).copy(alpha = 0.16f * dim)
    val pcbDark = Color(0xFF0A241A).copy(alpha = 0.22f * dim)
    val chipCol = Color(0xFF090B10).copy(alpha = 0.30f * dim)

    val pcbTop = (screenRect.bottom + 24f).coerceAtMost(h * 0.70f)
    drawRoundRect(
        color = pcbDark,
        topLeft = Offset(w * 0.06f, pcbTop),
        size = Size(w * 0.88f, (h - pcbTop - 16f).coerceAtLeast(24f)),
        cornerRadius = CornerRadius(14f, 14f),
    )

    val chipSize = minOf(w, h) * 0.13f
    val chipX = w * 0.44f
    val chipY = (pcbTop + 26f).coerceAtMost(h - chipSize - 24f)
    if (chipY > screenRect.bottom + 12f) {
        drawRoundRect(chipCol, Offset(chipX, chipY), Size(chipSize, chipSize), CornerRadius(4f, 4f))
        val pinStep = chipSize / 6f
        for (i in 1..5) {
            drawLine(traceCol, Offset(chipX - 5f, chipY + i * pinStep), Offset(chipX, chipY + i * pinStep), 1.4f)
            drawLine(traceCol, Offset(chipX + chipSize, chipY + i * pinStep), Offset(chipX + chipSize + 5f, chipY + i * pinStep), 1.4f)
        }
    }

    for (i in 0..6) {
        val y = h * (0.12f + i * 0.12f)
        drawLine(traceCol, Offset(w * 0.04f, y), Offset(w * 0.18f, y), 1.8f)
        drawCircle(traceCol, radius = 2.6f, center = Offset(w * 0.18f, y))
        drawLine(traceCol, Offset(w * 0.82f, y), Offset(w * 0.96f, y), 1.8f)
        drawCircle(traceCol, radius = 2.6f, center = Offset(w * 0.82f, y))
    }
}

private fun DrawScope.drawSnesNaBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    // NA SNES boxy purple top ridge + Power/Reset slider bay
    val ridgeY = (bezelRect.top * 0.46f).coerceIn(8f, 22f)
    drawLine(p.bezelOuter.copy(alpha = 0.55f * dim), Offset(w * 0.08f, ridgeY), Offset(w * 0.92f, ridgeY), 4f)
    drawLine(Color.Black.copy(alpha = 0.30f), Offset(w * 0.08f, ridgeY + 3f), Offset(w * 0.92f, ridgeY + 3f), 1.8f)

    // Bottom controller deck recess
    val deckY = h - minOf(w, h) * 0.075f
    drawRoundRect(
        color = p.bezelOuter.copy(alpha = 0.25f * dim),
        topLeft = Offset(w * 0.12f, deckY),
        size = Size(w * 0.76f, minOf(w, h) * 0.055f),
        cornerRadius = CornerRadius(6f, 6f),
    )
}

private fun DrawScope.drawSfcRainbowBodySculpting(w: Float, h: Float, bezelRect: Rect, @Suppress("UNUSED_PARAMETER") p: SkinColors, dim: Float) {
    // Rounded Super Famicom / PAL deck seam & 4-color crest bar on top margin
    val barY = (bezelRect.top * 0.45f).coerceIn(8f, 20f)
    val segW = (w * 0.09f).coerceIn(14f, 32f)
    val startX = w / 2f - segW * 2f
    val sfcCols = listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF3B82F6))
    sfcCols.forEachIndexed { idx, col ->
        drawRoundRect(
            color = col.copy(alpha = 0.78f * dim),
            topLeft = Offset(startX + idx * (segW + 2f), barY - 2.5f),
            size = Size(segW - 2f, 5f),
            cornerRadius = CornerRadius(3f, 3f),
        )
    }
    drawLine(Color.Black.copy(alpha = 0.24f), Offset(w * 0.10f, h - 18f), Offset(w * 0.90f, h - 18f), 2f)
}

private fun DrawScope.drawSnesJrBodySculpting(w: Float, h: Float, @Suppress("UNUSED_PARAMETER") bezelRect: Rect, p: SkinColors, dim: Float) {
    val inset = (minOf(w, h) * 0.045f).coerceIn(10f, 22f)
    drawRoundRect(
        color = p.accent.copy(alpha = 0.24f * dim),
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(32f, 32f),
        style = Stroke(width = 2f),
    )
}

private fun DrawScope.drawSatellaviewBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    // BS-X Satellaview expansion dock rails & telemetry dots
    val railY = (bezelRect.top * 0.45f).coerceIn(8f, 20f)
    drawLine(p.accent.copy(alpha = 0.50f * dim), Offset(w * 0.14f, railY), Offset(w * 0.86f, railY), 2.5f)
    for (i in 0 until 5) {
        val cx = w * 0.82f + i * 7f
        drawCircle(p.accent.copy(alpha = (0.35f + i * 0.12f) * dim), 2.2f, Offset(cx, h - 16f))
    }
}

private fun DrawScope.drawSufamiTurboBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    // Twin Slot A / Slot B cartridge bay outline above bezel
    val slotW = (w * 0.22f).coerceIn(32f, 92f)
    val slotY = (bezelRect.top * 0.22f).coerceIn(4f, 12f)
    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(w * 0.24f, slotY), Size(slotW, 8f), CornerRadius(3f, 3f))
    drawRoundRect(p.secondaryTrim.copy(alpha = 0.45f * dim), Offset(w * 0.54f, slotY), Size(slotW, 8f), CornerRadius(3f, 3f))
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(w * 0.12f, h - 14f), Offset(w * 0.76f, 6f).let { Size(it.x, it.y) }, CornerRadius(3f, 3f))
}

private fun DrawScope.drawNssArcadeBodySculpting(w: Float, h: Float, bezelRect: Rect, p: SkinColors, dim: Float) {
    // Arcade cabinet marquee header & coin return bezel line
    drawLine(p.accent.copy(alpha = 0.65f * dim), Offset(w * 0.06f, 10f), Offset(w * 0.94f, 10f), 3f)
    drawLine(p.secondaryTrim.copy(alpha = 0.50f * dim), Offset(w * 0.06f, h - 10f), Offset(w * 0.94f, h - 10f), 3f)
    val grilleX = bezelRect.left * 0.45f
    if (grilleX > 8f) {
        for (i in -2..2) {
            drawLine(Color.Black.copy(alpha = 0.40f), Offset(grilleX - 6f, h * 0.5f + i * 9f), Offset(grilleX + 6f, h * 0.5f + i * 9f), 2.2f)
        }
    }
}

private fun DrawScope.drawMsu1HiFiBodySculpting(w: Float, h: Float, @Suppress("UNUSED_PARAMETER") bezelRect: Rect, p: SkinColors, dim: Float) {
    // CD-Audio spectrum accent bars at bottom edge
    val barCount = 10
    val startX = w * 0.30f
    val step = (w * 0.40f) / barCount
    for (i in 0 until barCount) {
        val bh = (6f + ((i * 5) % 9)).toFloat()
        drawRoundRect(
            color = (if (i % 2 == 0) p.accent else p.secondaryTrim).copy(alpha = 0.55f * dim),
            topLeft = Offset(startX + i * step, h - 6f - bh),
            size = Size(step * 0.6f, bh),
            cornerRadius = CornerRadius(2f, 2f),
        )
    }
}

private fun DrawScope.drawAuroraPlasmaAccents(w: Float, h: Float, @Suppress("UNUSED_PARAMETER") bezelRect: Rect, p: SkinColors, dim: Float) {
    drawLine(
        brush = Brush.verticalGradient(listOf(Color.Transparent, p.accent.copy(alpha = 0.8f * dim), Color.Transparent)),
        start = Offset(3f, h * 0.10f),
        end = Offset(3f, h * 0.90f),
        strokeWidth = 3.5f,
    )
    drawLine(
        brush = Brush.verticalGradient(listOf(Color.Transparent, p.secondaryTrim.copy(alpha = 0.8f * dim), Color.Transparent)),
        start = Offset(w - 3f, h * 0.10f),
        end = Offset(w - 3f, h * 0.90f),
        strokeWidth = 3.5f,
    )
}

private fun DrawScope.drawSnesLensDetails(
    bezelRect: Rect,
    screenRect: Rect,
    padX: Float,
    @Suppress("UNUSED_PARAMETER") padTop: Float,
    padBot: Float,
    p: SkinColors,
    dim: Float,
) {
    val ledCenter = Offset(bezelRect.left + padX * 0.45f, screenRect.top + screenRect.height * 0.28f)
    drawCircle(p.powerLed.copy(alpha = 0.34f), 9.5f, ledCenter)
    drawCircle(p.powerLed, 4.2f, ledCenter)
    drawCircle(Color.White.copy(alpha = 0.65f), 1.4f, Offset(ledCenter.x - 1f, ledCenter.y - 1f))

    drawIntoCanvas { canvas ->
        val fontSize = (padBot * 0.42f).coerceIn(10f, 20f)
        val baseY = screenRect.bottom + padBot * 0.68f
        val paint = Paint().apply {
            isAntiAlias = true
            color = p.brandText.copy(alpha = 0.90f * dim).toArgb()
            textAlign = Paint.Align.CENTER
            textSize = fontSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            letterSpacing = 0.08f
        }
        canvas.nativeCanvas.drawText(p.title, bezelRect.center.x, baseY, paint)
    }
}

private fun Color.scaleRgb(factor: Float): Color {
    val f = factor.coerceIn(0f, 1.5f)
    return Color(
        red = (red * f).coerceIn(0f, 1f),
        green = (green * f).coerceIn(0f, 1f),
        blue = (blue * f).coerceIn(0f, 1f),
        alpha = alpha,
    )
}
