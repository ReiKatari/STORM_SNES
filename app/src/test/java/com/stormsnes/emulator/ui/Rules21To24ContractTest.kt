package com.stormsnes.emulator.ui

import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.common.StormBackButtonBottomPadding
import com.stormsnes.emulator.ui.common.StormBackButtonIconSize
import com.stormsnes.emulator.ui.common.StormBackButtonLandscapeSize
import com.stormsnes.emulator.ui.common.StormBackButtonSize
import com.stormsnes.emulator.ui.common.StormBackButtonTopPadding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Rules21To24ContractTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "app/build.gradle.kts").isFile && File(dir, "core/CMakeLists.txt").isFile) {
                return dir
            }
            dir = dir.parentFile ?: return@repeat
        }
        return File("""F:\STORM SNES""")
    }

    @Test
    fun rule21CompactBackButtonAndLandscapeFullHeightMenus() {
        assertEquals(38, StormBackButtonLandscapeSize.value.toInt())
        assertEquals(42, StormBackButtonSize.value.toInt())
        assertTrue(StormBackButtonIconSize.value in 19f..20f)
        assertTrue(StormBackButtonTopPadding.value in 4f..6f)
        assertTrue(StormBackButtonBottomPadding.value in 4f..6f)

        val root = resolveRepoRoot()
        val dialogsKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/common/WatermelonDialogs.kt").readText(Charsets.UTF_8)
        assertTrue(dialogsKt.contains("isLandscape -> Modifier.fillMaxHeight()"))

        val pauseKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(pauseKt.contains("if (isLandscape) it.fillMaxHeight() else it"))
        assertFalse("PauseMenuOverlay must not cap landscape grid to 260.dp", pauseKt.contains("heightIn(max = if (isLandscape) 260.dp"))
    }

    @Test
    fun rule22NssArcadeTogglesOnly8WayLeverAndFloatingStickNeverDpad() {
        val zeroProfile = SystemOverlayProfile(leftControlMode = 0, useAnalogStick = false)
        assertEquals(1, zeroProfile.effectiveLeftControlMode(ConsoleSystem.NSS))
        assertEquals(0, zeroProfile.effectiveLeftControlMode(ConsoleSystem.SNES))

        val floatingProfile = SystemOverlayProfile(leftControlMode = 2, useAnalogStick = true)
        assertEquals(2, floatingProfile.effectiveLeftControlMode(ConsoleSystem.NSS))

        val root = resolveRepoRoot()
        val dockKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadDockBar.kt").readText(Charsets.UTF_8)
        assertFalse("GamepadDockBar must not hide STICK_TOGGLE on arcade", dockKt.contains("showStickToggle && !meta.isArcadeSystem"))
        assertTrue(dockKt.contains("if (meta.isArcadeSystem)"))

        val touchKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/GamepadTouchDispatcher.kt").readText(Charsets.UTF_8)
        assertFalse("GamepadTouchDispatcher must allow floating stick on NSS", touchKt.contains("leftMode == 2 && !m.isArcadeSystem"))

        val overlayTabsKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/OverlayPickerTabs.kt").readText(Charsets.UTF_8)
        assertTrue(overlayTabsKt.contains("overlay_left_mode_arcade_lever"))
        assertTrue(overlayTabsKt.contains("overlay_left_mode_arcade_floating"))
        assertTrue(overlayTabsKt.contains("if (!isArcade)"))
    }

    @Test
    fun rule23SinglePlayerTouchOverlayAndFull2PSupport() {
        val root = resolveRepoRoot()
        val hwTab = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/PauseMenuHardwareTab.kt").readText(Charsets.UTF_8)
        assertFalse("PauseMenuHardwareTab must not expose 1P/2P virtual touch toggle", hwTab.contains("ActiveVirtualPortCard"))

        val tabsKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/OverlayPickerTabs.kt").readText(Charsets.UTF_8)
        assertFalse("OverlayPickerTabs must not expose 1P/2P virtual touch toggle", tabsKt.contains("ActiveVirtualPortCard"))

        val overlayKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt").readText(Charsets.UTF_8)
        assertFalse("VirtualGamepadOverlay must not render 2P touch banner", overlayKt.contains("activeVirtualPortState"))

        val jniCpp = File(root, "core/jni/storm_snes_jni.cpp").readText(Charsets.UTF_8)
        assertTrue("storm_snes_jni.cpp must wire android_relay_send_cb", jniCpp.contains("android_relay_send_cb"))
        assertTrue("storm_snes_jni.cpp must expose nativeNetplaySetRelayInfo", jniCpp.contains("nativeNetplaySetRelayInfo"))

        val inputCpp = File(root, "core/src/storm_snes_input.cpp").readText(Charsets.UTF_8)
        assertTrue("storm_snes_input.cpp must keep local 2P independent", inputCpp.contains("if (np_st.mode == STORM_NETPLAY_MODE_LOCAL) return;"))

        val inputBridgeKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorInputBridge.kt").readText(Charsets.UTF_8)
        assertTrue(inputBridgeKt.contains("isRemoteNetplayActive()"))

        val winSession = File(root, "windows/src/StormSnes.Core/Engine/SnesEmulatorSession.cs").readText(Charsets.UTF_8)
        assertTrue(winSession.contains("isRemoteNetplay"))
        assertTrue(winSession.contains("storm_snes_set_player_keys(_ctx, 1, p2Mask)"))
    }

    @Test
    fun rule24AutoHideTouchOverlayDefaultTrueAndLiveListenerWired() {
        assertTrue("hideTouchOnGamepad must default to true", SnesCoreConfig().hideTouchOnGamepad)

        val root = resolveRepoRoot()
        val emuKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("inputBridge.registerDeviceListener()"))
        assertTrue(emuKt.contains("coreCfg.hideTouchOnGamepad && (inputBridge.isGamepadConnectedState.value || isTv)"))

        val tablesKt = File(root, "app/src/main/java/com/stormsnes/emulator/ui/emulator/EmulatorInputTables.kt").readText(Charsets.UTF_8)
        assertTrue(tablesKt.contains("isPhysicalGamepadDevice"))

        val winStore = File(root, "windows/src/StormSnes.Core/Configuration/SnesSettingsStore.cs").readText(Charsets.UTF_8)
        assertTrue(winStore.contains("public bool HideTouchOnGamepad { get; set; } = true;"))

        val winSessionView = File(root, "windows/src/StormSnes.UI/Views/Emulation/SingleScreenSessionView.cs").readText(Charsets.UTF_8)
        assertTrue(winSessionView.contains("settings.HideTouchOnGamepad"))
    }
}
