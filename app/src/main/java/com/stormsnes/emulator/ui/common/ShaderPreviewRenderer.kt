package com.stormsnes.emulator.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.data.ShaderRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore
import kotlin.math.abs
import kotlin.math.sin

/**
 * Generates an authentic SNES 256x224 16-bit pixel-art reference frame with Mode-2 parallax hills,
 * castle stone pillars, shaded sprite art, crisp diagonals, palette swatches, and HUD typography.
 */
private fun buildSnesSampleBitmap(): Bitmap {
    val w = 256
    val h = 224
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val px = IntArray(w * h)

    val skyTop = AndroidColor.rgb(24, 48, 128)
    val skyMid = AndroidColor.rgb(56, 112, 216)
    val skyBot = AndroidColor.rgb(120, 184, 248)
    val mtnFar = AndroidColor.rgb(64, 72, 136)
    val mtnFarHi = AndroidColor.rgb(96, 108, 176)
    val hillMid = AndroidColor.rgb(24, 128, 72)
    val hillMidHi = AndroidColor.rgb(56, 168, 96)
    val cloudWhite = AndroidColor.rgb(248, 248, 255)
    val cloudShade = AndroidColor.rgb(192, 216, 248)
    val grassTop = AndroidColor.rgb(88, 216, 80)
    val grassRim = AndroidColor.rgb(40, 160, 48)
    val stoneLight = AndroidColor.rgb(184, 192, 216)
    val stoneMid = AndroidColor.rgb(120, 128, 152)
    val stoneDark = AndroidColor.rgb(56, 60, 80)
    val earthDark = AndroidColor.rgb(88, 56, 36)
    val earthMid = AndroidColor.rgb(128, 84, 48)
    val crystalLight = AndroidColor.rgb(112, 248, 255)
    val crystalCore = AndroidColor.rgb(0, 168, 248)
    val hudBg = AndroidColor.rgb(12, 16, 32)
    val hudBorder = AndroidColor.rgb(168, 184, 232)
    val hudWhite = AndroidColor.rgb(248, 248, 252)
    val hudGold = AndroidColor.rgb(252, 216, 64)

    for (y in 0 until h) {
        for (x in 0 until w) {
            val idx = y * w + x
            var c = when {
                y < 32 -> hudBg
                y < 88 -> {
                    val band = (y - 32) / 18
                    when (band) {
                        0 -> skyTop
                        1 -> skyMid
                        else -> skyBot
                    }
                }
                y < 188 -> skyBot
                y < 194 -> if (y < 191) grassTop else grassRim
                else -> {
                    val tx = x and 15
                    val ty = (y - 194) and 15
                    when {
                        ty == 0 || tx == 0 -> earthDark
                        ((x / 8) + (y / 8)) and 1 == 0 -> earthMid
                        else -> earthDark
                    }
                }
            }

            if (y in 40..62) {
                val dx1 = (x - 64) / 2.2f
                val dy1 = (y - 50).toFloat()
                val dx2 = (x - 192) / 2.0f
                val dy2 = (y - 48).toFloat()
                if (dx1 * dx1 + dy1 * dy1 <= 92f || dx2 * dx2 + dy2 * dy2 <= 82f) {
                    c = if (y > 54) cloudShade else cloudWhite
                }
            }

            if (y in 90..187) {
                val ridgeY = 128 - (sin(x * 0.042) * 20.0 + sin(x * 0.095) * 9.0).toInt()
                if (y >= ridgeY) c = if (y <= ridgeY + 3) mtnFarHi else mtnFar
            }

            if (y in 134..187) {
                val hillY = 158 - (abs(((x + 40) % 96) - 48) * 0.45f).toInt()
                if (y >= hillY) c = if (y <= hillY + 2) hillMidHi else hillMid
            }

            if (x in 22..64 && y in 116..187) {
                val bx = (x - 22) and 15
                val by = (y - 116) and 15
                val battlement = y < 124 && ((x - 22) % 12 in 6..11)
                if (!battlement) {
                    c = when {
                        x == 22 || x == 64 || by == 0 || bx == 0 -> stoneDark
                        y < 128 || bx < 3 -> stoneLight
                        else -> stoneMid
                    }
                    if (x in 38..48 && y in 158..187) c = stoneDark
                }
            }

            if (x in 108..148 && y in 140..155) {
                val bx = (x - 108) and 15
                val by = (y - 140) and 15
                c = when {
                    bx == 0 || by == 0 || bx == 15 || by == 15 -> stoneDark
                    bx < 4 || by < 3 -> hudGold
                    else -> AndroidColor.rgb(216, 136, 32)
                }
            }

            val cx = x - 128
            val cy = y - 122
            if (abs(cx) * 2 + abs(cy) <= 18) {
                c = if (cx <= 0 && cy <= 0) crystalLight else crystalCore
            }

            if (x in 80..95 && y in 162..187) {
                val sx = x - 80
                val sy = y - 162
                if (sy in 0..5 && sx in 3..12) c = AndroidColor.rgb(0, 184, 80)
                else if (sy in 6..12 && sx in 4..11) c = AndroidColor.rgb(248, 208, 160)
                else if (sy in 13..20 && sx in 2..13) c = AndroidColor.rgb(32, 96, 224)
                else if (sy in 21..25 && (sx in 3..6 || sx in 9..12)) c = AndroidColor.rgb(120, 64, 24)
            }

            val dxSlime = x - 196
            val dySlime = y - 178
            if (dxSlime * dxSlime + dySlime * dySlime <= 105 && y <= 187) {
                c = if (dySlime < -3) AndroidColor.rgb(252, 96, 144) else AndroidColor.rgb(208, 32, 80)
                if ((x == 192 || x == 200) && y == 175) c = cloudWhite
            }

            if (y == 31 && x in 8..247) c = hudBorder
            if (y in 21..26 && x in 14..141) {
                c = when ((x - 14) / 16) {
                    0 -> AndroidColor.rgb(224, 40, 48)
                    1 -> AndroidColor.rgb(248, 144, 32)
                    2 -> AndroidColor.rgb(248, 224, 48)
                    3 -> AndroidColor.rgb(48, 208, 72)
                    4 -> AndroidColor.rgb(32, 216, 232)
                    5 -> AndroidColor.rgb(48, 104, 248)
                    6 -> AndroidColor.rgb(168, 72, 240)
                    else -> AndroidColor.rgb(248, 248, 252)
                }
            }

            px[idx] = c
        }
    }

    drawSnesHudText(px, w, h, "STORM", 14, 8, hudWhite)
    drawSnesHudText(px, w, h, "16BIT", 60, 8, hudGold)
    drawSnesHudText(px, w, h, "SCORE", 118, 8, hudWhite)
    drawSnesHudText(px, w, h, "016400", 162, 8, hudGold)
    drawSnesHudText(px, w, h, "MSU-1", 212, 8, AndroidColor.rgb(0, 229, 255))
    drawSnesHudText(px, w, h, "HP", 154, 20, hudWhite)

    for (y in 20..26) {
        for (x in 174..242) {
            px[y * w + x] = if (x < 224) AndroidColor.rgb(0, 229, 118) else AndroidColor.rgb(40, 48, 72)
        }
    }

    bmp.setPixels(px, 0, w, 0, 0, w, h)
    return bmp
}

private class PreviewRenderScratch {
    var srcPx = IntArray(0)
    var outPx = IntArray(0)

    fun ensureSize(srcLen: Int, dstW: Int, dstH: Int) {
        if (srcPx.size < srcLen) srcPx = IntArray(srcLen)
        val outLen = dstW * dstH
        if (outPx.size < outLen) outPx = IntArray(outLen)
    }

    fun release() {
        srcPx = IntArray(0)
        outPx = IntArray(0)
    }
}

private fun hasNonBlackRgbPixels(pixels: IntArray, count: Int): Boolean {
    val step = (count / 256).coerceAtLeast(1)
    var i = 0
    while (i < count) {
        if ((pixels[i] and 0x00FFFFFF) != 0) return true
        i += step
    }
    return false
}

private fun resolveFallbackPreviewFilterMode(filterMode: Int, slangpPath: String): Int {
    if (slangpPath.isBlank()) return filterMode
    val name = slangpPath.substringAfterLast('/').substringAfterLast('\\').lowercase()
    return when {
        name.contains("crt") || name.contains("lottes") || name.contains("scanline") -> NativeCore.FILTER_CRT_SCANLINES
        name.contains("lcd") || name.contains("dot") -> NativeCore.FILTER_CRT_MASK
        name.contains("fsr3") -> NativeCore.FILTER_FSR3
        name.contains("fsr") -> NativeCore.FILTER_FSR1
        name.contains("xbr") || name.contains("sabr") || name.contains("hq") ||
            name.contains("scalefx") || name.contains("scale2x") -> NativeCore.FILTER_XBRZ_LITE
        name.contains("sharp") || name.contains("pixellate") -> NativeCore.FILTER_SHARP_BILINEAR
        name.contains("bilinear") -> NativeCore.FILTER_BILINEAR
        name.contains("nearest") -> NativeCore.FILTER_NEAREST
        else -> filterMode
    }
}

private fun renderShaderPreviewBitmap(
    context: Context,
    source: Bitmap,
    filterMode: Int,
    slangpPath: String,
    ccMode: Int,
    scratch: PreviewRenderScratch,
): Bitmap {
    val sw = source.width.coerceAtLeast(1)
    val sh = source.height.coerceAtLeast(1)
    var scaledTemp: Bitmap? = null
    val normSrc = if (sw > 256 || sh > 224) {
        Bitmap.createScaledBitmap(source, 256, 224, false).also { scaledTemp = it }
    } else {
        source
    }
    val nw = normSrc.width
    val nh = normSrc.height
    val scale = 2
    val dw = nw * scale
    val dh = nh * scale

    scratch.ensureSize(nw * nh, dw, dh)
    val srcPx = scratch.srcPx
    val out = scratch.outPx
    normSrc.getPixels(srcPx, 0, nw, 0, 0, nw, nh)

    val playablePath = if (slangpPath.isNotBlank()) {
        runCatching { ShaderRepository.resolvePlayableSlangpPath(context, slangpPath) }.getOrDefault(slangpPath)
    } else {
        ""
    }
    val slangRendered = if (playablePath.isNotBlank()) {
        runCatching {
            NativeCore.nativeRenderSlangPresetPreview(
                srcPx, nw, nh, playablePath, out, dw, dh, ccMode,
            )
        }.getOrDefault(false)
    } else {
        false
    }

    val freshBitmap = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
    val srcNonBlank = hasNonBlackRgbPixels(srcPx, nw * nh)
    if (slangRendered && (!srcNonBlank || hasNonBlackRgbPixels(out, dw * dh))) {
        scaledTemp?.let { if (!it.isRecycled) it.recycle() }
        freshBitmap.setPixels(out, 0, dw, 0, 0, dw, dh)
        return freshBitmap
    }

    val fallbackMode = resolveFallbackPreviewFilterMode(filterMode, slangpPath)
    val rc = runCatching {
        NativeCore.nativeRenderPostProcessPreview(srcPx, nw, nh, fallbackMode, ccMode, out, dw, dh)
    }.getOrDefault(-1)

    if (rc == 0 && (!srcNonBlank || hasNonBlackRgbPixels(out, dw * dh))) {
        scaledTemp?.let { if (!it.isRecycled) it.recycle() }
        freshBitmap.setPixels(out, 0, dw, 0, 0, dw, dh)
        return freshBitmap
    }

    AndroidCanvas(freshBitmap).drawBitmap(
        normSrc,
        Rect(0, 0, nw, nh),
        Rect(0, 0, dw, dh),
        Paint().apply { isFilterBitmap = false },
    )
    scaledTemp?.let { if (!it.isRecycled) it.recycle() }
    return freshBitmap
}

@Composable
fun ShaderBeforeAfterPreviewCard(
    filterMode: Int,
    slangpPath: String,
    activeLabel: String,
    liveFrameBitmap: Bitmap? = null,
    modifier: Modifier = Modifier,
    previewHeight: Dp? = 180.dp,
    fillPreviewHeight: Boolean = false,
    compactHeader: Boolean = false,
) {
    val colors = watermelon
    val context = LocalContext.current
    var previewMode by remember { mutableStateOf(ShaderPreviewMode.SPLIT) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    val ccMode = SnesPrefs.coreConfigState.value.colorCorrectionMode

    val ownedSampleBitmap = remember { buildSnesSampleBitmap() }
    val scratch = remember { PreviewRenderScratch() }
    val sourceBitmap = remember(liveFrameBitmap, ownedSampleBitmap) {
        if (liveFrameBitmap != null && !liveFrameBitmap.isRecycled) liveFrameBitmap else ownedSampleBitmap
    }
    val isNearestPreview = remember(filterMode, slangpPath) {
        slangpPath.isBlank() && filterMode == NativeCore.FILTER_NEAREST
    }

    var beforeImg by remember(sourceBitmap) { mutableStateOf<ImageBitmap?>(null) }
    var afterImg by remember(sourceBitmap, filterMode, slangpPath, ccMode) { mutableStateOf<ImageBitmap?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            scratch.release()
            if (!ownedSampleBitmap.isRecycled) {
                ownedSampleBitmap.recycle()
            }
            runCatching { NativeCore.nativeReleaseSlangPreviewer() }
        }
    }

    LaunchedEffect(sourceBitmap, filterMode, slangpPath, ccMode) {
        val (origBmp, procBmp) = withContext(Dispatchers.Default) {
            sourceBitmap.asImageBitmap() to renderShaderPreviewBitmap(
                context = context,
                source = sourceBitmap,
                filterMode = filterMode,
                slangpPath = slangpPath,
                ccMode = ccMode,
                scratch = scratch,
            ).asImageBitmap()
        }
        beforeImg = origBmp
        afterImg = procBmp
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.bg)
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(if (compactHeader) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactHeader) 6.dp else 8.dp),
    ) {
        ShaderPreviewHeaderRow(
            activeLabel = activeLabel,
            previewMode = previewMode,
            compactHeader = compactHeader,
            onSelectMode = { previewMode = it },
        )

        val previewSizeModifier = when {
            fillPreviewHeight -> Modifier.fillMaxWidth().weight(1f)
            previewHeight != null -> Modifier.fillMaxWidth().height(previewHeight)
            else -> Modifier.fillMaxWidth().height(180.dp)
        }
        ShaderSplitPreviewCanvas(
            orig = beforeImg,
            proc = afterImg,
            previewMode = previewMode,
            splitFraction = splitFraction,
            isNearestPreview = isNearestPreview,
            onSplitChange = { splitFraction = it },
            modifier = previewSizeModifier,
        )
    }
}
