package com.stormsnes.emulator.ui.emulator.overlay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapVert
import com.stormsnes.emulator.data.GbcaPrefs

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Upload
import com.stormsnes.emulator.model.CustomControlPos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.RightStickMapping
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import ru.stormgames.snes.NativeCore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween

private const val DPAD_DIRECTION_MASK =
    NativeCore.KEY_UP or NativeCore.KEY_DOWN or NativeCore.KEY_LEFT or NativeCore.KEY_RIGHT

private fun resolveVibrator(context: Context): Vibrator? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}.getOrNull()

private fun triggerHapticTick(vibrator: Vibrator?, enabled: Boolean) {
    if (!enabled || vibrator == null) return
    runCatching {
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(14L, 90))
        }
    }
}

private enum class QuickActionId {
    REWIND,
    FAST_FORWARD,
    QUICK_SAVE,
    QUICK_LOAD,
    SCREENSHOT,
    MENU,
    TRANSLATE,
    SPECIAL,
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
): ResolvedControlRects {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val isLandscape = w > h
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val activeControls = if (isLandscape) profile.landscapeControls else profile.portraitControls

    val safeW = (w - safeLeftPx - safeRightPx).coerceAtLeast(1f)
    val safeH = (h - safeTopPx - safeBottomPx).coerceAtLeast(1f)

    fun dpPx(v: Float): Float = v * densityPx.coerceIn(1.5f, 4.5f)
    fun ctrlScale(s: Float): Float = s.coerceIn(0.60f, 1.60f)
    val minDim = minOf(w, h)
    val dpadR = (minDim * (if (isLandscape) 0.142f else 0.150f) * baseScale * ctrlScale(activeControls.dpadPos.scale)).coerceIn(dpPx(46f), dpPx(82f))
    val rStickR = (minDim * (if (isLandscape) 0.120f else 0.132f) * baseScale * ctrlScale(activeControls.rightStickPos.scale)).coerceIn(dpPx(40f), dpPx(74f))
    val baseFaceR = (minDim * (if (isLandscape) 0.056f else 0.062f) * baseScale).coerceIn(dpPx(21f), dpPx(32f))
    val abClusterScale = ctrlScale(activeControls.abPos.scale)
    val btnAR = (baseFaceR * if (profile.separateABButtons) ctrlScale(activeControls.btnAPos.scale) else abClusterScale).coerceIn(dpPx(17f), dpPx(44f))
    val btnBR = (baseFaceR * if (profile.separateABButtons) ctrlScale(activeControls.btnBPos.scale) else abClusterScale).coerceIn(dpPx(17f), dpPx(44f))
    val btnXR = (baseFaceR * if (profile.separateABButtons) ctrlScale(activeControls.btnXPos.scale) else abClusterScale).coerceIn(dpPx(17f), dpPx(44f))
    val btnYR = (baseFaceR * if (profile.separateABButtons) ctrlScale(activeControls.btnYPos.scale) else abClusterScale).coerceIn(dpPx(17f), dpPx(44f))
    val basePillW = (minDim * (if (isLandscape) 0.136f else 0.148f) * baseScale).coerceIn(dpPx(44f), dpPx(62f))
    val selectW = (basePillW * ctrlScale(activeControls.selectPos.scale)).coerceIn(dpPx(34f), dpPx(84f))
    val selectH = selectW * 0.39f
    val startW = (basePillW * ctrlScale(activeControls.startPos.scale)).coerceIn(dpPx(34f), dpPx(84f))
    val startH = startW * 0.39f
    val baseShW = (minDim * (if (isLandscape) 0.168f else 0.215f) * baseScale).coerceIn(dpPx(58f), dpPx(82f))
    val shLW = (baseShW * ctrlScale(activeControls.lPos.scale)).coerceIn(dpPx(42f), dpPx(112f))
    val shLH = shLW * 0.40f
    val shRW = (baseShW * ctrlScale(activeControls.rPos.scale)).coerceIn(dpPx(42f), dpPx(112f))
    val shRH = shRW * 0.40f
    val specialW = (basePillW * 0.94f * ctrlScale(activeControls.specialBtnPos.scale)).coerceIn(dpPx(38f), dpPx(78f))
    val specialH = specialW * 0.39f
    val nssCoinW = (basePillW * 0.88f * ctrlScale(activeControls.nssCoinPos.scale)).coerceIn(dpPx(34f), dpPx(74f))
    val nssCoinH = nssCoinW * 0.39f
    val nss1pW = (basePillW * 0.88f * ctrlScale(activeControls.nss1pPos.scale)).coerceIn(dpPx(34f), dpPx(74f))
    val nss1pH = nss1pW * 0.39f
    val baseQBtnR = (minDim * (if (isLandscape) 0.038f else 0.044f) * baseScale).coerceIn(dpPx(14f), dpPx(20f))

    val dpadC: Offset
    val abBase: Offset
    val selectC: Offset
    val startC: Offset
    val lC: Offset
    val rC: Offset
    val spC: Offset
    val coinC: Offset
    val p1C: Offset

    when (preset) {
        OverlayLayoutPreset.CUSTOM, OverlayLayoutPreset.CLASSIC_HANDHELD -> {
            dpadC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else activeControls.dpadPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.520f else activeControls.dpadPos.yFraction))
            abBase = Offset(safeLeftPx + safeW * (if (isLandscape) 0.900f else activeControls.abPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.560f else activeControls.abPos.yFraction))
            selectC = Offset(safeLeftPx + safeW * activeControls.selectPos.xFraction, safeTopPx + safeH * activeControls.selectPos.yFraction)
            startC = Offset(safeLeftPx + safeW * activeControls.startPos.xFraction, safeTopPx + safeH * activeControls.startPos.yFraction)
            lC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else activeControls.lPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.240f else activeControls.lPos.yFraction))
            rC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else activeControls.rPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.240f else activeControls.rPos.yFraction))
            spC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else activeControls.specialBtnPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.810f else activeControls.specialBtnPos.yFraction))
            coinC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else activeControls.nssCoinPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.720f else activeControls.nssCoinPos.yFraction))
            p1C = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else activeControls.nss1pPos.xFraction), safeTopPx + safeH * (if (isLandscape) 0.810f else activeControls.nss1pPos.yFraction))
        }
        OverlayLayoutPreset.WIDE_GRIP -> {
            dpadC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.090f else 0.175f), safeTopPx + safeH * (if (isLandscape) 0.525f else 0.760f))
            abBase = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.820f), safeTopPx + safeH * (if (isLandscape) 0.560f else 0.760f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.340f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.935f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.660f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.935f))
            lC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.165f), safeTopPx + safeH * (if (isLandscape) 0.240f else 0.560f))
            rC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.835f), safeTopPx + safeH * (if (isLandscape) 0.240f else 0.560f))
            spC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.610f))
            coinC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.720f else 0.725f))
            p1C = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.810f))
        }
        OverlayLayoutPreset.COMPACT_MINIMAL -> {
            dpadC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.098f else 0.185f), safeTopPx + safeH * (if (isLandscape) 0.530f else 0.775f))
            abBase = Offset(safeLeftPx + safeW * (if (isLandscape) 0.898f else 0.810f), safeTopPx + safeH * (if (isLandscape) 0.565f else 0.775f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.098f else 0.355f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.935f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.902f else 0.645f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.935f))
            lC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.098f else 0.165f), safeTopPx + safeH * (if (isLandscape) 0.245f else 0.560f))
            rC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.902f else 0.835f), safeTopPx + safeH * (if (isLandscape) 0.245f else 0.560f))
            spC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.902f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.610f))
            coinC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.098f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.720f else 0.725f))
            p1C = Offset(safeLeftPx + safeW * (if (isLandscape) 0.098f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.810f))
        }
        OverlayLayoutPreset.FLOATING_GLASS -> {
            dpadC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.190f), safeTopPx + safeH * (if (isLandscape) 0.525f else 0.765f))
            abBase = Offset(safeLeftPx + safeW * (if (isLandscape) 0.898f else 0.805f), safeTopPx + safeH * (if (isLandscape) 0.560f else 0.765f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.345f), safeTopPx + safeH * (if (isLandscape) 0.910f else 0.930f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.655f), safeTopPx + safeH * (if (isLandscape) 0.910f else 0.930f))
            lC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.165f), safeTopPx + safeH * (if (isLandscape) 0.240f else 0.560f))
            rC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.835f), safeTopPx + safeH * (if (isLandscape) 0.240f else 0.560f))
            spC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.610f))
            coinC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.720f else 0.725f))
            p1C = Offset(safeLeftPx + safeW * (if (isLandscape) 0.095f else 0.500f), safeTopPx + safeH * (if (isLandscape) 0.810f else 0.810f))
        }
    }

    val btnA: Offset
    val btnB: Offset
    val btnX: Offset
    val btnY: Offset
    if (profile.separateABButtons) {
        btnA = Offset(
            (safeLeftPx + safeW * activeControls.btnAPos.xFraction).coerceIn(safeLeftPx + btnAR + 8f, (w - safeRightPx - btnAR - 8f).coerceAtLeast(safeLeftPx + btnAR + 8f)),
            (safeTopPx + safeH * activeControls.btnAPos.yFraction).coerceIn(safeTopPx + btnAR + 8f, (h - safeBottomPx - btnAR - 8f).coerceAtLeast(safeTopPx + btnAR + 8f)),
        )
        btnB = Offset(
            (safeLeftPx + safeW * activeControls.btnBPos.xFraction).coerceIn(safeLeftPx + btnBR + 8f, (w - safeRightPx - btnBR - 8f).coerceAtLeast(safeLeftPx + btnBR + 8f)),
            (safeTopPx + safeH * activeControls.btnBPos.yFraction).coerceIn(safeTopPx + btnBR + 8f, (h - safeBottomPx - btnBR - 8f).coerceAtLeast(safeTopPx + btnBR + 8f)),
        )
        btnX = Offset(
            (safeLeftPx + safeW * activeControls.btnXPos.xFraction).coerceIn(safeLeftPx + btnXR + 8f, (w - safeRightPx - btnXR - 8f).coerceAtLeast(safeLeftPx + btnXR + 8f)),
            (safeTopPx + safeH * activeControls.btnXPos.yFraction).coerceIn(safeTopPx + btnXR + 8f, (h - safeBottomPx - btnXR - 8f).coerceAtLeast(safeTopPx + btnXR + 8f)),
        )
        btnY = Offset(
            (safeLeftPx + safeW * activeControls.btnYPos.xFraction).coerceIn(safeLeftPx + btnYR + 8f, (w - safeRightPx - btnYR - 8f).coerceAtLeast(safeLeftPx + btnYR + 8f)),
            (safeTopPx + safeH * activeControls.btnYPos.yFraction).coerceIn(safeTopPx + btnYR + 8f, (h - safeBottomPx - btnYR - 8f).coerceAtLeast(safeTopPx + btnYR + 8f)),
        )
    } else {
        val spacingFactor = (profile.abSpacingPercent.coerceIn(100, 180) / 100f)
        val diamondArm = btnAR * 1.48f * spacingFactor
        val minCenterX = safeLeftPx + btnYR + diamondArm + 8f
        val maxCenterX = (w - safeRightPx - btnAR - diamondArm - 8f).coerceAtLeast(minCenterX)
        val cx = abBase.x.coerceIn(minCenterX, maxCenterX)
        val cy = abBase.y.coerceIn(safeTopPx + btnXR + diamondArm + 8f, (h - safeBottomPx - btnBR - diamondArm - 8f).coerceAtLeast(safeTopPx + btnXR + diamondArm + 8f))
        btnA = Offset(cx + diamondArm, cy)
        btnB = Offset(cx, cy + diamondArm)
        btnX = Offset(cx, cy - diamondArm)
        btnY = Offset(cx - diamondArm, cy)
    }

    fun clampQuick(pos: CustomControlPos): Pair<Offset, Float> {
        val r = (baseQBtnR * ctrlScale(pos.scale)).coerceIn(20f, 88f)
        val minX = safeLeftPx + r + 6f
        val maxX = (w - safeRightPx - r - 6f).coerceAtLeast(minX)
        val minY = safeTopPx + r + 6f
        val maxY = (h - safeBottomPx - r - 6f).coerceAtLeast(minY)
        return Offset(
            (safeLeftPx + safeW * pos.xFraction).coerceIn(minX, maxX),
            (safeTopPx + safeH * pos.yFraction).coerceIn(minY, maxY),
        ) to r
    }

    var (menuC, menuR) = clampQuick(activeControls.menuBtnPos)
    var (rewC, rewR) = clampQuick(activeControls.rewindBtnPos)
    var (ffC, ffR) = clampQuick(activeControls.fastForwardBtnPos)
    var (qsC, qsR) = clampQuick(activeControls.quickSaveBtnPos)
    var (qlC, qlR) = clampQuick(activeControls.quickLoadBtnPos)
    var (shC, shR) = clampQuick(activeControls.screenshotBtnPos)
    val (trC, trR) = clampQuick(activeControls.translateBtnPos)

    // Guarantee zero horizontal collision between adjacent top-bar quick buttons even on compact/cutout screens
    if (isLandscape) {
        val minGap = 6f
        if (rewC.x - rewR < menuC.x + menuR + minGap && kotlin.math.abs(rewC.y - menuC.y) < rewR + menuR) {
            rewC = rewC.copy(x = (menuC.x + menuR + minGap + rewR).coerceAtMost(w - safeRightPx - rewR - 6f))
        }
        if (ffC.x - ffR < rewC.x + rewR + minGap && kotlin.math.abs(ffC.y - rewC.y) < ffR + rewR) {
            ffC = ffC.copy(x = (rewC.x + rewR + minGap + ffR).coerceAtMost(w - safeRightPx - ffR - 6f))
        }
        if (qlC.x + qlR + minGap > shC.x - shR && kotlin.math.abs(qlC.y - shC.y) < qlR + shR) {
            qlC = qlC.copy(x = (shC.x - shR - minGap - qlR).coerceAtLeast(safeLeftPx + qlR + 6f))
        }
        if (qsC.x + qsR + minGap > qlC.x - qlR && kotlin.math.abs(qsC.y - qlC.y) < qsR + qlR) {
            qsC = qsC.copy(x = (qlC.x - qlR - minGap - qsR).coerceAtLeast(safeLeftPx + qsR + 6f))
        }
    }

    val baseTurboR = (baseFaceR * 0.72f).coerceIn(24f, 56f)
    val turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(20f, 84f)
    val turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(20f, 84f)
    val rawTurboA = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboAPos.xFraction, safeTopPx + safeH * activeControls.turboAPos.yFraction)
    } else {
        Offset(btnA.x, (btnX.y - btnXR - turboAR - 12f).coerceAtLeast(safeTopPx + turboAR + 8f))
    }
    val rawTurboB = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboBPos.xFraction, safeTopPx + safeH * activeControls.turboBPos.yFraction)
    } else {
        Offset(btnY.x, (btnX.y - btnXR - turboBR - 12f).coerceAtLeast(safeTopPx + turboBR + 8f))
    }
    val turboA = Offset(
        rawTurboA.x.coerceIn(safeLeftPx + turboAR + 8f, (w - safeRightPx - turboAR - 8f).coerceAtLeast(safeLeftPx + turboAR + 8f)),
        rawTurboA.y.coerceIn(safeTopPx + turboAR + 8f, (h - safeBottomPx - turboAR - 8f).coerceAtLeast(safeTopPx + turboAR + 8f)),
    )
    val turboB = Offset(
        rawTurboB.x.coerceIn(safeLeftPx + turboBR + 8f, (w - safeRightPx - turboBR - 8f).coerceAtLeast(safeLeftPx + turboBR + 8f)),
        rawTurboB.y.coerceIn(safeTopPx + turboBR + 8f, (h - safeBottomPx - turboBR - 8f).coerceAtLeast(safeTopPx + turboBR + 8f)),
    )

    val effDpadSwap = if (profile.swapDpadAndStick) Offset(dpadC.x, (safeTopPx + safeH * (if (isLandscape) 0.56f else 0.64f)).coerceIn(safeTopPx + dpadR + 8f, (h - safeBottomPx - dpadR - 8f).coerceAtLeast(safeTopPx + dpadR + 8f))) else dpadC
    return ResolvedControlRects(
        dpadCenter = Offset(
            effDpadSwap.x.coerceIn(safeLeftPx + dpadR + 8f, (w - safeRightPx - dpadR - 8f).coerceAtLeast(safeLeftPx + dpadR + 8f)),
            effDpadSwap.y.coerceIn(safeTopPx + dpadR + 8f, (h - safeBottomPx - dpadR - 8f).coerceAtLeast(safeTopPx + dpadR + 8f)),
        ),
        dpadRadius = dpadR,
        rightStickCenter = Offset(
            (safeLeftPx + safeW * activeControls.rightStickPos.xFraction).coerceIn(safeLeftPx + rStickR + 8f, (w - safeRightPx - rStickR - 8f).coerceAtLeast(safeLeftPx + rStickR + 8f)),
            (safeTopPx + safeH * activeControls.rightStickPos.yFraction).coerceIn(safeTopPx + rStickR + 8f, (h - safeBottomPx - rStickR - 8f).coerceAtLeast(safeTopPx + rStickR + 8f)),
        ),
        rightStickRadius = rStickR,
        btnACenter = btnA,
        btnARadius = btnAR,
        btnBCenter = btnB,
        btnBRadius = btnBR,
        btnXCenter = btnX,
        btnXRadius = btnXR,
        btnYCenter = btnY,
        btnYRadius = btnYR,
        turboACenter = turboA,
        turboARadius = turboAR,
        turboBCenter = turboB,
        turboBRadius = turboBR,
        selectCenter = Offset(
            selectC.x.coerceIn(safeLeftPx + selectW * 0.55f + 6f, (w - safeRightPx - selectW * 0.55f - 6f).coerceAtLeast(safeLeftPx + selectW * 0.55f + 6f)),
            selectC.y.coerceIn(safeTopPx + selectH * 0.5f + 6f, (h - safeBottomPx - selectH * 0.5f - 6f).coerceAtLeast(safeTopPx + selectH * 0.5f + 6f)),
        ),
        selectW = selectW,
        selectH = selectH,
        startCenter = Offset(
            startC.x.coerceIn(safeLeftPx + startW * 0.55f + 6f, (w - safeRightPx - startW * 0.55f - 6f).coerceAtLeast(safeLeftPx + startW * 0.55f + 6f)),
            startC.y.coerceIn(safeTopPx + startH * 0.5f + 6f, (h - safeBottomPx - startH * 0.5f - 6f).coerceAtLeast(safeTopPx + startH * 0.5f + 6f)),
        ),
        startW = startW,
        startH = startH,
        shoulderLCenter = Offset(
            lC.x.coerceIn(safeLeftPx + shLW * 0.5f + 8f, (w - safeRightPx - shLW * 0.5f - 8f).coerceAtLeast(safeLeftPx + shLW * 0.5f + 8f)),
            lC.y.coerceIn(safeTopPx + shLH * 0.5f + 8f, (h - safeBottomPx - shLH * 0.5f - 8f).coerceAtLeast(safeTopPx + shLH * 0.5f + 8f)),
        ),
        shoulderLW = shLW,
        shoulderLH = shLH,
        shoulderRCenter = Offset(
            rC.x.coerceIn(safeLeftPx + shRW * 0.5f + 8f, (w - safeRightPx - shRW * 0.5f - 8f).coerceAtLeast(safeLeftPx + shRW * 0.5f + 8f)),
            rC.y.coerceIn(safeTopPx + shRH * 0.5f + 8f, (h - safeBottomPx - shRH * 0.5f - 8f).coerceAtLeast(safeTopPx + shRH * 0.5f + 8f)),
        ),
        shoulderRW = shRW,
        shoulderRH = shRH,
        specialCenter = Offset(
            spC.x.coerceIn(safeLeftPx + specialW * 0.55f + 6f, (w - safeRightPx - specialW * 0.55f - 6f).coerceAtLeast(safeLeftPx + specialW * 0.55f + 6f)),
            spC.y.coerceIn(safeTopPx + specialH * 0.5f + 6f, (h - safeBottomPx - specialH * 0.5f - 6f).coerceAtLeast(safeTopPx + specialH * 0.5f + 6f)),
        ),
        specialW = specialW,
        specialH = specialH,
        nssCoinCenter = Offset(
            coinC.x.coerceIn(safeLeftPx + nssCoinW * 0.55f + 6f, (w - safeRightPx - nssCoinW * 0.55f - 6f).coerceAtLeast(safeLeftPx + nssCoinW * 0.55f + 6f)),
            coinC.y.coerceIn(safeTopPx + nssCoinH * 0.5f + 6f, (h - safeBottomPx - nssCoinH * 0.5f - 6f).coerceAtLeast(safeTopPx + nssCoinH * 0.5f + 6f)),
        ),
        nssCoinW = nssCoinW,
        nssCoinH = nssCoinH,
        nss1pCenter = Offset(
            p1C.x.coerceIn(safeLeftPx + nss1pW * 0.55f + 6f, (w - safeRightPx - nss1pW * 0.55f - 6f).coerceAtLeast(safeLeftPx + nss1pW * 0.55f + 6f)),
            p1C.y.coerceIn(safeTopPx + nss1pH * 0.5f + 6f, (h - safeBottomPx - nss1pH * 0.5f - 6f).coerceAtLeast(safeTopPx + nss1pH * 0.5f + 6f)),
        ),
        nss1pW = nss1pW,
        nss1pH = nss1pH,
        translateCenter = trC,
        translateRadius = trR,
        menuCenter = menuC,
        menuRadius = menuR,
        rewindCenter = rewC,
        rewindRadius = rewR,
        fastForwardCenter = ffC,
        fastForwardRadius = ffR,
        quickSaveCenter = qsC,
        quickSaveRadius = qsR,
        quickLoadCenter = qlC,
        quickLoadRadius = qlR,
        screenshotCenter = shC,
        screenshotRadius = shR,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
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
    onTakeScreenshot: () -> Unit = {},
    onTranslateTap: () -> Unit = {},
    onSpecialAction: () -> Unit = {},
    modifier: Modifier = Modifier,
    onTurboMaskChanged: (Int) -> Unit = {},
    hideGameplayControls: Boolean = false,
) {
    val context = LocalContext.current
    val vibrator = remember(context) { resolveVibrator(context) }
    val style = remember(profile.buttonStyle, profile.customAccentColorHex) { OverlayCustomizationKit.applyAccentTint(ButtonThemeManager.resolve(profile.buttonStyle), profile.customAccentColorHex) }
    val alpha = (profile.opacityPercent.coerceIn(20, 100) / 100f)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val showShoulders = profile.showShoulders
    val rightStickMapping = remember(profile.rightStickMapping) { RightStickMapping.fromKey(profile.rightStickMapping) }

    var activeTouchMask by remember { mutableIntStateOf(0) }
    val touchMaskProvider = remember { { activeTouchMask } }
    var activeTurboMask by remember { mutableIntStateOf(0) }
    val turboMaskProvider = remember { { activeTurboMask } }
    val pointerButtons = remember { mutableMapOf<Int, Int>() }
    val pointerTurboButtons = remember { mutableMapOf<Int, Int>() }
    val quickBounds = remember { mutableStateMapOf<QuickActionId, Rect>() }
    val pointerQuickButtons = remember { mutableMapOf<Int, QuickActionId>() }
    val quickCallbacks = remember { mutableMapOf<QuickActionId, () -> Unit>() }

    var stickDx by remember { mutableFloatStateOf(0f) }
    var stickDy by remember { mutableFloatStateOf(0f) }
    var stickPointerId by remember { mutableIntStateOf(-1) }
    val stickDxProvider = remember { { stickDx } }
    val stickDyProvider = remember { { stickDy } }

    var rightStickDx by remember { mutableFloatStateOf(0f) }
    var rightStickDy by remember { mutableFloatStateOf(0f) }
    var rightStickPointerId by remember { mutableIntStateOf(-1) }
    var rightStickHotkeyDir by remember { mutableIntStateOf(0) }
    val rightStickDxProvider = remember { { rightStickDx } }
    val rightStickDyProvider = remember { { rightStickDy } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val isLandscape = w > h
        val activeControls = if (isLandscape) profile.landscapeControls else profile.portraitControls

        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val safeDrawing = WindowInsets.safeDrawing
        val safeLeftPx = safeDrawing.getLeft(density, layoutDirection).toFloat()
        val safeTopPx = safeDrawing.getTop(density).toFloat()
        val safeRightPx = safeDrawing.getRight(density, layoutDirection).toFloat()
        val safeBottomPx = safeDrawing.getBottom(density).toFloat()

        val densityPx = density.density
        val rects = remember(
            w, h, system, isLandscape, preset, profile, baseScale, activeControls,
            safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, densityPx,
        ) {
            computeOverlayControlRects(
                width = w,
                height = h,
                system = system,
                profile = profile,
                safeLeftPx = safeLeftPx,
                safeTopPx = safeTopPx,
                safeRightPx = safeRightPx,
                safeBottomPx = safeBottomPx,
                densityPx = densityPx,
            )
        }

        fun resolveDirectionalMask(dx: Float, dy: Float): Int {
            val dist = hypot(dx, dy)
            if (profile.useAnalogStick) {
                val deadzone = rects.dpadRadius * 0.14f
                if (dist < deadzone) return 0
                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                if (angle < 0.0) angle += 360.0
                return when {
                    angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_RIGHT
                    angle < 67.5 -> NativeCore.KEY_RIGHT or NativeCore.KEY_DOWN
                    angle < 112.5 -> NativeCore.KEY_DOWN
                    angle < 157.5 -> NativeCore.KEY_DOWN or NativeCore.KEY_LEFT
                    angle < 202.5 -> NativeCore.KEY_LEFT
                    angle < 247.5 -> NativeCore.KEY_LEFT or NativeCore.KEY_UP
                    angle < 292.5 -> NativeCore.KEY_UP
                    else -> NativeCore.KEY_UP or NativeCore.KEY_RIGHT
                }
            }
            val dead = rects.dpadRadius * 0.22f
            var mask = 0
            if (dx < -dead) mask = mask or NativeCore.KEY_LEFT
            if (dx > dead) mask = mask or NativeCore.KEY_RIGHT
            if (dy < -dead) mask = mask or NativeCore.KEY_UP
            if (dy > dead) mask = mask or NativeCore.KEY_DOWN
            return mask
        }

        fun updateStickDisplacement(dx: Float, dy: Float) {
            val maxTravel = rects.dpadRadius * 0.44f
            val dist = hypot(dx, dy)
            if (dist > maxTravel && dist > 0.001f) {
                val s = maxTravel / dist
                stickDx = dx * s
                stickDy = dy * s
            } else {
                stickDx = dx
                stickDy = dy
            }
        }

        fun updateRightStickDisplacement(dx: Float, dy: Float) {
            val maxTravel = rects.rightStickRadius * 0.44f
            val dist = hypot(dx, dy)
            if (dist > maxTravel && dist > 0.001f) {
                val s = maxTravel / dist
                rightStickDx = dx * s
                rightStickDy = dy * s
            } else {
                rightStickDx = dx
                rightStickDy = dy
            }
        }

        fun resolveRightStickKeyMasks(dx: Float, dy: Float): Pair<Int, Int> {
            val dist = hypot(dx, dy)
            val deadzone = rects.rightStickRadius * 0.18f
            if (dist < deadzone) {
                rightStickHotkeyDir = 0
                return 0 to 0
            }
            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
            if (angle < 0.0) angle += 360.0

            return when (rightStickMapping) {
                RightStickMapping.DPAD -> {
                    val m = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_RIGHT
                        angle < 67.5 -> NativeCore.KEY_RIGHT or NativeCore.KEY_DOWN
                        angle < 112.5 -> NativeCore.KEY_DOWN
                        angle < 157.5 -> NativeCore.KEY_DOWN or NativeCore.KEY_LEFT
                        angle < 202.5 -> NativeCore.KEY_LEFT
                        angle < 247.5 -> NativeCore.KEY_LEFT or NativeCore.KEY_UP
                        angle < 292.5 -> NativeCore.KEY_UP
                        else -> NativeCore.KEY_UP or NativeCore.KEY_RIGHT
                    }
                    m to 0
                }
                RightStickMapping.AB_LR -> {
                    val leftBit = NativeCore.KEY_L
                    val upBit = NativeCore.KEY_R
                    val m = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_A
                        angle < 67.5 -> NativeCore.KEY_A or NativeCore.KEY_B
                        angle < 112.5 -> NativeCore.KEY_B
                        angle < 157.5 -> NativeCore.KEY_B or leftBit
                        angle < 202.5 -> leftBit
                        angle < 247.5 -> leftBit or upBit
                        angle < 292.5 -> upBit
                        else -> upBit or NativeCore.KEY_A
                    }
                    m to 0
                }
                RightStickMapping.TURBO_AB -> {
                    val leftBit = NativeCore.KEY_L
                    val upBit = NativeCore.KEY_R
                    val t = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_A
                        angle < 67.5 -> NativeCore.KEY_A or NativeCore.KEY_B
                        angle < 112.5 -> NativeCore.KEY_B
                        angle < 157.5 -> NativeCore.KEY_B or leftBit
                        angle < 202.5 -> leftBit
                        angle < 247.5 -> leftBit or upBit
                        angle < 292.5 -> upBit
                        else -> upBit or NativeCore.KEY_A
                    }
                    0 to t
                }
                RightStickMapping.HOTKEYS -> {
                    val activateThreshold = rects.rightStickRadius * 0.50f
                    val releaseThreshold = rects.rightStickRadius * 0.24f
                    if (dist < releaseThreshold) {
                        rightStickHotkeyDir = 0
                    } else if (dist >= activateThreshold) {
                        val dir = if (abs(dx) >= abs(dy)) {
                            if (dx >= 0f) 1 else 2
                        } else {
                            if (dy < 0f) 3 else 4
                        }
                        if (rightStickHotkeyDir != dir) {
                            rightStickHotkeyDir = dir
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            when (dir) {
                                1 -> onToggleFastForward()
                                2 -> onRewindTap()
                                3 -> onQuickSave()
                                4 -> onQuickLoad()
                                5 -> onTakeScreenshot()
                            }
                        }
                    }
                    0 to 0
                }
            }
        }

        fun resolveNonDpadMaskAt(pt: Offset): Int {
            fun distSqTo(c: Offset): Float {
                val cx = pt.x - c.x
                val cy = pt.y - c.y
                return cx * cx + cy * cy
            }
            if (profile.showABButtons) {
                val candidates = listOf(
                    Triple(NativeCore.KEY_A, rects.btnACenter, rects.btnARadius),
                    Triple(NativeCore.KEY_B, rects.btnBCenter, rects.btnBRadius),
                    Triple(NativeCore.KEY_X, rects.btnXCenter, rects.btnXRadius),
                    Triple(NativeCore.KEY_Y, rects.btnYCenter, rects.btnYRadius),
                )
                var bestKey = 0
                var bestDist = Float.MAX_VALUE
                for ((key, c, r) in candidates) {
                    val hr2 = (r * 1.16f) * (r * 1.16f)
                    val d = distSqTo(c)
                    if (d <= hr2 && d < bestDist) {
                        bestDist = d
                        bestKey = key
                    }
                }
                if (bestKey != 0) return bestKey
            }

            fun insideRect(c: Offset, rw: Float, rh: Float): Boolean {
                return abs(pt.x - c.x) <= rw * 0.60f && abs(pt.y - c.y) <= rh * 0.85f
            }
            if (profile.showStartSelect) {
                if (insideRect(rects.selectCenter, rects.selectW, rects.selectH)) return NativeCore.KEY_SELECT
                if (insideRect(rects.startCenter, rects.startW, rects.startH)) return NativeCore.KEY_START
                if (system == ConsoleSystem.NSS) {
                    if (insideRect(rects.nssCoinCenter, rects.nssCoinW, rects.nssCoinH)) return NativeCore.KEY_COIN
                    if (insideRect(rects.nss1pCenter, rects.nss1pW, rects.nss1pH)) return NativeCore.KEY_1P
                    if (insideRect(rects.specialCenter, rects.specialW, rects.specialH)) return NativeCore.KEY_INST
                }
            }
            if (showShoulders && insideRect(rects.shoulderLCenter, rects.shoulderLW, rects.shoulderLH)) return NativeCore.KEY_L
            if (showShoulders && insideRect(rects.shoulderRCenter, rects.shoulderRW, rects.shoulderRH)) return NativeCore.KEY_R
            return 0
        }

        fun resolveTurboMaskAt(pt: Offset): Int {
            if (!profile.showTurboButtons) return 0
            fun distSqTo(c: Offset): Float {
                val cx = pt.x - c.x
                val cy = pt.y - c.y
                return cx * cx + cy * cy
            }
            val hitR2A = (rects.turboARadius * 1.24f) * (rects.turboARadius * 1.24f)
            val hitR2B = (rects.turboBRadius * 1.24f) * (rects.turboBRadius * 1.24f)
            if (distSqTo(rects.turboACenter) <= hitR2A) return NativeCore.KEY_A
            if (distSqTo(rects.turboBCenter) <= hitR2B) return NativeCore.KEY_B
            return 0
        }

        fun isInsideDpadArea(pt: Offset, radiusMultiplier: Float = 1.25f): Boolean {
            if (!profile.showDpad) return false
            val dx = pt.x - rects.dpadCenter.x
            val dy = pt.y - rects.dpadCenter.y
            val hitR = rects.dpadRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideRightStickArea(pt: Offset, radiusMultiplier: Float = 1.25f): Boolean {
            if (!profile.showRightStick) return false
            val dx = pt.x - rects.rightStickCenter.x
            val dy = pt.y - rects.rightStickCenter.y
            val hitR = rects.rightStickRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun dispatchQuickActionAt(pt: Offset): QuickActionId? {
            for ((id, rect) in quickBounds) {
                if (rect.contains(pt)) {
                    quickCallbacks[id]?.invoke()
                    return id
                }
            }
            return null
        }

        // Multi-touch surface capturing all physical-style virtual buttons
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alpha)
                .pointerInteropFilter { ev ->
                    val action = ev.actionMasked
                    val idx = ev.actionIndex
                    var changed = false
                    when (action) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                            val pid = ev.getPointerId(idx)
                            val pt = Offset(ev.getX(idx), ev.getY(idx))
                            val quickId = dispatchQuickActionAt(pt)
                            if (quickId != null) {
                                pointerQuickButtons[pid] = quickId
                            } else if (!hideGameplayControls) {
                                if (stickPointerId == -1 && isInsideDpadArea(pt, 1.25f)) {
                                    stickPointerId = pid
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    updateStickDisplacement(dx, dy)
                                    pointerButtons[pid] = resolveDirectionalMask(dx, dy)
                                    changed = true
                                } else if (rightStickPointerId == -1 && isInsideRightStickArea(pt, 1.25f)) {
                                    rightStickPointerId = pid
                                    val dx = pt.x - rects.rightStickCenter.x
                                    val dy = pt.y - rects.rightStickCenter.y
                                    updateRightStickDisplacement(dx, dy)
                                    val (rm, rtm) = resolveRightStickKeyMasks(dx, dy)
                                    if (rm != 0) pointerButtons[pid] = rm
                                    if (rtm != 0) pointerTurboButtons[pid] = rtm
                                    changed = true
                                } else {
                                    val mask = resolveNonDpadMaskAt(pt)
                                    if (mask != 0) {
                                        pointerButtons[pid] = mask
                                        changed = true
                                    } else {
                                        val tMask = resolveTurboMaskAt(pt)
                                        if (tMask != 0) {
                                            pointerTurboButtons[pid] = tMask
                                            changed = true
                                        }
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            for (i in 0 until ev.pointerCount) {
                                val pid = ev.getPointerId(i)
                                if (pid in pointerQuickButtons || hideGameplayControls) continue
                                val pt = Offset(ev.getX(i), ev.getY(i))
                                if (pid == stickPointerId) {
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    if (profile.useAnalogStick || isInsideDpadArea(pt, 1.32f)) {
                                        updateStickDisplacement(dx, dy)
                                        val mask = resolveDirectionalMask(dx, dy)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    } else {
                                        stickPointerId = -1
                                        stickDx = 0f
                                        stickDy = 0f
                                        val mask = resolveNonDpadMaskAt(pt)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    }
                                } else if (pid == rightStickPointerId) {
                                    val dx = pt.x - rects.rightStickCenter.x
                                    val dy = pt.y - rects.rightStickCenter.y
                                    updateRightStickDisplacement(dx, dy)
                                    val (rm, rtm) = resolveRightStickKeyMasks(dx, dy)
                                    val prevRm = pointerButtons[pid] ?: 0
                                    if (rm != prevRm) {
                                        if (rm == 0) pointerButtons.remove(pid) else pointerButtons[pid] = rm
                                        changed = true
                                    }
                                    val prevRtm = pointerTurboButtons[pid] ?: 0
                                    if (rtm != prevRtm) {
                                        if (rtm == 0) pointerTurboButtons.remove(pid) else pointerTurboButtons[pid] = rtm
                                        changed = true
                                    }
                                } else if (stickPointerId == -1 && isInsideDpadArea(pt, 1.25f)) {
                                    stickPointerId = pid
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    updateStickDisplacement(dx, dy)
                                    val mask = resolveDirectionalMask(dx, dy)
                                    val prev = pointerButtons[pid] ?: 0
                                    if (mask != prev) {
                                        pointerButtons[pid] = mask
                                        changed = true
                                    }
                                } else {
                                    val mask = resolveNonDpadMaskAt(pt)
                                    val prev = pointerButtons[pid] ?: 0
                                    if (mask != prev) {
                                        if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                        changed = true
                                    }
                                    val tMask = if (mask == 0) resolveTurboMaskAt(pt) else 0
                                    val prevTurbo = pointerTurboButtons[pid] ?: 0
                                    if (tMask != prevTurbo) {
                                        if (tMask == 0) pointerTurboButtons.remove(pid) else pointerTurboButtons[pid] = tMask
                                        changed = true
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                            val pid = ev.getPointerId(idx)
                            pointerQuickButtons.remove(pid)
                            if (pid == stickPointerId) {
                                stickPointerId = -1
                                stickDx = 0f
                                stickDy = 0f
                            }
                            if (pid == rightStickPointerId) {
                                rightStickPointerId = -1
                                rightStickDx = 0f
                                rightStickDy = 0f
                                rightStickHotkeyDir = 0
                            }
                            if (pointerButtons.remove(pid) != null) changed = true
                            if (pointerTurboButtons.remove(pid) != null) changed = true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            pointerQuickButtons.clear()
                            stickPointerId = -1
                            stickDx = 0f
                            stickDy = 0f
                            rightStickPointerId = -1
                            rightStickDx = 0f
                            rightStickDy = 0f
                            rightStickHotkeyDir = 0
                            if (pointerButtons.isNotEmpty()) {
                                pointerButtons.clear()
                                changed = true
                            }
                            if (pointerTurboButtons.isNotEmpty()) {
                                pointerTurboButtons.clear()
                                changed = true
                            }
                        }
                    }
                    if (changed) {
                        var combined = 0
                        for (m in pointerButtons.values) combined = combined or m
                        val prevCombined = activeTouchMask
                        if (combined != prevCombined) {
                            val newlyPressed = combined and prevCombined.inv()
                            if (newlyPressed != 0) {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                            }
                            activeTouchMask = combined
                            onKeyMaskChanged(combined)
                        }
                        var combinedTurbo = 0
                        for (m in pointerTurboButtons.values) combinedTurbo = combinedTurbo or m
                        if (combinedTurbo != activeTurboMask) {
                            if ((combinedTurbo and activeTurboMask.inv()) != 0) {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                            }
                            activeTurboMask = combinedTurbo
                            onTurboMaskChanged(combinedTurbo)
                        }
                    }
                    pointerButtons.isNotEmpty() || pointerTurboButtons.isNotEmpty() || stickPointerId != -1 || rightStickPointerId != -1 || pointerQuickButtons.isNotEmpty()
                },
        ) {
            val gameplayAlpha by animateFloatAsState(
                targetValue = if (hideGameplayControls) 0f else 1f,
                animationSpec = tween(200),
                label = "gameplayOverlayFade",
            )
            if (gameplayAlpha > 0.01f) {
            Box(modifier = Modifier.fillMaxSize().alpha(gameplayAlpha)) {
            if (profile.showDpad) {
                if (profile.useAnalogStick) {
                    ModernAnalogStick(
                        center = rects.dpadCenter,
                        isArcadeLever = (system == ConsoleSystem.NSS),
                        radius = rects.dpadRadius,
                        stickDxProvider = stickDxProvider,
                        stickDyProvider = stickDyProvider,
                        style = style,
                        touchMaskProvider = touchMaskProvider,
                        stickStyle = profile.stickStyle,
                    )
                } else {
                    Modern3DDpad(
                        center = rects.dpadCenter,
                        radius = rects.dpadRadius,
                        style = style,
                        touchMaskProvider = touchMaskProvider,
                    )
                }
            }

            if (profile.showRightStick) {
                val rBadge = when (rightStickMapping) {
                    RightStickMapping.DPAD -> "D"
                    RightStickMapping.AB_LR -> "R"
                    RightStickMapping.TURBO_AB -> "T"
                    RightStickMapping.HOTKEYS -> "H"
                }
                ModernAnalogStick(
                    center = rects.rightStickCenter,
                    radius = rects.rightStickRadius,
                    stickDxProvider = rightStickDxProvider,
                    stickDyProvider = rightStickDyProvider,
                    style = style,
                    touchMaskProvider = touchMaskProvider,
                        stickStyle = profile.stickStyle,
                    centerBadge = rBadge,
                )
            }

            if (profile.showABButtons) {
                ConcaveCircleButton(
                    label = "Y",
                    center = rects.btnYCenter,
                    radius = rects.btnYRadius,
                    topColor = style.btnYTop,
                    bottomColor = style.btnYBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_Y,
                    touchMaskProvider = touchMaskProvider,
                    overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["Y"]),
                )
                ConcaveCircleButton(
                    label = "X",
                    center = rects.btnXCenter,
                    radius = rects.btnXRadius,
                    topColor = style.btnXTop,
                    bottomColor = style.btnXBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_X,
                    touchMaskProvider = touchMaskProvider,
                    overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["X"]),
                )
                ConcaveCircleButton(
                    label = "B",
                    center = rects.btnBCenter,
                    radius = rects.btnBRadius,
                    topColor = style.btnBTop,
                    bottomColor = style.btnBBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_B,
                    touchMaskProvider = touchMaskProvider,
                    overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["B"]),
                )
                ConcaveCircleButton(
                    label = "A",
                    center = rects.btnACenter,
                    radius = rects.btnARadius,
                    topColor = style.btnATop,
                    bottomColor = style.btnABottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_A,
                    touchMaskProvider = touchMaskProvider,
                    overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["A"]),
                )
            }

            if (profile.showTurboButtons) {
                ConcaveCircleButton(
                    label = "B+",
                    center = rects.turboBCenter,
                    radius = rects.turboBRadius,
                    topColor = style.btnBTop.copy(alpha = 0.88f),
                    bottomColor = style.btnBBottom.copy(alpha = 0.88f),
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_B,
                    touchMaskProvider = turboMaskProvider,
                )
                ConcaveCircleButton(
                    label = "A+",
                    center = rects.turboACenter,
                    radius = rects.turboARadius,
                    topColor = style.btnATop.copy(alpha = 0.88f),
                    bottomColor = style.btnABottom.copy(alpha = 0.88f),
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_A,
                    touchMaskProvider = turboMaskProvider,
                )
            }

            if (profile.showStartSelect) {
                PillButton(
                    label = "SELECT",
                    center = rects.selectCenter,
                    widthPx = rects.selectW,
                    heightPx = rects.selectH,
                    bgColor = style.pillBg,
                    borderColor = style.dpadBorder,
                    glowColor = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_SELECT,
                    touchMaskProvider = touchMaskProvider,
                )
                PillButton(
                    label = "START",
                    center = rects.startCenter,
                    widthPx = rects.startW,
                    heightPx = rects.startH,
                    bgColor = style.pillBg,
                    borderColor = style.dpadBorder,
                    glowColor = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_START,
                    touchMaskProvider = touchMaskProvider,
                )
                if (system == ConsoleSystem.NSS) {
                    PillButton(
                        label = "COIN",
                        center = rects.nssCoinCenter,
                        widthPx = rects.nssCoinW,
                        heightPx = rects.nssCoinH,
                        bgColor = style.pillBg,
                        borderColor = style.glow,
                        glowColor = style.glow,
                        textColor = style.labelColor,
                        keyBit = NativeCore.KEY_COIN,
                        touchMaskProvider = touchMaskProvider,
                    )
                    PillButton(
                        label = "1P",
                        center = rects.nss1pCenter,
                        widthPx = rects.nss1pW,
                        heightPx = rects.nss1pH,
                        bgColor = style.pillBg,
                        borderColor = style.glow,
                        glowColor = style.glow,
                        textColor = style.labelColor,
                        keyBit = NativeCore.KEY_1P,
                        touchMaskProvider = touchMaskProvider,
                    )
                    PillButton(
                        label = "INST",
                        center = rects.specialCenter,
                        widthPx = rects.specialW,
                        heightPx = rects.specialH,
                        bgColor = style.pillBg,
                        borderColor = style.dpadBorder,
                        glowColor = style.glow,
                        textColor = style.labelColor,
                        keyBit = NativeCore.KEY_INST,
                        touchMaskProvider = touchMaskProvider,
                    )
                }
            }

            if (showShoulders) {
                ShoulderButton(
                    label = "L",
                    isLeft = true,
                    center = rects.shoulderLCenter,
                    widthPx = rects.shoulderLW,
                    heightPx = rects.shoulderLH,
                    topColor = style.shoulderTop,
                    bottomColor = style.shoulderBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_L,
                    touchMaskProvider = touchMaskProvider,
                )
                ShoulderButton(
                    label = "R",
                    isLeft = false,
                    center = rects.shoulderRCenter,
                    widthPx = rects.shoulderRW,
                    heightPx = rects.shoulderRH,
                    topColor = style.shoulderTop,
                    bottomColor = style.shoulderBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = NativeCore.KEY_R,
                    touchMaskProvider = touchMaskProvider,
                )
            }
            }
            }
        }

        // 5 SEPARATE INDEPENDENTLY POSITIONABLE QUICK ACTION BUTTONS (STORM DS Parity!)
        // Unified Collapsible Top Hotkey Drawer (hidden by default like STORM SATURN, wrapped into 2 rows)
        quickBounds.clear()
        quickCallbacks.clear()
        var hotkeysExpanded by remember { mutableStateOf(false) }
        val showAnyQuick = profile.showQuickStrip
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp, start = 12.dp, end = 12.dp)
                .alpha(alpha.coerceIn(0.45f, 1.0f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (profile.showMenuBtn || !showAnyQuick) {
                    StormDrawerIconButton(
                        icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["MENU"]) ?: Icons.Filled.Menu,
                        accent = Color.White,
                        borderGlow = style.glow,
                        active = false,
                        sizeDp = 38.dp,
                        onClick = {
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            onOpenMenu()
                        },
                    )
                }
                if (showAnyQuick) {
                    StormDrawerIconButton(
                        icon = if (hotkeysExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        accent = if (hotkeysExpanded) style.glow else Color(0xFFCBD5E1),
                        borderGlow = style.glow,
                        active = hotkeysExpanded,
                        sizeDp = 38.dp,
                        onClick = {
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            hotkeysExpanded = !hotkeysExpanded
                        },
                    )
                }
            }
            if (showAnyQuick && hotkeysExpanded) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xD80A0E18))
                        .border(1.2.dp, style.glow.copy(alpha = 0.50f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (profile.showRewindBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["REWIND"]) ?: Icons.Filled.History,
                                accent = Color(0xFF94A3B8),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onRewindTap() },
                            )
                        }
                        if (profile.showFastForwardBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["FAST_FORWARD"]) ?: Icons.Filled.FastForward,
                                accent = style.glow,
                                borderGlow = style.glow,
                                active = fastForwardActive,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onToggleFastForward() },
                            )
                        }
                        if (profile.showQuickSaveBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["QUICK_SAVE"]) ?: Icons.Filled.Save,
                                accent = Color(0xFF38BDF8),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onQuickSave() },
                            )
                        }
                        if (profile.showQuickLoadBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["QUICK_LOAD"]) ?: Icons.Filled.Upload,
                                accent = Color(0xFFA855F7),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onQuickLoad() },
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (profile.showScreenshotBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["SCREENSHOT"]) ?: Icons.Filled.CameraAlt,
                                accent = Color(0xFF00E5FF),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onTakeScreenshot() },
                            )
                        }
                        StormDrawerIconButton(
                            icon = Icons.Filled.SportsEsports,
                            accent = if (profile.useAnalogStick) style.glow else Color(0xFFE2E8F0),
                            borderGlow = style.glow,
                            active = profile.useAnalogStick,
                            onClick = {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                                GbcaPrefs.saveOverlayProfile(system, profile.copy(useAnalogStick = !profile.useAnalogStick))
                            },
                        )
                        StormDrawerIconButton(
                            icon = Icons.Filled.SwapVert,
                            accent = if (profile.swapDpadAndStick) style.glow else Color(0xFFE2E8F0),
                            borderGlow = style.glow,
                            active = profile.swapDpadAndStick,
                            onClick = {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                                GbcaPrefs.saveOverlayProfile(system, profile.copy(swapDpadAndStick = !profile.swapDpadAndStick))
                            },
                        )

                    }
                }
            }
        }
    }
}


@Composable
private fun StormDrawerIconButton(
    icon: ImageVector,
    accent: Color,
    borderGlow: Color,
    active: Boolean,
    onClick: () -> Unit,
    sizeDp: androidx.compose.ui.unit.Dp = 42.dp,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(if (active) borderGlow.copy(alpha = 0.28f) else Color(0xCC111827))
            .border(
                width = if (active) 1.6.dp else 1.1.dp,
                color = if (active) borderGlow else borderGlow.copy(alpha = 0.42f),
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) borderGlow else accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun buildUnifiedCrossPath(
    cx: Float,
    cy: Float,
    armWidth: Float,
    armLen: Float,
    outerCornerRadius: Float,
    innerFilletRadius: Float,
): Path {
    val hw = armWidth * 0.5f
    val hl = armLen * 0.5f
    val maxCorner = (hl - hw) * 0.45f
    val rOut = outerCornerRadius.coerceIn(1f, minOf(hw * 0.85f, maxCorner))
    val rIn = innerFilletRadius.coerceIn(1f, (hl - hw - rOut).coerceAtLeast(1f))

    val x0 = cx - hl
    val x1 = cx - hw
    val x2 = cx + hw
    val x3 = cx + hl
    val y0 = cy - hl
    val y1 = cy - hw
    val y2 = cy + hw
    val y3 = cy + hl

    return Path().apply {
        moveTo(x1 + rOut, y0)
        lineTo(x2 - rOut, y0)
        quadraticTo(x2, y0, x2, y0 + rOut)
        lineTo(x2, y1 - rIn)
        quadraticTo(x2, y1, x2 + rIn, y1)
        lineTo(x3 - rOut, y1)
        quadraticTo(x3, y1, x3, y1 + rOut)
        lineTo(x3, y2 - rOut)
        quadraticTo(x3, y2, x3 - rOut, y2)
        lineTo(x2 + rIn, y2)
        quadraticTo(x2, y2, x2, y2 + rIn)
        lineTo(x2, y3 - rOut)
        quadraticTo(x2, y3, x2 - rOut, y3)
        lineTo(x1 + rOut, y3)
        quadraticTo(x1, y3, x1, y3 - rOut)
        lineTo(x1, y2 + rIn)
        quadraticTo(x1, y2, x1 - rIn, y2)
        lineTo(x0 + rOut, y2)
        quadraticTo(x0, y2, x0, y2 - rOut)
        lineTo(x0, y1 + rOut)
        quadraticTo(x0, y1, x0 + rOut, y1)
        lineTo(x1 - rIn, y1)
        quadraticTo(x1, y1, x1, y1 - rIn)
        lineTo(x1, y0 + rOut)
        quadraticTo(x1, y0, x1 + rOut, y0)
        close()
    }
}

@Composable
private fun Modern3DDpad(
    center: Offset,
    radius: Float,
    style: GbcaButtonStyle,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val upPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_UP) != 0 } }
    val downPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_DOWN) != 0 } }
    val leftPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_LEFT) != 0 } }
    val rightPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_RIGHT) != 0 } }

    val dpadSpring = remember { spring<Float>(stiffness = 900f, dampingRatio = 0.70f) }
    val upAnim by animateFloatAsState(if (upPressed) 1f else 0f, dpadSpring, label = "dpadUp")
    val downAnim by animateFloatAsState(if (downPressed) 1f else 0f, dpadSpring, label = "dpadDown")
    val leftAnim by animateFloatAsState(if (leftPressed) 1f else 0f, dpadSpring, label = "dpadLeft")
    val rightAnim by animateFloatAsState(if (rightPressed) 1f else 0f, dpadSpring, label = "dpadRight")

    val wellR = radius * 1.04f
    val armWidth = radius * 0.56f
    val armLen = radius * 1.78f
    val outerCornerR = armWidth * 0.22f
    val innerFilletR = armWidth * 0.16f
    val centerDimpleRadius = armWidth * 0.34f
    val crossBoxHalf = radius * 1.15f
    val crossBoxDp = with(density) { (crossBoxHalf * 2f).toDp() }
    val normalStrokePx = with(density) { 1.5.dp.toPx() }
    val pressedStrokePx = with(density) { 2.4.dp.toPx() }

    val wellBrush = remember(center, wellR, style) {
        Brush.radialGradient(
            colors = listOf(
                Color(0xBB05070D),
                style.dpadBgBottom.copy(alpha = 0.56f),
                style.dpadBgBottom.copy(alpha = 0.34f),
            ),
            center = center,
            radius = wellR,
        )
    }
    val crossBodyBrush = remember(crossBoxHalf, armLen, style) {
        Brush.verticalGradient(
            colors = listOf(style.dpadBgTop, style.dpadBgBottom),
            startY = crossBoxHalf - armLen * 0.5f,
            endY = crossBoxHalf + armLen * 0.5f,
        )
    }
    val crossPathLocal = remember(crossBoxHalf, armWidth, armLen, outerCornerR, innerFilletR) {
        buildUnifiedCrossPath(
            cx = crossBoxHalf,
            cy = crossBoxHalf,
            armWidth = armWidth,
            armLen = armLen,
            outerCornerRadius = outerCornerR,
            innerFilletRadius = innerFilletR,
        )
    }
    val baseChevronColor = remember(style) { style.labelColor.copy(alpha = 0.44f) }

    // 1. Grounded circular housing well + dynamic contact shadow shifting opposite pressed direction
    Canvas(modifier = Modifier.fillMaxSize()) {
        val tiltX = rightAnim - leftAnim
        val tiltY = downAnim - upAnim
        val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)

        drawCircle(brush = wellBrush, radius = wellR, center = center)
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.48f), style.glow.copy(alpha = 0.72f), press * 0.45f),
            radius = wellR,
            center = center,
            style = Stroke(width = 2.4f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = wellR - 2.4f,
            center = center,
            style = Stroke(width = 1.2f),
        )

        // Contact shadow shifts opposite the depressed side (tighter under pressed arm, deeper under lifted arm)
        val shadowOffset = Offset(
            x = -tiltX * 3.4f,
            y = 4.2f * (1f - 0.35f * press) - tiltY * 2.6f,
        )
        val shadowPath = buildUnifiedCrossPath(
            cx = center.x + shadowOffset.x,
            cy = center.y + shadowOffset.y,
            armWidth = armWidth,
            armLen = armLen,
            outerCornerRadius = outerCornerR,
            innerFilletRadius = innerFilletR,
        )
        drawPath(
            path = shadowPath,
            color = Color.Black.copy(alpha = 0.58f - 0.10f * press),
        )
    }

    // 2. Physical 3D rocking cross body
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (center.x - crossBoxHalf).roundToInt(),
                    (center.y - crossBoxHalf).roundToInt(),
                )
            }
            .size(crossBoxDp)
            .graphicsLayer {
                val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)
                // Clean straight inward-depression without perspective skew distortion
                val s = 1f - 0.022f * press
                scaleX = s
                scaleY = s
                translationX = 0f
                translationY = 1.6f * press
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(crossBoxHalf, crossBoxHalf)
            val tiltX = rightAnim - leftAnim
            val tiltY = downAnim - upAnim
            val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)
            val halfArmL = armLen * 0.5f
            val armDist = armLen * 0.33f
            val chevronWidth = armWidth * 0.30f
            val chevronDepth = armWidth * 0.16f

            clipPath(crossPathLocal) {
                // Unified cross body fill
                drawPath(path = crossPathLocal, brush = crossBodyBrush)

                // Dynamic rocker tilt shading: lifted edge highlight + depressed side darkening
                if (press > 0.005f) {
                    val vecMag = hypot(tiltX, tiltY).coerceAtLeast(0.001f)
                    val nx = tiltX / vecMag
                    val ny = tiltY / vecMag
                    val span = halfArmL * 0.92f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f * press),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.24f * press),
                            ),
                            start = Offset(c.x - nx * span, c.y - ny * span),
                            end = Offset(c.x + nx * span, c.y + ny * span),
                        ),
                        size = size,
                    )

                    // Smooth directional & diagonal accent glow sweeping along pressed arm(s)
                    val glowCenter = Offset(
                        c.x + tiltX * halfArmL * 0.56f,
                        c.y + tiltY * halfArmL * 0.56f,
                    )
                    val glowR = armLen * 0.58f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                style.glow.copy(alpha = 0.44f * press),
                                style.glow.copy(alpha = 0.14f * press),
                                Color.Transparent,
                            ),
                            center = glowCenter,
                            radius = glowR,
                        ),
                        radius = glowR,
                        center = glowCenter,
                    )
                }

                // Per-arm inward recess depression ("sinks into housing" without skewing the cross)
                fun drawArmDepression(anim: Float, armCenter: Offset, dirX: Float, dirY: Float) {
                    if (anim <= 0.005f) return
                    val hw = armWidth * 0.5f
                    val armTopLeft = when {
                        dirY < -0.5f -> Offset(c.x - hw, c.y - halfArmL)
                        dirY > 0.5f -> Offset(c.x - hw, c.y + hw * 0.35f)
                        dirX < -0.5f -> Offset(c.x - halfArmL, c.y - hw)
                        else -> Offset(c.x + hw * 0.35f, c.y - hw)
                    }
                    val armSize = when {
                        dirY != 0f -> Size(armWidth, halfArmL - hw * 0.35f)
                        else -> Size(halfArmL - hw * 0.35f, armWidth)
                    }
                    val outerEdge = Offset(c.x + dirX * halfArmL, c.y + dirY * halfArmL)
                    val innerPivot = Offset(c.x + dirX * hw * 0.35f, c.y + dirY * hw * 0.35f)
                    // Deep sunken cavity shadow receding from outer arm edge toward center pivot
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.52f * anim),
                                Color.Black.copy(alpha = 0.28f * anim),
                                Color.Transparent,
                            ),
                            start = outerEdge,
                            end = innerPivot,
                        ),
                        topLeft = armTopLeft,
                        size = armSize,
                    )
                    // Subtle glowing recessed cavity highlight under the pressed thumb
                    val r = armWidth * 0.78f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                style.glow.copy(alpha = 0.34f * anim),
                                style.glow.copy(alpha = 0.10f * anim),
                                Color.Transparent,
                            ),
                            center = armCenter,
                            radius = r,
                        ),
                        radius = r,
                        center = armCenter,
                    )
                    // Crisp inner recessed rim shadow along the pressed outer lip
                    val px = -dirY
                    val py = dirX
                    drawLine(
                        color = Color.Black.copy(alpha = 0.55f * anim),
                        start = Offset(outerEdge.x - dirX * 3f + px * hw * 0.78f, outerEdge.y - dirY * 3f + py * hw * 0.78f),
                        end = Offset(outerEdge.x - dirX * 3f - px * hw * 0.78f, outerEdge.y - dirY * 3f - py * hw * 0.78f),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round,
                    )
                }
                drawArmDepression(upAnim, Offset(c.x, c.y - armDist), 0f, -1f)
                drawArmDepression(downAnim, Offset(c.x, c.y + armDist), 0f, 1f)
                drawArmDepression(leftAnim, Offset(c.x - armDist, c.y), -1f, 0f)
                drawArmDepression(rightAnim, Offset(c.x + armDist, c.y), 1f, 0f)

                // Specular rim lines along top and horizontal shoulders (brighter on lifted side)
                val topRimAlpha = (0.24f + 0.12f * downAnim - 0.10f * upAnim).coerceIn(0.08f, 0.36f)
                drawLine(
                    color = Color.White.copy(alpha = topRimAlpha),
                    start = Offset(c.x - armWidth * 0.32f, c.y - halfArmL + 2f),
                    end = Offset(c.x + armWidth * 0.32f, c.y - halfArmL + 2f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = (0.18f + 0.08f * rightAnim).coerceAtMost(0.28f)),
                    start = Offset(c.x - halfArmL + armWidth * 0.16f, c.y - armWidth * 0.5f + 2f),
                    end = Offset(c.x - armWidth * 0.5f - innerFilletR, c.y - armWidth * 0.5f + 2f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = (0.18f + 0.08f * leftAnim).coerceAtMost(0.28f)),
                    start = Offset(c.x + armWidth * 0.5f + innerFilletR, c.y - armWidth * 0.5f + 2f),
                    end = Offset(c.x + halfArmL - armWidth * 0.16f, c.y - armWidth * 0.5f + 2f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round,
                )
            }

            // Unified outer cross border transitioning smoothly from dpadBorder -> glow
            val borderCol = lerp(style.dpadBorder.copy(alpha = 0.62f), style.glow, press)
            val borderW = normalStrokePx + (pressedStrokePx - normalStrokePx) * press
            drawPath(
                path = crossPathLocal,
                color = borderCol,
                style = Stroke(width = borderW, join = StrokeJoin.Round),
            )

            // Molded directional chevron ribs integrated on each arm
            fun drawMoldedChevron(anim: Float, armCenter: Offset, dirX: Float, dirY: Float) {
                val px = -dirY
                val py = dirX
                val recessedCenter = Offset(
                    armCenter.x + dirX * (1.2f * anim),
                    armCenter.y + dirY * (1.2f * anim) + 1.1f * anim,
                )
                val tip = Offset(recessedCenter.x + dirX * chevronDepth, recessedCenter.y + dirY * chevronDepth)
                val leftWing = Offset(
                    recessedCenter.x - dirX * chevronDepth * 0.55f + px * chevronWidth * 0.5f,
                    recessedCenter.y - dirY * chevronDepth * 0.55f + py * chevronWidth * 0.5f,
                )
                val rightWing = Offset(
                    recessedCenter.x - dirX * chevronDepth * 0.55f - px * chevronWidth * 0.5f,
                    recessedCenter.y - dirY * chevronDepth * 0.55f - py * chevronWidth * 0.5f,
                )
                val ribPath = Path().apply {
                    moveTo(leftWing.x, leftWing.y)
                    lineTo(tip.x, tip.y)
                    lineTo(rightWing.x, rightWing.y)
                }
                // Subtle etched groove shadow
                val shadowPath = Path().apply {
                    moveTo(leftWing.x, leftWing.y + 1.2f)
                    lineTo(tip.x, tip.y + 1.2f)
                    lineTo(rightWing.x, rightWing.y + 1.2f)
                }
                drawPath(
                    path = shadowPath,
                    color = Color.Black.copy(alpha = 0.42f * (1f - 0.35f * anim)),
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = ribPath,
                    color = lerp(baseChevronColor, style.glow, anim),
                    style = Stroke(width = 2.1f + 0.7f * anim, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            drawMoldedChevron(upAnim, Offset(c.x, c.y - armDist), 0f, -1f)
            drawMoldedChevron(downAnim, Offset(c.x, c.y + armDist), 0f, 1f)
            drawMoldedChevron(leftAnim, Offset(c.x - armDist, c.y), -1f, 0f)
            drawMoldedChevron(rightAnim, Offset(c.x + armDist, c.y), 1f, 0f)

            // Sculpted concave center thumb pivot dimple with specular highlight shifting with (tiltX, tiltY)
            val dimpleFocus = Offset(
                c.x - tiltX * centerDimpleRadius * 0.22f,
                c.y + 1.5f - tiltY * centerDimpleRadius * 0.22f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.48f),
                        style.dpadBgBottom.copy(alpha = 0.76f),
                    ),
                    center = dimpleFocus,
                    radius = centerDimpleRadius,
                ),
                radius = centerDimpleRadius,
                center = c,
            )
            val specOffset = Offset(
                c.x + tiltX * centerDimpleRadius * 0.26f,
                c.y - centerDimpleRadius * 0.22f + tiltY * centerDimpleRadius * 0.26f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f + 0.08f * press),
                        Color.Transparent,
                    ),
                    center = specOffset,
                    radius = centerDimpleRadius * 0.75f,
                ),
                radius = centerDimpleRadius,
                center = c,
            )
            drawCircle(
                color = lerp(Color.White.copy(alpha = 0.14f), style.glow.copy(alpha = 0.36f), press * 0.5f),
                radius = centerDimpleRadius,
                center = c,
                style = Stroke(width = 1.2f),
            )
        }
    }
}

@Composable
private fun ModernAnalogStick(
    center: Offset,
    radius: Float,
    stickDxProvider: () -> Float,
    stickDyProvider: () -> Float,
    style: GbcaButtonStyle,
    touchMaskProvider: () -> Int,
    centerBadge: String? = null,
    stickStyle: String = "classic",
    isArcadeLever: Boolean = false,
) {
    val targetDx = stickDxProvider()
    val targetDy = stickDyProvider()
    val stickSpring = remember { spring<Float>(stiffness = 680f, dampingRatio = 0.68f) }
    val animDx by animateFloatAsState(targetDx, stickSpring, label = "stickDx")
    val animDy by animateFloatAsState(targetDy, stickSpring, label = "stickDy")

    val isDeflected by remember(radius, centerBadge) {
        derivedStateOf {
            hypot(stickDxProvider(), stickDyProvider()) > radius * 0.06f
        }
    }
    val activeGlowAnim by animateFloatAsState(
        targetValue = if (isDeflected) 1f else 0f,
        animationSpec = spring(stiffness = 680f, dampingRatio = 0.72f),
        label = "stickActiveGlow",
    )

    val socketR = radius * 0.98f
    val thumbR = radius * 0.52f

    val socketWellBrush = remember(center, socketR, style) {
        Brush.radialGradient(
            colors = listOf(
                Color(0xCC04060B),
                style.dpadBgBottom.copy(alpha = 0.66f),
                style.dpadBgBottom.copy(alpha = 0.34f),
            ),
            center = center,
            radius = socketR,
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val isArcadeBallTop = isArcadeLever || stickStyle == "arcade_octo"
        if (isArcadeBallTop) {
            // Authentic 8-Way Arcade Lever: metallic octagonal restrictor gate + dust washer + steel shaft + 3D glossy ball-top
            drawCircle(brush = socketWellBrush, radius = socketR, center = center)
            val octo = Path().apply {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val px = center.x + (kotlin.math.cos(a) * socketR * 0.94f).toFloat()
                    val py = center.y + (kotlin.math.sin(a) * socketR * 0.94f).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(octo, color = Color(0xCC060911))
            drawPath(
                octo,
                color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, 0.30f + 0.70f * activeGlowAnim),
                style = Stroke(width = 3.2f, join = StrokeJoin.Round),
            )
            // 8 directional gate notches (N, NE, E, SE, S, SW, W, NW)
            val deflDist8 = hypot(animDx, animDy)
            val deflAngle = if (deflDist8 > radius * 0.10f) {
                var deg = Math.toDegrees(kotlin.math.atan2(animDy.toDouble(), animDx.toDouble()))
                if (deg < 0.0) deg += 360.0
                deg
            } else -1.0
            for (i in 0 until 8) {
                val deg = i * 45.0
                val rad = Math.toRadians(deg)
                val cosA = kotlin.math.cos(rad).toFloat()
                val sinA = kotlin.math.sin(rad).toFloat()
                val diff = if (deflAngle >= 0.0) {
                    val d = kotlin.math.abs(deflAngle - deg)
                    minOf(d, 360.0 - d)
                } else 999.0
                val gateLit = diff < 26.0
                val notchIn = socketR * (if (i % 2 == 0) 0.74f else 0.80f)
                val notchOut = socketR * 0.92f
                drawLine(
                    color = if (gateLit) style.glow else style.dpadBorder.copy(alpha = 0.55f),
                    start = Offset(center.x + cosA * notchIn, center.y + sinA * notchIn),
                    end = Offset(center.x + cosA * notchOut, center.y + sinA * notchOut),
                    strokeWidth = if (gateLit) 3.8f else 2.2f,
                    cap = StrokeCap.Round,
                )
            }

            // Dark arcade dust-washer disc sliding subtly with lever
            val washerC = Offset(center.x + animDx * 0.24f, center.y + animDy * 0.24f)
            val washerR = socketR * 0.42f
            drawCircle(color = Color(0xE00A0D16), radius = washerR, center = washerC)
            drawCircle(color = Color.White.copy(alpha = 0.14f), radius = washerR, center = washerC, style = Stroke(width = 1.6f))
            drawCircle(color = Color(0xFF030508), radius = washerR * 0.42f, center = washerC)

            // Brushed chrome steel lever shaft from center pivot to tilted ball-top
            val ballCenter = Offset(center.x + animDx * 1.08f, center.y + animDy * 1.08f)
            val ballR = radius * 0.46f
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = Offset(washerC.x + 2f, washerC.y + 4f),
                end = Offset(ballCenter.x + 2f, ballCenter.y + 5f),
                strokeWidth = radius * 0.20f,
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF475569), Color(0xFFE2E8F0), Color(0xFF64748B)),
                    start = washerC,
                    end = ballCenter,
                ),
                start = washerC,
                end = ballCenter,
                strokeWidth = radius * 0.17f,
                cap = StrokeCap.Round,
            )

            // Drop shadow under glossy arcade ball-top
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f),
                    radius = ballR * 1.25f,
                ),
                radius = ballR * 1.25f,
                center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f),
            )
            // Active neon aura behind ball-top
            if (activeGlowAnim > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(style.glow.copy(alpha = 0.52f * activeGlowAnim), Color.Transparent),
                        center = ballCenter,
                        radius = ballR * 1.32f,
                    ),
                    radius = ballR * 1.32f,
                    center = ballCenter,
                )
            }
            // Glossy 3D spherical arcade ball-top
            val ballHighlight = Offset(ballCenter.x - ballR * 0.30f, ballCenter.y - ballR * 0.32f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(style.btnATop, Color.White, 0.35f),
                        style.btnATop,
                        style.btnABottom,
                        Color(0xFF0A0D16),
                    ),
                    center = ballHighlight,
                    radius = ballR * 1.55f,
                ),
                radius = ballR,
                center = ballCenter,
            )
            // Crisp glass specular reflection dot on top-left of arcade ball
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
                    center = ballHighlight,
                    radius = ballR * 0.42f,
                ),
                radius = ballR * 0.42f,
                center = ballHighlight,
            )
            drawCircle(
                color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, activeGlowAnim),
                radius = ballR,
                center = ballCenter,
                style = Stroke(width = 2.0f + 1.2f * activeGlowAnim),
            )
            return@Canvas
        }
        // 1. Socket ring (supports classic, neon_ring, arcade_octo, tactile_concave, minimal_dot)
        val isMinimalStick = stickStyle == "minimal_dot"
        val isNeonStick = stickStyle == "neon_ring"
        val isOctoStick = stickStyle == "arcade_octo"
        if (!isMinimalStick) {
            drawCircle(brush = socketWellBrush, radius = socketR, center = center)
        }
        if (isOctoStick) {
            val octo = Path().apply {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val px = center.x + (kotlin.math.cos(a) * socketR).toFloat()
                    val py = center.y + (kotlin.math.sin(a) * socketR).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(octo, color = lerp(style.dpadBorder, style.glow, 0.35f + 0.65f * activeGlowAnim), style = Stroke(width = 3.2f))
        } else if (isNeonStick) {
            drawCircle(
                color = style.glow.copy(alpha = 0.72f + 0.28f * activeGlowAnim),
                radius = socketR,
                center = center,
                style = Stroke(width = 3.6f),
            )
        }
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.52f), style.glow.copy(alpha = 0.85f), activeGlowAnim * 0.55f),
            radius = socketR,
            center = center,
            style = Stroke(width = 2.4f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.10f),
            radius = socketR - 3f,
            center = center,
            style = Stroke(width = 1.1f),
        )

        val tickInner = socketR * 0.82f
        val tickOuter = socketR * 0.94f
        val tickColor = style.dpadBorder.copy(alpha = 0.68f)
        // North, South, East, West ticks
        drawLine(tickColor, Offset(center.x, center.y - tickInner), Offset(center.x, center.y - tickOuter), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x - tickInner, center.y), Offset(center.x - tickOuter, center.y), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), strokeWidth = 2.4f, cap = StrokeCap.Round)

        // 2. Active directional radial rim glow along deflected direction
        val deflDist = hypot(animDx, animDy)
        if (activeGlowAnim > 0.02f && deflDist > 1f) {
            val nx = animDx / deflDist
            val ny = animDy / deflDist
            val rimGlowCenter = Offset(center.x + nx * socketR * 0.88f, center.y + ny * socketR * 0.88f)
            val rimGlowR = socketR * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.glow.copy(alpha = 0.42f * activeGlowAnim), Color.Transparent),
                    center = rimGlowCenter,
                    radius = rimGlowR,
                ),
                radius = rimGlowR,
                center = rimGlowCenter,
            )
        }

        // 3. 3D Thumb Cap at (c.x + animDx, c.y + animDy)
        val thumbCenter = Offset(center.x + animDx, center.y + animDy)

        // Dynamic offset drop shadow
        val shadowCenter = Offset(thumbCenter.x + animDx * 0.14f, thumbCenter.y + 5f + animDy * 0.14f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                center = shadowCenter,
                radius = thumbR * 1.15f,
            ),
            radius = thumbR * 1.15f,
            center = shadowCenter,
        )

        // Expanding active aura ring
        if (activeGlowAnim > 0.01f) {
            val auraR = thumbR * (1.08f + 0.12f * activeGlowAnim)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.glow.copy(alpha = 0.40f * activeGlowAnim), Color.Transparent),
                    center = thumbCenter,
                    radius = auraR,
                ),
                radius = auraR,
                center = thumbCenter,
            )
        }

        // 3D vertical dome gradient + glossy top bevel rim
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(style.dpadBgTop, style.dpadBgBottom),
                startY = thumbCenter.y - thumbR,
                endY = thumbCenter.y + thumbR,
            ),
            radius = thumbR,
            center = thumbCenter,
        )
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.72f), style.glow, activeGlowAnim),
            radius = thumbR,
            center = thumbCenter,
            style = Stroke(width = 2.0f + 1.0f * activeGlowAnim),
        )
        // Glossy top bevel highlight
        drawArc(
            color = Color.White.copy(alpha = 0.30f),
            startAngle = 210f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(thumbCenter.x - thumbR + 2f, thumbCenter.y - thumbR + 2f),
            size = Size((thumbR - 2f) * 2f, (thumbR - 2f) * 2f),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round),
        )

        // Inner concave thumb dish + inner rim highlight
        val dishR = thumbR * 0.66f
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(style.dpadBgBottom, style.dpadBgTop.copy(alpha = 0.92f)),
                startY = thumbCenter.y - dishR,
                endY = thumbCenter.y + dishR,
            ),
            radius = dishR,
            center = thumbCenter,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = dishR,
            center = thumbCenter,
            style = Stroke(width = 1.2f),
        )

        // Central grip ring
        val gripR = thumbR * 0.24f
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.45f), style.glow.copy(alpha = 0.90f), activeGlowAnim),
            radius = gripR,
            center = thumbCenter,
            style = Stroke(width = 1.8f),
        )
        if (!centerBadge.isNullOrBlank()) {
            drawIntoCanvas { canvas ->
                val txtP = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = style.labelColor.copy(alpha = 0.85f).toArgb()
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (thumbR * 0.42f).coerceIn(10f, 22f)
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                }
                canvas.nativeCanvas.drawText(centerBadge, thumbCenter.x, thumbCenter.y + txtP.textSize * 0.36f, txtP)
            }
        }
    }
}

@Composable
private fun FloatingQuickActionButton(
    icon: ImageVector,
    center: Offset,
    radiusPx: Float,
    accent: Color,
    borderGlow: Color,
    active: Boolean,
    alpha: Float,
    onBoundsChanged: (Rect) -> Unit,
    hotkeyStyle: String = "circle",
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val diameterDp = with(density) { (radiusPx * 2f).toDp() }
    val iconDp = with(density) { (radiusPx * 1.05f).toDp() }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressAnim by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.68f),
        label = "quickBtnPress",
    )
    val bgBrush = remember(active, accent) {
        Brush.verticalGradient(
            if (active) {
                listOf(accent.copy(alpha = 0.42f), Color(0xDD0A0E1A))
            } else {
                listOf(Color(0xCC161C2E), Color(0xCC090C14))
            },
        )
    }
    val hkShape = remember(hotkeyStyle) { OverlayCustomizationKit.resolveHotkeyShape(hotkeyStyle) }
    val isMinimalHk = hotkeyStyle == "minimal"
    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - radiusPx).roundToInt(), (center.y - radiusPx).roundToInt()) }
            .size(diameterDp)
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInParent()) }
            .graphicsLayer {
                val s = 1f - 0.13f * pressAnim
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val ringR = radiusPx * (1.05f + 0.28f * pressAnim)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.42f * pressAnim), Color.Transparent),
                            center = Offset(radiusPx, radiusPx),
                            radius = ringR,
                        ),
                        radius = ringR,
                    )
                }
            }
            .alpha(if (active) 1f else alpha.coerceIn(0.45f, 0.96f))
            .shadow(if (isMinimalHk) 0.dp else if (active) 10.dp else 4.dp, hkShape, spotColor = if (active) accent else borderGlow)
            .clip(hkShape)
            .background(if (isMinimalHk && !active) Color(0x550A0E1A) else Color.Transparent)
            .then(if (isMinimalHk && !active) Modifier else Modifier.background(bgBrush))
            .border(
                width = if (active || isPressed) 1.8.dp else 1.1.dp,
                color = if (active || isPressed) accent else borderGlow.copy(alpha = 0.55f),
                shape = hkShape,
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active || isPressed) accent else Color.White,
            modifier = Modifier.size(iconDp),
        )
    }
}

@Composable
private fun ConcaveCircleButton(
    label: String,
    center: Offset,
    radius: Float,
    topColor: Color,
    bottomColor: Color,
    borderGlow: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val diameterDp = with(density) { (radius * 2f).toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "circlePress_$label",
    )
    val normalStrokePx = with(density) { 1.6.dp.toPx() }
    val pressedStrokePx = with(density) { 2.7.dp.toPx() }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()) }
            .size(diameterDp)
            .graphicsLayer {
                val s = 1f - 0.11f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 3.5f * pressAnim
            }
            .drawBehind {
                val glowR = radius * (1.16f + 0.16f * pressAnim)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(borderGlow.copy(alpha = 0.22f + 0.34f * pressAnim), Color.Transparent),
                        center = Offset(radius, radius),
                        radius = glowR,
                    ),
                    radius = glowR,
                )
                val gradTop = lerp(topColor, bottomColor, pressAnim * 0.72f)
                val gradBottom = lerp(bottomColor, topColor, pressAnim * 0.50f)
                drawCircle(
                    brush = Brush.verticalGradient(listOf(gradTop, gradBottom), startY = 0f, endY = radius * 2f),
                    radius = radius,
                )
                // Glossy top-crescent highlight
                drawArc(
                    color = Color.White.copy(alpha = 0.28f * (1f - 0.45f * pressAnim)),
                    startAngle = 210f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(3f, 3f),
                    size = Size((radius - 3f) * 2f, (radius - 3f) * 2f),
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round),
                )
                val borderCol = lerp(borderGlow.copy(alpha = 0.72f), borderGlow, pressAnim)
                val strokeW = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim
                drawCircle(
                    color = borderCol,
                    radius = radius - 1f,
                    style = Stroke(width = strokeW),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (overrideIcon != null) {
            Icon(
                imageVector = overrideIcon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(with(density) { (radius * 0.92f).toDp() }),
            )
        } else Text(
            text = label,
            color = textColor,
            fontFamily = SpaceGrotesk,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PillButton(
    label: String,
    center: Offset,
    widthPx: Float,
    heightPx: Float,
    bgColor: Color,
    borderColor: Color,
    glowColor: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val wDp = with(density) { widthPx.toDp() }
    val hDp = with(density) { heightPx.toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "pillPress_$label",
    )
    val corner = remember(heightPx) { CornerRadius(heightPx / 2f, heightPx / 2f) }
    val normalStroke = with(density) { 1.2.dp.toPx() }
    val pressedStroke = with(density) { 2.0.dp.toPx() }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - widthPx / 2f).roundToInt(), (center.y - heightPx / 2f).roundToInt()) }
            .size(wDp, hDp)
            .rotate(-10f)
            .graphicsLayer {
                val s = 1f - 0.10f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 2.5f * pressAnim
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.62f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor.copy(alpha = 0.34f * pressAnim), Color.Transparent),
                            center = Offset(widthPx * 0.5f, heightPx * 0.5f),
                            radius = glowR,
                        ),
                        radius = glowR,
                    )
                }
                val fillCol = lerp(bgColor, glowColor.copy(alpha = 0.55f), pressAnim)
                val strokeCol = lerp(borderColor.copy(alpha = 0.85f), glowColor, pressAnim)
                drawRoundRect(color = fillCol, cornerRadius = corner)
                drawRoundRect(
                    color = strokeCol,
                    cornerRadius = corner,
                    style = Stroke(width = normalStroke + (pressedStroke - normalStroke) * pressAnim),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (overrideIcon != null) {
            Icon(
                imageVector = overrideIcon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(with(density) { (minOf(widthPx, heightPx) * 0.65f).toDp() }),
            )
        } else Text(
            text = label,
            color = textColor,
            fontFamily = WatermelonMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ShoulderButton(
    label: String,
    isLeft: Boolean,
    center: Offset,
    widthPx: Float,
    heightPx: Float,
    topColor: Color,
    bottomColor: Color,
    borderGlow: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val wDp = with(density) { widthPx.toDp() }
    val hDp = with(density) { heightPx.toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "shoulderPress_$label",
    )
    val normalStrokePx = with(density) { 1.5.dp.toPx() }
    val pressedStrokePx = with(density) { 2.5.dp.toPx() }

    val bumperPath = remember(isLeft, widthPx, heightPx) {
        val outerTopR = heightPx * 0.72f
        val innerTopR = heightPx * 0.28f
        val bottomR = heightPx * 0.26f
        val tl = if (isLeft) outerTopR else innerTopR
        val tr = if (isLeft) innerTopR else outerTopR
        Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, widthPx, heightPx),
                    topLeft = CornerRadius(tl, tl),
                    topRight = CornerRadius(tr, tr),
                    bottomRight = CornerRadius(bottomR, bottomR),
                    bottomLeft = CornerRadius(bottomR, bottomR),
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - widthPx / 2f).roundToInt(), (center.y - heightPx / 2f).roundToInt()) }
            .size(wDp, hDp)
            .graphicsLayer {
                val s = 1f - 0.08f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 4f * pressAnim
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.60f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(borderGlow.copy(alpha = 0.36f * pressAnim), Color.Transparent),
                            center = Offset(widthPx * 0.5f, heightPx * 0.5f),
                            radius = glowR,
                        ),
                        radius = glowR,
                    )
                }
                val gradTop = lerp(topColor, bottomColor, pressAnim * 0.65f)
                val gradBottom = lerp(bottomColor, borderGlow.copy(alpha = 0.45f), pressAnim * 0.40f)
                drawPath(
                    path = bumperPath,
                    brush = Brush.verticalGradient(listOf(gradTop, gradBottom), startY = 0f, endY = heightPx),
                )
                // Top specular lip
                val lipLeft = if (isLeft) heightPx * 0.48f else heightPx * 0.22f
                val lipRight = widthPx - (if (isLeft) heightPx * 0.22f else heightPx * 0.48f)
                drawLine(
                    color = Color.White.copy(alpha = 0.26f * (1f - 0.4f * pressAnim)),
                    start = Offset(lipLeft, 2.5f),
                    end = Offset(lipRight, 2.5f),
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = bumperPath,
                    color = lerp(borderGlow.copy(alpha = 0.72f), borderGlow, pressAnim),
                    style = Stroke(
                        width = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim,
                        join = StrokeJoin.Round,
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (overrideIcon != null) {
            Icon(
                imageVector = overrideIcon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(with(density) { (minOf(widthPx, heightPx) * 0.65f).toDp() }),
            )
        } else Text(
            text = label,
            color = textColor,
            fontFamily = SpaceGrotesk,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}
