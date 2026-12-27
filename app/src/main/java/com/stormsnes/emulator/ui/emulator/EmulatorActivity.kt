package com.stormsnes.emulator.ui.emulator

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.stormsnes.emulator.ui.common.isSoftwareKeyboardVisible
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.stormsnes.emulator.netplay.StormNetplayUiSync
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.BoxArtRepository
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.ShaderRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.GamepadAxisBinding
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.LocalIsTvMode
import com.stormsnes.emulator.ui.common.ProvideStormTvMode
import com.stormsnes.emulator.ui.common.StormFolderPickerLogic
import com.stormsnes.emulator.ui.common.StormTvMode
import com.stormsnes.emulator.ui.emulator.overlay.BezelCutoutSpec
import com.stormsnes.emulator.ui.emulator.overlay.LayoutEditorActivity
import com.stormsnes.emulator.ui.emulator.overlay.MinimalFpsOverlayBadge
import com.stormsnes.emulator.ui.emulator.overlay.PlayfieldLayoutSolver
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.VirtualGamepadOverlay
import com.stormsnes.emulator.ui.emulator.overlay.formatFastForwardSpeedBadge
import com.stormsnes.emulator.ui.emulator.overlay.formatRewindSpeedBadge
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.overlay.skinDimmingStateFor
import com.stormsnes.emulator.ui.emulator.overlay.skinStateFor
import com.stormsnes.emulator.ui.emulator.skin.BezelRepository
import com.stormsnes.emulator.ui.emulator.skin.ConsoleBezelOverlayView
import com.stormsnes.emulator.ui.emulator.skin.ConsoleSkinOverlayView
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle
import com.stormsnes.emulator.ui.settings.SettingsActivity
import com.stormsnes.emulator.ui.theme.AppOrientationManager
import com.stormsnes.emulator.utils.DirectoryPickerContract
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.StormWatermelonTheme
import com.stormsnes.emulator.ui.theme.Theme
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.stormgames.snes.NativeCore
import kotlin.math.roundToInt
class EmulatorActivity : AppCompatActivity(), SensorEventListener {
    companion object {
        const val EXTRA_ROM_JSON = "extra_rom_json"
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val activityScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, _ -> }
    )
    private lateinit var controller: EmulatorController
    private lateinit var surfaceHost: EmulatorSurfaceHost
    private lateinit var inputBridge: EmulatorInputBridge
    private lateinit var saveManager: EmulatorSaveStateManager
    private lateinit var netplayBridge: EmulatorNetplayBridge
    private lateinit var raBridge: EmulatorRaBridge
    private val modalState = EmulatorModalState()
    private val surfaceMountReadyState = mutableStateOf(false)
    private var activeFocusManager: FocusManager? = null
    private var prevGameplayRightMouseDown = false
    private val tvInputDispatcher = createEmulatorTvDispatcher(
        focusManagerProvider = { activeFocusManager },
        isGameplayPassthrough = { !::controller.isInitialized || (!controller.showPauseMenuState.value && !hasOpenModalOverlay()) },
        canToggleMenuClosed = { ::controller.isInitialized && controller.showPauseMenuState.value && !hasOpenModalOverlay() },
        onBack = { onBackPressedDispatcher.onBackPressed() },
        onCloseMenu = {
            inputBridge.rebuildFastInputCache()
            controller.setPaused(false, keepOverlayBitmap = modalState.showOverlayPicker.value)
        },
    )
    private fun hasOpenModalOverlay(): Boolean =
        modalState.hasOpenModalOverlay(if (::raBridge.isInitialized) raBridge else null)
    private fun handleSystemBackPressed() =
        modalState.handleSystemBackPressed(
            controller = if (::controller.isInitialized) controller else null,
            inputBridge = if (::inputBridge.isInitialized) inputBridge else null,
            raBridge = if (::raBridge.isInitialized) raBridge else null,
        )
    private val patchPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) saveManager.applySoftPatchFromUri(uri, keepOverlayBitmap = modalState.showOverlayPicker.value)
    }

    private val sufamiSlotBPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            DirectoryPickerContract.takePersistableUriPermissionSafe(contentResolver, uri)
            SnesPrefs.updateCoreConfig { it.copy(sufamiSlotBPath = uri.toString()) }
            controller.applyCoreConfig()
        }
    }

    private fun resolveCompilerMode(cfg: SnesCoreConfig): Int =
        if (cfg.enableStormCompiler) cfg.stormCompilerMode else NativeCore.COMPILER_COMPATIBILITY

    private fun setRewindHeldState(pressed: Boolean) =
        setEmulatorRewindActiveState(this, controller, raBridge, pressed)

    private fun toggleOrientationLock() = toggleEmulatorOrientationLock(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        SnesOverlayExtras.ensureInit(this)
        if (AppOrientationManager.isLocked()) AppOrientationManager.applyToActivity(this)
        AppThemeManager.applyEdgeToEdgeTheme(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AppThemeManager.applyImmersiveFullscreen(this)

        val rom = intent.getStringExtra(EXTRA_ROM_JSON)
            ?.let { runCatching { json.decodeFromString<RomEntry>(it) }.getOrNull() }
            ?: run {
                Toast.makeText(this, getString(R.string.toast_open_rom_fail), Toast.LENGTH_SHORT).show()
                finish()
                return
            }

        controller = EmulatorController(this, activityScope, ::resolveCompilerMode).apply {
            romEntry = rom; activeSystem = rom.consoleSystem; perGameOverrides = PerGameRuntimeOverrides.load(this@EmulatorActivity, rom)
        }
        netplayBridge = EmulatorNetplayBridge()
        surfaceHost = EmulatorSurfaceHost(this, activityScope, controller)
        raBridge = EmulatorRaBridge(this, activityScope, controller)
        saveManager = EmulatorSaveStateManager(this, controller)
        inputBridge = EmulatorInputBridge(this, activityScope, controller, ::setRewindHeldState, ::toggleOrientationLock) { GamepadAxisBinding.isAxis(it) }
        controller.attachSubsystems(this, surfaceHost, inputBridge, saveManager, netplayBridge, raBridge)

        inputBridge.registerDeviceListener()
        inputBridge.rebuildFastInputCache()
        surfaceHost.initBackend()
        surfaceMountReadyState.value = surfaceHost.useVulkanState.value

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleSystemBackPressed()
                }
            },
        )

        setContent {
            ProvideStormTvMode { EmulatorScreenContent(rom) }
        }
        controller.bootNativeCore(rom)
    }

    @Composable
    private fun EmulatorScreenContent(rom: RomEntry) {
        val activeSystem = controller.activeSystem
        val initOverlayForTheme = SnesPrefs.overlayStateFor(activeSystem).value
        val systemThemeOverride = remember(initOverlayForTheme.uiThemeKey) {
            initOverlayForTheme.uiThemeKey.takeIf { it.isNotBlank() }?.let { Theme.fromPreference(it) }
        }
        StormWatermelonTheme(themeOverride = systemThemeOverride) {
            val fm = LocalFocusManager.current
            SideEffect { activeFocusManager = fm }
            val isTv = LocalIsTvMode.current
            val skinKey = SnesPrefs.skinStateFor(activeSystem).value
            val skinDim = SnesPrefs.skinDimmingStateFor(activeSystem).intValue
            val perGameOv = remember(rom) { controller.perGameOverrides }
            val rawOverlayProfile = SnesPrefs.overlayStateFor(activeSystem).value; val rawCoreCfg = SnesPrefs.coreConfigState.value
            val overlayProfile = remember(rawOverlayProfile, perGameOv) { perGameOv.applyOverlay(rawOverlayProfile) }
            val coreCfg = remember(rawCoreCfg, perGameOv) { perGameOv.applyCoreConfig(rawCoreCfg) }

            LaunchedEffect(overlayProfile.retroArchShaderPath) {
                val playable = ShaderRepository.resolvePlayableSlangpPath(this@EmulatorActivity, overlayProfile.retroArchShaderPath)
                NativeCore.nativeSetRetroArchShader(playable)
                surfaceHost.requestVideoRender()
            }
            LaunchedEffect(overlayProfile.shaderOverlay, coreCfg.fsrSharpness, coreCfg.fsrQualityMode, coreCfg.frameGenerationEnabled) {
                surfaceHost.syncPostProcessConfig()
                surfaceHost.requestVideoRender()
            }
            LaunchedEffect(coreCfg.turboRateHz) { controller.turboRateHz = coreCfg.turboRateHz.coerceIn(5, 30) }

            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
                val hPx = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
                val isLandscape = wPx > hPx
                val effectiveAutoSkinEnabled = perGameOv.resolveEffectiveSkinEnabled(rawCoreCfg.consoleSkinEnabled, coreCfg.autoSkinBezelOrientation, isLandscape)
                val effectiveBezelStyle = perGameOv.resolveEffectiveBezelStyle(rawOverlayProfile.bezelStyle, coreCfg.autoSkinBezelOrientation, isLandscape)
                val skinId = remember(skinKey, activeSystem, effectiveAutoSkinEnabled) {
                    if (effectiveAutoSkinEnabled) SnesSkinId.fromKey(skinKey, activeSystem) else SnesSkinId.NONE
                }
                val effectiveOverlayProfile = remember(overlayProfile, effectiveBezelStyle) {
                    if (overlayProfile.bezelStyle == effectiveBezelStyle) overlayProfile else overlayProfile.copy(bezelStyle = effectiveBezelStyle)
                }
                val activeScreenCfg = if (isLandscape) effectiveOverlayProfile.landscapeScreen else effectiveOverlayProfile.portraitScreen

                LaunchedEffect(activeScreenCfg.rotationDeg) {
                    surfaceHost.activeRotationDeg = activeScreenCfg.rotationDeg
                    NativeCore.nativeGlesSetRotation(activeScreenCfg.rotationDeg)
                    surfaceHost.requestVideoRender()
                }

                val vpLayoutDir = LocalLayoutDirection.current
                val vpSafeInsets = WindowInsets.safeDrawing
                val safeL = vpSafeInsets.getLeft(density, vpLayoutDir).toFloat()
                val safeT = vpSafeInsets.getTop(density).toFloat()
                val safeR = vpSafeInsets.getRight(density, vpLayoutDir).toFloat()
                val safeB = vpSafeInsets.getBottom(density).toFloat()

                val activeBezelCutout by produceState<BezelCutoutSpec?>(null, effectiveBezelStyle, skinId) {
                    value = if (skinId == SnesSkinId.NONE && SystemBezelStyle.fromKey(effectiveBezelStyle) != SystemBezelStyle.NONE) {
                        withContext(Dispatchers.IO) { BezelRepository.getCutoutSpec(this@EmulatorActivity, effectiveBezelStyle) }
                    } else null
                }

                val playfieldLayout = remember(
                    wPx, hPx, activeSystem, skinId, coreCfg.aspectMode,
                    surfaceHost.videoWidthState.intValue, surfaceHost.videoHeightState.intValue,
                    activeScreenCfg, density.density, activeBezelCutout, safeL, safeT, safeR, safeB,
                ) {
                    PlayfieldLayoutSolver.solve(
                        containerW = wPx, containerH = hPx,
                        nativeW = surfaceHost.videoWidthState.intValue, nativeH = surfaceHost.videoHeightState.intValue,
                        skinId = skinId, aspectMode = coreCfg.aspectMode, customScreen = activeScreenCfg,
                        safeLeftPx = safeL, safeTopPx = safeT, safeRightPx = safeR, safeBottomPx = safeB,
                        densityPx = density.density, bezelCutout = activeBezelCutout,
                    )
                }
                val screenRect = playfieldLayout.gameRect
                SideEffect {
                    surfaceHost.updateSafeInsets(safeL, safeT, safeR, safeB)
                    surfaceHost.updateViewportFromRect(screenRect, hPx)
                }

                val pointerActive = SnesOverlayExtras.isPointerPeripheralActive()
                val pointerAimMode = SnesOverlayExtras.pointerAimModeState.value

                LaunchedEffect(inputBridge.pointerReticleState.value) {
                    if (inputBridge.pointerReticleState.value != null) {
                        delay(260L)
                        inputBridge.pointerReticleState.value = null
                        inputBridge.pointerReticleNormalizedState.value = null
                    }
                }

                @OptIn(ExperimentalComposeUiApi::class)
                val videoMod = if (pointerActive && pointerAimMode) {
                    Modifier.fillMaxSize().pointerInteropFilter { ev -> inputBridge.handlePointerTouch(ev, screenRect) }
                } else {
                    Modifier.fillMaxSize()
                }
                LaunchedEffect(surfaceMountReadyState.value) {
                    if (!surfaceMountReadyState.value) {
                        delay(1200L)
                        surfaceMountReadyState.value = true
                    }
                }
                val activeSurface = if (surfaceHost.useVulkanState.value) surfaceHost.vkView else surfaceHost.glView
                if (activeSurface != null && surfaceMountReadyState.value) {
                    key(surfaceHost.useVulkanState.value) {
                        AndroidView(factory = { activeSurface }, modifier = videoMod)
                    }
                }

                val isFullscreenMode = activeScreenCfg.screenPreset == 1 || activeScreenCfg.screenPreset == 2 ||
                    (activeScreenCfg.useCustom && activeScreenCfg.widthFraction >= 0.96f && activeScreenCfg.heightFraction >= 0.88f)
                val effectiveSkinId = if (isFullscreenMode && activeScreenCfg.hideSkinInFullscreen) SnesSkinId.NONE else skinId

                ConsoleSkinOverlayView(effectiveSkinId, screenRect, dimmingPercent = skinDim, modifier = Modifier.fillMaxSize())
                if (effectiveSkinId == SnesSkinId.NONE && SystemBezelStyle.fromKey(effectiveBezelStyle) != SystemBezelStyle.NONE &&
                    (!isFullscreenMode || !activeScreenCfg.hideSkinInFullscreen)
                ) {
                    ConsoleBezelOverlayView(activeSystem, effectiveOverlayProfile, screenRect, Modifier.fillMaxSize())
                }

                val hideGameplayForGamepad = coreCfg.hideTouchOnGamepad && (inputBridge.isGamepadConnectedState.value || isTv)
                val showOverlayRoot = (coreCfg.showTouchControls && (!hideGameplayForGamepad || coreCfg.keepHotkeysOnGamepad)) ||
                    pointerActive || activeSystem == ConsoleSystem.NSS ||
                    activeSystem == ConsoleSystem.SATELLAVIEW || activeSystem == ConsoleSystem.SUFAMI_TURBO

                AnimatedVisibility(visible = showOverlayRoot, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.fillMaxSize()) {
                    VirtualGamepadOverlay(
                        system = activeSystem,
                        profile = overlayProfile,
                        fastForwardActive = controller.fastForwardActiveState.value,
                        onKeyMaskChanged = { mask -> inputBridge.touchKeyMask.set(mask); inputBridge.pushCombinedKeys() },
                        onQuickSave = { saveManager.saveStateSlot(SnesPrefs.getActiveQuickSlot()) },
                        onQuickLoad = { saveManager.loadStateSlot(SnesPrefs.getActiveQuickSlot()) },
                        onToggleFastForward = {
                            setEmulatorFastForwardActiveState(this@EmulatorActivity, controller, !controller.fastForward.get())
                        },
                        onFastForwardActiveChanged = { enabled ->
                            setEmulatorFastForwardActiveState(this@EmulatorActivity, controller, enabled)
                        },
                        onRewindTap = { controller.performRewindStep() },
                        onOpenMenu = { controller.togglePauseMenu() },
                        onTakeScreenshot = { saveManager.captureScreenshot() },
                        onTurboMaskChanged = { inputBridge.touchTurboMask.set(it) },
                        hideGameplayControls = hideGameplayForGamepad || !coreCfg.showTouchControls,
                        playfieldLayout = playfieldLayout,
                        pointerActive = pointerActive,
                        pointerAimMode = pointerAimMode,
                        onTogglePointerAimMode = { SnesOverlayExtras.setPointerAimMode(this@EmulatorActivity, !pointerAimMode) },
                        onPointerReload = { inputBridge.triggerPointerOffscreenReload() },
                        pointerReticleNormalized = inputBridge.pointerReticleNormalizedState.value,
                        pointerFlashPulse = inputBridge.pointerFlashPulseState.longValue,
                        onNssKeyPulse = { keyBit -> inputBridge.pulseCoreKey(0, keyBit) },
                        onSpecialPulse = { inputBridge.pulseCoreKey(0, NativeCore.KEY_SELECT or NativeCore.KEY_START) },
                        isMsu1Active = controller.isMsu1ActiveState.value,
                        onShowToast = { controller.showToast(it) },
                        rewindActive = controller.rewindActiveState.value,
                        onRewindHoldChanged = ::setRewindHeldState,
                        fastForwardMultiplier = coreCfg.fastForwardMultiplier,
                        onFastForwardMultiplierChanged = { mult ->
                            controller.updateFastForwardMultiplier(mult)
                            val lbl = formatFastForwardSpeedBadge(mult, getString(R.string.ff_speed_unlimited))
                            controller.showToast(getString(R.string.toast_ff_speed_set_fmt, lbl))
                        },
                        rewindSpeedMultiplier = coreCfg.rewindSpeedMultiplier,
                        onRewindSpeedMultiplierChanged = { mult ->
                            SnesPrefs.updateCoreConfig { it.copy(rewindSpeedMultiplier = mult) }
                            controller.showToast(getString(R.string.toast_rewind_speed_set_fmt, formatRewindSpeedBadge(mult)))
                        },
                        skinId = effectiveSkinId,
                    )
                }

                if (coreCfg.showFpsCounter) {
                    MinimalFpsOverlayBadge(controller.fpsValueState, screenRect, wPx, safeT, safeR)
                }

                EmulatorToastsAndBannersHost(isLandscape, raBridge, controller.statusToastState.value)
                EmulatorPauseAndDialogs(rom)
            }
        }
    }

    @Composable
    private fun EmulatorPauseAndDialogs(rom: RomEntry) {
        val activeSystem = controller.activeSystem

        EmulatorWalkthroughHost(rom, raBridge, controller)
        if (controller.showPauseMenuState.value) {
            val coverPath = remember(rom) {
                BoxArtRepository.getCachedBoxArtPath(this@EmulatorActivity, rom, allowLibretro = true, allowRa = true)
            }
            LaunchedEffect(StormNetplayUiSync.statusVersion.intValue, modalState.showMultiplayer.value) { netplayBridge.refreshLinkStatus(controller.nativeHandle) }
            PauseMenuOverlay(
                rom = rom,
                system = activeSystem,
                boxArtPath = coverPath,
                sessionStartMs = controller.sessionStartMs,
                activeCoreName = controller.activeCoreLabelState.value.ifBlank { NativeCore.CORE_BRAND_NAME },
                activeBackendLabel = surfaceHost.activeBackendLabelState.value,
                fastForwardActive = controller.fastForwardActiveState.value,
                rewindAvailableFrames = saveManager.rewindFramesState.intValue,
                raSession = raBridge.raSessionState.value,
                raHardcoreActive = raBridge.raHardcoreActiveState.value,
                raRichPresence = raBridge.raRichPresenceState.value,
                raPrimedIds = raBridge.raPrimedMapState.value.keys,
                raMeasuredMap = raBridge.raMeasuredMapState.value,
                linkStatus = netplayBridge.linkStatusState.value,
                nativeHandle = controller.nativeHandle,
                isMsu1Active = controller.isMsu1ActiveState.value,
                onResume = { controller.setPaused(false, keepOverlayBitmap = modalState.showOverlayPicker.value) },
                onQuickSave = { saveManager.saveStateSlot(it) },
                onQuickLoad = { saveManager.loadStateSlot(it) },
                onSaveSlot = { saveManager.saveStateSlot(it) },
                onLoadSlot = { saveManager.loadStateSlot(it) },
                onDeleteSlot = { saveManager.deleteStateSlot(it) },
                onRewindStep = { controller.performRewindStep() },
                onToggleFastForward = { controller.applyFastForwardState(!controller.fastForward.get()) },
                onToggleHardcoreMode = { raBridge.requestRaModeSwitch(it) },
                onHardcoreBlocked = { controller.showToast(it) },
                onOpenSkinPicker = { modalState.showSkinPicker.value = true },
                onOpenOverlayPicker = { modalState.showOverlayPicker.value = true },
                onOpenLayoutEditor = {
                    startActivity(Intent(this@EmulatorActivity, LayoutEditorActivity::class.java).putExtra("system", activeSystem.name))
                },
                onOpenRamFinder = {
                    if (raBridge.raHardcoreActive.get()) controller.showToast(getString(R.string.ra_hardcore_blocked_ram_finder))
                    else modalState.showRamFinder.value = true
                },
                onOpenMultiplayer = { netplayBridge.refreshLinkStatus(controller.nativeHandle); modalState.showMultiplayer.value = true },
                onOpenRaAccount = { modalState.showRaAccount.value = true },
                onConfigApplied = { controller.applyCoreConfig() },
                onCheatsUpdated = { controller.applyCheats(it) },
                onApplySoftPatch = {
                    if (raBridge.raHardcoreActive.get()) controller.showToast(getString(R.string.ra_hardcore_blocked_patch))
                    else if (StormTvMode.isTv(this@EmulatorActivity)) modalState.showTvPatchPicker.value = true
                    else StormFolderPickerLogic.safeLaunchSaf(patchPickerLauncher, arrayOf("*/*")) { modalState.showTvPatchPicker.value = true }
                },
                onPickSufamiSlotB = {
                    if (StormTvMode.isTv(this@EmulatorActivity)) modalState.showTvSufamiPicker.value = true
                    else StormFolderPickerLogic.safeLaunchSaf(sufamiSlotBPickerLauncher, arrayOf("*/*")) { modalState.showTvSufamiPicker.value = true }
                },
                onTakeScreenshot = { saveManager.captureScreenshot() },
                onOpenSettings = { startActivity(Intent(this@EmulatorActivity, SettingsActivity::class.java).putExtra("in_game", true)) },
                onReset = { controller.resetRomLocked(); controller.setPaused(false) },
                onExit = { saveManager.flushSram(); finish() },
                liveFrameBitmap = saveManager.livePauseFrameState.value,
            )
        }
        EmulatorAuxiliaryDialogsHost(
            rom = rom, controller = controller, surfaceHost = surfaceHost,
            saveManager = saveManager, raBridge = raBridge,
            showMultiplayer = modalState.showMultiplayer.value,
            showSkinPicker = modalState.showSkinPicker.value,
            showOverlayPicker = modalState.showOverlayPicker.value,
            showRamFinder = modalState.showRamFinder.value,
            showRaAccount = modalState.showRaAccount.value,
            onDismissMultiplayer = { modalState.showMultiplayer.value = false; netplayBridge.refreshLinkStatus(controller.nativeHandle) },
            onDismissSkinPicker = { modalState.showSkinPicker.value = false },
            onDismissOverlayPicker = { modalState.showOverlayPicker.value = false },
            onDismissRamFinder = { modalState.showRamFinder.value = false },
            onDismissRaAccount = { modalState.showRaAccount.value = false },
        )
        EmulatorTvFilePickersHost(
            showPatchPicker = modalState.showTvPatchPicker.value,
            showSufamiSlotBPicker = modalState.showTvSufamiPicker.value,
            onSelectPatch = { uri -> saveManager.applySoftPatchFromUri(uri, keepOverlayBitmap = modalState.showOverlayPicker.value) },
            onSelectSufamiSlotB = { uri ->
                SnesPrefs.updateCoreConfig { it.copy(sufamiSlotBPath = uri.toString()) }
                controller.applyCoreConfig()
            },
            onDismissPatch = { modalState.showTvPatchPicker.value = false },
            onDismissSufamiSlotB = { modalState.showTvSufamiPicker.value = false },
        )
        BackHandler(enabled = hasOpenModalOverlay()) {
            modalState.dismissTopModalOverlay(if (::raBridge.isInitialized) raBridge else null)
        }
    }

    override fun onResume() {
        super.onResume()
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) AppOrientationManager.applyToActivity(this)
        AppThemeManager.applyImmersiveFullscreen(this)
        if (::inputBridge.isInitialized) inputBridge.rebuildFastInputCache()
        if (::controller.isInitialized) controller.onResume()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            if (!isSoftwareKeyboardVisible(window?.decorView)) AppThemeManager.applyImmersiveFullscreen(this)
            surfaceMountReadyState.value = true
        }
    }

    override fun onPause() { super.onPause(); if (::controller.isInitialized) controller.onPause() }
    override fun onStop() { super.onStop(); if (::controller.isInitialized) controller.onStop() }
    override fun onDestroy() {
        if (::controller.isInitialized) controller.onDestroy()
        activityScope.cancel()
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) { if (::controller.isInitialized) controller.onSensorChanged(event) }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    private fun isGameplayInputActive(): Boolean =
        ::controller.isInitialized && !controller.showPauseMenuState.value && !hasOpenModalOverlay()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView) && event.keyCode != KeyEvent.KEYCODE_BUTTON_B) {
            return super.dispatchKeyEvent(event)
        }
        if (isGameplayInputActive() && ::inputBridge.isInitialized && event.keyCode != KeyEvent.KEYCODE_BACK) {
            val handled = when (event.action) {
                KeyEvent.ACTION_DOWN -> inputBridge.onKeyDown(event.keyCode, event)
                KeyEvent.ACTION_UP -> inputBridge.onKeyUp(event.keyCode, event)
                else -> null
            }
            if (handled == true) return true
        }
        return tvInputDispatcher.dispatchKeyEvent(event) { super.dispatchKeyEvent(it) }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView)) {
            return super.dispatchGenericMotionEvent(event)
        }
        val activeGameplay = isGameplayInputActive()
        if (activeGameplay) {
            val pausedByMouse = handleGameplayAirMouseRightClick(
                event = event, prevRightDown = prevGameplayRightMouseDown, isMenuClosed = true,
                onUpdatePrevRightDown = { prevGameplayRightMouseDown = it },
                onTogglePauseMenu = { controller.togglePauseMenu() },
            )
            if (pausedByMouse) return true
            val isPadMotion = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
                (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            if (isPadMotion && ::inputBridge.isInitialized && inputBridge.onGenericMotionEvent(event)) {
                return true
            }
        }
        return tvInputDispatcher.dispatchGenericMotionEvent(event) { super.dispatchGenericMotionEvent(it) }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean =
        (if (::inputBridge.isInitialized) inputBridge.onKeyDown(keyCode, event) else null) ?: super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean =
        (if (::inputBridge.isInitialized) inputBridge.onKeyUp(keyCode, event) else null) ?: super.onKeyUp(keyCode, event)
    override fun onGenericMotionEvent(event: MotionEvent?): Boolean =
        (::inputBridge.isInitialized && inputBridge.onGenericMotionEvent(event)) || super.onGenericMotionEvent(event)
}
