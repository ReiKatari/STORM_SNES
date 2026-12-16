package com.stormsnes.emulator.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.roundToInt

private val SNES_GLYPHS_5X7: Map<Char, IntArray> = mapOf(
    'S' to intArrayOf(0x1E, 0x21, 0x20, 0x1E, 0x01, 0x21, 0x1E),
    'T' to intArrayOf(0x3F, 0x0C, 0x0C, 0x0C, 0x0C, 0x0C, 0x0C),
    'O' to intArrayOf(0x1E, 0x21, 0x21, 0x21, 0x21, 0x21, 0x1E),
    'R' to intArrayOf(0x3E, 0x21, 0x21, 0x3E, 0x24, 0x22, 0x21),
    'M' to intArrayOf(0x21, 0x33, 0x2D, 0x21, 0x21, 0x21, 0x21),
    'N' to intArrayOf(0x21, 0x31, 0x29, 0x25, 0x23, 0x21, 0x21),
    'E' to intArrayOf(0x3F, 0x20, 0x20, 0x3E, 0x20, 0x20, 0x3F),
    'H' to intArrayOf(0x21, 0x21, 0x21, 0x3F, 0x21, 0x21, 0x21),
    'P' to intArrayOf(0x3E, 0x21, 0x21, 0x3E, 0x20, 0x20, 0x20),
    'U' to intArrayOf(0x21, 0x21, 0x21, 0x21, 0x21, 0x21, 0x1E),
    'B' to intArrayOf(0x3E, 0x21, 0x21, 0x3E, 0x21, 0x21, 0x3E),
    'I' to intArrayOf(0x1E, 0x0C, 0x0C, 0x0C, 0x0C, 0x0C, 0x1E),
    '0' to intArrayOf(0x1E, 0x21, 0x23, 0x25, 0x29, 0x21, 0x1E),
    '1' to intArrayOf(0x0C, 0x1C, 0x0C, 0x0C, 0x0C, 0x0C, 0x3F),
    '4' to intArrayOf(0x02, 0x06, 0x0A, 0x12, 0x3F, 0x02, 0x02),
    '6' to intArrayOf(0x1E, 0x20, 0x20, 0x3E, 0x21, 0x21, 0x1E),
    '-' to intArrayOf(0x00, 0x00, 0x00, 0x1E, 0x00, 0x00, 0x00),
)

internal fun drawSnesHudText(px: IntArray, w: Int, h: Int, text: String, startX: Int, startY: Int, color: Int) {
    var cursorX = startX
    for (ch in text) {
        val glyph = SNES_GLYPHS_5X7[ch]
        if (glyph != null) {
            for (row in 0 until 7) {
                val py = startY + row
                if (py !in 0 until h) continue
                val bits = glyph[row]
                for (col in 0 until 6) {
                    val pxX = cursorX + col
                    if (pxX in 0 until w && ((bits ushr (5 - col)) and 1) != 0) {
                        px[py * w + pxX] = color
                    }
                }
            }
        }
        cursorX += 7
    }
}

@Composable
internal fun ShaderPreviewHeaderRow(
    activeLabel: String,
    previewMode: ShaderPreviewMode,
    compactHeader: Boolean,
    onSelectMode: (ShaderPreviewMode) -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (compactHeader) Modifier.height(28.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = null,
                tint = colors.green,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = activeLabel,
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ShaderPreviewMode.entries.forEach { mode ->
                val selected = previewMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) colors.greenDim else colors.surface2)
                        .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(7.dp))
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(mode.labelRes),
                        color = if (selected) colors.green else colors.text2,
                        fontFamily = WatermelonMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ShaderSplitPreviewCanvas(
    orig: ImageBitmap?,
    proc: ImageBitmap?,
    previewMode: ShaderPreviewMode,
    splitFraction: Float,
    isNearestPreview: Boolean,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black)
            .border(1.dp, colors.line, RoundedCornerShape(10.dp))
            .pointerInput(previewMode) {
                detectTapGestures { offset ->
                    if (previewMode == ShaderPreviewMode.SPLIT && size.width > 0) {
                        onSplitChange((offset.x / size.width.toFloat()).coerceIn(0.05f, 0.95f))
                    }
                }
            }
            .pointerInput(previewMode) {
                detectHorizontalDragGestures { change, _ ->
                    if (previewMode == ShaderPreviewMode.SPLIT && size.width > 0) {
                        change.consume()
                        onSplitChange((change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f))
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cw = size.width.roundToInt().coerceAtLeast(1)
            val ch = size.height.roundToInt().coerceAtLeast(1)
            val dstSize = IntSize(cw, ch)
            when (previewMode) {
                ShaderPreviewMode.BEFORE -> if (orig != null) {
                    drawImage(orig, dstOffset = IntOffset.Zero, dstSize = dstSize, filterQuality = FilterQuality.None)
                }
                ShaderPreviewMode.AFTER -> if (proc != null) {
                    drawImage(
                        proc,
                        dstOffset = IntOffset.Zero,
                        dstSize = dstSize,
                        filterQuality = if (isNearestPreview) FilterQuality.None else FilterQuality.Low,
                    )
                }
                ShaderPreviewMode.SPLIT -> {
                    val splitX = size.width * splitFraction
                    if (orig != null) {
                        clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                            drawImage(orig, dstOffset = IntOffset.Zero, dstSize = dstSize, filterQuality = FilterQuality.None)
                        }
                    }
                    if (proc != null) {
                        clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
                            drawImage(
                                proc,
                                dstOffset = IntOffset.Zero,
                                dstSize = dstSize,
                                filterQuality = if (isNearestPreview) FilterQuality.None else FilterQuality.Low,
                            )
                        }
                    }
                    drawLine(colors.green, Offset(splitX, 0f), Offset(splitX, size.height), strokeWidth = 3f)
                    drawCircle(colors.surface, radius = 16f, center = Offset(splitX, size.height * 0.5f))
                    drawCircle(colors.green, radius = 16f, center = Offset(splitX, size.height * 0.5f), style = Stroke(width = 3f))
                }
            }
        }
        if (previewMode != ShaderPreviewMode.AFTER) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(stringResource(R.string.shader_preview_original), color = Color.White, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (previewMode != ShaderPreviewMode.BEFORE) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, colors.green.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(stringResource(R.string.shader_preview_after), color = colors.green, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
