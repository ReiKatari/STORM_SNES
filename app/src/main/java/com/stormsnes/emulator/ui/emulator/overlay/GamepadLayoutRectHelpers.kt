package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.ui.geometry.Offset
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.SystemOverlayProfile

internal enum class QuickActionId {
    REWIND,
    FAST_FORWARD,
    QUICK_SAVE,
    QUICK_LOAD,
    SCREENSHOT,
    MENU,
}

internal data class PlatformLayoutMeta(
    val isFloatingHotkeys: Boolean,
    val isArcadeSystem: Boolean,
    val showPlatActions: Boolean,
    val showSelectButton: Boolean,
    val showStartButton: Boolean,
    val showSpecialPill: Boolean,
    val showNssPills: Boolean,
    val rightStickMapping: RightStickMapping,
)

internal fun resolvePlatformLayoutMeta(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
): PlatformLayoutMeta {
    val isArcadeSystem = system == ConsoleSystem.NSS
    return PlatformLayoutMeta(
        isFloatingHotkeys = SnesOverlayExtras.effectiveHotkeyPlacement(system, profile) == "floating",
        isArcadeSystem = isArcadeSystem,
        showPlatActions = profile.showShoulders,
        showSelectButton = profile.showStartSelect,
        showStartButton = profile.showStartSelect,
        showSpecialPill = system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO,
        showNssPills = isArcadeSystem,
        rightStickMapping = RightStickMapping.fromKey(profile.rightStickMapping),
    )
}

data class ResolvedControlRects(
    val dpadCenter: Offset,
    val dpadRadius: Float,
    val rightStickCenter: Offset,
    val rightStickRadius: Float,
    val btnACenter: Offset,
    val btnARadius: Float,
    val btnBCenter: Offset,
    val btnBRadius: Float,
    val btnXCenter: Offset,
    val btnXRadius: Float,
    val btnYCenter: Offset,
    val btnYRadius: Float,
    val turboACenter: Offset,
    val turboARadius: Float,
    val turboBCenter: Offset,
    val turboBRadius: Float,
    val selectCenter: Offset,
    val selectW: Float,
    val selectH: Float,
    val startCenter: Offset,
    val startW: Float,
    val startH: Float,
    val shoulderLCenter: Offset,
    val shoulderLW: Float,
    val shoulderLH: Float,
    val shoulderRCenter: Offset,
    val shoulderRW: Float,
    val shoulderRH: Float,
    val specialCenter: Offset,
    val specialW: Float,
    val specialH: Float,
    val nssCoinCenter: Offset,
    val nssCoinW: Float,
    val nssCoinH: Float,
    val nss1pCenter: Offset,
    val nss1pW: Float,
    val nss1pH: Float,
    val translateCenter: Offset,
    val translateRadius: Float,
    val menuCenter: Offset,
    val menuRadius: Float,
    val rewindCenter: Offset,
    val rewindRadius: Float,
    val fastForwardCenter: Offset,
    val fastForwardRadius: Float,
    val quickSaveCenter: Offset,
    val quickSaveRadius: Float,
    val quickLoadCenter: Offset,
    val quickLoadRadius: Float,
    val screenshotCenter: Offset,
    val screenshotRadius: Float,
)

internal fun clampPointX(pt: Offset, halfW: Float, minBoundX: Float, maxBoundX: Float): Offset {
    val lo = minBoundX + halfW
    val hi = maxBoundX - halfW
    val clampedX = if (lo <= hi) pt.x.coerceIn(lo, hi) else (minBoundX + maxBoundX) * 0.5f
    return Offset(clampedX, pt.y)
}

internal fun ResolvedControlRects.mirroredHorizontally(axisSum: Float): ResolvedControlRects {
    fun m(pt: Offset): Offset = Offset(axisSum - pt.x, pt.y)
    return copy(
        dpadCenter = m(dpadCenter), rightStickCenter = m(rightStickCenter),
        btnACenter = m(btnACenter), btnBCenter = m(btnBCenter), btnXCenter = m(btnXCenter), btnYCenter = m(btnYCenter),
        turboACenter = m(turboACenter), turboBCenter = m(turboBCenter),
        selectCenter = m(selectCenter), startCenter = m(startCenter),
        shoulderLCenter = m(shoulderLCenter), shoulderRCenter = m(shoulderRCenter),
        specialCenter = m(specialCenter), nssCoinCenter = m(nssCoinCenter), nss1pCenter = m(nss1pCenter),
        translateCenter = m(translateCenter), menuCenter = m(menuCenter), rewindCenter = m(rewindCenter),
        fastForwardCenter = m(fastForwardCenter), quickSaveCenter = m(quickSaveCenter),
        quickLoadCenter = m(quickLoadCenter), screenshotCenter = m(screenshotCenter),
    )
}

internal fun ResolvedControlRects.clampedHorizontally(minBoundX: Float, maxBoundX: Float): ResolvedControlRects = copy(
    dpadCenter = clampPointX(dpadCenter, dpadRadius, minBoundX, maxBoundX),
    rightStickCenter = clampPointX(rightStickCenter, rightStickRadius, minBoundX, maxBoundX),
    btnACenter = clampPointX(btnACenter, btnARadius, minBoundX, maxBoundX),
    btnBCenter = clampPointX(btnBCenter, btnBRadius, minBoundX, maxBoundX),
    btnXCenter = clampPointX(btnXCenter, btnXRadius, minBoundX, maxBoundX),
    btnYCenter = clampPointX(btnYCenter, btnYRadius, minBoundX, maxBoundX),
    turboACenter = clampPointX(turboACenter, turboARadius, minBoundX, maxBoundX),
    turboBCenter = clampPointX(turboBCenter, turboBRadius, minBoundX, maxBoundX),
    selectCenter = clampPointX(selectCenter, selectW * 0.5f, minBoundX, maxBoundX),
    startCenter = clampPointX(startCenter, startW * 0.5f, minBoundX, maxBoundX),
    shoulderLCenter = clampPointX(shoulderLCenter, shoulderLW * 0.5f, minBoundX, maxBoundX),
    shoulderRCenter = clampPointX(shoulderRCenter, shoulderRW * 0.5f, minBoundX, maxBoundX),
    specialCenter = clampPointX(specialCenter, specialW * 0.5f, minBoundX, maxBoundX),
    nssCoinCenter = clampPointX(nssCoinCenter, nssCoinW * 0.5f, minBoundX, maxBoundX),
    nss1pCenter = clampPointX(nss1pCenter, nss1pW * 0.5f, minBoundX, maxBoundX),
    translateCenter = clampPointX(translateCenter, translateRadius, minBoundX, maxBoundX),
    menuCenter = clampPointX(menuCenter, menuRadius, minBoundX, maxBoundX),
    rewindCenter = clampPointX(rewindCenter, rewindRadius, minBoundX, maxBoundX),
    fastForwardCenter = clampPointX(fastForwardCenter, fastForwardRadius, minBoundX, maxBoundX),
    quickSaveCenter = clampPointX(quickSaveCenter, quickSaveRadius, minBoundX, maxBoundX),
    quickLoadCenter = clampPointX(quickLoadCenter, quickLoadRadius, minBoundX, maxBoundX),
    screenshotCenter = clampPointX(screenshotCenter, screenshotRadius, minBoundX, maxBoundX),
)
