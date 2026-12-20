package com.stormsnes.emulator.model

import kotlinx.serialization.Serializable
import ru.stormgames.snes.NativeCore

enum class ConsoleSystem(
    val label: String,
    val fullName: String,
    val linkedGroup: String,
) {
    SNES("Super Nintendo Entertainment System", "Super Nintendo Entertainment System", "snes_family"),
    SFC("Super Famicom", "Super Famicom", "snes_family"),
    SATELLAVIEW("Nintendo Satellaview", "Nintendo Satellaview", "satellaview"),
    SUFAMI_TURBO("Bandai Sufami Turbo", "Bandai Sufami Turbo", "sufami_turbo"),
    NSS("Nintendo Super System", "Nintendo Super System", "nss"),
    MSU1("Super Nintendo Entertainment System (MSU-1)", "Super Nintendo Entertainment System (MSU-1)", "snes_msu1");

    fun matchesLinkedGroup(other: ConsoleSystem): Boolean =
        this == other || linkedGroup == other.linkedGroup

    companion object {
        fun fromPlatform(platform: Int): ConsoleSystem = when (platform) {
            NativeCore.PLATFORM_SFC -> SFC
            NativeCore.PLATFORM_SATELLAVIEW -> SATELLAVIEW
            NativeCore.PLATFORM_SUFAMI_TURBO -> SUFAMI_TURBO
            NativeCore.PLATFORM_NSS -> NSS
            NativeCore.PLATFORM_MSU1 -> MSU1
            else -> SNES
        }
    }
}

enum class RomFilter {
    ALL,
    FAVORITES,
    RECENTLY_PLAYED,
    UNPLAYED,
    HAS_SAVES,
    SNES,
    SFC,
    SATELLAVIEW,
    SUFAMI_TURBO,
    NSS,
    MSU1,
    RUS_TRANSLATIONS,
    RETRO_ACHIEVEMENTS;

    val targetSystem: ConsoleSystem?
        get() = when (this) {
            SNES -> ConsoleSystem.SNES
            SFC -> ConsoleSystem.SFC
            SATELLAVIEW -> ConsoleSystem.SATELLAVIEW
            SUFAMI_TURBO -> ConsoleSystem.SUFAMI_TURBO
            NSS -> ConsoleSystem.NSS
            MSU1 -> ConsoleSystem.MSU1
            else -> null
        }

    val linkedGroup: String?
        get() = targetSystem?.linkedGroup

    fun matchesPlatform(platform: Int): Boolean {
        val group = linkedGroup ?: return true
        return ConsoleSystem.fromPlatform(platform).linkedGroup == group
    }
}

enum class RomSortMode {
    TITLE,
    RECENT,
    PLATFORM,
    PLAY_TIME,
}

enum class RomViewMode {
    GRID,
    LIST,
}

enum class OverlayLayoutPreset(val key: String) {
    CLASSIC_HANDHELD("classic_handheld"),
    WIDE_GRIP("wide_grip"),
    COMPACT_MINIMAL("compact_minimal"),
    FLOATING_GLASS("floating_glass"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): OverlayLayoutPreset =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CLASSIC_HANDHELD
    }
}

enum class RightStickMapping(val key: String) {
    DPAD("dpad"),
    AB_LR("ab_lr"),
    TURBO_AB("turbo_ab"),
    HOTKEYS("hotkeys");

    companion object {
        fun fromKey(key: String?): RightStickMapping =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: AB_LR
    }
}

@Serializable
data class CustomControlPos(
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
)

@Serializable
data class OrientationControlsLayout(
    val dpadPos: CustomControlPos,
    val abPos: CustomControlPos,
    val btnAPos: CustomControlPos,
    val btnBPos: CustomControlPos,
    val btnXPos: CustomControlPos = CustomControlPos(0.810f, 0.700f, 1.0f),
    val btnYPos: CustomControlPos = CustomControlPos(0.710f, 0.775f, 1.0f),
    val selectPos: CustomControlPos,
    val startPos: CustomControlPos,
    val lPos: CustomControlPos,
    val rPos: CustomControlPos,
    val menuBtnPos: CustomControlPos,
    val rewindBtnPos: CustomControlPos,
    val fastForwardBtnPos: CustomControlPos,
    val quickSaveBtnPos: CustomControlPos,
    val quickLoadBtnPos: CustomControlPos,
    val screenshotBtnPos: CustomControlPos = CustomControlPos(0.91f, 0.048f, 1.0f),
    val translateBtnPos: CustomControlPos = CustomControlPos(0.50f, 0.56f, 1.0f),
    val specialBtnPos: CustomControlPos = CustomControlPos(0.50f, 0.64f, 1.0f),
    val nssCoinPos: CustomControlPos = CustomControlPos(0.50f, 0.73f, 1.0f),
    val nss1pPos: CustomControlPos = CustomControlPos(0.50f, 0.82f, 1.0f),
    val turboAPos: CustomControlPos = CustomControlPos(0.910f, 0.505f, 1.0f),
    val turboBPos: CustomControlPos = CustomControlPos(0.735f, 0.505f, 1.0f),
    val rightStickPos: CustomControlPos = CustomControlPos(0.640f, 0.840f, 1.0f),
) {
    companion object {
        fun defaultPortrait(system: ConsoleSystem = ConsoleSystem.SNES): OrientationControlsLayout {
            val qy = 0.048f
            val specialPos = when (system) {
                ConsoleSystem.NSS -> CustomControlPos(0.500f, 0.640f, 1.0f)
                else -> CustomControlPos(0.500f, 0.605f, 1.0f)
            }
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.185f, 0.775f, 1.0f),
                abPos = CustomControlPos(0.815f, 0.775f, 1.0f),
                btnAPos = CustomControlPos(0.905f, 0.775f, 1.0f),
                btnBPos = CustomControlPos(0.815f, 0.845f, 1.0f),
                btnXPos = CustomControlPos(0.815f, 0.705f, 1.0f),
                btnYPos = CustomControlPos(0.725f, 0.775f, 1.0f),
                selectPos = CustomControlPos(0.355f, 0.935f, 1.0f),
                startPos = CustomControlPos(0.645f, 0.935f, 1.0f),
                lPos = CustomControlPos(0.165f, 0.560f, 1.0f),
                rPos = CustomControlPos(0.835f, 0.560f, 1.0f),
                rewindBtnPos = CustomControlPos(0.090f, qy, 1.0f),
                fastForwardBtnPos = CustomControlPos(0.254f, qy, 1.0f),
                menuBtnPos = CustomControlPos(0.418f, qy, 1.0f),
                quickSaveBtnPos = CustomControlPos(0.582f, qy, 1.0f),
                quickLoadBtnPos = CustomControlPos(0.746f, qy, 1.0f),
                screenshotBtnPos = CustomControlPos(0.910f, qy, 1.0f),
                translateBtnPos = CustomControlPos(0.500f, 0.545f, 1.0f),
                specialBtnPos = specialPos,
                nssCoinPos = CustomControlPos(0.500f, 0.725f, 1.0f),
                nss1pPos = CustomControlPos(0.500f, 0.810f, 1.0f),
                turboAPos = CustomControlPos(0.905f, 0.620f, 1.0f),
                turboBPos = CustomControlPos(0.680f, 0.620f, 1.0f),
                rightStickPos = CustomControlPos(0.600f, 0.855f, 1.0f),
            )
        }

        fun defaultLandscape(system: ConsoleSystem = ConsoleSystem.SNES): OrientationControlsLayout {
            val specialPos = when (system) {
                ConsoleSystem.NSS -> CustomControlPos(0.195f, 0.445f, 1.0f)
                else -> CustomControlPos(0.195f, 0.445f, 1.0f)
            }
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.098f, 0.615f, 1.0f),
                abPos = CustomControlPos(0.895f, 0.625f, 1.0f),
                btnAPos = CustomControlPos(0.945f, 0.625f, 1.0f),
                btnBPos = CustomControlPos(0.895f, 0.725f, 1.0f),
                btnXPos = CustomControlPos(0.895f, 0.525f, 1.0f),
                btnYPos = CustomControlPos(0.845f, 0.625f, 1.0f),
                selectPos = CustomControlPos(0.095f, 0.915f, 1.0f),
                startPos = CustomControlPos(0.905f, 0.915f, 1.0f),
                lPos = CustomControlPos(0.095f, 0.300f, 1.0f),
                rPos = CustomControlPos(0.905f, 0.300f, 1.0f),
                menuBtnPos = CustomControlPos(0.046f, 0.100f, 1.0f),
                rewindBtnPos = CustomControlPos(0.105f, 0.100f, 1.0f),
                fastForwardBtnPos = CustomControlPos(0.164f, 0.100f, 1.0f),
                quickSaveBtnPos = CustomControlPos(0.836f, 0.100f, 1.0f),
                quickLoadBtnPos = CustomControlPos(0.895f, 0.100f, 1.0f),
                screenshotBtnPos = CustomControlPos(0.954f, 0.100f, 1.0f),
                translateBtnPos = CustomControlPos(0.220f, 0.800f, 1.0f),
                specialBtnPos = specialPos,
                nssCoinPos = CustomControlPos(0.195f, 0.635f, 1.0f),
                nss1pPos = CustomControlPos(0.195f, 0.785f, 1.0f),
                turboAPos = CustomControlPos(0.790f, 0.445f, 1.0f),
                turboBPos = CustomControlPos(0.790f, 0.625f, 1.0f),
                rightStickPos = CustomControlPos(0.760f, 0.820f, 1.0f),
            )
        }
    }
}

@Serializable
data class ScreenRectConfig(
    val useCustom: Boolean = false,
    val screenPreset: Int = 0,
    val hideSkinInFullscreen: Boolean = true,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.30f,
    val widthFraction: Float = 0.92f,
    val heightFraction: Float = 0.46f,
    val aspectMode: Int = 0, // 0=Original (8:7 PAR), 1=Integer, 2=Stretch, 3=CRT TV 4:3 DAR
    val rotationDeg: Int = 0,
)

val DEFAULT_HOTKEY_ORDER: List<String> = listOf(
    "MENU", "QUICK_SAVE", "QUICK_LOAD", "FAST_FORWARD",
    "REWIND", "SCREENSHOT", "STICK_TOGGLE", "SWAP_SIDES",
)

@Serializable
data class SystemOverlayProfile(
    val layoutVersion: Int = 10,
    val layoutPreset: String = OverlayLayoutPreset.CLASSIC_HANDHELD.key,
    val buttonStyle: String = "storm_neon",
    val customAccentColorHex: String = "",
    val stickStyle: String = "classic",
    val hotkeyStyle: String = "circle",
    val hotkeyDisplayMode: String = "docked",
    val hotkeyPlacement: String = "pinned_bar",
    val hotkeyOrder: List<String> = DEFAULT_HOTKEY_ORDER,
    val hotkeyScale: Float = 1.0f,
    val dpadStyle: String = "sculpted",
    val buttonIconOverrides: Map<String, String> = emptyMap(),
    val uiThemeKey: String = "",
    val shaderOverlay: Int = NativeCore.FILTER_NEAREST,
    val retroArchShaderPath: String = "",
    val bezelStyle: String = "none",
    val customBezelPath: String = "",
    val bezelDimmingPercent: Int = 100,
    val opacityPercent: Int = 78,
    val scalePercent: Int = 100,
    val hapticsEnabled: Boolean = true,
    val showDpad: Boolean = true,
    val showABButtons: Boolean = true,
    val showStartSelect: Boolean = true,
    val showShoulders: Boolean = true,
    val showQuickStrip: Boolean = true,
    val showMenuBtn: Boolean = true,
    val showRewindBtn: Boolean = true,
    val showFastForwardBtn: Boolean = true,
    val showQuickSaveBtn: Boolean = true,
    val showQuickLoadBtn: Boolean = true,
    val showScreenshotBtn: Boolean = true,
    val showTranslateBtn: Boolean = false,
    val showStickToggleBtn: Boolean = true,
    val showSwapSidesBtn: Boolean = true,
    val separateABButtons: Boolean = false,
    val abSpacingPercent: Int = 128,
    val useAnalogStick: Boolean = false,
    val leftControlMode: Int = 0, // 0=D-Pad, 1=Visible Stick, 2=Floating Invisible Stick
    val swapDpadAndStick: Boolean = false,
    val showRightStick: Boolean = false,
    val rightStickMapping: String = RightStickMapping.AB_LR.key,
    val showTurboButtons: Boolean = false,
    val portraitScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.30f, widthFraction = 0.94f, heightFraction = 0.43f, aspectMode = 0, rotationDeg = 0,
    ),
    val landscapeScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.50f, widthFraction = 1.0f, heightFraction = 1.0f, aspectMode = 0, rotationDeg = 0,
    ),
    val portraitControls: OrientationControlsLayout = OrientationControlsLayout.defaultPortrait(),
    val landscapeControls: OrientationControlsLayout = OrientationControlsLayout.defaultLandscape(),
) {
    fun effectiveHotkeyPlacement(): String = when {
        hotkeyPlacement.equals("minimal", ignoreCase = true) -> "minimal"
        hotkeyPlacement.equals("floating", ignoreCase = true) -> "floating"
        hotkeyDisplayMode.equals("floating", ignoreCase = true) &&
            hotkeyPlacement.equals("pinned_bar", ignoreCase = true) -> "floating"
        else -> "pinned_bar"
    }

    fun normalizedHotkeyOrder(): List<String> {
        val known = DEFAULT_HOTKEY_ORDER.toSet()
        val seen = LinkedHashSet<String>(DEFAULT_HOTKEY_ORDER.size)
        hotkeyOrder.forEach { raw ->
            val key = raw.trim().uppercase()
            if (key in known) seen.add(key)
        }
        DEFAULT_HOTKEY_ORDER.forEach { seen.add(it) }
        return seen.toList()
    }

    fun effectiveDpadStyle(): String = when (dpadStyle.trim().lowercase()) {
        "classic" -> "classic"
        else -> "sculpted"
    }

    fun effectiveLeftControlMode(): Int = when {
        leftControlMode in 0..2 -> if (leftControlMode == 0 && useAnalogStick) 1 else leftControlMode
        else -> if (useAnalogStick) 1 else 0
    }

    fun effectiveLeftControlMode(system: ConsoleSystem): Int {
        val m = effectiveLeftControlMode()
        return if (system == ConsoleSystem.NSS && m == 0) 1 else m
    }
}

@Serializable
data class CheatItem(
    val id: String,
    val name: String,
    val code: String,
    val enabled: Boolean = true,
)

private val YEAR_TAG_REGEX = Regex("""\s*[\(\[]\s*(?:19|20)\d{2}\b.*""")
private val BRACKET_TAG_REGEX = Regex("""\s*[\(\[].*""")

@Serializable
data class RomEntry(
    val uriString: String,
    val fileName: String,
    val internalTitle: String,
    val platform: Int,
    val gameCode: String,
    val region: String,
    val crc32: Long,
    val md5: String,
    val romSize: Long,
    val hwFlags: Int,
    val isFavorite: Boolean = false,
    val coreOverride: Int = -1,
    val softPatchUri: String = "",
    val customName: String = "",
    val lastPlayedEpochMs: Long = 0L,
    val totalPlaySeconds: Long = 0L,
    val isCloudSgw: Boolean = false,
    val sgwGameId: Int = 0,
    val sgwReleaseId: Int = 0,
    val sgwDownloadUrl: String = "",
    val sgwFallbackUrls: List<String> = emptyList(),
    val sgwCoverUrl: String? = null,
    val sgwIsStormTeam: Boolean = false,
    val sgwTranslator: String = "",
    val sgwVersion: String = "",
) {
    @kotlinx.serialization.Transient
    var cachedStorageKey: String? = null

    val consoleSystem: ConsoleSystem get() = ConsoleSystem.fromPlatform(platform)

    val platformLabel: String get() = ConsoleSystem.fromPlatform(platform).fullName

    val fileExtension: String get() {
        val ext = fileName.substringAfterLast('.', "").trim()
        return if (ext.isNotBlank() && ext.length <= 8) ".${ext.uppercase()}" else "-"
    }

    val displayTitle: String get() {
        ArcadeTitleResolver.resolveOrNull(fileName)?.let { return it }
        val base = fileName.substringBeforeLast('.').replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        return if (base.isNotBlank()) base else internalTitle.ifBlank { fileName.replace('_', ' ') }
    }

    val cleanTitleBeforeYear: String get() {
        val raw = displayTitle
        val yearMatch = YEAR_TAG_REGEX.find(raw)
        val cut = if (yearMatch != null) {
            raw.substring(0, yearMatch.range.first)
        } else {
            raw.replace(BRACKET_TAG_REGEX, "")
        }
        val trimmed = cut.trim().trimEnd('-', '_').trim()
        return trimmed.ifBlank { raw }
    }

    fun formattedTitle(useInternalTitle: Boolean): String =
        customName.trim().ifBlank {
            if (useInternalTitle && internalTitle.isNotBlank()) internalTitle else displayTitle
        }

    val hasSuperFx: Boolean get() = (hwFlags and NativeCore.HW_SUPERFX) != 0
    val hasSa1: Boolean get() = (hwFlags and NativeCore.HW_SA1) != 0
    val hasMsu1: Boolean get() = (hwFlags and NativeCore.HW_MSU1) != 0 || platform == NativeCore.PLATFORM_MSU1
    val hasBsx: Boolean get() = (hwFlags and NativeCore.HW_BSX) != 0
    val hasSufami: Boolean get() = (hwFlags and NativeCore.HW_SUFAMI) != 0
    val hasRtc: Boolean get() = (hwFlags and NativeCore.HW_RTC) != 0
}

@Serializable
data class SnesCoreConfig(
    val regionOverride: Int = NativeCore.REGION_AUTO,
    val overscanCrop: Boolean = true,
    val hiresBlend: Int = NativeCore.HIRES_BLEND_OFF,
    val superfxOverclockPct: Int = 100,
    val reduceSlowdown: Boolean = false,
    val colorCorrectionMode: Int = NativeCore.CC_DISABLED,
    val videoFilter: Int = NativeCore.FILTER_CRT_MASK,
    val aspectMode: Int = 0, // 0=Original (8:7 PAR), 1=Integer, 2=Stretch, 3=CRT TV 4:3 DAR
    val audioHighpassMode: Int = NativeCore.HIGHPASS_ACCURATE,
    val audioInterpMode: Int = NativeCore.INTERP_GAUSSIAN,
    val channelVolumes: List<Float> = listOf(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f),
    val masterVolume: Float = 1.0f,
    val msu1Volume: Float = 1.0f,
    val audioMuted: Boolean = false,
    val runAheadFrames: Int = 0,
    val rewindEnabled: Boolean = true,
    val rewindBufferMb: Int = 16,
    val rewindInterval: Int = 1,
    val bsxBiosPath: String = "",
    val sufamiBiosPath: String = "",
    val sufamiSlotBPath: String = "",
    val peripheralType: Int = 0,
    val nssDipMask: Int = 0,
    val dynamicRateControl: Boolean = true,
    val drcMaxSkew: Float = 0.005f,
    val fastForwardMultiplier: Float = 2.0f,
    val rewindSpeedMultiplier: Float = 1.0f,
    val rumbleEnabled: Boolean = true,
    val showBootSplash: Boolean = false,

    val showLibretroCovers: Boolean = true,
    val showRaCovers: Boolean = false,
    val showPlatformBadge: Boolean = false,
    val showRegionBadge: Boolean = true,
    val showHardwareBadges: Boolean = true,
    val showRaBadge: Boolean = true,
    val romDisplayNameMode: Int = 0,

    val graphicsBackend: Int = 1,
    val customVulkanDriverPath: String = "",
    val resolutionScale: Int = 1,
    val upscaleMode: Int = NativeCore.UPSCALE_NONE,
    val fsrSharpness: Int = 65,
    val fsrQualityMode: Int = 1,
    val frameGenerationEnabled: Boolean = false,
    val depth3dMode: Int = 0,
    val depth3dStrength: Int = 50,
    val cpuOverclockPct: Int = 100,
    val frameSkip: Int = 0,
    val optimizationProfile: Int = -1,
    val enableStormCompiler: Boolean = true,
    val stormCompilerMode: Int = NativeCore.COMPILER_AUTO,

    val appLanguage: String = "system",
    val appOrientation: String = "auto",
    val extendedPauseMenu: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val updateChannel: String = "stable",
    val updateSourcePref: String = "auto",
    val autoCheckGameUpdates: Boolean = true,
    val sgwDirectPlayEnabled: Boolean = false,

    val mpRoomName: String = "STORM SNES Room",
    val mpPort: Int = 54320,
    val mpLastHostIp: String = "192.168.1.2",

    val showFpsCounter: Boolean = false,
    val fpsCounterPosition: Int = 0,
    val muteAudioOnFastForward: Boolean = false,
    val audioLatencyMs: Int = 48,
    val autoSaveOnExit: Boolean = true,
    val autoLoadOnStart: Boolean = false,
    val periodicAutoSaveMin: Int = 0,
    val consoleSkinEnabled: Boolean = false,
    val autoSkinBezelOrientation: Boolean = false,
    val turboRateHz: Int = 15,
    val showTouchControls: Boolean = true,
    val hideTouchOnGamepad: Boolean = true,
    val keepHotkeysOnGamepad: Boolean = false,
    val fastForwardMode: String = FastForwardMode.TOGGLE.prefValue,
    val screenViewLocked: Boolean = false,
    val audioStereoPanorama: Int = 0,
    val tvCalibrationMode: String = "off",
    val tvCalibrationAsBackground: Boolean = false,
)

enum class FastForwardMode(val prefValue: String) {
    TOGGLE("toggle"),
    HOLD("hold");

    companion object {
        fun fromPrefValue(value: String?): FastForwardMode =
            entries.firstOrNull { it.prefValue.equals(value?.trim(), ignoreCase = true) } ?: TOGGLE
    }
}

enum class PhysicalAction(val defaultKeyCode: Int, val coreKeyMask: Int = 0, val isTurbo: Boolean = false) {
    UP(android.view.KeyEvent.KEYCODE_DPAD_UP, NativeCore.KEY_UP),
    DOWN(android.view.KeyEvent.KEYCODE_DPAD_DOWN, NativeCore.KEY_DOWN),
    LEFT(android.view.KeyEvent.KEYCODE_DPAD_LEFT, NativeCore.KEY_LEFT),
    RIGHT(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, NativeCore.KEY_RIGHT),
    A(android.view.KeyEvent.KEYCODE_BUTTON_B, NativeCore.KEY_A),
    B(android.view.KeyEvent.KEYCODE_BUTTON_A, NativeCore.KEY_B),
    X(android.view.KeyEvent.KEYCODE_BUTTON_Y, NativeCore.KEY_X),
    Y(android.view.KeyEvent.KEYCODE_BUTTON_X, NativeCore.KEY_Y),
    L(android.view.KeyEvent.KEYCODE_BUTTON_L1, NativeCore.KEY_L),
    R(android.view.KeyEvent.KEYCODE_BUTTON_R1, NativeCore.KEY_R),
    TURBO_A(0, NativeCore.KEY_A, isTurbo = true),
    TURBO_B(0, NativeCore.KEY_B, isTurbo = true),
    TURBO_X(0, NativeCore.KEY_X, isTurbo = true),
    TURBO_Y(0, NativeCore.KEY_Y, isTurbo = true),
    TURBO_L(0, NativeCore.KEY_L, isTurbo = true),
    TURBO_R(0, NativeCore.KEY_R, isTurbo = true),
    START(android.view.KeyEvent.KEYCODE_BUTTON_START, NativeCore.KEY_START),
    SELECT(android.view.KeyEvent.KEYCODE_BUTTON_SELECT, NativeCore.KEY_SELECT),
    COIN(0, NativeCore.KEY_COIN),
    START_1P(0, NativeCore.KEY_1P),
    INST(0, NativeCore.KEY_INST),
    FAST_FORWARD(android.view.KeyEvent.KEYCODE_BUTTON_R2),
    HOLD_FAST_FORWARD(0),
    REWIND(android.view.KeyEvent.KEYCODE_BUTTON_L2),
    SLOW_MOTION(0),
    FRAME_ADVANCE(0),
    QUICK_SAVE(0),
    QUICK_LOAD(0),
    SAVE_SLOT_PREV(0),
    SAVE_SLOT_NEXT(0),
    TAKE_SCREENSHOT(0),
    OPEN_MENU(0),
    PAUSE_TOGGLE(0),
    TOGGLE_SOFT_INPUT(0),
    SCREEN_VIEW_LOCK(0),
    LOCK_ROTATION(0),
    CYCLE_LAYOUT(0),
    RESET_ROM(0),
}
