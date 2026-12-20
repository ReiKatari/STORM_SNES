package com.stormsnes.emulator.ui.emulator.skin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.WatermelonSwitch
import com.stormsnes.emulator.ui.common.StormPlatformDropdown
import com.stormsnes.emulator.ui.emulator.overlay.BezelCutoutSpec
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.theme.Manrope
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun BezelMiniPreview(
    system: ConsoleSystem,
    style: SystemBezelStyle,
    customPath: String = "",
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val ctx = LocalContext.current
    val theme = bezelThemeFor(system)

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF060810)),
    ) {
        val wPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(80)
        val hPx = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(45)

        val previewBitmap by produceState<ImageBitmap?>(
            initialValue = null,
            wPx, hPx, system, style, customPath,
        ) {
            value = withContext(Dispatchers.IO) {
                val previewBmp = if (style == SystemBezelStyle.NONE) null
                else if (style == SystemBezelStyle.CUSTOM) {
                    BezelRepository.loadScaledBitmap(customPath, wPx, hPx)
                        ?: BezelRepository.loadStudioBezelBitmap(ctx, SystemBezelStyle.HARDWARE_ART.key, false, wPx, hPx, system)
                } else {
                    BezelRepository.loadStudioBezelBitmap(ctx, style.key, false, wPx, hPx, system)
                }
                val cutout: BezelCutoutSpec? = if (style == SystemBezelStyle.NONE) null
                else if (style == SystemBezelStyle.CUSTOM && customPath.isNotBlank()) null
                else BezelRepository.getCutoutSpec(ctx, if (style == SystemBezelStyle.CUSTOM) SystemBezelStyle.HARDWARE_ART.key else style.key, system)

                val bmp = ImageBitmap(wPx, hPx, ImageBitmapConfig.Argb8888)
                val canvas = ComposeCanvas(bmp)
                CanvasDrawScope().draw(density, layoutDirection, canvas, Size(wPx.toFloat(), hPx.toFloat())) {
                    val rect = Rect(wPx * 0.21f, hPx * 0.08f, wPx * 0.79f, hPx * 0.92f)
                    if (style == SystemBezelStyle.NONE) {
                        drawRect(Color(0xFF0A0D16), size = size)
                    } else {
                        val hole = Path().apply { addRoundRect(RoundRect(rect, CornerRadius(4f, 4f))) }
                        clipPath(hole, ClipOp.Difference) {
                            if (previewBmp != null) {
                                drawStudioImageBezelFrame(previewBmp, wPx, hPx, rect, 1f, cutout)
                            } else {
                                val eff = if (style == SystemBezelStyle.CUSTOM) SystemBezelStyle.HARDWARE_ART else style
                                drawProceduralBezelArtwork(size.width, size.height, rect, system, eff, 1f)
                            }
                        }
                        drawBezelInnerFrame(rect, theme, 1f)
                    }
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))),
                        topLeft = Offset(rect.left, rect.top),
                        size = Size(rect.width, rect.height),
                    )
                }
                bmp.prepareToDraw()
                bmp
            }
        }

        val activePreview = previewBitmap
        if (activePreview != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(activePreview)
            }
        }
    }
}

@Composable
fun BezelPickerDialog(
    initialSystem: ConsoleSystem,
    onDismiss: () -> Unit,
    onImportCustomPng: (ConsoleSystem) -> Unit,
) {
    UnifiedSkinBezelDialog(
        initialSystem = initialSystem,
        initialTab = 1,
        onDismiss = onDismiss,
        onImportCustomPng = onImportCustomPng,
    )
}
