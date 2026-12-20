package ru.stormgames.snes

data class RomInfo(
    val platform: Int,
    val title: String,
    val gameCode: String,
    val maker: String,
    val region: String,
    val crc32: Long,
    val md5: String,
    val romSize: Long,
    val hwFlags: Int,
    val activeCore: String,
) {
    val hasSuperFx: Boolean get() = (hwFlags and NativeCore.HW_SUPERFX) != 0
    val hasSa1: Boolean get() = (hwFlags and NativeCore.HW_SA1) != 0
    val hasCx4: Boolean get() = (hwFlags and NativeCore.HW_CX4) != 0
    val hasSdd1: Boolean get() = (hwFlags and NativeCore.HW_SDD1) != 0
    val hasSpc7110: Boolean get() = (hwFlags and NativeCore.HW_SPC7110) != 0
    val hasDsp: Boolean get() = (hwFlags and NativeCore.HW_DSP) != 0
    val hasObc1: Boolean get() = (hwFlags and NativeCore.HW_OBC1) != 0
    val hasBsx: Boolean get() = (hwFlags and NativeCore.HW_BSX) != 0
    val hasSufami: Boolean get() = (hwFlags and NativeCore.HW_SUFAMI) != 0
    val hasMsu1: Boolean get() = (hwFlags and NativeCore.HW_MSU1) != 0
    val hasRtc: Boolean get() = (hwFlags and NativeCore.HW_RTC) != 0
    val isHiRom: Boolean get() = (hwFlags and NativeCore.HW_HIROM) != 0
    val isPal: Boolean get() = (hwFlags and NativeCore.HW_PAL) != 0
}

object NativeCore {
    init {
        System.loadLibrary("storm_snes_core")
    }

    const val VERSION = "1.4.0"

    // Key bitmask (matches storm_snes_core.h)
    const val KEY_B = 1 shl 0
    const val KEY_Y = 1 shl 1
    const val KEY_SELECT = 1 shl 2
    const val KEY_START = 1 shl 3
    const val KEY_UP = 1 shl 4
    const val KEY_DOWN = 1 shl 5
    const val KEY_LEFT = 1 shl 6
    const val KEY_RIGHT = 1 shl 7
    const val KEY_A = 1 shl 8
    const val KEY_X = 1 shl 9
    const val KEY_L = 1 shl 10
    const val KEY_R = 1 shl 11
    const val KEY_COIN = 1 shl 12
    const val KEY_1P = 1 shl 13
    const val KEY_INST = 1 shl 14
    const val KEY_NSS_2P = 1 shl 15
    const val KEY_NSS_SERVICE = 1 shl 16
    const val KEY_NSS_COIN = KEY_COIN
    const val KEY_NSS_1P = KEY_1P
    const val KEY_NSS_INST = KEY_INST
    const val KEY_2P = KEY_NSS_2P
    const val KEY_SERVICE = KEY_NSS_SERVICE

    // Peripheral device modes (matches storm_snes_core.h)
    const val EXP_DEVICE_PAD = 0
    const val EXP_DEVICE_MOUSE = 1
    const val EXP_DEVICE_SUPERSCOPE = 2
    const val EXP_DEVICE_JUSTIFIER = 3
    const val EXP_DEVICE_MULTITAP = 4

    // 6 SNES-family Platform IDs
    const val PLATFORM_NONE = 0
    const val PLATFORM_SNES = 1
    const val PLATFORM_SFC = 2
    const val PLATFORM_SATELLAVIEW = 3
    const val PLATFORM_SUFAMI_TURBO = 4
    const val PLATFORM_NSS = 5
    const val PLATFORM_MSU1 = 6

    const val CORE_UNIFIED = 0

    // Video region override
    const val REGION_AUTO = 0
    const val REGION_NTSC = 1
    const val REGION_PAL = 2

    // Hi-Res 512px blend
    const val HIRES_BLEND_OFF = 0
    const val HIRES_BLEND_BLUR = 1
    const val HIRES_BLEND_MERGE = 2

    // Pixel formats
    const val PIXEL_FORMAT_RGBA8888 = 0
    const val PIXEL_FORMAT_BGRA8888 = 1

    // Color correction modes
    const val CC_DISABLED = 0
    const val CC_CRT_GAMMA = 1
    const val CC_MODERN_BALANCED = 2
    const val CC_MODERN_BOOST = 3
    const val CC_REDUCE_CONTRAST = 4
    const val CC_LOW_CONTRAST = 5
    const val CC_MODERN_ACCURATE = 6

    // Video filter / GLES3 display modes
    const val FILTER_NEAREST = 0
    const val FILTER_BILINEAR = 1
    const val FILTER_CRT_MASK = 2
    const val FILTER_RGB_SUBPIXEL = 3
    const val FILTER_XBRZ_LITE = 4
    const val FILTER_CRT_SCANLINES = 5
    const val FILTER_SHARP_BILINEAR = 6
    const val FILTER_FSR1 = 7
    const val FILTER_FSR3 = 8

    // Audio highpass & interp
    const val HIGHPASS_OFF = 0
    const val HIGHPASS_ACCURATE = 1
    const val HIGHPASS_REMOVE_DC = 2

    const val INTERP_NEAREST = 0
    const val INTERP_LINEAR = 1
    const val INTERP_GAUSSIAN = 2
    const val INTERP_HERMITE = 3
    const val INTERP_CUBIC = 4
    const val INTERP_SINC = 5

    // Hardware capability flags
    const val HW_SUPERFX = 1 shl 0
    const val HW_SA1 = 1 shl 1
    const val HW_CX4 = 1 shl 2
    const val HW_SDD1 = 1 shl 3
    const val HW_SPC7110 = 1 shl 4
    const val HW_DSP = 1 shl 5
    const val HW_OBC1 = 1 shl 6
    const val HW_BSX = 1 shl 7
    const val HW_SUFAMI = 1 shl 8
    const val HW_MSU1 = 1 shl 9
    const val HW_RTC = 1 shl 10
    const val HW_HIROM = 1 shl 11
    const val HW_PAL = 1 shl 12

    // Memory regions
    const val MEM_CART_ROM = 0
    const val MEM_CART_RAM = 1
    const val MEM_WRAM = 2
    const val MEM_VRAM = 3
    const val MEM_IRAM = 4
    const val MEM_OAM = 5
    const val MEM_CGRAM = 6
    const val MEM_APU_RAM = 7
    const val MEM_SYSTEM_BUS = 8

    fun parseRomInfo(raw: String?): RomInfo? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split('\t')
        if (parts.size < 10) return null
        return RomInfo(
            platform = parts[0].toIntOrNull() ?: PLATFORM_NONE,
            title = parts[1],
            gameCode = parts[2],
            maker = parts[3],
            region = parts[4],
            crc32 = parts[5].toLongOrNull() ?: 0L,
            md5 = parts[6],
            romSize = parts[7].toLongOrNull() ?: 0L,
            hwFlags = parts[8].toIntOrNull() ?: 0,
            activeCore = parts[9],
        )
    }

    fun inspectRomFile(path: String): RomInfo? = parseRomInfo(nativeInspectRomFile(path))
    fun inspectRomBuffer(data: ByteArray, virtualName: String): RomInfo? = parseRomInfo(nativeInspectRomBuffer(data, virtualName))
    fun getRomInfo(handle: Long): RomInfo? = parseRomInfo(nativeGetRomInfo(handle))

    @JvmStatic external fun nativeVersion(): String
    @JvmStatic external fun nativeCreate(): Long
    @JvmStatic external fun nativeDestroy(handle: Long)
    @JvmStatic external fun nativeReset(handle: Long)
    @JvmStatic external fun nativeLoadRomFile(handle: Long, path: String): Int
    @JvmStatic external fun nativeLoadRomBuffer(handle: Long, data: ByteArray, virtualName: String): Int
    @JvmStatic external fun nativeUnloadRom(handle: Long)
    @JvmStatic external fun nativeInspectRomFile(path: String): String?
    @JvmStatic external fun nativeInspectRomBuffer(data: ByteArray, virtualName: String): String?
    @JvmStatic external fun nativeGetRomInfo(handle: Long): String?
    @JvmStatic external fun nativeApplyPatchFile(handle: Long, patchPath: String): Int

    @JvmStatic external fun nativeSetConfig(
        handle: Long,
        regionOverride: Int,
        overscanCrop: Boolean,
        hiresBlend: Int,
        superfxOverclockPct: Int,
        reduceSlowdown: Boolean,
        colorCorrectionMode: Int,
        videoFilter: Int,
        audioHighpassMode: Int,
        audioInterpMode: Int,
        channelVolumes: FloatArray?,
        masterVolume: Float,
        msu1Volume: Float,
        runAheadFrames: Int,
        rewindEnabled: Boolean,
        rewindBufferMb: Int,
        rewindInterval: Int,
        dynamicRateControl: Boolean,
        drcMaxSkew: Float,
        bsxBiosPath: String?,
        sufamiBiosPath: String?,
        sufamiSlotBPath: String?,
    ): Int

    @JvmStatic external fun nativeSetKeys(handle: Long, mask: Int)
    @JvmStatic external fun nativeSetPortKeys(handle: Long, port: Int, mask: Int)
    @JvmStatic external fun nativeSetPlayerKeys(handle: Long, playerIndex: Int, mask: Int)
    @JvmStatic external fun nativeSetPeripheralDevice(handle: Long, device: Int)
    @JvmStatic external fun nativeSetPointerInput(handle: Long, normX: Float, normY: Float, buttonsMask: Int, offscreen: Boolean)
    @JvmStatic external fun nativeSetSufamiSlotB(handle: Long, slotBPath: String?): Int
    @JvmStatic external fun nativeNssGetState(handle: Long, outState4: IntArray?): Int
    @JvmStatic external fun nativeNssSetDip(handle: Long, dipMask: Int)
    @JvmStatic external fun nativeRunFrame(handle: Long): Int
    @JvmStatic external fun nativeSetFastForward(handle: Long, mult: Float)
    @JvmStatic external fun nativeGetVideoInfo(handle: Long, outWH: IntArray): Float
    @JvmStatic external fun nativeGetFrameDimensions(handle: Long, outWH: IntArray?): Int
    @JvmStatic external fun nativeCopyFrame(handle: Long, dstPixels: IntArray, dstStridePx: Int, pixelFormat: Int): Int
    @JvmStatic external fun nativeRewindStep(handle: Long): Int
    @JvmStatic external fun nativeRewindAvailableFrames(handle: Long): Int

    @JvmStatic external fun nativeSaveStateFile(handle: Long, path: String): Int
    @JvmStatic external fun nativeLoadStateFile(handle: Long, path: String): Int
    @JvmStatic external fun nativeSaveSramFile(handle: Long, path: String): Int
    @JvmStatic external fun nativeLoadSramFile(handle: Long, path: String): Int
    @JvmStatic external fun nativeIsSramDirty(handle: Long): Boolean

    @JvmStatic external fun nativeCheatsClear(handle: Long)
    @JvmStatic external fun nativeCheatAdd(handle: Long, name: String, code: String, enabled: Boolean): Int
    @JvmStatic external fun nativeReadMemory(handle: Long, region: Int, addr: Int, dst: ByteArray): Int
    @JvmStatic external fun nativeComputeRaHash(path: String, platform: Int): String?
    @JvmStatic external fun nativeComputeRaHashBuffer(data: ByteArray, platform: Int): String?

    @JvmStatic external fun nativeAudioStart(handle: Long): Boolean
    @JvmStatic external fun nativeAudioStop()
    @JvmStatic external fun nativeAudioPause(paused: Boolean)
    @JvmStatic external fun nativeSetAudioLatencyMs(handle: Long, latencyMs: Int)
    @JvmStatic external fun nativeSetAudioStereoPanorama(handle: Long, level: Int)
    @JvmStatic external fun nativeSetAudioConfig(
        handle: Long,
        highpassMode: Int,
        interpMode: Int,
        channelVolumes: FloatArray?,
        masterVolume: Float,
        msu1Volume: Float,
        dynamicRateControl: Boolean,
        drcMaxSkew: Float,
        targetSampleRate: Int,
        audioLatencyMs: Int,
    ): Int
    @JvmStatic external fun nativeSetChannelVolumes(handle: Long, vols: FloatArray)
    @JvmStatic external fun nativeSetMsu1Volume(handle: Long, volume: Float)
    @JvmStatic external fun nativeIsMsu1Active(handle: Long): Boolean
    @JvmStatic external fun nativeSetRewindActive(handle: Long, active: Boolean)
    @JvmStatic external fun nativeFlushRewindAudio(handle: Long)

    @JvmStatic external fun nativeGlesInit(shaderSource: String): Boolean
    @JvmStatic external fun nativeGlesResize(width: Int, height: Int)
    @JvmStatic external fun nativeGlesSetRotation(rotDeg: Int)
    @JvmStatic external fun nativeGlesRender(
        handle: Long,
        vpX: Int,
        vpY: Int,
        vpW: Int,
        vpH: Int,
        displayMode: Int,
        ghosting: Float,
        ccStrength: Float,
        isGrayscale: Boolean,
        integerScaling: Boolean,
    )
    @JvmStatic external fun nativeGlesDestroy()

    const val UPSCALE_NONE = 0
    const val UPSCALE_XBRZ = 1
    const val UPSCALE_SCALE_EPX = 2
    const val UPSCALE_MMPX = 3
    const val UPSCALE_LCD_HD = 4
    const val UPSCALE_CRT_HD = 5

    const val SEARCH_EQ = 0
    const val SEARCH_NEQ = 1
    const val SEARCH_GT = 2
    const val SEARCH_LT = 3
    const val SEARCH_CHANGED = 4
    const val SEARCH_UNCHANGED = 5
    const val SEARCH_INCREASED = 6
    const val SEARCH_DECREASED = 7

    @JvmStatic external fun nativeSetUpscale(handle: Long, scale: Int, mode: Int)
    @JvmStatic external fun nativeSetPerformance(handle: Long, cpuOverclockPct: Int, frameSkip: Int)
    @JvmStatic external fun nativeWriteMemory(handle: Long, region: Int, addr: Int, value: Int, sizeBytes: Int): Int
    @JvmStatic external fun nativeMemSearchReset(handle: Long, region: Int, valueSize: Int): Int
    @JvmStatic external fun nativeMemSearchFilter(handle: Long, cmpOp: Int, targetValue: Int): Int
    @JvmStatic external fun nativeMemSearchGetResults(handle: Long, outAddrs: IntArray, outVals: IntArray): Int

    @JvmStatic external fun nativeIsLibrashaderAvailable(): Boolean
    @JvmStatic external fun nativeGetLibrashaderStatus(): String
    @JvmStatic external fun nativeSetRetroArchShader(presetPath: String)

    @JvmStatic external fun nativeSetCacheDir(cacheDir: String)
    @JvmStatic external fun nativeClearShaderCache(): Int
    @JvmStatic external fun nativeRenderPostProcessPreview(
        srcPixels: IntArray,
        srcW: Int,
        srcH: Int,
        displayMode: Int,
        colorCorrectionMode: Int,
        dstPixels: IntArray,
        dstW: Int,
        dstH: Int,
    ): Int
    @JvmStatic external fun nativeRenderSlangPresetPreview(
        srcPixels: IntArray,
        srcW: Int,
        srcH: Int,
        presetPath: String,
        dstPixels: IntArray,
        dstW: Int,
        dstH: Int,
        colorCorrectionMode: Int,
    ): Boolean
    @JvmStatic external fun nativeReleaseSlangPreviewer()
    @JvmStatic external fun nativeSetEmulationThreadTuning(pinBigCores: Boolean, adpfEnabled: Boolean)

    @JvmStatic external fun nativeIsVulkanSupported(): Boolean
    @JvmStatic external fun nativeGetVulkanDeviceName(): String
    @JvmStatic external fun nativeVkInit(
        surface: android.view.Surface,
        customDriverPath: String,
        nativeLibDir: String = "",
        tmpDir: String = "",
    ): Boolean
    @JvmStatic external fun nativeVkResize(width: Int, height: Int)
    @JvmStatic external fun nativeVkRender(
        handle: Long,
        vpX: Int,
        vpY: Int,
        vpW: Int,
        vpH: Int,
        displayMode: Int,
        rotDeg: Int,
        ghosting: Float,
        ccStrength: Float,
        isGrayscale: Boolean,
        integerScaling: Boolean,
    ): Boolean
    @JvmStatic external fun nativeVkDestroy()

    const val CORE_BRAND_NAME = "STORM CORE"
    const val COMPILER_BRAND_NAME = "STORM COMPILER"

    const val OPT_LITE = 0
    const val OPT_BALANCED = 1
    const val OPT_PERFORMANCE = 2
    const val OPT_HIGH_ACCURACY = 3

    const val COMPILER_COMPATIBILITY = 0
    const val COMPILER_BALANCED = 1
    const val COMPILER_PERFORMANCE = 2
    const val COMPILER_ULTRA = 3
    const val COMPILER_AUTO = 4

    @JvmStatic external fun nativeSetOptimizationProfile(handle: Long, profile: Int)
    @JvmStatic external fun nativeSetCompilerConfig(handle: Long, enabled: Boolean, mode: Int)
    @JvmStatic external fun nativeGetCompilerStats(handle: Long): String

    // RetroAchievements Hardcore Compliance & Live rcheevos Runtime
    const val RA_CONSOLE_SNES = 3
    const val RA_EVT_ACH_TRIGGERED = 1
    const val RA_EVT_ACH_PRIMED = 2
    const val RA_EVT_ACH_UNPRIMED = 3
    const val RA_EVT_ACH_MEASURED = 4
    const val RA_EVT_LBOARD_STARTED = 5
    const val RA_EVT_LBOARD_UPDATED = 6
    const val RA_EVT_LBOARD_CANCELED = 7
    const val RA_EVT_LBOARD_TRIGGERED = 8
    const val RA_EVT_ACH_RESET = 9
    const val STORM_ERR_HARDCORE_BLOCKED = -10

    @JvmStatic external fun setHardcoreMode(ctx: Long, enabled: Boolean): Int
    @JvmStatic external fun isHardcoreMode(ctx: Long): Boolean
    @JvmStatic external fun raReset(ctx: Long)
    @JvmStatic external fun raClearAll(ctx: Long)
    @JvmStatic external fun raActivateAchievement(ctx: Long, id: Int, memAddr: String): Int
    @JvmStatic external fun raDeactivateAchievement(ctx: Long, id: Int)
    @JvmStatic external fun raActivateLeaderboard(ctx: Long, id: Int, memAddr: String, format: String): Int
    @JvmStatic external fun raDeactivateLeaderboard(ctx: Long, id: Int)
    @JvmStatic external fun raActivateRichPresence(ctx: Long, script: String): Int
    @JvmStatic external fun raPollEvent(ctx: Long): String?
    @JvmStatic external fun raGetRichPresence(ctx: Long): String
    @JvmStatic external fun raGetAchievementMeasured(ctx: Long, id: Int): LongArray?
    @JvmStatic external fun raGetAchievementState(ctx: Long, id: Int): Int
    @JvmStatic external fun raSerializeProgress(ctx: Long): ByteArray?
    @JvmStatic external fun raDeserializeProgress(ctx: Long, data: ByteArray): Int
    @JvmStatic external fun raBuildLoginRequest(username: String, password: String, apiToken: String): Array<String>?
    @JvmStatic external fun raBuildStartSessionRequest(username: String, apiToken: String, gameId: Int, gameHash: String, hardcore: Boolean): Array<String>?
    @JvmStatic external fun raBuildAwardRequest(username: String, apiToken: String, achievementId: Int, hardcore: Boolean, gameHash: String): Array<String>?
    @JvmStatic external fun raBuildLboardRequest(username: String, apiToken: String, lboardId: Int, score: Int, gameHash: String): Array<String>?
    @JvmStatic external fun raBuildPingRequest(username: String, apiToken: String, gameId: Int, richPresence: String, gameHash: String, hardcore: Boolean): Array<String>?
    @JvmStatic external fun raGetLoadedRomHash(ctx: Long): String?

    // FSR / Frame Gen / 3D Depth constants (FILTER_FSR1/FILTER_FSR3 defined above)
    const val FSR_QUALITY_NATIVE = 0
    const val FSR_QUALITY_SUPER_QUALITY = 1
    const val FSR_QUALITY_ULTRA = 1
    const val FSR_QUALITY_QUALITY = 2
    const val FSR_QUALITY_BALANCED = 3
    const val FSR_QUALITY_PERFORMANCE = 4
    const val FSR_QUALITY_ULTRA_PERFORMANCE = 5

    const val DEPTH_3D_OFF = 0
    const val DEPTH_3D_GYRO_PARALLAX = 1
    const val DEPTH_3D_ANAGLYPH = 2
    const val DEPTH_3D_SBS_XR = 3

    @JvmStatic external fun nativeGetVulkanInfo(): String
    @JvmStatic external fun nativeGetVulkanInfoWithDriver(customDriverPath: String, nativeLibDir: String, tmpDir: String): String
    @JvmStatic external fun nativeGetGlesVersion(): String
    @JvmStatic external fun nativeSetPostProcess(fsrMode: Int, rcasSharpness: Float, fsrQuality: Int, frameGenEnabled: Boolean)
    @JvmStatic external fun nativeSetFrameGenAlpha(alpha: Float)
    @JvmStatic external fun nativeSetDepth3d(mode: Int, strength: Float)
    @JvmStatic external fun nativeSetDepth3dTilt(tiltX: Float, tiltY: Float)

    // Step 1.3 Part B: Unified Netplay (Local / LAN / Internet / Local-over-Internet)
    const val NETPLAY_MODE_NONE = 0
    const val NETPLAY_MODE_LOCAL = 1
    const val NETPLAY_MODE_LAN_HOST = 2
    const val NETPLAY_MODE_LAN_CLIENT = 3
    const val NETPLAY_MODE_INTERNET_HOST = 4
    const val NETPLAY_MODE_INTERNET_CLIENT = 5
    const val NETPLAY_MODE_LOCAL_NET_HOST = 6
    const val NETPLAY_MODE_LOCAL_NET_CLIENT = 7

    @JvmStatic external fun nativeNetplayStartLocal(handle: Long, gameTitle: String): Int
    @JvmStatic external fun nativeNetplayStartLanHost(handle: Long, gameTitle: String, roomName: String, tcpPort: Int): Int
    @JvmStatic external fun nativeNetplayStartLanClient(handle: Long, hostIp: String, tcpPort: Int): Int
    @JvmStatic external fun nativeNetplayStartInternet(handle: Long, mode: Int, roomCode: String, playerSlot: Int, gameTitle: String): Int
    @JvmStatic external fun nativeNetplaySetRelayInfo(handle: Long, playerCount: Int, pingMs: Int): Int
    @JvmStatic external fun nativeNetplayDiscoverLan(timeoutMs: Int): Array<String>?
    @JvmStatic external fun nativeNetplayPushRelayPacket(handle: Long, frame: Int, channel: Int, playerSlot: Int, flags: Int, payload: ByteArray?): Int
    @JvmStatic external fun nativeNetplayGetStatus(handle: Long): String?
    @JvmStatic external fun nativeNetplaySendInput(handle: Long, frame: Int, playerSlot: Int, padMask: Int): Int
    @JvmStatic external fun nativeNetplayPollInput(handle: Long, outFrameSlotMask3: IntArray?): Int
    @JvmStatic external fun nativeNetplaySyncState(handle: Long): Int
    @JvmStatic external fun nativeNetplayStop(handle: Long)

    @Volatile var relayOutboundCallback: ((String, Int, Int, Int, Int, ByteArray) -> Unit)? = null

    @JvmStatic
    fun onNativeRelayOutboundPacket(
        roomCode: String,
        frame: Int,
        channel: Int,
        playerSlot: Int,
        flags: Int,
        payload: ByteArray?,
    ) {
        relayOutboundCallback?.invoke(roomCode, frame, channel, playerSlot, flags, payload ?: ByteArray(0))
    }

    data class NetplayStatusInfo(
        val mode: Int = NETPLAY_MODE_NONE,
        val active: Boolean = false,
        val connected: Boolean = false,
        val playerSlot: Int = 0,
        val playerCount: Int = 1,
        val pingMs: Int = 0,
        val txPackets: Long = 0L,
        val rxPackets: Long = 0L,
        val roomCode: String = "",
        val statusText: String = "",
    )

    data class NetplayLanRoomInfo(
        val hostIp: String,
        val port: Int,
        val roomName: String,
        val emulator: String,
        val gameTitle: String,
        val playerCount: Int,
    )

    fun parseNetplayStatus(raw: String?): NetplayStatusInfo {
        if (raw.isNullOrBlank()) return NetplayStatusInfo()
        val p = raw.split('|')
        if (p.size < 10) return NetplayStatusInfo(statusText = raw)
        return NetplayStatusInfo(
            mode = p[0].toIntOrNull() ?: NETPLAY_MODE_NONE,
            active = (p[1].toIntOrNull() ?: 0) != 0,
            connected = (p[2].toIntOrNull() ?: 0) != 0,
            playerSlot = p[3].toIntOrNull() ?: 0,
            playerCount = p[4].toIntOrNull() ?: 1,
            pingMs = p[5].toIntOrNull() ?: 0,
            txPackets = p[6].toLongOrNull() ?: 0L,
            rxPackets = p[7].toLongOrNull() ?: 0L,
            roomCode = p[8],
            statusText = p[9],
        )
    }

    fun parseNetplayLanRooms(arr: Array<String>?): List<NetplayLanRoomInfo> {
        if (arr == null || arr.isEmpty()) return emptyList()
        return arr.mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 6) return@mapNotNull null
            NetplayLanRoomInfo(
                hostIp = p[0],
                port = p[1].toIntOrNull() ?: 55435,
                roomName = p[2],
                emulator = p[3],
                gameTitle = p[4],
                playerCount = p[5].toIntOrNull() ?: 1,
            )
        }
    }
}
