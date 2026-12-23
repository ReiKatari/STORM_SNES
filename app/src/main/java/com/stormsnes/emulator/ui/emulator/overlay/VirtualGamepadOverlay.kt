package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.emulator.skin.Skin3DRepository
import com.stormsnes.emulator.ui.emulator.skin.Skin3DTouchAlignmentMapper
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import ru.stormgames.snes.NativeCore

@Composable
fun VirtualGamepadOverlay(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    fastForwardActive: Boolean,
    onKeyMaskChanged: (Int) -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onToggleFastForward: () -> Unit,
    onRewindTap: () -> Unit,
    onOpenMenu: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onTurboMaskChanged: (Int) -> Unit = {},
    hideGameplayControls: Boolean = false,
    playfieldLayout: PlayfieldLayout? = null,
    pointerActive: Boolean = false,
    pointerAimMode: Boolean = true,
    onTogglePointerAimMode: (() -> Unit)? = null,
    onPointerReload: (() -> Unit)? = null,
    pointerReticleNormalized: Offset? = null,
    pointerFlashPulse: Long = 0L,
    onNssKeyPulse: ((Int) -> Unit)? = null,
    onSpecialPulse: (() -> Unit)? = null,
    isMsu1Active: Boolean = false,
    onShowToast: ((String) -> Unit)? = null,
    rewindActive: Boolean = false,
    onRewindHoldChanged: (Boolean) -> Unit = {},
    fastForwardMultiplier: Float = 2.0f,
    onFastForwardMultiplierChanged: (Float) -> Unit = {},
    rewindSpeedMultiplier: Float = 1.0f,
    onRewindSpeedMultiplierChanged: (Float) -> Unit = {},
    onFastForwardActiveChanged: (Boolean) -> Unit = { _ -> onToggleFastForward() },
    skinId: SnesSkinId = SnesSkinId.NONE,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val safeInsets = WindowInsets.safeDrawing
    val vibrator = remember(context) { resolveVibrator(context) }
    val touchState = rememberGamepadTouchState()
    LaunchedEffect(Unit) { SnesOverlayExtras.ensureInit(context) }

    val style = remember(profile.buttonStyle, profile.customAccentColorHex) {
        OverlayCustomizationKit.applyAccentTint(ButtonThemeManager.resolve(profile.buttonStyle), profile.customAccentColorHex)
    }
    val meta = remember(system, profile) { resolvePlatformLayoutMeta(system, profile) }
    val alpha = (profile.opacityPercent.coerceIn(15, 100) / 100f)
    val dpadStyle = SnesOverlayExtras.dpadStyleState(system).value
    val isSnesNaStyle = system == ConsoleSystem.SNES || style.key == "snes_na_purple"

    val dockActions = remember(
        onOpenMenu, onRewindTap, onRewindHoldChanged, onToggleFastForward, onFastForwardActiveChanged, onQuickSave, onQuickLoad, onTakeScreenshot,
        onTogglePointerAimMode, onPointerReload, onNssKeyPulse, onSpecialPulse, onShowToast,
    ) {
        DockActionCallbacks(
            onOpenMenu = onOpenMenu, onRewindTap = onRewindTap, onRewindHoldChanged = onRewindHoldChanged,
            onToggleFastForward = onToggleFastForward, onFastForwardActiveChanged = onFastForwardActiveChanged,
            onQuickSave = onQuickSave, onQuickLoad = onQuickLoad, onTakeScreenshot = onTakeScreenshot,
            onTogglePointerAimMode = onTogglePointerAimMode, onPointerReload = onPointerReload,
            onNssKeyPulse = onNssKeyPulse, onSpecialPulse = onSpecialPulse, onShowToast = onShowToast,
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val safeL = safeInsets.getLeft(density, layoutDir).toFloat()
        val safeT = safeInsets.getTop(density).toFloat()
        val safeR = safeInsets.getRight(density, layoutDir).toFloat()
        val safeB = safeInsets.getBottom(density).toFloat()

        val effectiveLayout = playfieldLayout ?: remember(wPx, hPx, safeL, safeT, safeR, safeB, density.density) {
            PlayfieldLayoutSolver.solve(
                containerW = wPx.toInt(), containerH = hPx.toInt(), nativeW = 256, nativeH = 224,
                skinId = SnesSkinId.NONE, aspectMode = 0, customScreen = null,
                safeLeftPx = safeL, safeTopPx = safeT, safeRightPx = safeR, safeBottomPx = safeB, densityPx = density.density,
            )
        }
        val rawRects = remember(wPx, hPx, system, profile, safeL, safeT, safeR, safeB, density.density, effectiveLayout) {
            computeOverlayControlRects(wPx, hPx, system, profile, safeL, safeT, safeR, safeB, density.density, effectiveLayout)
        }
        val rects = remember(
            rawRects, context, skinId, system, effectiveLayout, wPx, hPx,
            profile.layoutPreset, profile.swapDpadAndStick, safeL, safeT, safeR, safeB,
        ) {
            alignSnesRectsWithSkin3D(
                context = context,
                rects = rawRects,
                system = system,
                skinId = skinId,
                preset = OverlayLayoutPreset.fromKey(profile.layoutPreset),
                isLandscape = effectiveLayout.isLandscape,
                containerW = wPx,
                containerH = hPx,
                swapDpadAndStick = profile.swapDpadAndStick,
                safeLeftPx = safeL,
                safeTopPx = safeT,
                safeRightPx = safeR,
                safeBottomPx = safeB,
                dockRect = effectiveLayout.dockBarRect,
            )
        }

        val dispatcherMod = Modifier.fillMaxSize().gamepadTouchDispatcher(
            state = touchState, rects = rects, profile = profile, meta = meta,
            effectiveLayout = effectiveLayout,
            hideGameplayControls = hideGameplayControls, vibrator = vibrator,
            onKeyMaskChanged = onKeyMaskChanged, onTurboMaskChanged = onTurboMaskChanged,
            onToggleFastForward = onToggleFastForward, onRewindTap = onRewindTap,
            onQuickSave = onQuickSave, onQuickLoad = onQuickLoad,
        )

        Box(modifier = dispatcherMod) {
            if (!hideGameplayControls) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (profile.showDpad) {
                        val leftMode = profile.effectiveLeftControlMode(system)
                        if (leftMode == 1 || (meta.isArcadeSystem && leftMode != 2)) {
                            ModernAnalogStick(
                                center = rects.dpadCenter, radius = rects.dpadRadius,
                                stickDxProvider = touchState.stickDxProvider, stickDyProvider = touchState.stickDyProvider,
                                style = style, touchMaskProvider = touchState.touchMaskProvider,
                                stickStyle = profile.stickStyle, isArcadeLever = meta.isArcadeSystem,
                            )
                        } else if (leftMode == 2) {
                            val origin = touchState.floatingStickOrigin
                            if (touchState.stickPointerId != -1 && origin != null) {
                                FloatingInvisibleAnalogStick(
                                    origin = origin,
                                    radius = rects.dpadRadius,
                                    stickDxProvider = touchState.stickDxProvider,
                                    stickDyProvider = touchState.stickDyProvider,
                                    style = style,
                                )
                            }
                        } else {
                            Modern3DDpad(
                                center = rects.dpadCenter, radius = rects.dpadRadius, style = style,
                                touchMaskProvider = touchState.touchMaskProvider, dpadStyle = dpadStyle,
                            )
                        }
                    }

                    if (profile.showRightStick) {
                        val rStickBadge = when (meta.rightStickMapping) {
                            RightStickMapping.DPAD -> "D"
                            RightStickMapping.TURBO_AB -> "T"
                            RightStickMapping.HOTKEYS -> "H"
                            else -> "R"
                        }
                        ModernAnalogStick(
                            center = rects.rightStickCenter, radius = rects.rightStickRadius,
                            stickDxProvider = touchState.rightStickDxProvider, stickDyProvider = touchState.rightStickDyProvider,
                            style = style, touchMaskProvider = touchState.touchMaskProvider,
                            centerBadge = rStickBadge, stickStyle = profile.stickStyle, isArcadeLever = false,
                        )
                    }

                    if (profile.showABButtons) {
                        // SNES-069: SNES NA has concave X/Y + convex A/B; SFC/BSX/Sufami/NSS have 4 convex buttons + high-contrast dark label on Yellow B
                        SnesFaceCircleButton(
                            label = "A", center = rects.btnACenter, radius = rects.btnARadius,
                            topColor = style.btnATop, bottomColor = style.btnABottom, borderGlow = style.glow,
                            textColor = style.contrastLabelFor(style.btnATop), keyBit = NativeCore.KEY_A, concave = false,
                            touchMaskProvider = touchState.touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["A"]),
                        )
                        SnesFaceCircleButton(
                            label = "B", center = rects.btnBCenter, radius = rects.btnBRadius,
                            topColor = style.btnBTop, bottomColor = style.btnBBottom, borderGlow = style.glow,
                            textColor = style.contrastLabelFor(style.btnBTop), keyBit = NativeCore.KEY_B, concave = false,
                            touchMaskProvider = touchState.touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["B"]),
                        )
                        SnesFaceCircleButton(
                            label = "X", center = rects.btnXCenter, radius = rects.btnXRadius,
                            topColor = style.btnXTop, bottomColor = style.btnXBottom, borderGlow = style.glow,
                            textColor = style.contrastLabelFor(style.btnXTop), keyBit = NativeCore.KEY_X, concave = isSnesNaStyle,
                            touchMaskProvider = touchState.touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["X"]),
                        )
                        SnesFaceCircleButton(
                            label = "Y", center = rects.btnYCenter, radius = rects.btnYRadius,
                            topColor = style.btnYTop, bottomColor = style.btnYBottom, borderGlow = style.glow,
                            textColor = style.contrastLabelFor(style.btnYTop), keyBit = NativeCore.KEY_Y, concave = isSnesNaStyle,
                            touchMaskProvider = touchState.touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["Y"]),
                        )
                    }

                    if (profile.showTurboButtons) {
                        SnesFaceCircleButton("TA", rects.turboACenter, rects.turboARadius, style.btnATop, style.btnABottom, style.glow, style.contrastLabelFor(style.btnATop), NativeCore.KEY_A, concave = false, touchMaskProvider = touchState.turboMaskProvider)
                        SnesFaceCircleButton("TB", rects.turboBCenter, rects.turboBRadius, style.btnBTop, style.btnBBottom, style.glow, style.contrastLabelFor(style.btnBTop), NativeCore.KEY_B, concave = false, touchMaskProvider = touchState.turboMaskProvider)
                    }

                    if (meta.showSelectButton) {
                        PillButton("SELECT", rects.selectCenter, rects.selectW, rects.selectH, style.pillBg, style.dpadBorder, style.glow, style.labelColor, VIS_SELECT, touchState.visualControlMaskProvider)
                    }
                    if (meta.showStartButton) {
                        PillButton("START", rects.startCenter, rects.startW, rects.startH, style.pillBg, style.dpadBorder, style.glow, style.labelColor, VIS_START, touchState.visualControlMaskProvider)
                    }
                    if (meta.showPlatActions) {
                        val swapped = profile.swapDpadAndStick
                        ShoulderButton("L", isLeft = !swapped, rects.shoulderLCenter, rects.shoulderLW, rects.shoulderLH, style.shoulderTop, style.shoulderBottom, style.glow, style.labelColor, VIS_L, touchState.visualControlMaskProvider)
                        ShoulderButton("R", isLeft = swapped, rects.shoulderRCenter, rects.shoulderRW, rects.shoulderRH, style.shoulderTop, style.shoulderBottom, style.glow, style.labelColor, VIS_R, touchState.visualControlMaskProvider)
                    }
                    if (meta.showSpecialPill) {
                        PillButton("SPECIAL", rects.specialCenter, rects.specialW, rects.specialH, style.pillBg, style.dpadBorder, style.glow, style.labelColor, VIS_SPECIAL, touchState.visualControlMaskProvider)
                    }
                    if (meta.showNssPills) {
                        PillButton("COIN", rects.nssCoinCenter, rects.nssCoinW, rects.nssCoinH, style.pillBg, style.dpadBorder, style.glow, style.labelColor, VIS_COIN, touchState.visualControlMaskProvider)
                        PillButton("1P", rects.nss1pCenter, rects.nss1pW, rects.nss1pH, style.pillBg, style.dpadBorder, style.glow, style.labelColor, VIS_1P, touchState.visualControlMaskProvider)
                    }
                }
            }

            PointerReticleOverlay(
                pointerActive = pointerActive, pointerAimMode = pointerAimMode,
                reticleNormalized = pointerReticleNormalized, flashPulse = pointerFlashPulse,
                gameRect = effectiveLayout.gameRect, glow = style.glow,
            )

            GamepadHotkeysAndDockLayer(
                system = system, profile = profile, meta = meta, style = style, alpha = alpha,
                fastForwardActive = fastForwardActive, rewindActive = rewindActive,
                fastForwardMultiplier = fastForwardMultiplier, onFastForwardMultiplierChanged = onFastForwardMultiplierChanged,
                rewindSpeedMultiplier = rewindSpeedMultiplier, onRewindSpeedMultiplierChanged = onRewindSpeedMultiplierChanged,
                effectiveLayout = effectiveLayout, rects = rects,
                touchState = touchState, vibrator = vibrator,
                viewportW = wPx, viewportH = hPx, safeLeftPx = safeL, safeTopPx = safeT, safeRightPx = safeR, safeBottomPx = safeB,
                pointerActive = pointerActive, pointerAimMode = pointerAimMode, isMsu1Active = isMsu1Active,
                actions = dockActions,
            )
        }
    }
}

private fun alignSnesRectsWithSkin3D(
    context: android.content.Context,
    rects: ResolvedControlRects,
    system: ConsoleSystem,
    skinId: SnesSkinId,
    preset: OverlayLayoutPreset,
    isLandscape: Boolean,
    containerW: Float,
    containerH: Float,
    swapDpadAndStick: Boolean,
    safeLeftPx: Float,
    safeTopPx: Float,
    safeRightPx: Float,
    safeBottomPx: Float,
    dockRect: androidx.compose.ui.geometry.Rect,
): ResolvedControlRects {
    if (skinId == SnesSkinId.NONE || preset == OverlayLayoutPreset.CUSTOM) return rects
    val styleKey = Skin3DRepository.resolveStyleForSkin(skinId) ?: return rects
    val platKey = (skinId.system ?: system).name.lowercase()
    val regions = Skin3DTouchAlignmentMapper.resolveComposeRegions(
        context = context,
        skinAssetPathOrId = "${platKey}__${styleKey}",
        isLandscape = isLandscape,
        containerWidth = containerW,
        containerHeight = containerH,
    )
    if (regions.isEmpty()) return rects

    val minYFloor = if (!isLandscape && !dockRect.isEmpty) maxOf(safeTopPx, dockRect.bottom + 4f) else safeTopPx
    fun alignedCenter(key: String, halfW: Float, halfH: Float, fallback: Offset): Offset {
        val reg = regions[key] ?: return fallback
        val cxRaw = if (swapDpadAndStick) (containerW - reg.center.x) else reg.center.x
        val minX = safeLeftPx + halfW + 2f
        val maxX = (containerW - safeRightPx - halfW - 2f).coerceAtLeast(minX)
        val minY = minYFloor + halfH + 2f
        val maxY = (containerH - safeBottomPx - halfH - 2f).coerceAtLeast(minY)
        return Offset(cxRaw.coerceIn(minX, maxX), reg.center.y.coerceIn(minY, maxY))
    }

    return rects.copy(
        dpadCenter = alignedCenter("dpad", rects.dpadRadius, rects.dpadRadius, rects.dpadCenter),
        btnACenter = alignedCenter("a", rects.btnARadius, rects.btnARadius, rects.btnACenter),
        btnBCenter = alignedCenter("b", rects.btnBRadius, rects.btnBRadius, rects.btnBCenter),
        btnXCenter = alignedCenter("x", rects.btnXRadius, rects.btnXRadius, rects.btnXCenter),
        btnYCenter = alignedCenter("y", rects.btnYRadius, rects.btnYRadius, rects.btnYCenter),
        selectCenter = alignedCenter("select", rects.selectW * 0.5f, rects.selectH * 0.5f, rects.selectCenter),
        startCenter = alignedCenter("start", rects.startW * 0.5f, rects.startH * 0.5f, rects.startCenter),
        shoulderLCenter = alignedCenter("l", rects.shoulderLW * 0.5f, rects.shoulderLH * 0.5f, rects.shoulderLCenter),
        shoulderRCenter = alignedCenter("r", rects.shoulderRW * 0.5f, rects.shoulderRH * 0.5f, rects.shoulderRCenter),
    )
}
