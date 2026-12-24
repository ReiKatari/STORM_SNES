package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.ui.geometry.Offset
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import kotlin.math.roundToInt

private data class LayoutMeasureEnv(
    val w: Float,
    val h: Float,
    val d: Float,
    val safeLeftPx: Float,
    val safeTopPx: Float,
    val safeRightPx: Float,
    val safeBottomPx: Float,
    val safeW: Float,
    val safeH: Float,
    val layout: PlayfieldLayout,
    val system: ConsoleSystem,
    val profile: SystemOverlayProfile,
    val preset: OverlayLayoutPreset,
    val isFloatingHotkeys: Boolean, val activeControls: OrientationControlsLayout,
    val baseScale: Float, val dpadR: Float, val rStickR: Float, val baseAbR: Float,
    val btnAR: Float, val btnBR: Float, val btnXR: Float, val btnYR: Float,
    val selectW: Float, val selectH: Float, val startW: Float, val startH: Float,
    val shLW: Float, val shLH: Float, val shRW: Float, val shRH: Float,
    val specialW: Float, val specialH: Float, val nssCoinW: Float, val nssCoinH: Float, val nss1pW: Float, val nss1pH: Float,
    val baseQBtnR: Float,
) {
    fun dpPx(v: Float): Float = v * d
    fun ctrlScale(s: Float): Float = s.coerceIn(0.60f, 1.60f)

    fun clampPos(pos: CustomControlPos, halfW: Float, halfH: Float = halfW): Offset {
        val minX = safeLeftPx + halfW + 6f
        val maxX = (w - safeRightPx - halfW - 6f).coerceAtLeast(minX)
        val minY = safeTopPx + halfH + 6f
        val maxY = (h - safeBottomPx - halfH - 6f).coerceAtLeast(minY)
        return Offset(
            (safeLeftPx + safeW * pos.xFraction).coerceIn(minX, maxX),
            (safeTopPx + safeH * pos.yFraction).coerceIn(minY, maxY),
        )
    }
}

fun computeOverlayControlRects(
    width: Float,
    height: Float,
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    safeLeftPx: Float = 0f,
    safeTopPx: Float = 0f,
    safeRightPx: Float = 0f,
    safeBottomPx: Float = 0f,
    densityPx: Float = 3.0f,
    playfieldLayout: PlayfieldLayout? = null,
): ResolvedControlRects {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val d = densityPx.coerceIn(1.5f, 4.5f)
    fun dpPx(v: Float): Float = v * d
    fun ctrlScale(s: Float): Float = s.coerceIn(0.60f, 1.60f)

    val layout = playfieldLayout ?: PlayfieldLayoutSolver.solve(
        containerW = w.roundToInt(), containerH = h.roundToInt(),
        nativeW = 256, nativeH = 224, skinId = SnesSkinId.NONE, aspectMode = 0, customScreen = null,
        safeLeftPx = safeLeftPx, safeTopPx = safeTopPx, safeRightPx = safeRightPx, safeBottomPx = safeBottomPx, densityPx = d,
    )

    val isLandscape = layout.isLandscape
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val activeControls = if (isLandscape) profile.landscapeControls else profile.portraitControls
    val safeW = (w - safeLeftPx - safeRightPx).coerceAtLeast(1f)
    val safeH = (h - safeTopPx - safeBottomPx).coerceAtLeast(1f)
    val minDim = minOf(w, h)

    val dpadR = (minDim * (if (isLandscape) 0.185f else 0.172f) * baseScale * ctrlScale(activeControls.dpadPos.scale))
        .coerceIn(dpPx(46f), dpPx(96f))
    val rStickR = (minDim * 0.132f * baseScale * ctrlScale(activeControls.rightStickPos.scale))
        .coerceIn(dpPx(38f), dpPx(72f))
    val baseAbR = (minDim * (if (isLandscape) 0.088f else 0.082f) * baseScale).coerceIn(dpPx(24f), dpPx(39f))
    val abClusterScale = ctrlScale(activeControls.abPos.scale)
    val btnAR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnAPos.scale) else abClusterScale).coerceIn(dpPx(18f), dpPx(44f))
    val btnBR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnBPos.scale) else abClusterScale).coerceIn(dpPx(18f), dpPx(44f))
    val btnXR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnXPos.scale) else abClusterScale).coerceIn(dpPx(18f), dpPx(44f))
    val btnYR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnYPos.scale) else abClusterScale).coerceIn(dpPx(18f), dpPx(44f))

    val basePillW = (minDim * 0.162f * baseScale).coerceIn(dpPx(48f), dpPx(76f))
    val selectW = (basePillW * ctrlScale(activeControls.selectPos.scale)).coerceIn(dpPx(40f), dpPx(92f))
    val startW = (basePillW * ctrlScale(activeControls.startPos.scale)).coerceIn(dpPx(40f), dpPx(92f))
    val baseShW = (minDim * 0.205f * baseScale).coerceIn(dpPx(56f), dpPx(86f))
    val shLW = (baseShW * ctrlScale(activeControls.lPos.scale)).coerceIn(dpPx(44f), dpPx(104f))
    val shRW = (baseShW * ctrlScale(activeControls.rPos.scale)).coerceIn(dpPx(44f), dpPx(104f))
    val specW = (basePillW * 1.10f * ctrlScale(activeControls.specialBtnPos.scale)).coerceIn(dpPx(40f), dpPx(86f))
    val coinW = (basePillW * ctrlScale(activeControls.nssCoinPos.scale)).coerceIn(dpPx(36f), dpPx(76f))
    val p1W = (basePillW * ctrlScale(activeControls.nss1pPos.scale)).coerceIn(dpPx(36f), dpPx(76f))

    val env = LayoutMeasureEnv(
        w = w, h = h, d = d, safeLeftPx = safeLeftPx, safeTopPx = safeTopPx, safeRightPx = safeRightPx, safeBottomPx = safeBottomPx,
        safeW = safeW, safeH = safeH, layout = layout, system = system, profile = profile, preset = preset,
        isFloatingHotkeys = SnesOverlayExtras.effectiveHotkeyPlacement(system, profile) == "floating", activeControls = activeControls,
        baseScale = baseScale, dpadR = dpadR, rStickR = rStickR, baseAbR = baseAbR,
        btnAR = btnAR, btnBR = btnBR, btnXR = btnXR, btnYR = btnYR,
        selectW = selectW, selectH = selectW * 0.39f, startW = startW, startH = startW * 0.39f,
        shLW = shLW, shLH = shLW * 0.40f, shRW = shRW, shRH = shRW * 0.40f, specialW = specW, specialH = specW * 0.40f,
        nssCoinW = coinW, nssCoinH = coinW * 0.42f, nss1pW = p1W, nss1pH = p1W * 0.42f,
        baseQBtnR = (minDim * 0.044f * baseScale).coerceIn(dpPx(14f), dpPx(20f)),
    )

    return when {
        preset == OverlayLayoutPreset.CUSTOM -> {
            val raw = computeCustomControlRects(env)
            val rects = if (profile.swapDpadAndStick) raw.mirroredHorizontally(safeLeftPx + (w - safeRightPx)) else raw
            rects.clampedHorizontally(safeLeftPx, w - safeRightPx)
        }
        !isLandscape -> {
            val raw = computePortraitControlRects(env)
            val rects = if (profile.swapDpadAndStick) {
                raw.mirroredHorizontally(layout.controlsDeckRect.left + layout.controlsDeckRect.right)
            } else {
                raw
            }
            rects.clampedHorizontally(safeLeftPx, w - safeRightPx)
        }
        else -> computeLandscapeControlRects(env)
    }
}

private fun computeCustomControlRects(env: LayoutMeasureEnv): ResolvedControlRects = with(env) {
    val dpadC = clampPos(activeControls.dpadPos, dpadR)
    val btnA: Offset; val btnB: Offset; val btnX: Offset; val btnY: Offset
    if (profile.separateABButtons) {
        btnA = clampPos(activeControls.btnAPos, btnAR)
        btnB = clampPos(activeControls.btnBPos, btnBR)
        btnX = clampPos(activeControls.btnXPos, btnXR)
        btnY = clampPos(activeControls.btnYPos, btnYR)
    } else {
        val abBase = Offset(safeLeftPx + safeW * activeControls.abPos.xFraction, safeTopPx + safeH * activeControls.abPos.yFraction)
        val spacingFactor = (profile.abSpacingPercent.coerceIn(100, 180) / 100f)
        val step = maxOf(btnAR, btnBR, btnXR, btnYR) * 1.18f * spacingFactor
        val minCX = safeLeftPx + btnYR + step + 8f
        val maxCX = (w - safeRightPx - btnAR - step - 8f).coerceAtLeast(minCX)
        val minCY = safeTopPx + btnXR + step + 8f
        val maxCY = (h - safeBottomPx - btnBR - step - 8f).coerceAtLeast(minCY)
        val cx = abBase.x.coerceIn(minCX, maxCX)
        val cy = abBase.y.coerceIn(minCY, maxCY)
        btnA = Offset(cx + step, cy)
        btnB = Offset(cx, cy + step)
        btnX = Offset(cx, cy - step)
        btnY = Offset(cx - step, cy)
    }
    val baseTurboR = (baseAbR * 0.74f).coerceIn(dpPx(13f), dpPx(24f))
    val turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(dpPx(12f), dpPx(28f))
    val turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(dpPx(12f), dpPx(28f))
    fun clampQuick(pos: CustomControlPos): Pair<Offset, Float> {
        val r = (baseQBtnR * ctrlScale(pos.scale)).coerceIn(dpPx(14f), dpPx(30f))
        return clampPos(pos, r) to r
    }
    val (menuC, menuR) = clampQuick(activeControls.menuBtnPos)
    val (rewC, rewR) = clampQuick(activeControls.rewindBtnPos)
    val (ffC, ffR) = clampQuick(activeControls.fastForwardBtnPos)
    val (qsC, qsR) = clampQuick(activeControls.quickSaveBtnPos)
    val (qlC, qlR) = clampQuick(activeControls.quickLoadBtnPos)
    val (shC, shR) = clampQuick(activeControls.screenshotBtnPos)
    val (trC, trR) = clampQuick(activeControls.translateBtnPos)

    ResolvedControlRects(
        dpadCenter = dpadC, dpadRadius = dpadR,
        rightStickCenter = clampPos(activeControls.rightStickPos, rStickR), rightStickRadius = rStickR,
        btnACenter = btnA, btnARadius = btnAR, btnBCenter = btnB, btnBRadius = btnBR,
        btnXCenter = btnX, btnXRadius = btnXR, btnYCenter = btnY, btnYRadius = btnYR,
        turboACenter = clampPos(activeControls.turboAPos, turboAR), turboARadius = turboAR,
        turboBCenter = clampPos(activeControls.turboBPos, turboBR), turboBRadius = turboBR,
        selectCenter = clampPos(activeControls.selectPos, selectW * 0.5f, selectH * 0.5f), selectW = selectW, selectH = selectH,
        startCenter = clampPos(activeControls.startPos, startW * 0.5f, startH * 0.5f), startW = startW, startH = startH,
        shoulderLCenter = clampPos(activeControls.lPos, shLW * 0.5f, shLH * 0.5f), shoulderLW = shLW, shoulderLH = shLH,
        shoulderRCenter = clampPos(activeControls.rPos, shRW * 0.5f, shRH * 0.5f), shoulderRW = shRW, shoulderRH = shRH,
        specialCenter = clampPos(activeControls.specialBtnPos, specialW * 0.5f, specialH * 0.5f), specialW = specialW, specialH = specialH,
        nssCoinCenter = clampPos(activeControls.nssCoinPos, nssCoinW * 0.5f, nssCoinH * 0.5f), nssCoinW = nssCoinW, nssCoinH = nssCoinH,
        nss1pCenter = clampPos(activeControls.nss1pPos, nss1pW * 0.5f, nss1pH * 0.5f), nss1pW = nss1pW, nss1pH = nss1pH,
        translateCenter = trC, translateRadius = trR,
        menuCenter = menuC, menuRadius = menuR, rewindCenter = rewC, rewindRadius = rewR,
        fastForwardCenter = ffC, fastForwardRadius = ffR, quickSaveCenter = qsC, quickSaveRadius = qsR,
        quickLoadCenter = qlC, quickLoadRadius = qlR, screenshotCenter = shC, screenshotRadius = shR,
    )
}

private fun computePortraitControlRects(env: LayoutMeasureEnv): ResolvedControlRects = with(env) {
    val dock = layout.dockBarRect
    val deck = layout.controlsDeckRect
    val deckTop = deck.top
    val deckBot = deck.bottom
    val deckH = deck.height.coerceAtLeast(dpPx(120f))

    val qR = minOf(baseQBtnR, dock.height * 0.38f).coerceAtLeast(dpPx(12f))
    fun dockSlot(idx: Int, total: Int): Offset {
        val padX = qR + dpPx(8f)
        val span = (dock.width - padX * 2f).coerceAtLeast(1f)
        val frac = if (total <= 1) 0.5f else idx.toFloat() / (total - 1).toFloat()
        return Offset(dock.left + padX + span * frac, dock.center.y)
    }

    val quickOffsets = if (isFloatingHotkeys) {
        val y = (deckTop + qR + dpPx(6f)).coerceAtMost(deckBot - qR)
        listOf(
            activeControls.menuBtnPos, activeControls.rewindBtnPos, activeControls.fastForwardBtnPos,
            activeControls.quickSaveBtnPos, activeControls.quickLoadBtnPos, activeControls.screenshotBtnPos,
        ).map { Offset((safeLeftPx + safeW * it.xFraction).coerceIn(safeLeftPx + qR + 4f, w - safeRightPx - qR - 4f), y) }
    } else {
        List(6) { idx -> dockSlot(idx, 6) }
    }

    val padY = dpPx(8f)
    val shLCenter = Offset(
        (safeLeftPx + safeW * 0.16f).coerceIn(safeLeftPx + shLW * 0.5f + dpPx(6f), w - safeRightPx - shLW * 0.5f - dpPx(6f)),
        (deckTop + shLH * 0.5f + padY).coerceAtMost(deckBot - shLH * 0.5f - padY),
    )
    val shRCenter = Offset(
        (safeLeftPx + safeW * 0.84f).coerceIn(safeLeftPx + shRW * 0.5f + dpPx(6f), w - safeRightPx - shRW * 0.5f - dpPx(6f)),
        (deckTop + shRH * 0.5f + padY).coerceAtMost(deckBot - shRH * 0.5f - padY),
    )

    val presetSideSpread = when (preset) {
        OverlayLayoutPreset.WIDE_GRIP -> 0.175f
        OverlayLayoutPreset.COMPACT_MINIMAL -> 0.210f
        else -> 0.195f
    }
    val spacingFactor = (profile.abSpacingPercent.coerceIn(100, 180) / 100f)
    val maxBtnR = maxOf(btnAR, btnBR, btnXR, btnYR)
    val diamondStep = (maxBtnR * 1.18f * spacingFactor).coerceAtLeast(maxBtnR * 1.55f)
    val diamondHalfSpan = diamondStep + maxBtnR

    val dpadCenterX = (safeLeftPx + safeW * presetSideSpread).coerceIn(safeLeftPx + dpadR + dpPx(8f), safeLeftPx + safeW * 0.36f)
    val abMinCenterX = (dpadCenterX + dpadR + diamondHalfSpan + dpPx(24f)).coerceAtMost(w - safeRightPx - diamondHalfSpan - dpPx(8f))
    val abMaxCenterX = (w - safeRightPx - diamondHalfSpan - dpPx(8f)).coerceAtLeast(abMinCenterX)
    val abCenterX = (safeLeftPx + safeW * (1f - presetSideSpread)).coerceIn(abMinCenterX, abMaxCenterX)

    val baseTurboR = (baseAbR * 0.70f).coerceIn(dpPx(13f), dpPx(22f))
    val turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(dpPx(12f), dpPx(26f))
    val turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(dpPx(12f), dpPx(26f))
    val turboTopSpace = if (profile.showTurboButtons) maxOf(turboAR, turboBR) * 2f + dpPx(14f) else 0f

    val minMidY = maxOf(
        deckTop + dpadR + dpPx(14f),
        shRCenter.y + shRH * 0.5f + diamondHalfSpan + turboTopSpace + dpPx(10f),
    )
    val maxMidY = (deckBot - maxOf(dpadR, diamondHalfSpan) - maxOf(selectH, startH) - dpPx(20f)).coerceAtLeast(minMidY)
    val midY = (deckTop + deckH * 0.48f).coerceIn(minMidY, maxMidY)

    val dpadC = Offset(dpadCenterX, midY)
    val btnA = Offset(abCenterX + diamondStep, midY)
    val btnY = Offset(abCenterX - diamondStep, midY)
    val btnX = Offset(abCenterX, midY - diamondStep)
    val btnB = Offset(abCenterX, midY + diamondStep)

    val turboY = (btnX.y - btnXR - maxOf(turboAR, turboBR) - dpPx(8f))
        .coerceAtLeast(shRCenter.y + shRH * 0.5f + maxOf(turboAR, turboBR) + dpPx(6f))
    val turboAC = Offset((abCenterX + diamondStep * 0.65f).coerceAtMost(w - safeRightPx - turboAR - dpPx(6f)), turboY)
    val turboBC = Offset((abCenterX - diamondStep * 0.65f).coerceAtLeast(dpadC.x + dpadR + turboBR + dpPx(8f)), turboY)

    val pillY = (deckBot - maxOf(selectH, startH) * 0.5f - dpPx(14f))
        .coerceAtLeast(maxOf(dpadC.y + dpadR, btnB.y + btnBR) + maxOf(selectH, startH) * 0.5f + dpPx(10f))
        .coerceAtMost(deckBot - maxOf(selectH, startH) * 0.5f - dpPx(4f))
    val pillGap = dpPx(14f)
    val selectC = Offset(
        (safeLeftPx + safeW * 0.5f - selectW * 0.5f - pillGap * 0.5f).coerceAtLeast(safeLeftPx + selectW * 0.5f + dpPx(6f)),
        pillY,
    )
    val startC = Offset(
        (safeLeftPx + safeW * 0.5f + startW * 0.5f + pillGap * 0.5f).coerceAtMost(w - safeRightPx - startW * 0.5f - dpPx(6f)),
        pillY,
    )

    val centerColX = ((dpadC.x + dpadR + btnY.x - btnYR) * 0.5f).coerceIn(safeLeftPx + safeW * 0.35f, safeLeftPx + safeW * 0.65f)
    val specialC = Offset(centerColX, (deckTop + specialH * 0.5f + dpPx(8f)).coerceAtMost(pillY - selectH - specialH))
    val nssCoinMaxY = (pillY - maxOf(selectH, startH) * 0.5f - nss1pH - nssCoinH * 0.5f - dpPx(14f)).coerceAtLeast(deckTop + nssCoinH * 0.5f + dpPx(4f))
    val nssCoinC = Offset(centerColX, (deckTop + nssCoinH * 0.5f + dpPx(8f)).coerceAtMost(nssCoinMaxY))
    val nss1pMaxY = (pillY - maxOf(selectH, startH) * 0.5f - nss1pH * 0.5f - dpPx(6f)).coerceAtLeast(nssCoinC.y + nssCoinH * 0.5f + nss1pH * 0.5f + dpPx(4f))
    val nss1pC = Offset(centerColX, (nssCoinC.y + nssCoinH * 0.5f + nss1pH * 0.5f + dpPx(8f)).coerceAtMost(nss1pMaxY))
    val transC = Offset(centerColX, (nss1pC.y + nss1pH * 0.5f + qR + dpPx(8f)).coerceAtMost(pillY - selectH * 0.5f - qR - dpPx(4f)))
    val rightStickC = Offset(centerColX, ((midY + pillY) * 0.5f).coerceIn(deckTop + rStickR + dpPx(6f), deckBot - rStickR - dpPx(6f)))

    return ResolvedControlRects(
        dpadCenter = dpadC, dpadRadius = dpadR, rightStickCenter = rightStickC, rightStickRadius = rStickR,
        btnACenter = btnA, btnARadius = btnAR, btnBCenter = btnB, btnBRadius = btnBR,
        btnXCenter = btnX, btnXRadius = btnXR, btnYCenter = btnY, btnYRadius = btnYR,
        turboACenter = turboAC, turboARadius = turboAR, turboBCenter = turboBC, turboBRadius = turboBR,
        selectCenter = selectC, selectW = selectW, selectH = selectH, startCenter = startC, startW = startW, startH = startH,
        shoulderLCenter = shLCenter, shoulderLW = shLW, shoulderLH = shLH,
        shoulderRCenter = shRCenter, shoulderRW = shRW, shoulderRH = shRH,
        specialCenter = specialC, specialW = specialW, specialH = specialH,
        nssCoinCenter = nssCoinC, nssCoinW = nssCoinW, nssCoinH = nssCoinH,
        nss1pCenter = nss1pC, nss1pW = nss1pW, nss1pH = nss1pH,
        translateCenter = transC, translateRadius = qR,
        menuCenter = quickOffsets[0], menuRadius = qR, rewindCenter = quickOffsets[1], rewindRadius = qR,
        fastForwardCenter = quickOffsets[2], fastForwardRadius = qR, quickSaveCenter = quickOffsets[3], quickSaveRadius = qR,
        quickLoadCenter = quickOffsets[4], quickLoadRadius = qR, screenshotCenter = quickOffsets[5], screenshotRadius = qR,
    )
}

private fun computeLandscapeControlRects(env: LayoutMeasureEnv): ResolvedControlRects = with(env) {
    val lw = layout.leftWingRect
    val rw = layout.rightWingRect
    val hasWings = layout.hasSideWings && lw.width >= dpPx(48f) && rw.width >= dpPx(48f)
    val swapped = profile.swapDpadAndStick

    val dpadWing = if (swapped) rw else lw
    val abWing = if (swapped) lw else rw

    val dpadBoundL: Float
    val dpadBoundR: Float
    val abBoundL: Float
    val abBoundR: Float
    val edgeAnchorMargin = dpPx(8f)
    val bezelInvariantRail = minOf(safeW * 0.19f, dpPx(148f))
    val leftSideL = if (hasWings) lw.left else safeLeftPx + edgeAnchorMargin
    val leftSideR = if (hasWings) (lw.right - dpPx(2f)).coerceAtLeast(leftSideL + dpPx(32f)) else leftSideL + bezelInvariantRail
    val rightSideR = if (hasWings) rw.right else w - safeRightPx - edgeAnchorMargin
    val rightSideL = if (hasWings) (rw.left + dpPx(2f)).coerceAtMost(rightSideR - dpPx(32f)) else rightSideR - bezelInvariantRail
    if (swapped) {
        dpadBoundL = rightSideL; dpadBoundR = rightSideR
        abBoundL = leftSideL; abBoundR = leftSideR
    } else {
        dpadBoundL = leftSideL; dpadBoundR = leftSideR
        abBoundL = rightSideL; abBoundR = rightSideR
    }
    val dpadWingW = (dpadBoundR - dpadBoundL).coerceAtLeast(dpPx(32f))
    val abWingW = (abBoundR - abBoundL).coerceAtLeast(dpPx(32f))
    val wingTop = safeTopPx + dpPx(6f)
    val wingBot = h - safeBottomPx - dpPx(6f)
    val dpadCenterX = dpadBoundL + dpadWingW * 0.5f
    val abCenterX = abBoundL + abWingW * 0.5f

    val maxWingQR = ((minOf(dpadWingW, abWingW) - dpPx(12f)) / 6.6f).coerceAtLeast(dpPx(10f))
    val qR = minOf(baseQBtnR, maxWingQR)
    val quickRowY = (wingTop + qR + dpPx(2f)).coerceAtMost(wingBot - qR)
    fun wingSlotX(bL: Float, bW: Float, idx: Int, count: Int): Float {
        val pad = qR + dpPx(2f)
        val span = (bW - pad * 2f).coerceAtLeast(1f)
        val frac = if (count <= 1) 0.5f else idx.toFloat() / (count - 1).toFloat()
        return bL + pad + span * frac
    }

    val wingH = (wingBot - wingTop).coerceAtLeast(dpPx(180f))
    val hasPlatformToggleRow = system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO || system == ConsoleSystem.NSS || system == ConsoleSystem.MSU1
    val estHkBtnPx = dpPx((46f * profile.hotkeyScale.coerceIn(0.85f, 1.35f)).coerceIn(38f, 54f))
    val estHkBlockPx = estHkBtnPx * 2f + dpPx(6f) + (if (hasPlatformToggleRow) dpPx(32f) else 0f) + dpPx(16f)
    val topReserve = maxOf(qR * 2f + dpPx(12f), maxOf(dpPx(104f), estHkBlockPx).coerceAtMost(wingH * 0.36f))
    val contentTop = (wingTop + topReserve).coerceAtMost(wingBot - dpPx(80f))
    val availWingH = (wingBot - contentTop).coerceAtLeast(dpPx(80f))

    val effSelectW = minOf(selectW, (dpadWingW * 0.88f).coerceAtLeast(dpPx(28f)))
    val effSelectH = effSelectW * 0.39f
    val effStartW = minOf(startW, (abWingW * 0.88f).coerceAtLeast(dpPx(28f)))
    val effStartH = effStartW * 0.39f
    val effShLW = minOf(shLW, (dpadWingW * 0.86f).coerceAtLeast(dpPx(26f)))
    val effShLH = effShLW * 0.40f
    val effShRW = minOf(shRW, (abWingW * 0.86f).coerceAtLeast(dpPx(26f)))
    val effShRH = effShRW * 0.40f
    val effSpecW = minOf(specialW, (dpadWingW * 0.86f).coerceAtLeast(dpPx(28f)))
    val effSpecH = effSpecW * 0.40f
    val effCoinW = minOf(nssCoinW, (dpadWingW * 0.86f).coerceAtLeast(dpPx(28f)))
    val effCoinH = effCoinW * 0.42f
    val eff1pW = minOf(nss1pW, (abWingW * 0.86f).coerceAtLeast(dpPx(28f)))
    val eff1pH = eff1pW * 0.42f

    val hasExtraLeftPill = system == ConsoleSystem.SATELLAVIEW || system == ConsoleSystem.SUFAMI_TURBO || system == ConsoleSystem.NSS
    val hasExtraRightPill = system == ConsoleSystem.NSS

    val maxDpadR = minOf((dpadWingW * 0.46f).coerceAtLeast(dpPx(18f)), dpPx(96f))
    val rawDpadR = minOf(dpadWingW * 0.40f, h * 0.21f) * baseScale * ctrlScale(activeControls.dpadPos.scale)
    val effDpadR = rawDpadR.coerceIn(minOf(dpPx(22f), maxDpadR), maxDpadR)

    val targetAbR = minOf(abWingW * 0.145f, h * 0.080f) * baseScale
    val abClusterScale = ctrlScale(activeControls.abPos.scale)
    val minAbR = minOf(dpPx(14f), dpPx(34f))
    var effBtnAR = (targetAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnAPos.scale) else abClusterScale).coerceIn(minAbR, dpPx(34f))
    var effBtnBR = (targetAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnBPos.scale) else abClusterScale).coerceIn(minAbR, dpPx(34f))
    var effBtnXR = (targetAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnXPos.scale) else abClusterScale).coerceIn(minAbR, dpPx(34f))
    var effBtnYR = (targetAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnYPos.scale) else abClusterScale).coerceIn(minAbR, dpPx(34f))
    var effBaseAbR = targetAbR

    val spacingFactor = (profile.abSpacingPercent.coerceIn(100, 180) / 100f)
    val maxBtnR = maxOf(effBtnAR, effBtnBR, effBtnXR, effBtnYR)
    var step = maxBtnR * 1.62f * spacingFactor
    val maxClusterHalfSpan = (abWingW * 0.46f).coerceAtLeast(dpPx(20f))
    if (maxBtnR + step > maxClusterHalfSpan) {
        val ratio = maxClusterHalfSpan / (maxBtnR + step)
        effBtnAR *= ratio; effBtnBR *= ratio; effBtnXR *= ratio; effBtnYR *= ratio
        effBaseAbR *= ratio; step *= ratio
    }

    val shLCenter = clampPointX(Offset(dpadCenterX, maxOf(contentTop + effShLH * 0.5f + dpPx(2f), h * 0.30f).coerceAtMost(wingBot - effShLH * 0.5f)), effShLW * 0.5f, dpadBoundL, dpadBoundR)
    val shRCenter = clampPointX(Offset(abCenterX, maxOf(contentTop + effShRH * 0.5f + dpPx(2f), h * 0.30f).coerceAtMost(wingBot - effShRH * 0.5f)), effShRW * 0.5f, abBoundL, abBoundR)
    val selectC = clampPointX(Offset(dpadCenterX, (wingBot - effSelectH * 0.5f - dpPx(4f)).coerceAtLeast(contentTop + effSelectH * 0.5f)), effSelectW * 0.5f, dpadBoundL, dpadBoundR)
    val startC = clampPointX(Offset(abCenterX, (wingBot - effStartH * 0.5f - dpPx(4f)).coerceAtLeast(contentTop + effStartH * 0.5f)), effStartW * 0.5f, abBoundL, abBoundR)

    val extraGap = dpPx(12f)
    val specialC = clampPointX(Offset(dpadCenterX, (selectC.y - effSelectH * 0.5f - effSpecH * 0.5f - extraGap).coerceAtLeast(shLCenter.y + effShLH * 0.5f + effSpecH * 0.5f + extraGap)), effSpecW * 0.5f, dpadBoundL, dpadBoundR)
    val nssCoinC = clampPointX(Offset(dpadCenterX, (selectC.y - effSelectH * 0.5f - effCoinH * 0.5f - extraGap).coerceAtLeast(shLCenter.y + effShLH * 0.5f + effCoinH * 0.5f + extraGap)), effCoinW * 0.5f, dpadBoundL, dpadBoundR)
    val nss1pC = clampPointX(Offset(abCenterX, (startC.y - effStartH * 0.5f - eff1pH * 0.5f - extraGap).coerceAtLeast(shRCenter.y + effShRH * 0.5f + eff1pH * 0.5f + extraGap)), eff1pW * 0.5f, abBoundL, abBoundR)
    val transC = clampPointX(Offset(dpadCenterX, (shLCenter.y + effShLH * 0.5f + qR + dpPx(4f)).coerceAtMost(wingBot - qR)), qR, dpadBoundL, dpadBoundR)

    val dpadTopLimit = shLCenter.y + effShLH * 0.5f + (if (profile.showTranslateBtn) qR * 2f + dpPx(8f) else dpPx(6f))
    val dpadBotLimit = when {
        system == ConsoleSystem.NSS -> nssCoinC.y - effCoinH * 0.5f
        hasExtraLeftPill -> specialC.y - effSpecH * 0.5f
        else -> selectC.y - effSelectH * 0.5f
    }
    val clampedDpadR = minOf(effDpadR, ((dpadBotLimit - dpadTopLimit - dpPx(6f)) * 0.5f).coerceAtLeast(dpPx(16f)))
    val dpadMinY = dpadTopLimit + clampedDpadR
    val dpadMaxY = (dpadBotLimit - clampedDpadR - dpPx(6f)).coerceAtLeast(dpadMinY)
    val dpadC = clampPointX(Offset(dpadCenterX, (contentTop + availWingH * 0.52f).coerceIn(dpadMinY, dpadMaxY)), clampedDpadR, dpadBoundL, dpadBoundR)

    val minTurboR = dpPx(8f)
    val maxTurboAR = minOf(effBtnAR * 0.90f, dpPx(26f)).coerceAtLeast(minTurboR)
    val maxTurboBR = minOf(effBtnBR * 0.90f, dpPx(26f)).coerceAtLeast(minTurboR)
    val baseTurboR = (effBaseAbR * 0.72f).coerceIn(minOf(dpPx(12f), maxTurboAR, maxTurboBR), maxOf(dpPx(24f), minTurboR))
    var turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(minOf(dpPx(11f), maxTurboAR), maxTurboAR)
    var turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(minOf(dpPx(11f), maxTurboBR), maxTurboBR)
    val turboGap = dpPx(6f)
    val abBottomLimit = if (hasExtraRightPill) nss1pC.y - eff1pH * 0.5f else startC.y - effStartH * 0.5f
    val abTopLimit = shRCenter.y + effShRH * 0.5f + dpPx(6f)
    var diamondVertHalf = maxOf(effBtnXR, effBtnBR) + step
    var turboTopReserve = if (profile.showTurboButtons) maxOf(turboAR, turboBR) * 2f + turboGap else 0f
    val availAbH = (abBottomLimit - abTopLimit - dpPx(6f)).coerceAtLeast(dpPx(48f))
    val neededAbH = diamondVertHalf * 2f + turboTopReserve
    if (neededAbH > availAbH) {
        val vRatio = (availAbH / neededAbH).coerceIn(0.40f, 1f)
        effBtnAR *= vRatio; effBtnBR *= vRatio; effBtnXR *= vRatio; effBtnYR *= vRatio
        effBaseAbR *= vRatio; step *= vRatio
        turboAR *= vRatio; turboBR *= vRatio
        diamondVertHalf = maxOf(effBtnXR, effBtnBR) + step
        turboTopReserve = if (profile.showTurboButtons) maxOf(turboAR, turboBR) * 2f + turboGap else 0f
    }
    val abMaxY = (abBottomLimit - diamondVertHalf - dpPx(6f)).coerceAtLeast(contentTop + diamondVertHalf)
    val abMinY = (abTopLimit + diamondVertHalf + turboTopReserve).coerceAtMost(abMaxY)
    val abY = (contentTop + availWingH * 0.54f).coerceIn(abMinY, abMaxY)

    val btnA = clampPointX(Offset(if (swapped) abCenterX - step else abCenterX + step, abY), effBtnAR, abBoundL, abBoundR)
    val btnY = clampPointX(Offset(if (swapped) abCenterX + step else abCenterX - step, abY), effBtnYR, abBoundL, abBoundR)
    val btnX = clampPointX(Offset(abCenterX, abY - step), effBtnXR, abBoundL, abBoundR)
    val btnB = clampPointX(Offset(abCenterX, abY + step), effBtnBR, abBoundL, abBoundR)
    val turboY = (btnX.y - effBtnXR - maxOf(turboAR, turboBR) - turboGap).coerceAtLeast(shRCenter.y + effShRH * 0.5f + maxOf(turboAR, turboBR) + dpPx(3f))
    val turboAC = clampPointX(Offset(if (swapped) abCenterX - step * 0.72f else abCenterX + step * 0.72f, turboY), turboAR, abBoundL, abBoundR)
    val turboBC = clampPointX(Offset(if (swapped) abCenterX + step * 0.72f else abCenterX - step * 0.72f, turboY), turboBR, abBoundL, abBoundR)
    val effRStickR = minOf(rStickR, (abWingW * 0.38f).coerceAtLeast(dpPx(18f)))
    val rightStickC = clampPointX(Offset(abCenterX, (shRCenter.y + effShRH * 0.5f + effRStickR + dpPx(6f)).coerceAtMost(wingBot - effRStickR)), effRStickR, abBoundL, abBoundR)

    val dpadIdx0 = if (swapped) 2 else 0
    val dpadIdx1 = 1
    val dpadIdx2 = if (swapped) 0 else 2
    val abIdx0 = if (swapped) 2 else 0
    val abIdx1 = 1
    val abIdx2 = if (swapped) 0 else 2

    return ResolvedControlRects(
        dpadCenter = dpadC, dpadRadius = clampedDpadR, rightStickCenter = rightStickC, rightStickRadius = effRStickR,
        btnACenter = btnA, btnARadius = effBtnAR, btnBCenter = btnB, btnBRadius = effBtnBR,
        btnXCenter = btnX, btnXRadius = effBtnXR, btnYCenter = btnY, btnYRadius = effBtnYR,
        turboACenter = turboAC, turboARadius = turboAR, turboBCenter = turboBC, turboBRadius = turboBR,
        selectCenter = selectC, selectW = effSelectW, selectH = effSelectH, startCenter = startC, startW = effStartW, startH = effStartH,
        shoulderLCenter = shLCenter, shoulderLW = effShLW, shoulderLH = effShLH,
        shoulderRCenter = shRCenter, shoulderRW = effShRW, shoulderRH = effShRH,
        specialCenter = specialC, specialW = effSpecW, specialH = effSpecH,
        nssCoinCenter = nssCoinC, nssCoinW = effCoinW, nssCoinH = effCoinH,
        nss1pCenter = nss1pC, nss1pW = eff1pW, nss1pH = eff1pH,
        translateCenter = transC, translateRadius = qR,
        menuCenter = clampPointX(Offset(wingSlotX(dpadBoundL, dpadWingW, dpadIdx0, 3), quickRowY), qR, dpadBoundL, dpadBoundR), menuRadius = qR,
        rewindCenter = clampPointX(Offset(wingSlotX(dpadBoundL, dpadWingW, dpadIdx1, 3), quickRowY), qR, dpadBoundL, dpadBoundR), rewindRadius = qR,
        fastForwardCenter = clampPointX(Offset(wingSlotX(dpadBoundL, dpadWingW, dpadIdx2, 3), quickRowY), qR, dpadBoundL, dpadBoundR), fastForwardRadius = qR,
        quickSaveCenter = clampPointX(Offset(wingSlotX(abBoundL, abWingW, abIdx0, 3), quickRowY), qR, abBoundL, abBoundR), quickSaveRadius = qR,
        quickLoadCenter = clampPointX(Offset(wingSlotX(abBoundL, abWingW, abIdx1, 3), quickRowY), qR, abBoundL, abBoundR), quickLoadRadius = qR,
        screenshotCenter = clampPointX(Offset(wingSlotX(abBoundL, abWingW, abIdx2, 3), quickRowY), qR, abBoundL, abBoundR), screenshotRadius = qR,
    )
}
