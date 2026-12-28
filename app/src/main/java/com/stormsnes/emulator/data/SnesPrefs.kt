package com.stormsnes.emulator.data

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.preference.PreferenceManager
import com.stormsnes.emulator.model.AppOrientation
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.DEFAULT_HOTKEY_ORDER
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.RomFilter
import com.stormsnes.emulator.model.RomSortMode
import com.stormsnes.emulator.model.RomViewMode
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.sgw.SgwInstalledMeta
import com.stormsnes.emulator.vulkandriver.InstalledVulkanDriver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import ru.stormgames.snes.NativeCore
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.CRC32

data class SnesBiosEntryStatus(
    val key: String,
    val fileName: String,
    val requiredFor: String,
    val source: String, // "USER_OVERRIDE", "BUILT_IN", or "MISSING"
    val path: String,
    val sizeBytes: Long,
    val crc32Hex: String,
    val sha256Hex: String,
    val isVerified: Boolean,
)

object SnesPrefs {
    private data class BiosCatalogEntry(
        val key: String,
        val fileName: String,
        val requiredFor: String,
        val expectedSizeBytes: Long,
        val verifiedCrc32: String,
        val verifiedSha256: String,
    )

    private val BIOS_CATALOG = listOf(
        BiosCatalogEntry(
            key = "bsx",
            fileName = "BS-X.bin",
            requiredFor = "Nintendo Satellaview (BS-X)",
            expectedSizeBytes = 1048576L,
            verifiedCrc32 = "f51f07a0",
            verifiedSha256 = "3ce321496edc5d77038de2034eb3fb354d7724afd0bc7fd0319f3eb5d57b984d",
        ),
        BiosCatalogEntry(
            key = "sufami",
            fileName = "STBIOS.bin",
            requiredFor = "Bandai Sufami Turbo",
            expectedSizeBytes = 262144L,
            verifiedCrc32 = "9b4ca911",
            verifiedSha256 = "edacb453da14f825f05d1134d6035f4bf034e55f7cfb97c70c4ee107eabc7342",
        ),
        BiosCatalogEntry(
            key = "st018",
            fileName = "st018.rom",
            requiredFor = "SETA ST018 Coprocessor",
            expectedSizeBytes = 163840L,
            verifiedCrc32 = "5c403cc5",
            verifiedSha256 = "6df209ab5d2524d1839c038be400ae5eb20dafc14a3771a3239cd9e8acd53806",
        ),
        BiosCatalogEntry(
            key = "dsp1b",
            fileName = "dsp1b.rom",
            requiredFor = "NEC uPD77C25 DSP-1B",
            expectedSizeBytes = 8192L,
            verifiedCrc32 = "465c4e1c",
            verifiedSha256 = "d789cb3c36b05c0b23b6c6f23be7aa37c6e78b6ee9ceac8d2d2aa9d8c4d35fa9",
        ),
        BiosCatalogEntry(
            key = "cx4",
            fileName = "cx4.rom",
            requiredFor = "Capcom Cx4 Coprocessor",
            expectedSizeBytes = 3072L,
            verifiedCrc32 = "b6e76a6a",
            verifiedSha256 = "ae8d4d1961b93421ff00b3caa1d0f0ce7783e749772a3369c36b3dbf0d37ef18",
        ),
    )

    private const val MAX_BIOS_IMPORT_BYTES = 4 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var prefs: SharedPreferences
    private lateinit var appCtxRef: Context
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val coreConfigLock = Any()
    private val romCacheLock = Any()
    private val sgwMetaLock = Any()
    private val cheatsLock = Any()
    private val biosExtractLock = Any()
    private val warmupStarted = AtomicBoolean(false)
    private val warmupBarrier = CompletableDeferred<Unit>()

    @Volatile
    private var cachedRomsLoaded = false

    @Volatile
    private var sgwMetaLoaded = false

    private val _cachedRomsFlow = MutableStateFlow<List<RomEntry>>(emptyList())
    val cachedRomsFlow: StateFlow<List<RomEntry>> = _cachedRomsFlow.asStateFlow()
    private val _sgwInstalledMetaFlow = MutableStateFlow<Map<String, SgwInstalledMeta>>(emptyMap())
    val sgwInstalledMetaFlow: StateFlow<Map<String, SgwInstalledMeta>> = _sgwInstalledMetaFlow.asStateFlow()

    val coreConfigState = mutableStateOf(SnesCoreConfig())
    private val _coreConfigFlow = MutableStateFlow(coreConfigState.value)
    val coreConfigFlow: StateFlow<SnesCoreConfig> = _coreConfigFlow.asStateFlow()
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
    val raRevisionState = mutableIntStateOf(0)
    val hiddenPauseTilesState = mutableStateOf<Set<String>>(emptySet())
    val pauseTileOrderState = mutableStateOf<List<String>>(emptyList())
    val activeQuickSlotState = mutableIntStateOf(1)
    val installedVulkanDriversState = mutableStateOf<List<InstalledVulkanDriver>>(emptyList())
    val coverCacheGenState = mutableStateOf(0)

    @Volatile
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
            layoutVersion = 12,
            buttonStyle = "snes_na_purple",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = false,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SFC -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "sfc_rainbow",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = false,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SATELLAVIEW -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "bsx_broadcast",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = false,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.SUFAMI_TURBO -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "sufami_cyan",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = false,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.NSS -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "nss_arcade",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = true,
            leftControlMode = 1,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
        ConsoleSystem.MSU1 -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "msu1_symphony",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            hotkeyPlacement = "pinned_bar",
            hotkeyOrder = DEFAULT_HOTKEY_ORDER,
            hotkeyScale = 1.0f,
            dpadStyle = "sculpted",
            useAnalogStick = false,
            showShoulders = true,
            showTranslateBtn = false,
            showStickToggleBtn = true,
            showSwapSidesBtn = true,
            showTurboButtons = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(system),
            landscapeControls = OrientationControlsLayout.defaultLandscape(system),
        )
    }

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val appCtx = context.applicationContext
        appCtxRef = appCtx
        prefs = PreferenceManager.getDefaultSharedPreferences(appCtx)

        detectedPrimaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        isLowEndDevice = Build.SUPPORTED_64_BIT_ABIS.isEmpty()

        var loaded = loadCoreConfig()
        var dirty = false
        if (prefs.getInt("ui_badge_defaults_version", 0) < 1) {
            loaded = loaded.copy(
                showPlatformBadge = false,
                showRegionBadge = true,
                showHardwareBadges = true,
                showRaBadge = true,
            )
            prefs.edit().putInt("ui_badge_defaults_version", 1).apply()
            dirty = true
        }
        if (prefs.getInt("ui_cover_defaults_version", 0) < 1) {
            loaded = loaded.copy(showLibretroCovers = true)
            prefs.edit().putInt("ui_cover_defaults_version", 1).apply()
            dirty = true
        }
        if (dirty) {
            prefs.edit().putString("core_config_json", json.encodeToString(loaded)).apply()
        }
        coreConfigState.value = loaded
        _coreConfigFlow.value = loaded
        installedVulkanDriversState.value = loadInstalledVulkanDrivers()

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
        hiddenPauseTilesState.value = getHiddenPauseTiles()
        pauseTileOrderState.value = loadPauseTileOrder(appCtx)
        activeQuickSlotState.intValue = getActiveQuickSlot()

        warmupAsync(appCtx)
    }

    suspend fun awaitWarmup() {
        warmupBarrier.await()
    }

    fun warmupAsync(context: Context) {
        val appCtx = context.applicationContext
        if (!warmupStarted.compareAndSet(false, true)) return
        ioScope.launch {
            try {
                migrateLegacyUiPrefsIfNeeded(appCtx)
                migrateLegacyBiosDirsIfNeeded(appCtx)
                ensureBundledBiosExtracted(appCtx)
                detectDeviceCapabilities(appCtx)

                synchronized(coreConfigLock) {
                    var current = coreConfigState.value
                    var configDirty = false
                    if (current.optimizationProfile < 0) {
                        val autoProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED
                        current = if (autoProfile == NativeCore.OPT_LITE) {
                            current.copy(
                                optimizationProfile = NativeCore.OPT_LITE,
                                rewindBufferMb = 4,
                                rewindInterval = 2,
                                audioInterpMode = NativeCore.INTERP_NEAREST,
                                hiresBlend = NativeCore.HIRES_BLEND_OFF,
                                runAheadFrames = 0,
                                resolutionScale = 1,
                            )
                        } else {
                            current.copy(optimizationProfile = NativeCore.OPT_BALANCED)
                        }
                        configDirty = true
                    }

                    val sysDir = systemBiosDir(appCtx)
                    val bsxTarget = File(sysDir, "BS-X.bin")
                    val stTarget = File(sysDir, "STBIOS.bin")
                    val needsSeed = !prefs.getBoolean("snes_bios_system_seeded_v3", false) ||
                        current.bsxBiosPath.isBlank() || !File(current.bsxBiosPath).isFile ||
                        current.sufamiBiosPath.isBlank() || !File(current.sufamiBiosPath).isFile ||
                        !current.bsxBiosPath.startsWith(sysDir.absolutePath) ||
                        !current.sufamiBiosPath.startsWith(sysDir.absolutePath)
                    if (needsSeed) {
                        val nextBsx = when {
                            bsxTarget.isFile -> bsxTarget.absolutePath
                            current.bsxBiosPath.isNotBlank() && File(current.bsxBiosPath).isFile -> current.bsxBiosPath
                            else -> ""
                        }
                        val nextSufami = when {
                            stTarget.isFile -> stTarget.absolutePath
                            current.sufamiBiosPath.isNotBlank() && File(current.sufamiBiosPath).isFile -> current.sufamiBiosPath
                            else -> ""
                        }
                        if (nextBsx != current.bsxBiosPath || nextSufami != current.sufamiBiosPath) {
                            current = current.copy(bsxBiosPath = nextBsx, sufamiBiosPath = nextSufami)
                            configDirty = true
                        }
                        prefs.edit()
                            .putBoolean("snes_bios_turnkey_seeded_v1", true)
                            .putBoolean("snes_bios_turnkey_seeded_v2", true)
                            .putBoolean("snes_bios_system_seeded_v3", true)
                            .apply()
                    }

                    if (!current.updateChannel.equals("stable", ignoreCase = true)) {
                        current = current.copy(updateChannel = "stable")
                        configDirty = true
                    }

                    if (configDirty) {
                        val computed = sanitizeCoreConfig(current)
                        val latest = coreConfigState.value
                        val merged = computed.copy(customVulkanDriverPath = latest.customVulkanDriverPath)
                        coreConfigState.value = merged
                        _coreConfigFlow.value = merged
                        prefs.edit().putString("core_config_json", json.encodeToString(merged)).commit()
                    }
                }

                installedVulkanDriversState.value = loadInstalledVulkanDrivers()
                _cachedRomsFlow.value = getCachedRoms()
                _sgwInstalledMetaFlow.value = getSgwInstalledMeta()
            } finally {
                warmupBarrier.complete(Unit)
            }
        }
    }

    private fun storeDir(context: Context): File =
        File(context.filesDir, "store").apply { mkdirs() }

    private fun cachedRomsStoreFile(): File? =
        if (::appCtxRef.isInitialized) File(storeDir(appCtxRef), "cached_roms.json") else null

    private fun sgwMetaStoreFile(): File? =
        if (::appCtxRef.isInitialized) File(storeDir(appCtxRef), "sgw_installed_meta.json") else null

    private fun cheatsStoreFile(romKey: String): File? {
        if (!::appCtxRef.isInitialized) return null
        val safeKey = romKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }
        val dir = File(storeDir(appCtxRef), "cheats").apply { mkdirs() }
        return File(dir, "$safeKey.json")
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            tmp.writeBytes(bytes)
            if (target.exists() && !tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            } else if (!target.exists() && !tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun writeFileAtomically(target: File, text: String) {
        writeBytesAtomically(target, text.toByteArray(Charsets.UTF_8))
    }

    private fun migrateLegacyUiPrefsIfNeeded(context: Context) {
        if (prefs.getBoolean("migrated_gbca_ui_prefs_v1", false)) return
        runCatching {
            val legacy = context.getSharedPreferences("storm_snes_ui_prefs", Context.MODE_PRIVATE)
            val all = legacy.all
            if (all.isNotEmpty()) {
                val target = context.getSharedPreferences("storm_snes_ui_prefs", Context.MODE_PRIVATE)
                val edit = target.edit()
                for ((k, v) in all) {
                    if (target.contains(k)) continue
                    when (v) {
                        is Boolean -> edit.putBoolean(k, v)
                        is Int -> edit.putInt(k, v)
                        is Long -> edit.putLong(k, v)
                        is Float -> edit.putFloat(k, v)
                        is String -> edit.putString(k, v)
                        is Set<*> -> {
                            @Suppress("UNCHECKED_CAST")
                            edit.putStringSet(k, v as Set<String>)
                        }
                    }
                }
                edit.apply()
            }
            prefs.edit().putBoolean("migrated_gbca_ui_prefs_v1", true).apply()
        }
    }

    private fun systemBiosDir(context: Context): File =
        File(context.filesDir, "system").apply { mkdirs() }

    private fun userOverrideFile(systemDir: File, fileName: String): File =
        File(systemDir, "${fileName}.user")

    private fun migrateLegacyBiosDirsIfNeeded(context: Context) {
        val sysDir = systemBiosDir(context)
        val legacyDirs = listOf(
            File(context.filesDir, "bios"),
            File(context.cacheDir, "bios"),
        )
        synchronized(biosExtractLock) {
            for (legacyDir in legacyDirs) {
                if (!legacyDir.isDirectory) continue
                legacyDir.listFiles()?.forEach { src ->
                    if (!src.isFile || src.length() <= 0L) return@forEach
                    val dst = File(sysDir, src.name)
                    if (!dst.isFile || dst.length() == 0L) {
                        runCatching { writeBytesAtomically(dst, src.readBytes()) }
                    }
                }
            }
        }
    }

    fun ensureBundledBiosExtracted(context: Context) {
        synchronized(biosExtractLock) {
            val dir = systemBiosDir(context)
            for (entry in BIOS_CATALOG) {
                val overrideFile = userOverrideFile(dir, entry.fileName)
                val activeFile = File(dir, entry.fileName)
                if (overrideFile.isFile && overrideFile.length() > 0L) {
                    if (!activeFile.isFile || activeFile.length() == 0L) {
                        runCatching { writeBytesAtomically(activeFile, overrideFile.readBytes()) }
                    }
                }
            }
            fun walk(assetRel: String) {
                val children = runCatching { context.assets.list(assetRel) }.getOrNull() ?: return
                if (children.isEmpty()) {
                    val rel = assetRel.removePrefix("bios/").trimStart('/')
                    if (rel.isEmpty()) return
                    val fileName = File(rel).name
                    val overrideFile = userOverrideFile(dir, fileName)
                    if (overrideFile.isFile && overrideFile.length() > 0L) {
                        return
                    }
                    val dst = File(dir, rel)
                    if (dst.isFile && dst.length() > 0L) return
                    dst.parentFile?.mkdirs()
                    runCatching {
                        val bytes = context.assets.open(assetRel).use { it.readBytes() }
                        if (bytes.isNotEmpty()) {
                            writeBytesAtomically(dst, bytes)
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
    }

    private fun resolveBiosCatalogEntry(key: String): BiosCatalogEntry {
        val norm = key.trim().lowercase(Locale.ROOT)
        return BIOS_CATALOG.firstOrNull {
            it.key == norm || it.fileName.equals(key.trim(), ignoreCase = true)
        } ?: throw IllegalArgumentException("Unknown BIOS key: $key")
    }

    private fun buildBiosEntryStatus(context: Context, catalog: BiosCatalogEntry): SnesBiosEntryStatus {
        val sysDir = systemBiosDir(context)
        val overrideFile = userOverrideFile(sysDir, catalog.fileName)
        val activeFile = File(sysDir, catalog.fileName)
        if (!activeFile.isFile || activeFile.length() == 0L) {
            ensureBundledBiosExtracted(context)
        }
        val source = when {
            overrideFile.isFile && overrideFile.length() > 0L -> "USER_OVERRIDE"
            activeFile.isFile && activeFile.length() > 0L -> "BUILT_IN"
            else -> "MISSING"
        }
        if (source == "MISSING" || !activeFile.isFile) {
            return SnesBiosEntryStatus(
                key = catalog.key,
                fileName = catalog.fileName,
                requiredFor = catalog.requiredFor,
                source = "MISSING",
                path = activeFile.absolutePath,
                sizeBytes = 0L,
                crc32Hex = "",
                sha256Hex = "",
                isVerified = false,
            )
        }
        val bytes = runCatching { activeFile.readBytes() }.getOrNull() ?: ByteArray(0)
        if (bytes.isEmpty()) {
            return SnesBiosEntryStatus(
                key = catalog.key,
                fileName = catalog.fileName,
                requiredFor = catalog.requiredFor,
                source = "MISSING",
                path = activeFile.absolutePath,
                sizeBytes = 0L,
                crc32Hex = "",
                sha256Hex = "",
                isVerified = false,
            )
        }
        val sizeBytes = bytes.size.toLong()
        val crc = CRC32().apply { update(bytes) }.value
        val crc32Hex = String.format(Locale.US, "%08x", crc)
        val sha256Bytes = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sha256Hex = sha256Bytes.joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }
        val isVerified = sizeBytes == catalog.expectedSizeBytes && (
            crc32Hex.equals(catalog.verifiedCrc32, ignoreCase = true) ||
                sha256Hex.equals(catalog.verifiedSha256, ignoreCase = true)
            )
        return SnesBiosEntryStatus(
            key = catalog.key,
            fileName = catalog.fileName,
            requiredFor = catalog.requiredFor,
            source = source,
            path = activeFile.absolutePath,
            sizeBytes = sizeBytes,
            crc32Hex = crc32Hex,
            sha256Hex = sha256Hex,
            isVerified = isVerified,
        )
    }

    fun getBiosStatuses(context: Context): List<SnesBiosEntryStatus> {
        return BIOS_CATALOG.map { buildBiosEntryStatus(context, it) }
    }

    fun importCustomBios(context: Context, key: String, uri: Uri): Result<SnesBiosEntryStatus> = runCatching {
        val catalog = resolveBiosCatalogEntry(key)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total <= MAX_BIOS_IMPORT_BYTES) {
                val toRead = minOf(buf.size, MAX_BIOS_IMPORT_BYTES + 1 - total)
                val rd = input.read(buf, 0, toRead)
                if (rd <= 0) break
                out.write(buf, 0, rd)
                total += rd
            }
            out.toByteArray()
        } ?: error("Unable to read BIOS file")

        if (bytes.isEmpty() || bytes.size > MAX_BIOS_IMPORT_BYTES) {
            throw IllegalArgumentException("Invalid BIOS size: ${bytes.size} bytes")
        }

        val sysDir = systemBiosDir(context)
        val overrideFile = userOverrideFile(sysDir, catalog.fileName)
        val activeFile = File(sysDir, catalog.fileName)
        synchronized(biosExtractLock) {
            writeBytesAtomically(overrideFile, bytes)
            writeBytesAtomically(activeFile, bytes)
        }
        if (::prefs.isInitialized) {
            when (catalog.key) {
                "bsx" -> updateCoreConfig { it.copy(bsxBiosPath = activeFile.absolutePath) }
                "sufami" -> updateCoreConfig { it.copy(sufamiBiosPath = activeFile.absolutePath) }
            }
        }
        buildBiosEntryStatus(context, catalog)
    }

    fun resetBiosToBuiltIn(context: Context, key: String): SnesBiosEntryStatus {
        val catalog = resolveBiosCatalogEntry(key)
        val sysDir = systemBiosDir(context)
        val overrideFile = userOverrideFile(sysDir, catalog.fileName)
        val activeFile = File(sysDir, catalog.fileName)
        synchronized(biosExtractLock) {
            if (overrideFile.exists()) {
                runCatching { overrideFile.delete() }
            }
            val builtInBytes = runCatching {
                context.assets.open("bios/${catalog.fileName}").use { it.readBytes() }
            }.getOrNull()
            if (builtInBytes != null && builtInBytes.isNotEmpty()) {
                writeBytesAtomically(activeFile, builtInBytes)
            } else if (activeFile.exists()) {
                runCatching { activeFile.delete() }
            }
        }
        if (::prefs.isInitialized) {
            val resolvedPath = if (activeFile.isFile) activeFile.absolutePath else ""
            when (catalog.key) {
                "bsx" -> updateCoreConfig { it.copy(bsxBiosPath = resolvedPath) }
                "sufami" -> updateCoreConfig { it.copy(sufamiBiosPath = resolvedPath) }
            }
        }
        return buildBiosEntryStatus(context, catalog)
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

    private fun sanitizeCoreConfig(cfg: SnesCoreConfig): SnesCoreConfig {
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
            audioLatencyMs = cfg.audioLatencyMs.coerceIn(6, 250),
            audioStereoPanorama = cfg.audioStereoPanorama.coerceIn(0, 12),
            stormCompilerMode = cfg.stormCompilerMode.coerceIn(NativeCore.COMPILER_COMPATIBILITY, NativeCore.COMPILER_AUTO),
            superfxOverclockPct = cfg.superfxOverclockPct.coerceIn(100, 800),
            aspectMode = cfg.aspectMode.coerceIn(0, 3),
            masterVolume = cfg.masterVolume.coerceIn(0f, 2.0f),
            msu1Volume = cfg.msu1Volume.coerceIn(0f, 2.0f),
            fastForwardMultiplier = when {
                !cfg.fastForwardMultiplier.isFinite() -> 3.0f
                cfg.fastForwardMultiplier <= 0f || cfg.fastForwardMultiplier >= 15.5f -> 16.0f
                else -> cfg.fastForwardMultiplier.coerceIn(0.5f, 6.0f)
            },
            rewindSpeedMultiplier = cfg.rewindSpeedMultiplier.coerceIn(0.5f, 4.0f),
            updateChannel = "stable",
        )
    }

    fun setConsoleSkinEnabled(enabled: Boolean) {
        if (enabled) {
            if (!coreConfigState.value.autoSkinBezelOrientation) {
                ConsoleSystem.entries.forEach { sys ->
                    val cur = getOverlayProfile(sys)
                    if (!cur.bezelStyle.equals("none", ignoreCase = true)) {
                        saveOverlayProfile(sys, cur.copy(bezelStyle = "none"))
                    }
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

    fun setAutoSkinBezelOrientation(enabled: Boolean, activeSystem: ConsoleSystem? = null) {
        if (enabled) {
            val targets = activeSystem?.let { listOf(it) } ?: ConsoleSystem.entries
            targets.forEach { sys ->
                val cur = getOverlayProfile(sys)
                if (cur.bezelStyle.isBlank() || cur.bezelStyle.equals("none", ignoreCase = true)) {
                    saveOverlayProfile(sys, cur.copy(bezelStyle = "hardware_art"))
                }
            }
            updateCoreConfig {
                it.copy(
                    autoSkinBezelOrientation = true,
                    consoleSkinEnabled = true,
                    aspectMode = if (it.aspectMode == 2) 0 else it.aspectMode,
                    depth3dMode = 0,
                )
            }
        } else {
            val bezelEnabled = false
            ConsoleSystem.entries.forEach { sys ->
                val cur = getOverlayProfile(sys)
                if (!cur.bezelStyle.equals("none", ignoreCase = true)) {
                    saveOverlayProfile(sys, cur.copy(bezelStyle = if (bezelEnabled) cur.bezelStyle else "none"))
                }
            }
            updateCoreConfig {
                it.copy(
                    autoSkinBezelOrientation = false,
                    consoleSkinEnabled = false,
                )
            }
        }
    }

    private fun loadCoreConfig(): SnesCoreConfig {
        val raw = prefs.getString("core_config_json", null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val decoded = sanitizeCoreConfig(json.decodeFromString<SnesCoreConfig>(raw))
                val directFlag = if (prefs.contains("sgw_direct_play_enabled")) {
                    prefs.getBoolean("sgw_direct_play_enabled", decoded.sgwDirectPlayEnabled)
                } else {
                    decoded.sgwDirectPlayEnabled
                }
                val autoSkinBezelFlag = if (prefs.contains("auto_skin_bezel_orientation")) {
                    prefs.getBoolean("auto_skin_bezel_orientation", decoded.autoSkinBezelOrientation)
                } else {
                    decoded.autoSkinBezelOrientation
                }
                return decoded.copy(sgwDirectPlayEnabled = directFlag, autoSkinBezelOrientation = autoSkinBezelFlag)
            }
        }
        return SnesCoreConfig(
            sgwDirectPlayEnabled = prefs.getBoolean("sgw_direct_play_enabled", false),
            autoSkinBezelOrientation = prefs.getBoolean("auto_skin_bezel_orientation", false),
        )
    }

    fun updateCoreConfig(transform: (SnesCoreConfig) -> SnesCoreConfig) {
        synchronized(coreConfigLock) {
            val next = sanitizeCoreConfig(transform(coreConfigState.value))
            coreConfigState.value = next
            _coreConfigFlow.value = next
            prefs.edit()
                .putString("core_config_json", json.encodeToString(next))
                .putBoolean("sgw_direct_play_enabled", next.sgwDirectPlayEnabled)
                .putBoolean("auto_skin_bezel_orientation", next.autoSkinBezelOrientation)
                .commit()
        }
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
                var current = decoded
                var dirty = false
                if (current.layoutVersion < 10) {
                    val defaults = defaultOverlayFor(system)
                    current = current.copy(
                        layoutVersion = 10,
                        leftControlMode = current.effectiveLeftControlMode(),
                        showShoulders = true,
                        portraitControls = if (current.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)) {
                            current.portraitControls
                        } else {
                            defaults.portraitControls
                        },
                        landscapeControls = if (current.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)) {
                            current.landscapeControls
                        } else {
                            defaults.landscapeControls
                        },
                    )
                    dirty = true
                }
                if (current.layoutVersion < 12) {
                    current = current.copy(layoutVersion = 12, showTurboButtons = false)
                    dirty = true
                }
                val normMode = current.effectiveLeftControlMode()
                if (normMode != current.leftControlMode) {
                    current = current.copy(leftControlMode = normMode)
                }
                if (dirty) {
                    prefs.edit().putString(overlayPrefKey(system), json.encodeToString(current)).apply()
                }
                return current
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
        if (!next.bezelStyle.equals("none", ignoreCase = true) && coreConfigState.value.consoleSkinEnabled && !coreConfigState.value.autoSkinBezelOrientation) {
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
        }
        saveOverlayProfile(system, next)
    }

    fun resetAllSettings() {
        val defaultCfg = sanitizeCoreConfig(
            SnesCoreConfig(
                optimizationProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED,
            ),
        )
        synchronized(coreConfigLock) {
            coreConfigState.value = defaultCfg
            _coreConfigFlow.value = defaultCfg
            prefs.edit().putString("core_config_json", json.encodeToString(defaultCfg)).apply()
        }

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
        setPauseTileOrder(emptyList())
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
        if (cachedRomsLoaded) return _cachedRomsFlow.value
        synchronized(romCacheLock) {
            if (cachedRomsLoaded) return _cachedRomsFlow.value
            val storeFile = cachedRomsStoreFile()
            val list = if (storeFile != null && storeFile.isFile) {
                runCatching { json.decodeFromString<List<RomEntry>>(storeFile.readText()) }.getOrDefault(emptyList())
            } else {
                val legacyRaw = prefs.getString("cached_roms_json", null)
                val parsed = if (!legacyRaw.isNullOrBlank()) {
                    runCatching { json.decodeFromString<List<RomEntry>>(legacyRaw) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                if (storeFile != null && parsed.isNotEmpty()) {
                    runCatching { writeFileAtomically(storeFile, json.encodeToString(parsed)) }
                    prefs.edit().remove("cached_roms_json").apply()
                } else if (legacyRaw != null) {
                    prefs.edit().remove("cached_roms_json").apply()
                }
                parsed
            }
            _cachedRomsFlow.value = list
            cachedRomsLoaded = true
            return list
        }
    }

    fun getCloudSgwFavorites(): Set<String> {
        if (!::prefs.isInitialized) return emptySet()
        return prefs.getStringSet("sgw_cloud_favorites", null)?.toSet() ?: emptySet()
    }

    fun toggleCloudSgwFavorite(uriString: String): Boolean {
        if (!::prefs.isInitialized || uriString.isBlank()) return false
        val next = getCloudSgwFavorites().toMutableSet()
        val added = if (uriString in next) {
            next.remove(uriString)
            false
        } else {
            next.add(uriString)
            true
        }
        prefs.edit().putStringSet("sgw_cloud_favorites", next).apply()
        return added
    }

    fun saveCachedRoms(roms: List<RomEntry>) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val snapshot = roms.filterNot { it.isCloudSgw }.toList()
            val storeFile = cachedRomsStoreFile()
            if (storeFile != null) {
                runCatching { writeFileAtomically(storeFile, json.encodeToString(snapshot)) }
                if (prefs.contains("cached_roms_json")) {
                    prefs.edit().remove("cached_roms_json").apply()
                }
            } else {
                prefs.edit().putString("cached_roms_json", json.encodeToString(snapshot)).apply()
            }
            cachedRomsLoaded = true
            _cachedRomsFlow.value = snapshot
        }
    }

    private fun isUriSourceAvailable(context: Context, uriStr: String): Boolean {
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return false
        if (uri.scheme == null || uri.scheme == "file") {
            val path = uri.path ?: return false
            val f = File(path)
            return f.parentFile?.exists() == true || f.exists()
        }
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        val matchingRoot = romFoldersState.value.firstOrNull { folderStr ->
            val rootUri = runCatching { Uri.parse(folderStr) }.getOrNull() ?: return@firstOrNull false
            if (rootUri.scheme == "file") return@firstOrNull false
            val rootDoc = DocumentFile.fromTreeUri(context, rootUri)
            if (rootDoc == null || !rootDoc.exists() || !rootDoc.isDirectory) return@firstOrNull false
            val rootTreeId = runCatching { DocumentsContract.getTreeDocumentId(rootUri) }.getOrNull()
            docId == null || rootTreeId == null || docId.startsWith(rootTreeId.substringBefore(':') + ":")
        }
        if (matchingRoot == null && romFoldersState.value.any { it.startsWith("content://") }) {
            // SAF root is temporarily unmounted or unreachable; do not treat ROM as deleted
            return false
        }
        return true
    }

    fun pruneMissingCachedRoms(context: Context): List<RomEntry> {
        if (!::prefs.isInitialized) return emptyList()
        val cached = getCachedRoms()
        val meta = getSgwInstalledMeta()
        val existingRoms = cached.filter { entry ->
            if (!isUriSourceAvailable(context, entry.uriString)) {
                true
            } else {
                doesRomExistOnDisk(context, entry.uriString)
            }
        }
        if (existingRoms.size != cached.size) {
            saveCachedRoms(existingRoms)
        }
        val existingUris = existingRoms.mapTo(HashSet(existingRoms.size)) { it.uriString }
        val staleMetaKeys = meta.keys.filter { key ->
            key !in existingUris && isUriSourceAvailable(context, key) && !doesRomExistOnDisk(context, key)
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
        if (!::prefs.isInitialized) return emptyList()
        synchronized(cheatsLock) {
            val storeFile = cheatsStoreFile(romKey)
            if (storeFile != null && storeFile.isFile) {
                return runCatching { json.decodeFromString<List<CheatItem>>(storeFile.readText()) }.getOrDefault(emptyList())
            }
            val legacyKey = "cheats_$romKey"
            val legacyRaw = prefs.getString(legacyKey, null) ?: return emptyList()
            val parsed = runCatching { json.decodeFromString<List<CheatItem>>(legacyRaw) }.getOrDefault(emptyList())
            if (storeFile != null) {
                if (parsed.isNotEmpty()) {
                    runCatching { writeFileAtomically(storeFile, json.encodeToString(parsed)) }
                }
                prefs.edit().remove(legacyKey).apply()
            }
            return parsed
        }
    }

    fun saveCheatsForRom(romKey: String, cheats: List<CheatItem>) {
        if (!::prefs.isInitialized) return
        synchronized(cheatsLock) {
            val storeFile = cheatsStoreFile(romKey)
            if (storeFile != null) {
                runCatching { writeFileAtomically(storeFile, json.encodeToString(cheats)) }
                val legacyKey = "cheats_$romKey"
                if (prefs.contains(legacyKey)) {
                    prefs.edit().remove(legacyKey).apply()
                }
            } else {
                prefs.edit().putString("cheats_$romKey", json.encodeToString(cheats)).apply()
            }
        }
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

    private fun loadPauseTileOrder(context: Context): List<String> {
        val raw = context.getSharedPreferences("storm_snes_ui_prefs", Context.MODE_PRIVATE)
            .getString("pause_tile_order", "") ?: ""
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun getPauseTileOrder(): List<String> {
        if (::appCtxRef.isInitialized && pauseTileOrderState.value.isEmpty()) {
            val loaded = loadPauseTileOrder(appCtxRef)
            if (loaded.isNotEmpty()) pauseTileOrderState.value = loaded
        }
        return pauseTileOrderState.value
    }

    fun setPauseTileOrder(order: List<String>) {
        val copy = order.map { it.trim() }.filter { it.isNotEmpty() }
        pauseTileOrderState.value = copy
        if (::appCtxRef.isInitialized) {
            val edit = appCtxRef.getSharedPreferences("storm_snes_ui_prefs", Context.MODE_PRIVATE).edit()
            if (copy.isEmpty()) edit.remove("pause_tile_order")
            else edit.putString("pause_tile_order", copy.joinToString(","))
            edit.apply()
        }
    }

    // --- Pause Menu Tile Customization (STORM DS parity) ---
    fun getHiddenPauseTiles(): Set<String> =
        if (::prefs.isInitialized) (prefs.getStringSet("pause_menu_hidden_tiles", emptySet())?.toSet() ?: emptySet())
        else hiddenPauseTilesState.value

    fun setHiddenPauseTiles(keys: Set<String>) {
        val copy = keys.toSet()
        hiddenPauseTilesState.value = copy
        if (::prefs.isInitialized) {
            prefs.edit().putStringSet("pause_menu_hidden_tiles", HashSet(copy)).apply()
        }
    }

    fun getActiveQuickSlot(): Int =
        if (::prefs.isInitialized) prefs.getInt("active_quick_slot", 1).coerceIn(1, 10)
        else activeQuickSlotState.intValue

    fun setActiveQuickSlot(slot: Int) {
        val clamped = slot.coerceIn(1, 10)
        activeQuickSlotState.intValue = clamped
        if (::prefs.isInitialized) {
            prefs.edit().putInt("active_quick_slot", clamped).apply()
        }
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
        raRevisionState.intValue++
    }
    fun setRaProfileStats(points: Int, softcorePoints: Int, rank: Int, motto: String) {
        prefs.edit()
            .putInt("ra_points", points)
            .putInt("ra_softcore_points", softcorePoints)
            .putInt("ra_rank", rank)
            .putString("ra_motto", motto)
            .apply()
        raRevisionState.intValue++
    }
    fun setRaEnabled(v: Boolean) { prefs.edit().putBoolean("ra_enabled", v).apply(); raRevisionState.intValue++ }
    fun setRaHardcore(v: Boolean) {
        raHardcoreState.value = v
        prefs.edit().putBoolean("ra_hardcore", v).apply()
        raRevisionState.intValue++
    }
    fun setRaRichPresence(v: Boolean) { prefs.edit().putBoolean("ra_rich_presence", v).apply(); raRevisionState.intValue++ }
    fun setRaEncore(v: Boolean) { prefs.edit().putBoolean("ra_encore", v).apply(); raRevisionState.intValue++ }
    fun setRaUnofficial(v: Boolean) { prefs.edit().putBoolean("ra_unofficial", v).apply(); raRevisionState.intValue++ }
    fun setRaNotifications(v: Boolean) { prefs.edit().putBoolean("ra_notifications", v).apply(); raRevisionState.intValue++ }
    fun setRaOfflineSoftcore(v: Boolean) { prefs.edit().putBoolean("ra_offline_softcore", v).apply(); raRevisionState.intValue++ }
    fun setRaChallengeIndicators(v: Boolean) { prefs.edit().putBoolean("ra_challenge_indicators", v).apply(); raRevisionState.intValue++ }
    fun setRaProgressIndicators(v: Boolean) { prefs.edit().putBoolean("ra_progress_indicators", v).apply(); raRevisionState.intValue++ }
    fun setRaLeaderboardIndicators(v: Boolean) { prefs.edit().putBoolean("ra_leaderboard_indicators", v).apply(); raRevisionState.intValue++ }
    fun setLeaderboardPopupsEnabled(v: Boolean) { setRaLeaderboardIndicators(v) }
    fun setRaNotifPosition(v: String) { prefs.edit().putString("ra_notif_position", v).apply(); raRevisionState.intValue++ }
    fun setRaNotifStyle(v: String) { prefs.edit().putString("ra_notif_style", v).apply(); raRevisionState.intValue++ }
    fun setRaNotifSound(v: String) { prefs.edit().putString("ra_notif_sound", v).apply(); raRevisionState.intValue++ }

    fun getRaPendingQueueJson(): String {
        return try {
            prefs.getString("ra_pending_queue", "[]")?.takeIf { it.isNotBlank() } ?: "[]"
        } catch (_: ClassCastException) {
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
        if (sgwMetaLoaded) return _sgwInstalledMetaFlow.value
        synchronized(sgwMetaLock) {
            if (sgwMetaLoaded) return _sgwInstalledMetaFlow.value
            val storeFile = sgwMetaStoreFile()
            val map = if (storeFile != null && storeFile.isFile) {
                runCatching { json.decodeFromString<Map<String, SgwInstalledMeta>>(storeFile.readText()) }.getOrDefault(emptyMap())
            } else {
                val legacyRaw = prefs.getString("sgw_installed_meta_v1", null)
                val parsed = if (!legacyRaw.isNullOrBlank()) {
                    runCatching { json.decodeFromString<Map<String, SgwInstalledMeta>>(legacyRaw) }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                }
                if (storeFile != null && parsed.isNotEmpty()) {
                    runCatching { writeFileAtomically(storeFile, json.encodeToString(parsed)) }
                    prefs.edit().remove("sgw_installed_meta_v1").apply()
                } else if (legacyRaw != null) {
                    prefs.edit().remove("sgw_installed_meta_v1").apply()
                }
                parsed
            }
            _sgwInstalledMetaFlow.value = map
            sgwMetaLoaded = true
            return map
        }
    }

    fun putSgwInstalledMeta(meta: SgwInstalledMeta) {
        saveSgwInstalledMeta(meta)
    }

    fun saveSgwInstalledMeta(meta: SgwInstalledMeta) {
        if (!::prefs.isInitialized) return
        synchronized(sgwMetaLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            map[meta.uriString] = meta
            saveSgwInstalledMetaMapLocked(map)
        }
    }

    fun saveSgwInstalledMetaMap(map: Map<String, SgwInstalledMeta>) {
        if (!::prefs.isInitialized) return
        synchronized(sgwMetaLock) {
            saveSgwInstalledMetaMapLocked(map)
        }
    }

    private fun saveSgwInstalledMetaMapLocked(map: Map<String, SgwInstalledMeta>) {
        val copy = map.toMap()
        val storeFile = sgwMetaStoreFile()
        if (storeFile != null) {
            runCatching { writeFileAtomically(storeFile, json.encodeToString(copy)) }
            if (prefs.contains("sgw_installed_meta_v1")) {
                prefs.edit().remove("sgw_installed_meta_v1").apply()
            }
        } else {
            prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(copy)).apply()
        }
        sgwMetaLoaded = true
        _sgwInstalledMetaFlow.value = copy
    }

    fun removeSgwInstalledMeta(uriString: String) {
        if (!::prefs.isInitialized) return
        synchronized(sgwMetaLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            if (map.remove(uriString) != null) {
                saveSgwInstalledMetaMapLocked(map)
            }
        }
    }

    private fun loadInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        val raw = prefs.getString("installed_vulkan_drivers", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<InstalledVulkanDriver>>(raw) }
            .getOrDefault(emptyList())
            .filter { File(it.soPath).isFile }
    }

    fun getInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        if (!::prefs.isInitialized) return emptyList()
        return installedVulkanDriversState.value
    }

    fun saveInstalledVulkanDrivers(drivers: List<InstalledVulkanDriver>) {
        installedVulkanDriversState.value = drivers
        prefs.edit().putString("installed_vulkan_drivers", json.encodeToString(drivers)).commit()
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
