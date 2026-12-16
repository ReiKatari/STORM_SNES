package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.SystemOverlayProfile
import kotlin.math.abs
import kotlin.math.roundToInt

enum class EditorElement {
    DPAD, RIGHT_STICK, AB_CLUSTER, BTN_A, BTN_B, BTN_X, BTN_Y, TURBO_A, TURBO_B,
    SELECT, START, SHOULDER_L, SHOULDER_R, SPECIAL, NSS_COIN, NSS_1P,
    REWIND, FAST_FORWARD, QUICK_SAVE, QUICK_LOAD, SCREENSHOT, MENU,
}

enum class GridSnapMode(val stepFraction: Float, val label: String) {
    OFF(0f, "Off"),
    PCT_2(0.02f, "2%"),
    PCT_4(0.04f, "4%"),
    PCT_5(0.05f, "5%"),
    PCT_8(0.08f, "8%");

    fun cycleNext(): GridSnapMode = when (this) {
        OFF -> PCT_4
        PCT_4 -> PCT_5
        PCT_5 -> PCT_8
        PCT_8 -> PCT_2
        PCT_2 -> OFF
    }
}

enum class GuideKind {
    CENTER_SYMMETRY,
    SIBLING_ALIGN,
    EDGE_MAGNET,
    MIRROR_SYMMETRY,
    WING_CENTER,
}

data class SnapGuideLine(
    val isVertical: Boolean,
    val fraction: Float,
    val kind: GuideKind,
)

data class SnapSibling(
    val element: EditorElement,
    val xFraction: Float,
    val yFraction: Float,
    val halfWFrac: Float,
    val halfHFrac: Float,
)

data class SnapResult(
    val xFraction: Float,
    val yFraction: Float,
    val guides: List<SnapGuideLine>,
)

object LayoutEditorSnapEngine {

    fun snapToGrid(value: Float, mode: GridSnapMode, min: Float, max: Float): Float {
        if (mode == GridSnapMode.OFF || mode.stepFraction <= 0f) {
            return value.coerceIn(min, max)
        }
        val step = mode.stepFraction
        val snapped = (value / step).roundToInt() * step
        return snapped.coerceIn(min, max)
    }

    fun computeMagneticSnap(
        rawX: Float,
        rawY: Float,
        halfWFrac: Float,
        halfHFrac: Float,
        siblings: List<SnapSibling>,
        safeW: Float,
        safeH: Float,
        densityPx: Float,
        gridMode: GridSnapMode,
        gameRectFrac: Rect? = null,
        leftWingCenterFrac: Float? = null,
        rightWingCenterFrac: Float? = null,
        minX: Float = 0.03f,
        maxX: Float = 0.97f,
        minY: Float = 0.04f,
        maxY: Float = 0.96f,
    ): SnapResult {
        val threshX = ((8f * densityPx) / safeW.coerceAtLeast(1f)).coerceIn(0.008f, 0.045f)
        val threshY = ((8f * densityPx) / safeH.coerceAtLeast(1f)).coerceIn(0.008f, 0.045f)

        data class Anchor(val targetCenter: Float, val linePos: Float, val kind: GuideKind)

        val xAnchors = ArrayList<Anchor>(24)
        val yAnchors = ArrayList<Anchor>(24)

        xAnchors.add(Anchor(0.50f, 0.50f, GuideKind.CENTER_SYMMETRY))
        yAnchors.add(Anchor(0.50f, 0.50f, GuideKind.CENTER_SYMMETRY))

        if (leftWingCenterFrac != null) {
            xAnchors.add(Anchor(leftWingCenterFrac, leftWingCenterFrac, GuideKind.WING_CENTER))
        }
        if (rightWingCenterFrac != null) {
            xAnchors.add(Anchor(rightWingCenterFrac, rightWingCenterFrac, GuideKind.WING_CENTER))
        }

        if (gameRectFrac != null && gameRectFrac.width > 0f && gameRectFrac.height > 0f) {
            xAnchors.add(Anchor(gameRectFrac.left - halfWFrac, gameRectFrac.left, GuideKind.EDGE_MAGNET))
            xAnchors.add(Anchor(gameRectFrac.right + halfWFrac, gameRectFrac.right, GuideKind.EDGE_MAGNET))
            yAnchors.add(Anchor(gameRectFrac.top - halfHFrac, gameRectFrac.top, GuideKind.EDGE_MAGNET))
            yAnchors.add(Anchor(gameRectFrac.bottom + halfHFrac, gameRectFrac.bottom, GuideKind.EDGE_MAGNET))
        }

        for (sib in siblings) {
            xAnchors.add(Anchor(sib.xFraction, sib.xFraction, GuideKind.SIBLING_ALIGN))
            xAnchors.add(Anchor(1f - sib.xFraction, 1f - sib.xFraction, GuideKind.MIRROR_SYMMETRY))
            val sibL = sib.xFraction - sib.halfWFrac
            val sibR = sib.xFraction + sib.halfWFrac
            xAnchors.add(Anchor(sibL + halfWFrac, sibL, GuideKind.SIBLING_ALIGN))
            xAnchors.add(Anchor(sibR - halfWFrac, sibR, GuideKind.SIBLING_ALIGN))
            xAnchors.add(Anchor(sibL - halfWFrac, sibL, GuideKind.EDGE_MAGNET))
            xAnchors.add(Anchor(sibR + halfWFrac, sibR, GuideKind.EDGE_MAGNET))

            yAnchors.add(Anchor(sib.yFraction, sib.yFraction, GuideKind.SIBLING_ALIGN))
            val sibT = sib.yFraction - sib.halfHFrac
            val sibB = sib.yFraction + sib.halfHFrac
            yAnchors.add(Anchor(sibT + halfHFrac, sibT, GuideKind.SIBLING_ALIGN))
            yAnchors.add(Anchor(sibB - halfHFrac, sibB, GuideKind.SIBLING_ALIGN))
            yAnchors.add(Anchor(sibT - halfHFrac, sibT, GuideKind.EDGE_MAGNET))
            yAnchors.add(Anchor(sibB + halfHFrac, sibB, GuideKind.EDGE_MAGNET))
        }

        var bestXAnchor: Anchor? = null
        var bestXDist = threshX
        for (a in xAnchors) {
            if (a.targetCenter !in minX..maxX) continue
            val d = abs(rawX - a.targetCenter)
            if (d < bestXDist) {
                bestXDist = d
                bestXAnchor = a
            }
        }

        var bestYAnchor: Anchor? = null
        var bestYDist = threshY
        for (a in yAnchors) {
            if (a.targetCenter !in minY..maxY) continue
            val d = abs(rawY - a.targetCenter)
            if (d < bestYDist) {
                bestYDist = d
                bestYAnchor = a
            }
        }

        val guides = ArrayList<SnapGuideLine>(2)
        val outX = if (bestXAnchor != null) {
            guides.add(SnapGuideLine(isVertical = true, fraction = bestXAnchor.linePos, kind = bestXAnchor.kind))
            bestXAnchor.targetCenter.coerceIn(minX, maxX)
        } else {
            snapToGrid(rawX, gridMode, minX, maxX)
        }

        val outY = if (bestYAnchor != null) {
            guides.add(SnapGuideLine(isVertical = false, fraction = bestYAnchor.linePos, kind = bestYAnchor.kind))
            bestYAnchor.targetCenter.coerceIn(minY, maxY)
        } else {
            snapToGrid(rawY, gridMode, minY, maxY)
        }

        return SnapResult(outX, outY, guides)
    }

    fun mirrorPartnerOf(element: EditorElement): EditorElement? = when (element) {
        EditorElement.SHOULDER_L -> EditorElement.SHOULDER_R
        EditorElement.SHOULDER_R -> EditorElement.SHOULDER_L
        EditorElement.SELECT -> EditorElement.START
        EditorElement.START -> EditorElement.SELECT
        EditorElement.DPAD -> EditorElement.AB_CLUSTER
        EditorElement.AB_CLUSTER -> EditorElement.DPAD
        EditorElement.TURBO_A -> EditorElement.TURBO_B
        EditorElement.TURBO_B -> EditorElement.TURBO_A
        EditorElement.REWIND -> EditorElement.FAST_FORWARD
        EditorElement.FAST_FORWARD -> EditorElement.REWIND
        EditorElement.QUICK_SAVE -> EditorElement.QUICK_LOAD
        EditorElement.QUICK_LOAD -> EditorElement.QUICK_SAVE
        EditorElement.MENU -> EditorElement.SCREENSHOT
        EditorElement.SCREENSHOT -> EditorElement.MENU
        else -> null
    }

    fun applyMirrorSymmetry(
        controls: OrientationControlsLayout,
        element: EditorElement,
        newPos: CustomControlPos,
    ): OrientationControlsLayout {
        val updated = updateElementPos(controls, element, newPos)
        val partner = mirrorPartnerOf(element) ?: return updated
        val mirroredPos = CustomControlPos(
            xFraction = (1f - newPos.xFraction).coerceIn(0.03f, 0.97f),
            yFraction = newPos.yFraction.coerceIn(0.04f, 0.96f),
            scale = newPos.scale.coerceIn(0.60f, 1.60f),
        )
        return updateElementPos(updated, partner, mirroredPos)
    }

    fun posForElement(ctrl: OrientationControlsLayout, el: EditorElement): CustomControlPos = when (el) {
        EditorElement.DPAD -> ctrl.dpadPos
        EditorElement.RIGHT_STICK -> ctrl.rightStickPos
        EditorElement.AB_CLUSTER -> ctrl.abPos
        EditorElement.BTN_A -> ctrl.btnAPos
        EditorElement.BTN_B -> ctrl.btnBPos
        EditorElement.BTN_X -> ctrl.btnXPos
        EditorElement.BTN_Y -> ctrl.btnYPos
        EditorElement.TURBO_A -> ctrl.turboAPos
        EditorElement.TURBO_B -> ctrl.turboBPos
        EditorElement.SELECT -> ctrl.selectPos
        EditorElement.START -> ctrl.startPos
        EditorElement.SHOULDER_L -> ctrl.lPos
        EditorElement.SHOULDER_R -> ctrl.rPos
        EditorElement.SPECIAL -> ctrl.specialBtnPos
        EditorElement.NSS_COIN -> ctrl.nssCoinPos
        EditorElement.NSS_1P -> ctrl.nss1pPos
        EditorElement.REWIND -> ctrl.rewindBtnPos
        EditorElement.FAST_FORWARD -> ctrl.fastForwardBtnPos
        EditorElement.QUICK_SAVE -> ctrl.quickSaveBtnPos
        EditorElement.QUICK_LOAD -> ctrl.quickLoadBtnPos
        EditorElement.SCREENSHOT -> ctrl.screenshotBtnPos
        EditorElement.MENU -> ctrl.menuBtnPos
    }

    fun updateElementPos(
        ctrl: OrientationControlsLayout,
        el: EditorElement,
        pos: CustomControlPos,
    ): OrientationControlsLayout = when (el) {
        EditorElement.DPAD -> ctrl.copy(dpadPos = pos)
        EditorElement.RIGHT_STICK -> ctrl.copy(rightStickPos = pos)
        EditorElement.AB_CLUSTER -> ctrl.copy(abPos = pos)
        EditorElement.BTN_A -> ctrl.copy(btnAPos = pos)
        EditorElement.BTN_B -> ctrl.copy(btnBPos = pos)
        EditorElement.BTN_X -> ctrl.copy(btnXPos = pos)
        EditorElement.BTN_Y -> ctrl.copy(btnYPos = pos)
        EditorElement.TURBO_A -> ctrl.copy(turboAPos = pos)
        EditorElement.TURBO_B -> ctrl.copy(turboBPos = pos)
        EditorElement.SELECT -> ctrl.copy(selectPos = pos)
        EditorElement.START -> ctrl.copy(startPos = pos)
        EditorElement.SHOULDER_L -> ctrl.copy(lPos = pos)
        EditorElement.SHOULDER_R -> ctrl.copy(rPos = pos)
        EditorElement.SPECIAL -> ctrl.copy(specialBtnPos = pos)
        EditorElement.NSS_COIN -> ctrl.copy(nssCoinPos = pos)
        EditorElement.NSS_1P -> ctrl.copy(nss1pPos = pos)
        EditorElement.REWIND -> ctrl.copy(rewindBtnPos = pos)
        EditorElement.FAST_FORWARD -> ctrl.copy(fastForwardBtnPos = pos)
        EditorElement.QUICK_SAVE -> ctrl.copy(quickSaveBtnPos = pos)
        EditorElement.QUICK_LOAD -> ctrl.copy(quickLoadBtnPos = pos)
        EditorElement.SCREENSHOT -> ctrl.copy(screenshotBtnPos = pos)
        EditorElement.MENU -> ctrl.copy(menuBtnPos = pos)
    }

    fun resetSelectedElement(
        ctrl: OrientationControlsLayout,
        el: EditorElement,
        defaults: OrientationControlsLayout,
    ): OrientationControlsLayout = updateElementPos(ctrl, el, posForElement(defaults, el))

    internal fun collectVisibleSnapSiblings(
        exclude: EditorElement,
        profile: SystemOverlayProfile,
        meta: PlatformLayoutMeta,
        rects: ResolvedControlRects,
        safeLeftPx: Float,
        safeTopPx: Float,
        safeW: Float,
        safeH: Float,
        mirrored: Boolean,
    ): List<SnapSibling> {
        val invW = 1f / safeW.coerceAtLeast(1f)
        val invH = 1f / safeH.coerceAtLeast(1f)
        val out = ArrayList<SnapSibling>(18)
        fun add(el: EditorElement, center: Offset, halfW: Float, halfH: Float) {
            if (el == exclude) return
            val rawX = ((center.x - safeLeftPx) * invW).coerceIn(0.02f, 0.98f)
            val x = if (mirrored) 1f - rawX else rawX
            val y = ((center.y - safeTopPx) * invH).coerceIn(0.02f, 0.98f)
            out.add(SnapSibling(el, x, y, (halfW * invW).coerceAtLeast(0.005f), (halfH * invH).coerceAtLeast(0.005f)))
        }
        if (profile.showDpad) add(EditorElement.DPAD, rects.dpadCenter, rects.dpadRadius, rects.dpadRadius)
        if (profile.showRightStick) add(EditorElement.RIGHT_STICK, rects.rightStickCenter, rects.rightStickRadius, rects.rightStickRadius)
        if (profile.showABButtons) {
            if (profile.separateABButtons) {
                add(EditorElement.BTN_A, rects.btnACenter, rects.btnARadius, rects.btnARadius)
                add(EditorElement.BTN_B, rects.btnBCenter, rects.btnBRadius, rects.btnBRadius)
                add(EditorElement.BTN_X, rects.btnXCenter, rects.btnXRadius, rects.btnXRadius)
                add(EditorElement.BTN_Y, rects.btnYCenter, rects.btnYRadius, rects.btnYRadius)
            } else {
                val abC = Offset(
                    (rects.btnACenter.x + rects.btnBCenter.x + rects.btnXCenter.x + rects.btnYCenter.x) * 0.25f,
                    (rects.btnACenter.y + rects.btnBCenter.y + rects.btnXCenter.y + rects.btnYCenter.y) * 0.25f,
                )
                add(EditorElement.AB_CLUSTER, abC, rects.btnARadius * 2.2f, rects.btnBRadius * 2.2f)
            }
        }
        if (profile.showTurboButtons) {
            add(EditorElement.TURBO_A, rects.turboACenter, rects.turboARadius, rects.turboARadius)
            add(EditorElement.TURBO_B, rects.turboBCenter, rects.turboBRadius, rects.turboBRadius)
        }
        if (meta.showSelectButton) add(EditorElement.SELECT, rects.selectCenter, rects.selectW * 0.5f, rects.selectH * 0.5f)
        if (meta.showStartButton) add(EditorElement.START, rects.startCenter, rects.startW * 0.5f, rects.startH * 0.5f)
        if (profile.showShoulders) {
            add(EditorElement.SHOULDER_L, rects.shoulderLCenter, rects.shoulderLW * 0.5f, rects.shoulderLH * 0.5f)
            add(EditorElement.SHOULDER_R, rects.shoulderRCenter, rects.shoulderRW * 0.5f, rects.shoulderRH * 0.5f)
        }
        if (meta.showSpecialPill && profile.showStartSelect) add(EditorElement.SPECIAL, rects.specialCenter, rects.specialW * 0.5f, rects.specialH * 0.5f)
        if (meta.showNssPills && profile.showStartSelect) {
            add(EditorElement.NSS_COIN, rects.nssCoinCenter, rects.nssCoinW * 0.5f, rects.nssCoinH * 0.5f)
            add(EditorElement.NSS_1P, rects.nss1pCenter, rects.nss1pW * 0.5f, rects.nss1pH * 0.5f)
        }
        if (profile.showQuickStrip && profile.showRewindBtn) add(EditorElement.REWIND, rects.rewindCenter, rects.rewindRadius, rects.rewindRadius)
        if (profile.showQuickStrip && profile.showFastForwardBtn) add(EditorElement.FAST_FORWARD, rects.fastForwardCenter, rects.fastForwardRadius, rects.fastForwardRadius)
        if (profile.showQuickStrip && profile.showQuickSaveBtn) add(EditorElement.QUICK_SAVE, rects.quickSaveCenter, rects.quickSaveRadius, rects.quickSaveRadius)
        if (profile.showQuickStrip && profile.showQuickLoadBtn) add(EditorElement.QUICK_LOAD, rects.quickLoadCenter, rects.quickLoadRadius, rects.quickLoadRadius)
        if (profile.showQuickStrip && profile.showScreenshotBtn) add(EditorElement.SCREENSHOT, rects.screenshotCenter, rects.screenshotRadius, rects.screenshotRadius)
        if (profile.showMenuBtn || !profile.showQuickStrip) add(EditorElement.MENU, rects.menuCenter, rects.menuRadius, rects.menuRadius)
        return out
    }
}
