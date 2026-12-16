package com.stormsnes.emulator.ui.emulator

import androidx.compose.runtime.mutableStateOf
import ru.stormgames.snes.NativeCore

/**
 * Bridges unified Netplay status, LAN discovery, relay push, and session lifecycle
 * between NativeCore and Pause/Multiplayer UI overlays without killing active sessions
 * when dialogs dismiss.
 */
internal class EmulatorNetplayBridge {
    val linkStatusState = mutableStateOf(LinkStatusInfo())

    @Volatile var activeNetplayMode: Int = NativeCore.NETPLAY_MODE_NONE
        private set

    @Volatile var activePlayerSlot: Int = 0
        private set

    @Volatile private var lastRefreshMs = 0L

    fun isRemoteNetplayActive(): Boolean =
        activeNetplayMode != NativeCore.NETPLAY_MODE_NONE && activeNetplayMode != NativeCore.NETPLAY_MODE_LOCAL

    fun refreshLinkStatus(nativeHandle: Long = 0L): LinkStatusInfo {
        val st = if (nativeHandle != 0L) {
            val raw = runCatching { NativeCore.nativeNetplayGetStatus(nativeHandle) }.getOrNull()
            val info = if (!raw.isNullOrBlank()) NativeCore.parseNetplayStatus(raw) else null
            if (info != null && info.active && info.mode != NativeCore.NETPLAY_MODE_NONE) {
                activeNetplayMode = info.mode
                activePlayerSlot = info.playerSlot
                LinkStatusInfo(
                    active = true,
                    mode = info.mode,
                    connected = info.connected,
                    playerId = info.playerSlot,
                    playerCount = info.playerCount.coerceAtLeast(1),
                    pingMs = info.pingMs,
                    roomName = info.roomCode,
                    statusText = info.statusText,
                )
            } else {
                activeNetplayMode = NativeCore.NETPLAY_MODE_NONE
                activePlayerSlot = 0
                LinkStatusInfo()
            }
        } else {
            activeNetplayMode = NativeCore.NETPLAY_MODE_NONE
            activePlayerSlot = 0
            LinkStatusInfo()
        }
        linkStatusState.value = st
        return st
    }

    fun refreshStatusThrottled(nativeHandle: Long) {
        if (nativeHandle == 0L) return
        val now = System.currentTimeMillis()
        if (now - lastRefreshMs < 800L) return
        lastRefreshMs = now
        refreshLinkStatus(nativeHandle)
    }

    fun discoverLanRooms(timeoutMs: Int = 600): List<NativeCore.NetplayLanRoomInfo> {
        val raw = runCatching { NativeCore.nativeNetplayDiscoverLan(timeoutMs) }.getOrNull()
        return NativeCore.parseNetplayLanRooms(raw)
    }

    fun startLocalHost(nativeHandle: Long, gameTitle: String): Int {
        if (nativeHandle == 0L) return -1
        return runCatching { NativeCore.nativeNetplayStartLocal(nativeHandle, gameTitle) }.getOrDefault(-1).also {
            refreshLinkStatus(nativeHandle)
        }
    }

    fun startLanHost(nativeHandle: Long, gameTitle: String, roomName: String, tcpPort: Int): Int {
        if (nativeHandle == 0L) return -1
        return runCatching {
            NativeCore.nativeNetplayStartLanHost(nativeHandle, gameTitle, roomName, tcpPort)
        }.getOrDefault(-1).also {
            refreshLinkStatus(nativeHandle)
        }
    }

    fun joinLanRoom(nativeHandle: Long, hostIp: String, tcpPort: Int): Int {
        if (nativeHandle == 0L) return -1
        return runCatching {
            NativeCore.nativeNetplayStartLanClient(nativeHandle, hostIp, tcpPort)
        }.getOrDefault(-1).also {
            refreshLinkStatus(nativeHandle)
        }
    }

    fun startInternetSession(
        nativeHandle: Long,
        mode: Int,
        roomCode: String,
        playerSlot: Int,
        gameTitle: String,
    ): Int {
        if (nativeHandle == 0L) return -1
        return runCatching {
            NativeCore.nativeNetplayStartInternet(nativeHandle, mode, roomCode, playerSlot, gameTitle)
        }.getOrDefault(-1).also {
            refreshLinkStatus(nativeHandle)
        }
    }

    fun pushRelayPacket(
        nativeHandle: Long,
        frame: Int,
        channel: Int,
        playerSlot: Int,
        flags: Int,
        payload: ByteArray?,
    ): Int {
        if (nativeHandle == 0L) return -1
        return runCatching {
            NativeCore.nativeNetplayPushRelayPacket(nativeHandle, frame, channel, playerSlot, flags, payload)
        }.getOrDefault(-1)
    }

    fun stopNetplay(nativeHandle: Long) {
        if (nativeHandle != 0L) {
            runCatching { NativeCore.nativeNetplayStop(nativeHandle) }
        }
        activeNetplayMode = NativeCore.NETPLAY_MODE_NONE
        activePlayerSlot = 0
        linkStatusState.value = LinkStatusInfo()
    }

    fun resetState() {
        activeNetplayMode = NativeCore.NETPLAY_MODE_NONE
        activePlayerSlot = 0
        linkStatusState.value = LinkStatusInfo()
    }
}
