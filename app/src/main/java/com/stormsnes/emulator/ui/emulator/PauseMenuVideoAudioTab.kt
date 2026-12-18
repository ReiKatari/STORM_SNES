package com.stormsnes.emulator.ui.emulator

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.ui.common.LocalIsTvMode
import com.stormsnes.emulator.ui.common.ShaderGalleryCategory
import com.stormsnes.emulator.ui.common.StormChoiceOption
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsSwitch
import com.stormsnes.emulator.ui.common.StormFolderPickerLogic
import com.stormsnes.emulator.ui.common.StormSettingsChoiceDialog
import com.stormsnes.emulator.ui.common.StormShaderGalleryDialog
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.overlay.snesUiStr
import com.stormsnes.emulator.ui.emulator.skin.BezelPickerDialog
import com.stormsnes.emulator.ui.emulator.skin.BezelRepository
import com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle
import com.stormsnes.emulator.ui.settings.InterlockInlineHint
import com.stormsnes.emulator.ui.settings.VideoInterlockBanner
import com.stormsnes.emulator.ui.settings.applyBalancedProfile
import com.stormsnes.emulator.ui.settings.computeVideoInterlockState
import com.stormsnes.emulator.ui.settings.readDisplayRefreshHz
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import ru.stormgames.snes.NativeCore

private enum class VideoChoiceKind { NONE, ASPECT_MODE, COLOR_CORRECTION, FSR_QUALITY, DEPTH3D_MODE, DEPTH3D_STRENGTH }

private val UPSCALE_MODES = listOf(
    NativeCore.UPSCALE_NONE to R.string.upscaler_nearest,
    NativeCore.UPSCALE_XBRZ to R.string.upscaler_xbrz,
    NativeCore.UPSCALE_SCALE_EPX to R.string.upscaler_scale2x,
    NativeCore.UPSCALE_MMPX to R.string.upscaler_mmpx,
    NativeCore.UPSCALE_LCD_HD to R.string.upscaler_lcd_hd,
    NativeCore.UPSCALE_CRT_HD to R.string.upscaler_crt_hd,
)

private val FILTER_MODES = listOf(
    NativeCore.FILTER_RGB_SUBPIXEL to R.string.filter_rgb_subpixel,
    NativeCore.FILTER_CRT_MASK to R.string.filter_crt_mask,
    NativeCore.FILTER_SHARP_BILINEAR to R.string.filter_sharp_bilinear,
    NativeCore.FILTER_CRT_SCANLINES to R.string.filter_crt_scanlines,
    NativeCore.FILTER_XBRZ_LITE to R.string.filter_xbrz_lite,
    NativeCore.FILTER_NEAREST to R.string.filter_nearest,
    NativeCore.FILTER_BILINEAR to R.string.filter_bilinear,
    NativeCore.FILTER_FSR1 to R.string.filter_fsr1,
    NativeCore.FILTER_FSR3 to R.string.filter_fsr3,
)

private val FSR_QUALITIES = listOf(
    NativeCore.FSR_QUALITY_NATIVE to R.string.vid_fsr_q_native,
    NativeCore.FSR_QUALITY_SUPER_QUALITY to R.string.vid_fsr_q_super,
    NativeCore.FSR_QUALITY_QUALITY to R.string.vid_fsr_q_quality,
    NativeCore.FSR_QUALITY_BALANCED to R.string.vid_fsr_q_balanced,
    NativeCore.FSR_QUALITY_PERFORMANCE to R.string.vid_fsr_q_performance,
    NativeCore.FSR_QUALITY_ULTRA_PERFORMANCE to R.string.vid_fsr_q_ultra_perf,
)

private val COLOR_CORRECTIONS = listOf(
    NativeCore.CC_DISABLED to R.string.cc_off,
    NativeCore.CC_CRT_GAMMA to R.string.cc_curves,
    NativeCore.CC_MODERN_BALANCED to R.string.cc_modern_balanced,
    NativeCore.CC_MODERN_BOOST to R.string.cc_modern_boost,
    NativeCore.CC_REDUCE_CONTRAST to R.string.cc_reduce_contrast,
    NativeCore.CC_LOW_CONTRAST to R.string.cc_low_contrast,
    NativeCore.CC_MODERN_ACCURATE to R.string.cc_modern_accurate,
)

private val DEPTH_3D_MODES = listOf(R.string.vid_depth3d_mode_off, R.string.vid_depth3d_mode_gyro, R.string.vid_depth3d_mode_anaglyph, R.string.vid_depth3d_mode_sbs)

@Composable
internal fun VideoSettingsDialog(
    system: ConsoleSystem,
    isVulkanActive: Boolean,
    liveFrameBitmap: Bitmap? = null,
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val cfg = SnesPrefs.coreConfigState.value
    val overlayProf = SnesPrefs.overlayStateFor(system).value
    val activeFilter = overlayProf.shaderOverlay
    val displayRefreshHz = remember { readDisplayRefreshHz(context) }
    val interlock = computeVideoInterlockState(
        cfg = cfg,
        activeSlangpPath = overlayProf.retroArchShaderPath,
        effectiveFilter = activeFilter,
        isVulkan = isVulkanActive,
        displayRefreshHz = displayRefreshHz,
        fsrQualityMode = cfg.fsrQualityMode,
        fsrSharpness = cfg.fsrSharpness,
    )
    val clearSlangp: () -> Unit = {
        SnesPrefs.updateOverlayProfile(system) { it.copy(retroArchShaderPath = "") }
        runCatching { NativeCore.nativeSetRetroArchShader("") }
        onConfigApplied()
    }
    var showShaderGalleryCat by remember { mutableStateOf<ShaderGalleryCategory?>(null) }
    var activeChoice by remember { mutableStateOf(VideoChoiceKind.NONE) }
    var showBezelPicker by remember { mutableStateOf(false) }
    var showTvBezelPicker by remember { mutableStateOf(false) }
    val isTv = LocalIsTvMode.current
    val bezelScope = rememberCoroutineScope()
    var pendingBezelSys by remember { mutableStateOf(system) }
    val handleBezelUri: (android.net.Uri) -> Unit = { uri ->
        val targetSys = pendingBezelSys
        bezelScope.launch {
            BezelRepository.importCustomBezel(context, uri, targetSys)?.let { path ->
                SnesPrefs.updateOverlayProfile(targetSys) {
                    it.copy(bezelStyle = SystemBezelStyle.CUSTOM.key, customBezelPath = path)
                }
                onConfigApplied()
            }
        }
    }
    val bezelImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleBezelUri(uri)
    }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.set_video_title),
        icon = Icons.Filled.Tune,
        maxWidth = 760.dp,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VideoInterlockBanner(
                state = interlock,
                compact = true,
                onClearSlangp = clearSlangp,
                onSwitchToBalanced = { applyBalancedProfile(); onConfigApplied() },
            )

            val aspectLabels = listOf(
                snesUiStr("vid_aspect_4_3", "4:3 (TV DAR)"),
                stringResource(R.string.vid_aspect_int),
                stringResource(R.string.vid_aspect_full),
                snesUiStr("vid_aspect_8_7", "8:7 (Pixel PAR)"),
            )
            StormDsPreferenceCard(
                title = stringResource(R.string.vid_aspect),
                summary = aspectLabels.getOrElse(cfg.aspectMode) { aspectLabels.first() },
                horizontalPadding = 0.dp,
                onClick = { activeChoice = VideoChoiceKind.ASPECT_MODE },
            )

            val curBezelStyle = SystemBezelStyle.fromKey(overlayProf.bezelStyle)
            val pmBezelActive = curBezelStyle != SystemBezelStyle.NONE
            val pmSkinLocked = (!cfg.autoSkinBezelOrientation && pmBezelActive) || cfg.aspectMode == 2 || cfg.depth3dMode != 0
            val pmBezelLocked = (!cfg.autoSkinBezelOrientation && cfg.consoleSkinEnabled) || cfg.aspectMode == 2

            PauseVideoSwitchRow(
                title = stringResource(R.string.auto_skin_bezel_title),
                subtitle = stringResource(R.string.auto_skin_bezel_sub),
                checked = cfg.autoSkinBezelOrientation,
                useWatermelonSwitch = true,
            ) { c ->
                SnesPrefs.setAutoSkinBezelOrientation(c, system)
                onConfigApplied()
            }

            PauseVideoSwitchRow(
                title = stringResource(R.string.ctrl_skin_enabled),
                subtitle = if (pmSkinLocked) stringResource(R.string.video_interlock_locked_by_bezel) else stringResource(R.string.ctrl_skin_enabled_sub),
                checked = cfg.consoleSkinEnabled && (cfg.autoSkinBezelOrientation || !pmBezelActive),
                enabled = !pmSkinLocked,
            ) { c ->
                SnesPrefs.setConsoleSkinEnabled(c)
                if (c && !cfg.autoSkinBezelOrientation) SnesPrefs.updateOverlayProfile(system) { it.copy(bezelStyle = "none") }
                onConfigApplied()
            }

            StormDsPreferenceCard(
                title = stringResource(R.string.ctrl_bezel_fmt, system.label),
                summary = if (pmBezelLocked) stringResource(R.string.video_interlock_locked_by_skin) else stringResource(curBezelStyle.labelRes),
                enabled = !pmBezelLocked,
                horizontalPadding = 0.dp,
                onClick = { showBezelPicker = true },
            )

            Text(stringResource(R.string.vid_scale), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(1, 2, 3, 4).forEach { sc ->
                    PauseVideoChoiceChip(label = "${sc}x", selected = cfg.resolutionScale == sc, filledWhenSelected = true, modifier = Modifier.weight(1f)) {
                        SnesPrefs.updateCoreConfig {
                            val nextMode = if (sc > 1 && it.upscaleMode == NativeCore.UPSCALE_NONE) NativeCore.UPSCALE_XBRZ else it.upscaleMode
                            it.copy(resolutionScale = sc, upscaleMode = nextMode)
                        }
                        onConfigApplied()
                    }
                }
            }

            Text(stringResource(R.string.vid_upscaler), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
            UPSCALE_MODES.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (id, titleRes) ->
                        PauseVideoChoiceChip(label = stringResource(titleRes), selected = cfg.upscaleMode == id, filledWhenSelected = false, modifier = Modifier.weight(1f)) {
                            SnesPrefs.updateCoreConfig {
                                val nextScale = if (id != NativeCore.UPSCALE_NONE && it.resolutionScale < 2) 2 else it.resolutionScale
                                it.copy(upscaleMode = id, resolutionScale = nextScale)
                            }
                            onConfigApplied()
                        }
                    }
                }
            }

            PauseVideoSwitchRow(title = stringResource(R.string.vid_hires_blend), checked = cfg.hiresBlend != NativeCore.HIRES_BLEND_OFF, useWatermelonSwitch = true) { c ->
                SnesPrefs.updateCoreConfig { it.copy(hiresBlend = if (c) NativeCore.HIRES_BLEND_MERGE else NativeCore.HIRES_BLEND_OFF) }
                onConfigApplied()
            }
            PauseVideoSwitchRow(title = stringResource(R.string.sys_reduce_slowdown), checked = cfg.reduceSlowdown, useWatermelonSwitch = true) { c ->
                SnesPrefs.updateCoreConfig { it.copy(reduceSlowdown = c) }
                onConfigApplied()
            }

            StormDsPreferenceCard(
                title = stringResource(R.string.vid_color_correction_title),
                summary = stringResource(COLOR_CORRECTIONS.firstOrNull { it.first == cfg.colorCorrectionMode }?.second ?: R.string.cc_off),
                horizontalPadding = 0.dp,
                onClick = { activeChoice = VideoChoiceKind.COLOR_CORRECTION },
            )

            val activeSlangpLabel = remember(overlayProf.retroArchShaderPath) {
                overlayProf.retroArchShaderPath.substringAfterLast('/').substringAfterLast('\\')
            }
            Text(stringResource(R.string.vid_shader_preset), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
            val shaderBannerSrc = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (interlock.hasActiveSlangp) colors.greenDim else colors.surface2)
                    .border(1.dp, if (interlock.hasActiveSlangp) colors.green else colors.line, RoundedCornerShape(10.dp))
                    .stormTvFocusRing(shaderBannerSrc, shape = RoundedCornerShape(10.dp))
                    .clickable(interactionSource = shaderBannerSrc, indication = LocalIndication.current) { showShaderGalleryCat = ShaderGalleryCategory.ALL }.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeSlangpLabel.ifBlank { stringResource(R.string.off_label) }, color = if (interlock.hasActiveSlangp) colors.green else colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.shader_gallery_title), color = colors.text2, fontSize = 10.5.sp, maxLines = 1)
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = colors.text3, modifier = Modifier.size(18.dp))
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.vid_builtin_filter), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.greenDim).border(1.dp, colors.green.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).clickable { showShaderGalleryCat = ShaderGalleryCategory.BUILTIN }.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.shader_preview_mode_after), color = colors.green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (interlock.builtinFiltersLocked) {
                InterlockInlineHint(message = stringResource(R.string.video_interlock_locked_by_slangp), actionLabel = stringResource(R.string.video_interlock_clear_slangp), isWarning = true, onAction = clearSlangp)
            }
            FILTER_MODES.forEach { (id, titleRes) ->
                val lockedByMaxPerf = id == NativeCore.FILTER_FSR3 && interlock.isMaxPerformance
                PauseVideoFilterRow(
                    title = stringResource(titleRes),
                    selected = activeFilter == id,
                    enabled = !interlock.builtinFiltersLocked && !lockedByMaxPerf,
                    showMaxPerfLock = lockedByMaxPerf && !interlock.builtinFiltersLocked,
                ) {
                    SnesPrefs.updateOverlayProfile(system) { it.copy(shaderOverlay = id, retroArchShaderPath = "") }
                    SnesPrefs.updateCoreConfig { it.copy(videoFilter = id) }
                    runCatching { NativeCore.nativeSetRetroArchShader("") }
                    onConfigApplied()
                }
            }

            // SNES-072: Allow maxLines = 2 on FSR info banner
            val fsrInfoText = when {
                interlock.hasActiveSlangp -> stringResource(R.string.video_interlock_locked_by_slangp)
                !interlock.isFsrFilter -> stringResource(R.string.fsr_interlock_requires_fsr)
                else -> stringResource(FSR_QUALITIES.getOrElse(cfg.fsrQualityMode.coerceIn(0, 5)) { FSR_QUALITIES.first() }.second)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                    .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                Text(fsrInfoText, color = colors.text2, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }

            StormDsPreferenceCard(
                title = stringResource(R.string.vid_fsr_quality),
                summary = stringResource(FSR_QUALITIES.getOrElse(cfg.fsrQualityMode.coerceIn(0, 5)) { FSR_QUALITIES.first() }.second),
                enabled = !interlock.fsrParamsLocked,
                horizontalPadding = 0.dp,
                onClick = { activeChoice = VideoChoiceKind.FSR_QUALITY },
            )

            var fsrSharpnessSlider by remember(cfg.fsrSharpness) { mutableFloatStateOf(cfg.fsrSharpness.toFloat()) }
            Column(modifier = Modifier.fillMaxWidth().alpha(if (interlock.fsrParamsLocked) 0.48f else 1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.vid_fsr_sharpness), color = colors.text, fontSize = 12.sp)
                    Text("${fsrSharpnessSlider.roundToInt().coerceIn(0, 100)}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
                }
                Slider(
                    value = fsrSharpnessSlider, onValueChange = { fsrSharpnessSlider = it },
                    onValueChangeFinished = {
                        val clamped = fsrSharpnessSlider.roundToInt().coerceIn(0, 100)
                        fsrSharpnessSlider = clamped.toFloat()
                        SnesPrefs.updateCoreConfig { it.copy(fsrSharpness = clamped) }
                        onConfigApplied()
                    },
                    enabled = !interlock.fsrParamsLocked, valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                )
            }

            val frameGenEnabled = !interlock.frameGenLocked
            PauseVideoSwitchRow(
                title = stringResource(R.string.vid_frame_gen_title),
                subtitle = stringResource(if (interlock.frameGenLocked) R.string.video_interlock_frame_gen_locked_max_perf else R.string.vid_frame_gen_sub),
                subtitleColor = if (interlock.frameGenLocked) Color(0xFFF59E0B) else colors.text2,
                checked = cfg.frameGenerationEnabled && frameGenEnabled,
                enabled = frameGenEnabled,
            ) { c -> SnesPrefs.updateCoreConfig { it.copy(frameGenerationEnabled = c) }; onConfigApplied() }
            if (interlock.showVulkanLowHzWarning) {
                InterlockInlineHint(message = stringResource(R.string.video_interlock_frame_gen_vulkan_hz_warn), isWarning = true)
            }

            Text(stringResource(R.string.vid_depth3d_section), color = colors.text2, fontFamily = WatermelonMono, fontSize = 11.sp)
            StormDsPreferenceCard(
                title = stringResource(R.string.vid_depth3d_mode_title),
                summary = stringResource(DEPTH_3D_MODES[cfg.depth3dMode.coerceIn(0, 3)]),
                horizontalPadding = 0.dp,
                onClick = { activeChoice = VideoChoiceKind.DEPTH3D_MODE },
            )
            if (cfg.depth3dMode != 0) {
                StormDsPreferenceCard(title = stringResource(R.string.vid_depth3d_strength_title), summary = "${cfg.depth3dStrength}%", horizontalPadding = 0.dp, onClick = { activeChoice = VideoChoiceKind.DEPTH3D_STRENGTH })
            }
        }
    }

    when (activeChoice) {
        VideoChoiceKind.ASPECT_MODE -> StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_aspect), icon = Icons.Filled.AspectRatio,
            options = listOf(
                StormChoiceOption(snesUiStr("vid_aspect_4_3", "4:3 (TV DAR)")),
                StormChoiceOption(stringResource(R.string.vid_aspect_int)),
                StormChoiceOption(stringResource(R.string.vid_aspect_full)),
                StormChoiceOption(snesUiStr("vid_aspect_8_7", "8:7 (Pixel PAR)")),
            ),
            selectedIndex = cfg.aspectMode.coerceIn(0, 3),
            onSelect = { idx -> SnesPrefs.updateCoreConfig { it.copy(aspectMode = idx) }; onConfigApplied() },
            onDismiss = { activeChoice = VideoChoiceKind.NONE },
        )
        VideoChoiceKind.COLOR_CORRECTION -> StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_color_correction_title), icon = Icons.Filled.GridView,
            options = COLOR_CORRECTIONS.map { StormChoiceOption(stringResource(it.second)) },
            selectedIndex = COLOR_CORRECTIONS.indexOfFirst { it.first == cfg.colorCorrectionMode }.coerceAtLeast(0),
            onSelect = { idx -> SnesPrefs.updateCoreConfig { it.copy(colorCorrectionMode = COLOR_CORRECTIONS[idx].first) }; onConfigApplied() },
            onDismiss = { activeChoice = VideoChoiceKind.NONE },
        )
        VideoChoiceKind.FSR_QUALITY -> StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_fsr_quality), icon = Icons.Filled.GridView,
            options = FSR_QUALITIES.map { (_, resId) -> StormChoiceOption(title = stringResource(resId)) },
            selectedIndex = cfg.fsrQualityMode.coerceIn(0, 5),
            onSelect = { idx -> SnesPrefs.updateCoreConfig { it.copy(fsrQualityMode = idx) }; onConfigApplied() },
            onDismiss = { activeChoice = VideoChoiceKind.NONE },
        )
        VideoChoiceKind.DEPTH3D_MODE -> StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_depth3d_mode_title), icon = Icons.Filled.GridView,
            options = DEPTH_3D_MODES.map { StormChoiceOption(title = stringResource(it)) },
            selectedIndex = cfg.depth3dMode.coerceIn(0, 3),
            onSelect = { idx -> SnesPrefs.updateCoreConfig { it.copy(depth3dMode = idx) }; onConfigApplied() },
            onDismiss = { activeChoice = VideoChoiceKind.NONE },
        )
        VideoChoiceKind.DEPTH3D_STRENGTH -> {
            val strengths = listOf(25, 50, 75, 100)
            StormSettingsChoiceDialog(
                title = stringResource(R.string.vid_depth3d_strength_title), icon = Icons.Filled.GridView,
                options = strengths.map { StormChoiceOption(title = "$it%") },
                selectedIndex = strengths.indexOf(cfg.depth3dStrength).let { if (it >= 0) it else 1 },
                onSelect = { idx -> SnesPrefs.updateCoreConfig { it.copy(depth3dStrength = strengths.getOrElse(idx) { 50 }) }; onConfigApplied() },
                onDismiss = { activeChoice = VideoChoiceKind.NONE },
            )
        }
        VideoChoiceKind.NONE -> {}
    }
    showShaderGalleryCat?.let { galleryCat ->
        StormShaderGalleryDialog(initialSystem = system, showSystemTabs = false, initialCategory = galleryCat, liveFrameBitmap = liveFrameBitmap, onApplied = { _, _, _ -> onConfigApplied() }, onDismiss = { showShaderGalleryCat = null })
    }
    if (showBezelPicker) {
        BezelPickerDialog(
            initialSystem = system,
            onDismiss = { showBezelPicker = false },
            onImportCustomPng = { targetSys ->
                pendingBezelSys = targetSys
                if (isTv) showTvBezelPicker = true
                else StormFolderPickerLogic.safeLaunchSaf(bezelImportLauncher, arrayOf("image/*")) { showTvBezelPicker = true }
            },
        )
    }
    PauseMenuTvBezelPickerHost(showTvBezelPicker, handleBezelUri) { showTvBezelPicker = false }
}

@Composable
internal fun AudioMixerDialog(
    isMsu1Active: Boolean = false,
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val cfg = SnesPrefs.coreConfigState.value
    // SNES-072: 8 real S-DSP channels (snes_apu_ch_1..8) + MSU-1 audio volume slider
    val sdspChannelNames = remember {
        (1..8).map { "snes_apu_ch_$it" }
    }

    StormDsDialogScaffold(onDismiss = onDismiss, title = stringResource(R.string.set_audio_title), icon = Icons.Filled.GraphicEq, maxWidth = 480.dp, fillHeight = false) {
        Column(modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.aud_enable), color = colors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                StormDsSwitch(checked = !cfg.audioMuted, onCheckedChange = { enabled ->
                    val muted = !enabled
                    SnesPrefs.updateCoreConfig { it.copy(audioMuted = muted) }
                    NativeCore.nativeAudioPause(muted)
                })
            }
            PauseAudioSlider(label = stringResource(R.string.aud_master), value = cfg.masterVolume, labelColor = colors.text, fontSizeSp = 12.5f) { nextVol ->
                SnesPrefs.updateCoreConfig { it.copy(masterVolume = nextVol) }; onConfigApplied()
            }
            PauseAudioSlider(
                label = if (isMsu1Active) "${snesUiStr("aud_msu1", "MSU-1 CD Audio")} [ACTIVE]" else snesUiStr("aud_msu1", "MSU-1 CD Audio"),
                value = cfg.msu1Volume,
                labelColor = if (isMsu1Active) colors.green else colors.text,
                fontSizeSp = 12.5f,
            ) { nextVol ->
                SnesPrefs.updateCoreConfig { it.copy(msu1Volume = nextVol) }; onConfigApplied()
            }
            sdspChannelNames.forEachIndexed { idx, resName ->
                PauseAudioSlider(label = snesUiStr(resName, "S-DSP Ch ${idx + 1}"), value = cfg.channelVolumes.getOrElse(idx) { 1f }, labelColor = colors.text2, fontSizeSp = 12f) { nextVol ->
                    val next = SnesPrefs.coreConfigState.value.channelVolumes.toMutableList()
                    while (next.size < 8) next.add(1f)
                    next[idx] = nextVol
                    SnesPrefs.updateCoreConfig { it.copy(channelVolumes = next) }; onConfigApplied()
                }
            }
        }
    }
}
