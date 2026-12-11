package com.stormsnes.emulator.data

import android.app.ActivityManager
import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.documentfile.provider.DocumentFile
import android.provider.DocumentsContract
import android.net.Uri
import android.content.SharedPreferences
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager
import com.stormsnes.emulator.model.AppOrientation
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.GbcaCoreConfig
import kotlin.math.abs
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.RomFilter
import com.stormsnes.emulator.model.RomSortMode
import com.stormsnes.emulator.model.RomViewMode
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.sgw.SgwInstalledMeta
import com.stormsnes.emulator.vulkandriver.InstalledVulkanDriver
import kotlinx.serialization.json.Json
import ru.stormgames.snes.NativeCore

object GbcaPrefs {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var prefs: SharedPreferences
    private val romCacheLock = Any()
    private val _cachedRomsFlow = MutableStateFlow<List<RomEntry>>(emptyList())
    val cachedRomsFlow: StateFlow<List<RomEntry>> = _cachedRomsFlow.asStateFlow()
    private val _sgwInstalledMetaFlow = MutableStateFlow<Map<String, SgwInstalledMeta>>(emptyMap())
    val sgwInstalledMetaFlow: StateFlow<Map<String, SgwInstalledMeta>> = _sgwInstalledMetaFlow.asStateFlow()

    val coreConfigState = mutableStateOf(GbcaCoreConfig())
    val snesSkinState = mutableStateOf("snes_na_purple")
    val sfcSkinState = mutableStateOf("sfc_concave_rainbow")
    val bsxSkinState = mutableStateOf("bsx_base_unit")
    val sufamiSkinState = mutableStateOf("sufami_twin_slot")
    val nssSkinState = mutableStateOf("nss_arcade_cabinet")
    val msu1SkinState = mutableStateOf("msu1_symphony_black")

    val snesSkinDimmingState = mutableIntStateOf(100)
    val sfcSkinDimmingState = mutableIntStateOf(100)
    val bsxSkinDimmingState = mutableIntStateOf(100)
    val sufamiSkinDimmingState = mutableIntStateOf(100)
    val nssSkinDimmingState = mutableIntStateOf(100)
    val msu1SkinDimmingState = mutableIntStateOf(100)

    val snesOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.SNES))
    val sfcOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.SFC))
    val bsxOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.SATELLAVIEW))
    val sufamiOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.SUFAMI_TURBO))
    val nssOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.NSS))
    val msu1OverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.MSU1))
    val romFoldersState = mutableStateOf<List<String>>(emptyList())
    val raHardcoreState = mutableStateOf(false)
    val installedVulkanDriversState = mutableStateOf<List<InstalledVulkanDriver>>(emptyList())
    val coverCacheGenState = mutableStateOf(0)
    private var romFoldersDirty: Boolean = false

    fun consumeRomFoldersDirty(): Boolean {
        val d = romFoldersDirty
        romFoldersDirty = false
        return d
    }

    var detectedTotalRamMb: Long = 4096L
        private set
    var detectedPrimaryAbi: String = "arm64-v8a"
        private set
    var isLowEndDevice: Boolean = false
        private set

    fun defaultOverlayFor(system: ConsoleSystem): SystemOverlayProfile = when (system) {
        ConsoleSystem.SNES -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "snes_na_purple",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SFC -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "sfc_rainbow",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SATELLAVIEW -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "bsx_broadcast",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SUFAMI_TURBO -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "sufami_cyan",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.NSS -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "nss_arcade",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.MSU1 -> SystemOverlayProfile(
            layoutVersion = 10,
            buttonStyle = "msu1_symphony",
            shaderOverlay = NativeCore.FILTER_NEAREST,
        useAnalogStick = (system == ConsoleSystem.NSS),
            showShoulders = true,
            showTranslateBtn = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
    }

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val appCtx = context.applicationContext
        prefs = PreferenceManager.getDefaultSharedPreferences(appCtx)

        detectDeviceCapabilities(appCtx)
        ensureBundledBiosExtracted(appCtx)

        var loaded = loadCoreConfig()
        // Auto-select optimal profile on first run for old vs modern devices
        if (loaded.optimizationProfile < 0) {
            val autoProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED
            loaded = if (autoProfile == NativeCore.OPT_LITE) {
                loaded.copy(
                    optimizationProfile = NativeCore.OPT_LITE,
                    rewindBufferMb = 4,
                    rewindInterval = 2,
                    audioInterpMode = NativeCore.INTERP_NEAREST,
                    hiresBlend = NativeCore.HIRES_BLEND_OFF,
                    runAheadFrames = 0,
                    resolutionScale = 1,
                )
            } else {
                loaded.copy(optimizationProfile = NativeCore.OPT_BALANCED)
            }
            prefs.edit().putString("core_config_json", json.encodeToString(loaded)).apply()
        }
        // Populate optional BS-X / Sufami BIOS paths if present in bundled bios dir
        if (!prefs.getBoolean("snes_bios_turnkey_seeded_v2", false) || loaded.bsxBiosPath.isBlank() || !java.io.File(loaded.bsxBiosPath).isFile || loaded.sufamiBiosPath.isBlank() || !java.io.File(loaded.sufamiBiosPath).isFile) {
            val biosDir = bundledBiosDir(appCtx)
            fun seed(cur: String, vararg names: String): String {
                if (cur.isNotBlank() && java.io.File(cur).isFile) return cur
                for (name in names) {
                    val f = java.io.File(biosDir, name)
                    if (f.isFile) return f.absolutePath
                }
                return cur
            }
            loaded = loaded.copy(
                bsxBiosPath = seed(loaded.bsxBiosPath, "BS-X.bin", "bsx_bios.bin"),
                sufamiBiosPath = seed(loaded.sufamiBiosPath, "STBIOS.bin", "sufami_bios.bin"),
            )
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putBoolean("snes_bios_turnkey_seeded_v1", true)
                .putBoolean("snes_bios_turnkey_seeded_v2", true)
                .apply()
        }
        // One-time migration: enable informational badges by default (STORM DS parity)
        if (prefs.getInt("ui_badge_defaults_version", 0) < 1) {
            loaded = loaded.copy(
                showPlatformBadge = true,
                showRegionBadge = true,
                showHardwareBadges = true,
                showRaBadge = true,
            )
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putInt("ui_badge_defaults_version", 1)
                .apply()
        }
        if (prefs.getInt("ui_cover_defaults_version", 0) < 1) {
            loaded = loaded.copy(showLibretroCovers = true)
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putInt("ui_cover_defaults_version", 1)
                .apply()
        }
        coreConfigState.value = loaded

        // Apply saved app language immediately
        applyAppLanguage(loaded.appLanguage)

        snesSkinState.value = prefs.getString("snes_console_skin", "snes_na_purple") ?: "snes_na_purple"
        sfcSkinState.value = prefs.getString("sfc_console_skin", "sfc_concave_rainbow") ?: "sfc_concave_rainbow"
        bsxSkinState.value = prefs.getString("bsx_console_skin", "bsx_base_unit") ?: "bsx_base_unit"
        sufamiSkinState.value = prefs.getString("sufami_console_skin", "sufami_twin_slot") ?: "sufami_twin_slot"
        nssSkinState.value = prefs.getString("nss_console_skin", "nss_arcade_cabinet") ?: "nss_arcade_cabinet"
        msu1SkinState.value = prefs.getString("msu1_console_skin", "msu1_symphony_black") ?: "msu1_symphony_black"

        snesSkinDimmingState.intValue = prefs.getInt("snes_skin_dimming", 100).coerceIn(30, 100)
        sfcSkinDimmingState.intValue = prefs.getInt("sfc_skin_dimming", 100).coerceIn(30, 100)
        bsxSkinDimmingState.intValue = prefs.getInt("bsx_skin_dimming", 100).coerceIn(30, 100)
        sufamiSkinDimmingState.intValue = prefs.getInt("sufami_skin_dimming", 100).coerceIn(30, 100)
        nssSkinDimmingState.intValue = prefs.getInt("nss_skin_dimming", 100).coerceIn(30, 100)
        msu1SkinDimmingState.intValue = prefs.getInt("msu1_skin_dimming", 100).coerceIn(30, 100)

        snesOverlayState.value = loadOverlayProfile(ConsoleSystem.SNES)
        sfcOverlayState.value = loadOverlayProfile(ConsoleSystem.SFC)
        bsxOverlayState.value = loadOverlayProfile(ConsoleSystem.SATELLAVIEW)
        sufamiOverlayState.value = loadOverlayProfile(ConsoleSystem.SUFAMI_TURBO)
        nssOverlayState.value = loadOverlayProfile(ConsoleSystem.NSS)
        msu1OverlayState.value = loadOverlayProfile(ConsoleSystem.MSU1)
        romFoldersState.value = loadRomFolders()
        raHardcoreState.value = prefs.getBoolean("ra_hardcore", false)
        installedVulkanDriversState.value = loadInstalledVulkanDrivers()
        _cachedRomsFlow.value = getCachedRoms()
        _sgwInstalledMetaFlow.value = getSgwInstalledMeta()
    }

    private fun bundledBiosDir(context: Context): java.io.File =
        java.io.File(context.filesDir, "bios").apply { mkdirs() }

    fun ensureBundledBiosExtracted(context: Context) {
        val dir = bundledBiosDir(context)
        fun walk(assetRel: String) {
            val children = runCatching { context.assets.list(assetRel) }.getOrNull() ?: return
            if (children.isEmpty()) {
                val rel = assetRel.removePrefix("bios/").trimStart('/')
                if (rel.isEmpty()) return
                val dst = java.io.File(dir, rel)
                if (dst.isFile && dst.length() > 0L) return
                dst.parentFile?.mkdirs()
                runCatching {
                    context.assets.open(assetRel).use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                return
            }
            for (child in children) {
                walk("$assetRel/$child")
            }
        }
        walk("bios")
    }

    private fun detectDeviceCapabilities(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(mi)
            detectedTotalRamMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        }
        detectedPrimaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val profile = runCatching {
            com.stormsnes.emulator.impl.DevicePerformanceProfiler.inspectDevice(context)
        }.getOrNull()
        val is32BitOnly = Build.SUPPORTED_64_BIT_ABIS.isEmpty()
        isLowEndDevice = profile?.recommendsLiteMode ?: (is32BitOnly || detectedTotalRamMb < 3200L || (am?.isLowRamDevice == true))
    }

    fun applyAppLanguage(tag: String) {
        val locales = if (tag.isBlank() || tag == "system") {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun getAppOrientation(): AppOrientation {
        if (!::prefs.isInitialized) return AppOrientation.AUTO
        return AppOrientation.fromPrefValue(coreConfigState.value.appOrientation)
    }

    fun setAppOrientation(orientation: AppOrientation) {
        if (!::prefs.isInitialized) return
        updateCoreConfig { it.copy(appOrientation = orientation.prefValue) }
    }

    fun getEffectiveOptimizationProfile(): Int {
        val p = coreConfigState.value.optimizationProfile
        return if (p in 0..3) p else if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED
    }

    private fun sanitizeCoreConfig(cfg: GbcaCoreConfig): GbcaCoreConfig {
        val allowedStrength = when {
            cfg.depth3dStrength <= 37 -> 25
            cfg.depth3dStrength <= 62 -> 50
            cfg.depth3dStrength <= 87 -> 75
            else -> 100
        }
        return cfg.copy(
            fsrQualityMode = cfg.fsrQualityMode.coerceIn(0, 5),
            depth3dMode = cfg.depth3dMode.coerceIn(0, 3),
            depth3dStrength = allowedStrength,
            turboRateHz = cfg.turboRateHz.coerceIn(5, 30),
            stormCompilerMode = cfg.stormCompilerMode.coerceIn(NativeCore.COMPILER_COMPATIBILITY, NativeCore.COMPILER_AUTO),
            superfxOverclockPct = cfg.superfxOverclockPct.coerceIn(100, 800),
        )
    }

    fun setConsoleSkinEnabled(enabled: Boolean) {
        if (enabled) {
            ConsoleSystem.entries.forEach { sys ->
                val cur = getOverlayProfile(sys)
                if (!cur.bezelStyle.equals("none", ignoreCase = true)) {
                    saveOverlayProfile(sys, cur.copy(bezelStyle = "none"))
                }
            }
            updateCoreConfig {
                it.copy(
                    consoleSkinEnabled = true,
                    aspectMode = if (it.aspectMode == 2) 0 else it.aspectMode,
                    depth3dMode = 0,
                )
            }
        } else {
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
        }
    }

    private fun loadCoreConfig(): GbcaCoreConfig {
        val raw = prefs.getString("core_config_json", null)
        if (!raw.isNullOrBlank()) {
            runCatching { return sanitizeCoreConfig(json.decodeFromString<GbcaCoreConfig>(raw)) }
        }
        return GbcaCoreConfig()
    }

    fun updateCoreConfig(transform: (GbcaCoreConfig) -> GbcaCoreConfig) {
        val next = sanitizeCoreConfig(transform(coreConfigState.value))
        coreConfigState.value = next
        prefs.edit().putString("core_config_json", json.encodeToString(next)).apply()
    }

    fun getSkinKey(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.SNES -> snesSkinState.value
        ConsoleSystem.SFC -> sfcSkinState.value
        ConsoleSystem.SATELLAVIEW -> bsxSkinState.value
        ConsoleSystem.SUFAMI_TURBO -> sufamiSkinState.value
        ConsoleSystem.NSS -> nssSkinState.value
        ConsoleSystem.MSU1 -> msu1SkinState.value
    }

    fun setSkinKey(system: ConsoleSystem, key: String) {
        when (system) {
            ConsoleSystem.SNES -> {
                snesSkinState.value = key
                prefs.edit().putString("snes_console_skin", key).apply()
            }
            ConsoleSystem.SFC -> {
                sfcSkinState.value = key
                prefs.edit().putString("sfc_console_skin", key).apply()
            }
            ConsoleSystem.SATELLAVIEW -> {
                bsxSkinState.value = key
                prefs.edit().putString("bsx_console_skin", key).apply()
            }
            ConsoleSystem.SUFAMI_TURBO -> {
                sufamiSkinState.value = key
                prefs.edit().putString("sufami_console_skin", key).apply()
            }
            ConsoleSystem.NSS -> {
                nssSkinState.value = key
                prefs.edit().putString("nss_console_skin", key).apply()
            }
            ConsoleSystem.MSU1 -> {
                msu1SkinState.value = key
                prefs.edit().putString("msu1_console_skin", key).apply()
            }
        }
    }

    fun getSkinDimming(system: ConsoleSystem): Int = when (system) {
        ConsoleSystem.SNES -> snesSkinDimmingState.intValue
        ConsoleSystem.SFC -> sfcSkinDimmingState.intValue
        ConsoleSystem.SATELLAVIEW -> bsxSkinDimmingState.intValue
        ConsoleSystem.SUFAMI_TURBO -> sufamiSkinDimmingState.intValue
        ConsoleSystem.NSS -> nssSkinDimmingState.intValue
        ConsoleSystem.MSU1 -> msu1SkinDimmingState.intValue
    }

    fun setSkinDimming(system: ConsoleSystem, percent: Int) {
        val clamped = percent.coerceIn(30, 100)
        when (system) {
            ConsoleSystem.SNES -> {
                snesSkinDimmingState.intValue = clamped
                prefs.edit().putInt("snes_skin_dimming", clamped).apply()
            }
            ConsoleSystem.SFC -> {
                sfcSkinDimmingState.intValue = clamped
                prefs.edit().putInt("sfc_skin_dimming", clamped).apply()
            }
            ConsoleSystem.SATELLAVIEW -> {
                bsxSkinDimmingState.intValue = clamped
                prefs.edit().putInt("bsx_skin_dimming", clamped).apply()
            }
            ConsoleSystem.SUFAMI_TURBO -> {
                sufamiSkinDimmingState.intValue = clamped
                prefs.edit().putInt("sufami_skin_dimming", clamped).apply()
            }
            ConsoleSystem.NSS -> {
                nssSkinDimmingState.intValue = clamped
                prefs.edit().putInt("nss_skin_dimming", clamped).apply()
            }
            ConsoleSystem.MSU1 -> {
                msu1SkinDimmingState.intValue = clamped
                prefs.edit().putInt("msu1_skin_dimming", clamped).apply()
            }
        }
    }

    private fun overlayPrefKey(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.SNES -> "snes_overlay_profile_v1"
        ConsoleSystem.SFC -> "sfc_overlay_profile_v1"
        ConsoleSystem.SATELLAVIEW -> "bsx_overlay_profile_v1"
        ConsoleSystem.SUFAMI_TURBO -> "sufami_overlay_profile_v1"
        ConsoleSystem.NSS -> "nss_overlay_profile_v1"
        ConsoleSystem.MSU1 -> "msu1_overlay_profile_v1"
    }

    fun loadOverlayProfile(system: ConsoleSystem): SystemOverlayProfile {
        val raw = prefs.getString(overlayPrefKey(system), null)
        if (!raw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<SystemOverlayProfile>(raw) }.getOrNull()
            if (decoded != null) {
                if (decoded.layoutVersion < 10) {
                    val defaults = defaultOverlayFor(system)
                    val migrated = decoded.copy(
                        layoutVersion = 10,
                        showShoulders = true,
                        portraitControls = if (decoded.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)) {
                            decoded.portraitControls
                        } else {
                            defaults.portraitControls
                        },
                        landscapeControls = if (decoded.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)) {
                            decoded.landscapeControls
                        } else {
                            defaults.landscapeControls
                        },
                    )
                    prefs.edit().putString(overlayPrefKey(system), json.encodeToString(migrated)).apply()
                    return migrated
                }
                return decoded
            }
        }
        return defaultOverlayFor(system)
    }

    fun getOverlayProfile(system: ConsoleSystem): SystemOverlayProfile = when (system) {
        ConsoleSystem.SNES -> snesOverlayState.value
        ConsoleSystem.SFC -> sfcOverlayState.value
        ConsoleSystem.SATELLAVIEW -> bsxOverlayState.value
        ConsoleSystem.SUFAMI_TURBO -> sufamiOverlayState.value
        ConsoleSystem.NSS -> nssOverlayState.value
        ConsoleSystem.MSU1 -> msu1OverlayState.value
    }

    fun saveOverlayProfile(system: ConsoleSystem, profile: SystemOverlayProfile) {
        when (system) {
            ConsoleSystem.SNES -> snesOverlayState.value = profile
            ConsoleSystem.SFC -> sfcOverlayState.value = profile
            ConsoleSystem.SATELLAVIEW -> bsxOverlayState.value = profile
            ConsoleSystem.SUFAMI_TURBO -> sufamiOverlayState.value = profile
            ConsoleSystem.NSS -> nssOverlayState.value = profile
            ConsoleSystem.MSU1 -> msu1OverlayState.value = profile
        }
        prefs.edit().putString(overlayPrefKey(system), json.encodeToString(profile)).apply()
    }

    fun updateOverlayProfile(system: ConsoleSystem, transform: (SystemOverlayProfile) -> SystemOverlayProfile) {
        val next = transform(getOverlayProfile(system))
        if (!next.bezelStyle.equals("none", ignoreCase = true) && coreConfigState.value.consoleSkinEnabled) {
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
        }
        saveOverlayProfile(system, next)
    }

    fun resetAllSettings() {
        val defaultCfg = sanitizeCoreConfig(
            GbcaCoreConfig(
                optimizationProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED,
            ),
        )
        coreConfigState.value = defaultCfg
        prefs.edit().putString("core_config_json", json.encodeToString(defaultCfg)).apply()

        setSkinKey(ConsoleSystem.SNES, "snes_na_purple")
        setSkinKey(ConsoleSystem.SFC, "sfc_concave_rainbow")
        setSkinKey(ConsoleSystem.SATELLAVIEW, "bsx_base_unit")
        setSkinKey(ConsoleSystem.SUFAMI_TURBO, "sufami_twin_slot")
        setSkinKey(ConsoleSystem.NSS, "nss_arcade_cabinet")
        setSkinKey(ConsoleSystem.MSU1, "msu1_symphony_black")
        ConsoleSystem.entries.forEach { sys ->
            setSkinDimming(sys, 100)
            saveOverlayProfile(sys, defaultOverlayFor(sys))
        }
        resetKeyMappings()
        setHiddenPauseTiles(emptySet())
        setActiveQuickSlot(1)
        applyAppLanguage(defaultCfg.appLanguage)
    }

    private fun loadRomFolders(): List<String> {
        val raw = prefs.getString("rom_folder_uris_json", null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            if (parsed != null) {
                return parsed.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            }
        }
        val legacy = prefs.getStringSet("rom_folder_uris", null)
        if (!legacy.isNullOrEmpty()) {
            val migrated = legacy.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            saveRomFolders(migrated)
            return migrated
        }
        return emptyList()
    }

    private fun saveRomFolders(list: List<String>) {
        val clean = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        prefs.edit()
            .putString("rom_folder_uris_json", json.encodeToString(clean))
            .putStringSet("rom_folder_uris", HashSet(clean))
            .apply()
    }

    fun getRomFolders(): Set<String> = romFoldersState.value.toSet()

    fun getRomFoldersList(): List<String> = romFoldersState.value

    fun addRomFolder(uriString: String) {
        val trimmed = uriString.trim()
        if (trimmed.isBlank()) return
        val current = romFoldersState.value
        if (trimmed in current) return
        val next = current + trimmed
        saveRomFolders(next)
        romFoldersState.value = next
        romFoldersDirty = true
    }

    fun removeRomFolder(uriString: String) {
        val current = romFoldersState.value
        if (uriString !in current) return
        val next = current.filterNot { it == uriString }
        saveRomFolders(next)
        romFoldersState.value = next
        romFoldersDirty = true
    }

    fun getCachedRoms(): List<RomEntry> {
        if (!::prefs.isInitialized) return emptyList()
        synchronized(romCacheLock) {
            val raw = prefs.getString("cached_roms_json", null) ?: return emptyList()
            return runCatching { json.decodeFromString<List<RomEntry>>(raw) }.getOrDefault(emptyList())
        }
    }

    fun saveCachedRoms(roms: List<RomEntry>) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            prefs.edit().putString("cached_roms_json", json.encodeToString(roms)).apply()
            _cachedRomsFlow.value = roms
        }
    }

    fun pruneMissingCachedRoms(context: Context): List<RomEntry> {
        if (!::prefs.isInitialized) return emptyList()
        val cached = getCachedRoms()
        val meta = getSgwInstalledMeta()
        val existingRoms = cached.filter { doesRomExistOnDisk(context, it.uriString) }
        if (existingRoms.size != cached.size) {
            saveCachedRoms(existingRoms)
        }
        val existingUris = existingRoms.mapTo(HashSet(existingRoms.size)) { it.uriString }
        val staleMetaKeys = meta.keys.filter { key ->
            key !in existingUris && !doesRomExistOnDisk(context, key)
        }
        if (staleMetaKeys.isNotEmpty()) {
            val cleaned = meta.toMutableMap()
            staleMetaKeys.forEach { cleaned.remove(it) }
            saveSgwInstalledMetaMap(cleaned)
        }
        return existingRoms
    }

    private fun doesRomExistOnDisk(context: Context, uriStr: String): Boolean {
        if (uriStr.isBlank()) return false
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return false
        val scheme = uri.scheme
        if (scheme == null || scheme == "file") {
            val path = uri.path ?: uriStr
            val f = File(path)
            return f.exists() && f.isFile && f.length() > 0L
        }
        val docExists = runCatching {
            DocumentFile.fromSingleUri(context, uri)?.let { it.exists() && it.isFile }
        }.getOrNull()
        if (docExists == true) return true
        val fdExists = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize > 0L } ?: false
        }.getOrDefault(false)
        if (fdExists) return true
        if (scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null && docId.startsWith("primary:")) {
                val rel = docId.removePrefix("primary:").trimStart('/')
                val f = File("/storage/emulated/0", rel)
                return f.exists() && f.isFile && f.length() > 0L
            }
        }
        return false
    }

    // Persistent cache mapping MD5/RA hash -> RA GameID (0 = verified no RA set, >0 = verified RA set)
    fun getCachedRaGameIds(): MutableMap<String, Int> {
        val raw = prefs.getString("ra_hash_gameid_cache_v1", null) ?: return mutableMapOf()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw).toMutableMap() }.getOrDefault(mutableMapOf())
    }

    fun saveCachedRaGameIds(map: Map<String, Int>) {
        prefs.edit().putString("ra_hash_gameid_cache_v1", json.encodeToString(map)).apply()
    }

    fun getCheatsForRom(romKey: String): List<CheatItem> {
        val raw = prefs.getString("cheats_$romKey", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<CheatItem>>(raw) }.getOrDefault(emptyList())
    }

    fun saveCheatsForRom(romKey: String, cheats: List<CheatItem>) {
        prefs.edit().putString("cheats_$romKey", json.encodeToString(cheats)).apply()
    }

    fun getRomFilter(): RomFilter {
        val name = prefs.getString("rom_filter", RomFilter.ALL.name) ?: RomFilter.ALL.name
        return runCatching { RomFilter.valueOf(name) }.getOrDefault(RomFilter.ALL)
    }

    fun setRomFilter(filter: RomFilter) {
        prefs.edit().putString("rom_filter", filter.name).apply()
    }

    fun getRomSortMode(): RomSortMode {
        val name = prefs.getString("rom_sort_mode", RomSortMode.TITLE.name) ?: RomSortMode.TITLE.name
        return runCatching { RomSortMode.valueOf(name) }.getOrDefault(RomSortMode.TITLE)
    }

    fun setRomSortMode(mode: RomSortMode) {
        prefs.edit().putString("rom_sort_mode", mode.name).apply()
    }

    fun getRomViewMode(): RomViewMode {
        val name = prefs.getString("rom_view_mode", RomViewMode.LIST.name) ?: RomViewMode.LIST.name
        return runCatching { RomViewMode.valueOf(name) }.getOrDefault(RomViewMode.LIST)
    }

    fun setRomViewMode(mode: RomViewMode) {
        prefs.edit().putString("rom_view_mode", mode.name).apply()
    }

    fun getKeyCodeForAction(action: PhysicalAction): Int =
        prefs.getInt("key_map_${action.name}", action.defaultKeyCode)

    fun setKeyCodeForAction(action: PhysicalAction, keyCode: Int) {
        prefs.edit().putInt("key_map_${action.name}", keyCode).apply()
    }

    fun clearKeyCodeForAction(action: PhysicalAction) {
        prefs.edit().putInt("key_map_${action.name}", 0).apply()
    }

    fun clearAllKeyMappings() {
        val edit = prefs.edit()
        PhysicalAction.entries.forEach { edit.putInt("key_map_${it.name}", 0) }
        edit.apply()
    }

    fun resetKeyMappings() {
        val edit = prefs.edit()
        PhysicalAction.entries.forEach { edit.remove("key_map_${it.name}") }
        edit.apply()
    }

    // --- Pause Menu Tile Customization (STORM DS parity) ---
    fun getHiddenPauseTiles(): Set<String> = prefs.getStringSet("pause_menu_hidden_tiles", emptySet()) ?: emptySet()
    fun setHiddenPauseTiles(keys: Set<String>) {
        prefs.edit().putStringSet("pause_menu_hidden_tiles", keys).apply()
    }
    fun getActiveQuickSlot(): Int = prefs.getInt("active_quick_slot", 1).coerceIn(1, 10)
    fun setActiveQuickSlot(slot: Int) {
        prefs.edit().putInt("active_quick_slot", slot.coerceIn(1, 10)).apply()
    }

    // --- RetroAchievements full settings (STORM DS parity) ---
    fun getRaUsername(): String = prefs.getString("ra_username", "") ?: ""
    fun getRaToken(): String = prefs.getString("ra_token", "") ?: ""
    fun isRaEnabled(): Boolean = prefs.getBoolean("ra_enabled", true)
    fun isRaHardcore(): Boolean = prefs.getBoolean("ra_hardcore", false)
    fun isRaRichPresence(): Boolean = prefs.getBoolean("ra_rich_presence", true)
    fun isRaEncore(): Boolean = prefs.getBoolean("ra_encore", false)
    fun isRaUnofficial(): Boolean = prefs.getBoolean("ra_unofficial", false)
    fun isRaNotifications(): Boolean = prefs.getBoolean("ra_notifications", true)
    fun isRaOfflineSoftcore(): Boolean = prefs.getBoolean("ra_offline_softcore", true)
    fun isRaChallengeIndicators(): Boolean = prefs.getBoolean("ra_challenge_indicators", true)
    fun isRaProgressIndicators(): Boolean = prefs.getBoolean("ra_progress_indicators", true)
    fun isRaLeaderboardIndicators(): Boolean = prefs.getBoolean("ra_leaderboard_indicators", true)
    fun isLeaderboardPopupsEnabled(): Boolean = isRaLeaderboardIndicators()
    fun getRaNotifPosition(): String = prefs.getString("ra_notif_position", "top") ?: "top"
    fun getRaNotifStyle(): String = prefs.getString("ra_notif_style", "detailed") ?: "detailed"
    fun getRaNotifSound(): String = prefs.getString("ra_notif_sound", "chime") ?: "chime"
    fun getRaPendingQueueCount(): Int {
        val raw = getRaPendingQueueJson()
        return runCatching { org.json.JSONArray(raw).length() }.getOrDefault(0)
    }
    fun getRaPoints(): Int = prefs.getInt("ra_points", 0)
    fun getRaSoftcorePoints(): Int = prefs.getInt("ra_softcore_points", 0)
    fun getRaRank(): Int = prefs.getInt("ra_rank", 0)
    fun getRaMotto(): String = prefs.getString("ra_motto", "") ?: ""

    fun setRaCredentials(username: String, token: String) {
        prefs.edit().putString("ra_username", username).putString("ra_token", token).apply()
    }
    fun setRaProfileStats(points: Int, softcorePoints: Int, rank: Int, motto: String) {
        prefs.edit()
            .putInt("ra_points", points)
            .putInt("ra_softcore_points", softcorePoints)
            .putInt("ra_rank", rank)
            .putString("ra_motto", motto)
            .apply()
    }
    fun setRaEnabled(v: Boolean) { prefs.edit().putBoolean("ra_enabled", v).apply() }
    fun setRaHardcore(v: Boolean) {
        raHardcoreState.value = v
        prefs.edit().putBoolean("ra_hardcore", v).apply()
    }
    fun setRaRichPresence(v: Boolean) { prefs.edit().putBoolean("ra_rich_presence", v).apply() }
    fun setRaEncore(v: Boolean) { prefs.edit().putBoolean("ra_encore", v).apply() }
    fun setRaUnofficial(v: Boolean) { prefs.edit().putBoolean("ra_unofficial", v).apply() }
    fun setRaNotifications(v: Boolean) { prefs.edit().putBoolean("ra_notifications", v).apply() }
    fun setRaOfflineSoftcore(v: Boolean) { prefs.edit().putBoolean("ra_offline_softcore", v).apply() }
    fun setRaChallengeIndicators(v: Boolean) { prefs.edit().putBoolean("ra_challenge_indicators", v).apply() }
    fun setRaProgressIndicators(v: Boolean) { prefs.edit().putBoolean("ra_progress_indicators", v).apply() }
    fun setRaLeaderboardIndicators(v: Boolean) { prefs.edit().putBoolean("ra_leaderboard_indicators", v).apply() }
    fun setLeaderboardPopupsEnabled(v: Boolean) { setRaLeaderboardIndicators(v) }
    fun setRaNotifPosition(v: String) { prefs.edit().putString("ra_notif_position", v).apply() }
    fun setRaNotifStyle(v: String) { prefs.edit().putString("ra_notif_style", v).apply() }
    fun setRaNotifSound(v: String) { prefs.edit().putString("ra_notif_sound", v).apply() }

    fun getRaPendingQueueJson(): String {
        return try {
            prefs.getString("ra_pending_queue", "[]")?.takeIf { it.isNotBlank() } ?: "[]"
        } catch (_: ClassCastException) {
            // Migrate legacy StringSet queue to JSON array format
            val legacy = runCatching { prefs.getStringSet("ra_pending_queue", emptySet()) }.getOrNull().orEmpty()
            val arr = org.json.JSONArray()
            for (item in legacy) {
                val id = item.toIntOrNull() ?: continue
                arr.put(org.json.JSONObject().apply {
                    put("kind", "achievement")
                    put("id", id)
                    put("hardcore", false)
                    put("score", 0)
                    put("hash", "")
                    put("timestamp", System.currentTimeMillis())
                })
            }
            val migrated = arr.toString()
            prefs.edit().remove("ra_pending_queue").putString("ra_pending_queue", migrated).apply()
            migrated
        }
    }

    fun saveRaPendingQueueJson(jsonArrayStr: String) {
        prefs.edit().putString("ra_pending_queue", jsonArrayStr).apply()
    }

    fun clearRaPendingQueue() { prefs.edit().remove("ra_pending_queue").apply() }

    fun clearRaAccount() {
        prefs.edit()
            .remove("ra_username")
            .remove("ra_token")
            .remove("ra_points")
            .remove("ra_softcore_points")
            .remove("ra_rank")
            .remove("ra_motto")
            .apply()
    }

    fun getSkippedUpdateVersion(): String = prefs.getString("skipped_update_version", "") ?: ""
    fun setSkippedUpdateVersion(ver: String) {
        prefs.edit().putString("skipped_update_version", ver).apply()
    }

    fun getSgwInstalledMeta(): Map<String, SgwInstalledMeta> {
        if (!::prefs.isInitialized) return emptyMap()
        synchronized(romCacheLock) {
            val raw = prefs.getString("sgw_installed_meta_v1", null) ?: return emptyMap()
            return runCatching { json.decodeFromString<Map<String, SgwInstalledMeta>>(raw) }.getOrDefault(emptyMap())
        }
    }

    fun putSgwInstalledMeta(meta: SgwInstalledMeta) {
        saveSgwInstalledMeta(meta)
    }

    fun saveSgwInstalledMeta(meta: SgwInstalledMeta) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            map[meta.uriString] = meta
            prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(map)).apply()
            _sgwInstalledMetaFlow.value = map.toMap()
        }
    }

    fun saveSgwInstalledMetaMap(map: Map<String, SgwInstalledMeta>) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val copy = map.toMap()
            prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(copy)).apply()
            _sgwInstalledMetaFlow.value = copy
        }
    }

    fun removeSgwInstalledMeta(uriString: String) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            if (map.remove(uriString) != null) {
                prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(map)).apply()
                _sgwInstalledMetaFlow.value = map.toMap()
            }
        }
    }

    private fun loadInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        val raw = prefs.getString("installed_vulkan_drivers", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<InstalledVulkanDriver>>(raw) }
            .getOrDefault(emptyList())
            .filter { java.io.File(it.soPath).isFile }
    }

    fun getInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        if (!::prefs.isInitialized) return emptyList()
        return installedVulkanDriversState.value
    }

    fun saveInstalledVulkanDrivers(drivers: List<InstalledVulkanDriver>) {
        installedVulkanDriversState.value = drivers
        prefs.edit().putString("installed_vulkan_drivers", json.encodeToString(drivers)).apply()
    }

    fun getFsrSharpness(): Int = coreConfigState.value.fsrSharpness.coerceIn(0, 100)
    fun getFsrQualityMode(): Int = coreConfigState.value.fsrQualityMode.coerceIn(0, 5)
    fun isFrameGenerationEnabled(): Boolean = coreConfigState.value.frameGenerationEnabled

    fun exportAllPrefsJson(): String = buildString {
        appendLine("{")
        appendLine("  \"snesSkin\": \"${snesSkinState.value}\",")
        appendLine("  \"sfcSkin\": \"${sfcSkinState.value}\",")
        appendLine("  \"bsxSkin\": \"${bsxSkinState.value}\",")
        appendLine("  \"sufamiSkin\": \"${sufamiSkinState.value}\",")
        appendLine("  \"nssSkin\": \"${nssSkinState.value}\",")
        appendLine("  \"msu1Skin\": \"${msu1SkinState.value}\",")
        appendLine("  \"coreConfig\": ${json.encodeToString(coreConfigState.value)},")
        appendLine("  \"snesOverlay\": ${json.encodeToString(snesOverlayState.value)},")
        appendLine("  \"sfcOverlay\": ${json.encodeToString(sfcOverlayState.value)},")
        appendLine("  \"bsxOverlay\": ${json.encodeToString(bsxOverlayState.value)},")
        appendLine("  \"sufamiOverlay\": ${json.encodeToString(sufamiOverlayState.value)},")
        appendLine("  \"nssOverlay\": ${json.encodeToString(nssOverlayState.value)},")
        appendLine("  \"msu1Overlay\": ${json.encodeToString(msu1OverlayState.value)}")
        append("}")
    }
}
