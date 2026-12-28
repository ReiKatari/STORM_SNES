package com.stormsnes.emulator.ui.emulator.skin

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import com.stormsnes.emulator.R
import com.stormsnes.emulator.StormSnesApplication
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.ui.emulator.overlay.BezelCutoutSpec
import com.stormsnes.emulator.ui.emulator.overlay.PlayfieldLayoutSolver
import kotlin.math.roundToInt

enum class SnesSkinId(
    val key: String,
    val system: ConsoleSystem?,
    @StringRes val labelRes: Int,
) {
    NONE("none", null, R.string.skin_none),

    // SNES (10 authentic 3D models)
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

    // SUPER FAMICOM (10 authentic 3D models)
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

    // SATELLAVIEW (10 authentic 3D models)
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

    // SUFAMI TURBO (10 authentic 3D models)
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

    // NINTENDO SUPER SYSTEM (10 authentic 3D models)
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

    // SNES MSU-1 / ENHANCED (10 authentic 3D models)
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
        fun forSystem(system: ConsoleSystem): List<SnesSkinId> =
            entries.filter { it.system == system } + listOf(NONE)

        fun fromKey(key: String?, system: ConsoleSystem): SnesSkinId {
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

private fun resolvePalette(id: SnesSkinId): SkinColors = when (id) {
    SnesSkinId.SNES_NA_PURPLE -> SkinColors(Color(0xFFD5D3CE), Color(0xFFA7A49E), Color(0xFF6D28D9), Color(0xFF231F2C), Color(0xFF7C3AED), Color(0xFFC4B5FD), Color(0xFFFF2442), HardwareShellForm.SNES_NA)
    SnesSkinId.SNES_JR -> SkinColors(Color(0xFFDCDAD5), Color(0xFFB3B0AA), Color(0xFF6366F1), Color(0xFF1F212B), Color(0xFF8B5CF6), Color(0xFF94A3B8), Color(0xFFFF2442), HardwareShellForm.SNES_JR)
    SnesSkinId.SNES_SMOKED_CRYSTAL -> SkinColors(Color(0xFF3A4150), Color(0xFF1D222D), Color(0xFF7C3AED), Color(0xFF12151E), Color(0xFFA78BFA), Color(0xFF64748B), Color(0xFF38BDF8), HardwareShellForm.SNES_NA, translucent = true)
    SnesSkinId.SNES_STEALTH_CARBON -> SkinColors(Color(0xFF22252D), Color(0xFF0E1015), Color(0xFF475569), Color(0xFF0B0D12), Color(0xFF38BDF8), Color(0xFF334155), Color(0xFF38BDF8), HardwareShellForm.SNES_NA, metallic = true)
    SnesSkinId.SNES_GOLD_TRIFORCE -> SkinColors(Color(0xFFF2C94C), Color(0xFF9E7011), Color(0xFFB45309), Color(0xFF1D1609), Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFF22C55E), HardwareShellForm.SNES_NA, metallic = true)
    SnesSkinId.SNES_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1F2430), Color(0xFF10131C), Color(0xFFFF4D6D), Color(0xFF0F1219), Color(0xFF00F5D4), Color(0xFFFF4D6D), Color(0xFF00F5D4), HardwareShellForm.SNES_NA)
    SnesSkinId.SNES_ATOMIC_AMETHYST -> SkinColors(Color(0xFF7E57C2), Color(0xFF4527A0), Color(0xFFB39DDB), Color(0xFF181128), Color(0xFFD1C4E9), Color(0xFF5E35B1), Color(0xFFFF2442), HardwareShellForm.SNES_JR, translucent = true)
    SnesSkinId.SNES_CRIMSON_METROID -> SkinColors(Color(0xFF991B1B), Color(0xFF450A0A), Color(0xFFF59E0B), Color(0xFF1A0D0B), Color(0xFF22C55E), Color(0xFFEA580C), Color(0xFF22C55E), HardwareShellForm.SNES_NA, metallic = true)
    SnesSkinId.SNES_ARCTIC_WHITE -> SkinColors(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFF38BDF8), HardwareShellForm.SNES_JR)
    SnesSkinId.SNES_STORM_AURORA, SnesSkinId.NONE -> SkinColors(Color(0xFF0D1429), Color(0xFF050814), Color(0xFF00E5FF), Color(0xFF070B16), Color(0xFF00E5FF), Color(0xFF7C3AED), Color(0xFF00E5FF), HardwareShellForm.AURORA)

    SnesSkinId.SFC_CONCAVE_RAINBOW -> SkinColors(Color(0xFFD6D4CE), Color(0xFFA9A7A0), Color(0xFF525661), Color(0xFF1E2028), Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFFFF2442), HardwareShellForm.SFC_RAINBOW)
    SnesSkinId.SFC_JR_SHVC -> SkinColors(Color(0xFFE0DFDA), Color(0xFFB5B4AE), Color(0xFF5E626E), Color(0xFF22252D), Color(0xFF3B82F6), Color(0xFFEF4444), Color(0xFFFF2442), HardwareShellForm.SNES_JR)
    SnesSkinId.SFC_SMOKED_CRYSTAL -> SkinColors(Color(0xFF3E4656), Color(0xFF1D222D), Color(0xFF94A3B8), Color(0xFF11151E), Color(0xFFFACC15), Color(0xFF3B82F6), Color(0xFF22C55E), HardwareShellForm.SFC_RAINBOW, translucent = true)
    SnesSkinId.SFC_STEALTH_CARBON -> SkinColors(Color(0xFF23262E), Color(0xFF0E1016), Color(0xFF475569), Color(0xFF0A0C10), Color(0xFFEF4444), Color(0xFF38BDF8), Color(0xFFFF2442), HardwareShellForm.SFC_RAINBOW, metallic = true)
    SnesSkinId.SFC_GOLD_TRIFORCE -> SkinColors(Color(0xFFF6D365), Color(0xFFA87716), Color(0xFFD97706), Color(0xFF1F1608), Color(0xFFFEF08A), Color(0xFF22C55E), Color(0xFF22C55E), HardwareShellForm.SFC_RAINBOW, metallic = true)
    SnesSkinId.SFC_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1E2230), Color(0xFF0D1019), Color(0xFF00F5D4), Color(0xFF0E111A), Color(0xFFFF2E93), Color(0xFF00F5D4), Color(0xFF00F5D4), HardwareShellForm.SFC_RAINBOW)
    SnesSkinId.SFC_SAKURA_ROSE -> SkinColors(Color(0xFFFBCFE8), Color(0xFFF472B6), Color(0xFFBE185D), Color(0xFF2A1220), Color(0xFFFDF2F8), Color(0xFFDB2777), Color(0xFFFB7185), HardwareShellForm.SFC_RAINBOW)
    SnesSkinId.SFC_EMERALD_CRONO -> SkinColors(Color(0xFF10B981), Color(0xFF065F46), Color(0xFF34D399), Color(0xFF0C1F19), Color(0xFFA7F3D0), Color(0xFF059669), Color(0xFF34D399), HardwareShellForm.SFC_RAINBOW, translucent = true)
    SnesSkinId.SFC_OBSIDIAN_BLACK -> SkinColors(Color(0xFF191B22), Color(0xFF090A0E), Color(0xFF52525B), Color(0xFF0B0C10), Color(0xFFA855F7), Color(0xFF3B82F6), Color(0xFF38BDF8), HardwareShellForm.SFC_RAINBOW, metallic = true)
    SnesSkinId.SFC_STORM_AURORA -> SkinColors(Color(0xFF140D29), Color(0xFF060412), Color(0xFFA855F7), Color(0xFF090614), Color(0xFFA855F7), Color(0xFF00E5FF), Color(0xFF00E5FF), HardwareShellForm.AURORA)

    SnesSkinId.BSX_BASE_UNIT -> SkinColors(Color(0xFF2E3548), Color(0xFF181C28), Color(0xFF60A5FA), Color(0xFF101521), Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW)
    SnesSkinId.BSX_BROADCAST_SILVER -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF3B82F6), Color(0xFF141C2B), Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFF38BDF8), HardwareShellForm.SATELLAVIEW, metallic = true)
    SnesSkinId.BSX_SMOKED_CRYSTAL -> SkinColors(Color(0xFF354054), Color(0xFF1A202C), Color(0xFF38BDF8), Color(0xFF0F141E), Color(0xFF7DD3FC), Color(0xFF0284C7), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, translucent = true)
    SnesSkinId.BSX_STEALTH_CARBON -> SkinColors(Color(0xFF20242E), Color(0xFF0D0F14), Color(0xFF38BDF8), Color(0xFF090B10), Color(0xFF38BDF8), Color(0xFF0F172A), Color(0xFF00E5FF), HardwareShellForm.SATELLAVIEW, metallic = true)
    SnesSkinId.BSX_GOLD_TRIFORCE -> SkinColors(Color(0xFFF4CE5C), Color(0xFF9E6E10), Color(0xFFFACC15), Color(0xFF1B1508), Color(0xFFFEF08A), Color(0xFFB45309), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, metallic = true)
    SnesSkinId.BSX_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF181D2C), Color(0xFF0B0E17), Color(0xFF00F5D4), Color(0xFF0C1018), Color(0xFFFF2E93), Color(0xFF00F5D4), Color(0xFF00F5D4), HardwareShellForm.SATELLAVIEW)
    SnesSkinId.BSX_COBALT_ORBIT -> SkinColors(Color(0xFF1D4ED8), Color(0xFF172554), Color(0xFF93C5FD), Color(0xFF0D1429), Color(0xFF60A5FA), Color(0xFF2563EB), Color(0xFF38BDF8), HardwareShellForm.SATELLAVIEW, metallic = true)
    SnesSkinId.BSX_INDIGO_NIGHT -> SkinColors(Color(0xFF312E81), Color(0xFF1E1B4B), Color(0xFF818CF8), Color(0xFF11102A), Color(0xFFA5B4FC), Color(0xFF4F46E5), Color(0xFF34D399), HardwareShellForm.SATELLAVIEW, translucent = true)
    SnesSkinId.BSX_PEARL_WHITE -> SkinColors(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFF3B82F6), Color(0xFF1E293B), Color(0xFF38BDF8), Color(0xFF64748B), Color(0xFF22C55E), HardwareShellForm.SATELLAVIEW, metallic = true)
    SnesSkinId.BSX_STORM_AURORA -> SkinColors(Color(0xFF0A1629), Color(0xFF040914), Color(0xFF00E5FF), Color(0xFF070C17), Color(0xFF00E5FF), Color(0xFF38BDF8), Color(0xFF00E5FF), HardwareShellForm.AURORA)

    SnesSkinId.SUFAMI_TWIN_SLOT -> SkinColors(Color(0xFF06B6D4), Color(0xFF0E7490), Color(0xFFEF4444), Color(0xFF111C24), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO)
    SnesSkinId.SUFAMI_BANDAI_CYAN -> SkinColors(Color(0xFF22D3EE), Color(0xFF0891B2), Color(0xFFF8FAFC), Color(0xFF102028), Color(0xFFFDE047), Color(0xFFEF4444), Color(0xFF34D399), HardwareShellForm.SUFAMI_TURBO)
    SnesSkinId.SUFAMI_SMOKED_CRYSTAL -> SkinColors(Color(0xFF334155), Color(0xFF18202B), Color(0xFF22D3EE), Color(0xFF0E141C), Color(0xFF67E8F9), Color(0xFF0891B2), Color(0xFF22D3EE), HardwareShellForm.SUFAMI_TURBO, translucent = true)
    SnesSkinId.SUFAMI_STEALTH_CARBON -> SkinColors(Color(0xFF1E222A), Color(0xFF0C0E13), Color(0xFF06B6D4), Color(0xFF090B0F), Color(0xFF22D3EE), Color(0xFFEF4444), Color(0xFF22D3EE), HardwareShellForm.SUFAMI_TURBO, metallic = true)
    SnesSkinId.SUFAMI_GOLD_TRIFORCE -> SkinColors(Color(0xFFF59E0B), Color(0xFF92400E), Color(0xFFFDE047), Color(0xFF1A1208), Color(0xFFFEF08A), Color(0xFFB45309), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, metallic = true)
    SnesSkinId.SUFAMI_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1A162B), Color(0xFF0A0814), Color(0xFFFF2E93), Color(0xFF0E0B18), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFF00F5D4), HardwareShellForm.SUFAMI_TURBO)
    SnesSkinId.SUFAMI_ULTRAMAN_RED -> SkinColors(Color(0xFFDC2626), Color(0xFF7F1D1D), Color(0xFFE2E8F0), Color(0xFF1B1012), Color(0xFFFACC15), Color(0xFFCBD5E1), Color(0xFFFACC15), HardwareShellForm.SUFAMI_TURBO, metallic = true)
    SnesSkinId.SUFAMI_GUNDAM_RX -> SkinColors(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF2563EB), Color(0xFF182032), Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO)
    SnesSkinId.SUFAMI_CLEAR_GLACIER -> SkinColors(Color(0xFFA5F3FC), Color(0xFF38BDF8), Color(0xFF0E7490), Color(0xFF0F212B), Color(0xFFE0F2FE), Color(0xFF0284C7), Color(0xFF22C55E), HardwareShellForm.SUFAMI_TURBO, translucent = true)
    SnesSkinId.SUFAMI_STORM_AURORA -> SkinColors(Color(0xFF0D1829), Color(0xFF040914), Color(0xFF22D3EE), Color(0xFF080E1A), Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFF22D3EE), HardwareShellForm.AURORA)

    SnesSkinId.NSS_ARCADE_CABINET -> SkinColors(Color(0xFF2B303C), Color(0xFF14171F), Color(0xFFEF4444), Color(0xFF0C0E13), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE)
    SnesSkinId.NSS_RED_TENT -> SkinColors(Color(0xFFB91C1C), Color(0xFF690D0D), Color(0xFFFACC15), Color(0xFF190B0C), Color(0xFFFEF08A), Color(0xFF991B1B), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, metallic = true)
    SnesSkinId.NSS_SMOKED_CRYSTAL -> SkinColors(Color(0xFF343B48), Color(0xFF171B22), Color(0xFF94A3B8), Color(0xFF0E1015), Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE, translucent = true)
    SnesSkinId.NSS_STEALTH_CARBON -> SkinColors(Color(0xFF1F2229), Color(0xFF0C0D12), Color(0xFFF59E0B), Color(0xFF090A0E), Color(0xFFFBBF24), Color(0xFF334155), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE, metallic = true)
    SnesSkinId.NSS_GOLD_TRIFORCE -> SkinColors(Color(0xFFEAB308), Color(0xFF854D0E), Color(0xFFFEF08A), Color(0xFF171207), Color(0xFFFEF9C3), Color(0xFFB45309), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE, metallic = true)
    SnesSkinId.NSS_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF191529), Color(0xFF090712), Color(0xFFFF2E93), Color(0xFF0D0A16), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFF00F5D4), HardwareShellForm.NSS_ARCADE)
    SnesSkinId.NSS_CRT_SLATE -> SkinColors(Color(0xFF475569), Color(0xFF1E293B), Color(0xFFCBD5E1), Color(0xFF0F172A), Color(0xFF38BDF8), Color(0xFF64748B), Color(0xFF22C55E), HardwareShellForm.NSS_ARCADE)
    SnesSkinId.NSS_COBALT_COIN -> SkinColors(Color(0xFF1E40AF), Color(0xFF172554), Color(0xFF60A5FA), Color(0xFF0C142B), Color(0xFFFACC15), Color(0xFF2563EB), Color(0xFFFACC15), HardwareShellForm.NSS_ARCADE, metallic = true)
    SnesSkinId.NSS_AMBER_MARQUEE -> SkinColors(Color(0xFF432818), Color(0xFF1C1009), Color(0xFFF59E0B), Color(0xFF140C07), Color(0xFFFBBF24), Color(0xFFD97706), Color(0xFFF59E0B), HardwareShellForm.NSS_ARCADE)
    SnesSkinId.NSS_STORM_AURORA -> SkinColors(Color(0xFF101329), Color(0xFF050612), Color(0xFFF59E0B), Color(0xFF080A14), Color(0xFF00E5FF), Color(0xFFF59E0B), Color(0xFF00E5FF), HardwareShellForm.AURORA)

    SnesSkinId.MSU1_SYMPHONY_BLACK -> SkinColors(Color(0xFF1E2028), Color(0xFF0A0B0F), Color(0xFF00E5FF), Color(0xFF08090D), Color(0xFF00E5FF), Color(0xFFA855F7), Color(0xFF00E5FF), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_CD_SILVER -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF18202C), Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_SMOKED_CRYSTAL -> SkinColors(Color(0xFF323949), Color(0xFF171B24), Color(0xFFA855F7), Color(0xFF0D1017), Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, translucent = true)
    SnesSkinId.MSU1_STEALTH_CARBON -> SkinColors(Color(0xFF1B1E26), Color(0xFF090B0E), Color(0xFF00F5D4), Color(0xFF07090C), Color(0xFF00F5D4), Color(0xFF334155), Color(0xFF00F5D4), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_GOLD_TRIFORCE -> SkinColors(Color(0xFFF5D061), Color(0xFF9C6D14), Color(0xFFFEF08A), Color(0xFF191408), Color(0xFFFEF9C3), Color(0xFFB45309), Color(0xFF22C55E), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_SUPER_SCOPE_NEON -> SkinColors(Color(0xFF1A122B), Color(0xFF090612), Color(0xFFFF2E93), Color(0xFF0C0815), Color(0xFF00F5D4), Color(0xFFFF2E93), Color(0xFF00F5D4), HardwareShellForm.MSU1_HIFI)
    SnesSkinId.MSU1_PURPLE_HI_FI -> SkinColors(Color(0xFF5B21B6), Color(0xFF2E1065), Color(0xFFC4B5FD), Color(0xFF150B2E), Color(0xFFA78BFA), Color(0xFF7C3AED), Color(0xFF38BDF8), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_TITANIUM_DAC -> SkinColors(Color(0xFF64748B), Color(0xFF334155), Color(0xFFCBD5E1), Color(0xFF161D29), Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFF22C55E), HardwareShellForm.MSU1_HIFI, metallic = true)
    SnesSkinId.MSU1_CRIMSON_VINYL -> SkinColors(Color(0xFF7F1D1D), Color(0xFF450A0A), Color(0xFFFCA5A5), Color(0xFF18080A), Color(0xFFF87171), Color(0xFF991B1B), Color(0xFF34D399), HardwareShellForm.MSU1_HIFI)
    SnesSkinId.MSU1_STORM_AURORA -> SkinColors(Color(0xFF0A1024), Color(0xFF040712), Color(0xFF00E5FF), Color(0xFF060B18), Color(0xFF00E5FF), Color(0xFFA855F7), Color(0xFF00E5FF), HardwareShellForm.AURORA)
}


fun computeGameViewportRect(
    containerW: Int,
    containerH: Int,
    @Suppress("UNUSED_PARAMETER") system: ConsoleSystem,
    skinId: SnesSkinId,
    aspectMode: Int,
    nativeW: Int,
    nativeH: Int,
    customScreen: ScreenRectConfig? = null,
    safeLeftPx: Float = 0f,
    safeTopPx: Float = 0f,
    safeRightPx: Float = 0f,
    safeBottomPx: Float = 0f,
    densityPx: Float = 3.0f,
    bezelCutout: BezelCutoutSpec? = null,
): Rect = PlayfieldLayoutSolver.solve(
    containerW = containerW,
    containerH = containerH,
    nativeW = nativeW,
    nativeH = nativeH,
    skinId = skinId,
    aspectMode = aspectMode,
    customScreen = customScreen,
    safeLeftPx = safeLeftPx,
    safeTopPx = safeTopPx,
    safeRightPx = safeRightPx,
    safeBottomPx = safeBottomPx,
    densityPx = densityPx,
    bezelCutout = bezelCutout,
).gameRect

@Composable
fun ConsoleSkinOverlayView(
    skinId: SnesSkinId,
    screenRect: Rect,
    dimmingPercent: Int = 100,
    modifier: Modifier = Modifier,
) {
    if (skinId == SnesSkinId.NONE) return
    val context = LocalContext.current
    val palette = remember(skinId) { resolvePalette(skinId) }
    val styleKey3d = remember(skinId) { Skin3DRepository.resolveStyleForSkin(skinId) }
    val sys = skinId.system
    val dimFactor = (dimmingPercent.coerceIn(30, 100) / 100f)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wInt = constraints.maxWidth
        val hInt = constraints.maxHeight
        if (wInt <= 1 || hInt <= 1) return@BoxWithConstraints

        val isLandscape = wInt > hInt
        val cachedFastBmp = remember(sys, styleKey3d, wInt, hInt, isLandscape) {
            if (sys != null && styleKey3d != null) Skin3DRepository.getCachedBitmap(sys, styleKey3d, wInt, hInt, isLandscape) else null
        }
        val skinLoadResult by produceState<Pair<ImageBitmap?, Skin3DRepository.Skin3DCutout>?>(
            initialValue = cachedFastBmp?.let { it to Skin3DRepository.Skin3DCutout() },
            sys,
            styleKey3d,
            wInt,
            hInt,
            isLandscape,
        ) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (sys != null && styleKey3d != null) {
                    val bmp = Skin3DRepository.loadSkin3DBitmap(context, sys, styleKey3d, wInt, hInt, isLandscape)
                    val cut = Skin3DRepository.getCutout(context, sys, styleKey3d, isLandscape)
                    bmp to cut
                } else {
                    null to Skin3DRepository.Skin3DCutout()
                }
            }
        }
        val loadReady = skinLoadResult != null
        val skin3dBmp = skinLoadResult?.first
        val skin3dCutout = skinLoadResult?.second ?: Skin3DRepository.Skin3DCutout()

        var cachedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var renderedW by remember { mutableIntStateOf(0) }
        var renderedH by remember { mutableIntStateOf(0) }

        LaunchedEffect(wInt, hInt, skinId, loadReady, skin3dBmp, skin3dCutout, screenRect) {
            if (!loadReady) return@LaunchedEffect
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
                        if (skin3dBmp != null) {
                            drawSkin3DWebpFrame(skin3dBmp, wInt, hInt, screenRect, skin3dCutout)
                        } else {
                            drawSnesHardwareChassis(w, h, screenRect, palette, 1f)
                        }
                    }
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.85f),
                        topLeft = Offset(screenRect.left - 2.5f, screenRect.top - 2.5f),
                        size = Size(screenRect.width + 5f, screenRect.height + 5f),
                        cornerRadius = CornerRadius(8f, 8f),
                        style = Stroke(width = 3.5f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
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
                val holePath = Path().apply {
                    addRoundRect(RoundRect(rect = screenRect, cornerRadius = CornerRadius(6f, 6f)))
                }
                clipPath(holePath, clipOp = ClipOp.Difference) {
                    drawRect(color = Color.Black, size = size)
                    if (activeBmp.width == dw && activeBmp.height == dh) {
                        drawImage(activeBmp, alpha = dimFactor)
                    } else {
                        drawImage(activeBmp, dstSize = IntSize(dw, dh), alpha = dimFactor)
                    }
                }
            }
        }
    }
}
