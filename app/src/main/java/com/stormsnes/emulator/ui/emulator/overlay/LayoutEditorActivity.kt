package com.stormsnes.emulator.ui.emulator.overlay

import android.content.res.Configuration
import com.stormsnes.emulator.ui.common.isSoftwareKeyboardVisible
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.OrientationControlsLayout
import com.stormsnes.emulator.model.OverlayLayoutPreset
import com.stormsnes.emulator.model.ScreenRectConfig
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.common.StormBottomBackBar
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.UnifiedBackButton
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.emulator.skin.BezelRepository
import com.stormsnes.emulator.ui.emulator.skin.ConsoleBezelOverlayView
import com.stormsnes.emulator.ui.emulator.skin.ConsoleSkinOverlayView
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.ui.emulator.skin.SystemBezelStyle
import com.stormsnes.emulator.ui.theme.AppOrientationManager
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.StormWatermelonTheme
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.abs
import kotlin.math.roundToInt

class LayoutEditorActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyEdgeToEdgeTheme(this)
        val systemName = intent.getStringExtra("system") ?: ConsoleSystem.SNES.name
        val initialSystem = runCatching { ConsoleSystem.valueOf(systemName) }.getOrDefault(ConsoleSystem.SNES)
        setContent {
            StormWatermelonTheme {
                LayoutEditorScreen(initialSystem = initialSystem, onDone = { finish() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyImmersiveFullscreen(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) if (!isSoftwareKeyboardVisible(window?.decorView)) AppThemeManager.applyImmersiveFullscreen(this)
    }
}

@Composable
private fun LayoutEditorScreen(initialSystem: ConsoleSystem, onDone: () -> Unit) {
    val colors = watermelon
    val context = LocalContext.current
    var activeSystem by remember { mutableStateOf(initialSystem) }
    val initialSnapshots = remember { ConsoleSystem.entries.associateWith { SnesPrefs.getOverlayProfile(it) } }
    var draftProfiles by remember { mutableStateOf(initialSnapshots) }
    val undoStack = remember { mutableStateListOf<Pair<ConsoleSystem, SystemOverlayProfile>>() }
    val redoStack = remember { mutableStateListOf<Pair<ConsoleSystem, SystemOverlayProfile>>() }
    var panelExpanded by remember { mutableStateOf(false) }
    var elementsPanelExpanded by remember { mutableStateOf(false) }
    var selectedElement by remember { mutableStateOf<EditorElement?>(null) }
    var showRulers by remember { mutableStateOf(true) }
    var gridSnapMode by remember { mutableStateOf(GridSnapMode.OFF) }
    var mirrorSymmetry by remember { mutableStateOf(false) }
    var liveTestMode by remember { mutableStateOf(false) }
    var livePressedLabel by remember { mutableStateOf<String?>(null) }
    var activeGuides by remember { mutableStateOf<List<SnapGuideLine>>(emptyList()) }
    var showExitConfirm by remember { mutableStateOf(false) }

    val profile = draftProfiles[activeSystem] ?: SnesPrefs.getOverlayProfile(activeSystem)
    val hasUnsavedChanges = remember(draftProfiles, initialSnapshots) {
        ConsoleSystem.entries.any { draftProfiles[it] != initialSnapshots[it] }
    }

    fun pushUndoSnapshot() {
        if (undoStack.size >= 40) undoStack.removeAt(0)
        undoStack.add(activeSystem to profile)
        redoStack.clear()
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        val last = undoStack.removeAt(undoStack.lastIndex)
        if (redoStack.size >= 40) redoStack.removeAt(0)
        redoStack.add(activeSystem to (draftProfiles[activeSystem] ?: profile))
        activeSystem = last.first
        draftProfiles = draftProfiles + (last.first to last.second)
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        val nextItem = redoStack.removeAt(redoStack.lastIndex)
        if (undoStack.size >= 40) undoStack.removeAt(0)
        undoStack.add(activeSystem to (draftProfiles[activeSystem] ?: profile))
        activeSystem = nextItem.first
        draftProfiles = draftProfiles + (nextItem.first to nextItem.second)
    }

    fun setDraftProfile(next: SystemOverlayProfile, recordUndo: Boolean = true) {
        if (next == profile) return
        if (recordUndo) pushUndoSnapshot()
        draftProfiles = draftProfiles + (activeSystem to next)
    }

    fun saveAllAndExit() {
        ConsoleSystem.entries.forEach { sys ->
            val draft = draftProfiles[sys]
            if (draft != null && draft != initialSnapshots[sys]) {
                SnesPrefs.saveOverlayProfile(sys, draft)
            }
        }
        onDone()
    }

    fun requestExit() {
        if (hasUnsavedChanges) showExitConfirm = true else onDone()
    }

    BackHandler(onBack = ::requestExit)

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp > configuration.screenHeightDp
    val coreCfg = SnesPrefs.coreConfigState.value
    val currentScreenCfg = if (isLandscape) profile.landscapeScreen else profile.portraitScreen
    val currentControls = if (isLandscape) profile.landscapeControls else profile.portraitControls

    fun updateScreenCfg(recordUndo: Boolean = true, transform: (ScreenRectConfig) -> ScreenRectConfig) {
        val nextCfg = transform(currentScreenCfg)
        val next = if (isLandscape) profile.copy(landscapeScreen = nextCfg) else profile.copy(portraitScreen = nextCfg)
        setDraftProfile(next, recordUndo = recordUndo)
    }

    var activeCanvasRects: ResolvedControlRects? = null
    var activeCanvasSafe = FloatArray(4)

    fun updateControls(recordUndo: Boolean = true, transform: (OrientationControlsLayout) -> OrientationControlsLayout) {
        val wasCustom = OverlayLayoutPreset.fromKey(profile.layoutPreset) == OverlayLayoutPreset.CUSTOM
        val seededCur = if (wasCustom || activeCanvasRects == null) {
            currentControls
        } else {
            val sa = activeCanvasSafe
            seedControlsFromRects(
                base = currentControls,
                rects = activeCanvasRects as ResolvedControlRects,
                safeLeftPx = sa[0], safeTopPx = sa[1], safeW = sa[2], safeH = sa[3],
                mirrored = profile.swapDpadAndStick,
            )
        }
        val otherRects = if (wasCustom) {
            null
        } else {
            val ow = if (isLandscape) 1080f else 2400f
            val oh = if (isLandscape) 2400f else 1080f
            computeOverlayControlRects(ow, oh, activeSystem, profile.copy(swapDpadAndStick = false), densityPx = 3f)
        }
        val seededOther = if (otherRects == null) {
            if (isLandscape) profile.portraitControls else profile.landscapeControls
        } else {
            val ow = if (isLandscape) 1080f else 2400f
            val oh = if (isLandscape) 2400f else 1080f
            seedControlsFromRects(
                base = if (isLandscape) profile.portraitControls else profile.landscapeControls,
                rects = otherRects, safeLeftPx = 0f, safeTopPx = 0f, safeW = ow, safeH = oh, mirrored = false,
            )
        }
        val nextCtrl = transform(seededCur)
        val next = if (isLandscape) {
            profile.copy(layoutPreset = OverlayLayoutPreset.CUSTOM.key, landscapeControls = nextCtrl, portraitControls = seededOther)
        } else {
            profile.copy(layoutPreset = OverlayLayoutPreset.CUSTOM.key, portraitControls = nextCtrl, landscapeControls = seededOther)
        }
        setDraftProfile(next, recordUndo = recordUndo)
    }

    fun applyElementMove(el: EditorElement, newPos: CustomControlPos, recordUndo: Boolean = false) {
        updateControls(recordUndo = recordUndo) { ctrl ->
            if (mirrorSymmetry) {
                LayoutEditorSnapEngine.applyMirrorSymmetry(ctrl, el, newPos)
            } else {
                LayoutEditorSnapEngine.updateElementPos(ctrl, el, newPos)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF05070E))) {
        Surface(color = colors.surface.copy(alpha = 0.98f), elevation = 0.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().stormTopSystemBarPadding().stormHorizontalSafePadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isLandscape) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UnifiedBackButton(onClick = ::requestExit)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                            ConsoleSystem.entries.forEach { sys ->
                                val sel = sys == activeSystem
                                Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) colors.green else colors.surface2).clickable { activeSystem = sys; selectedElement = null }.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(sys.shortEditorLabel(), color = if (sel) Color(0xFF05060A) else colors.text, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            LayoutEditorActionChips(
                                panelExpanded = panelExpanded, onTogglePanel = { panelExpanded = !panelExpanded },
                                elementsExpanded = elementsPanelExpanded, onToggleElements = { elementsPanelExpanded = !elementsPanelExpanded },
                                canUndo = undoStack.isNotEmpty(), onUndo = ::performUndo,
                                canRedo = redoStack.isNotEmpty(), onRedo = ::performRedo,
                                showRulers = showRulers, onToggleRulers = { showRulers = !showRulers },
                                gridSnapMode = gridSnapMode, onCycleGridSnap = { gridSnapMode = gridSnapMode.cycleNext() },
                                mirrorSymmetry = mirrorSymmetry, onToggleMirrorSymmetry = { mirrorSymmetry = !mirrorSymmetry },
                                liveTestMode = liveTestMode, onToggleLiveTest = { liveTestMode = !liveTestMode; livePressedLabel = null; activeGuides = emptyList() },
                                onResetAll = { setDraftProfile(SnesPrefs.defaultOverlayFor(activeSystem), recordUndo = true); selectedElement = null },
                                onDone = ::saveAllAndExit,
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        ConsoleSystem.entries.forEach { sys ->
                            val sel = sys == activeSystem
                            Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) colors.green else colors.surface2).clickable { activeSystem = sys; selectedElement = null }.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(sys.shortEditorLabel(), color = if (sel) Color(0xFF05060A) else colors.text, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        LayoutEditorActionChips(
                            panelExpanded = panelExpanded, onTogglePanel = { panelExpanded = !panelExpanded },
                            elementsExpanded = elementsPanelExpanded, onToggleElements = { elementsPanelExpanded = !elementsPanelExpanded },
                            canUndo = undoStack.isNotEmpty(), onUndo = ::performUndo,
                            canRedo = redoStack.isNotEmpty(), onRedo = ::performRedo,
                            showRulers = showRulers, onToggleRulers = { showRulers = !showRulers },
                            gridSnapMode = gridSnapMode, onCycleGridSnap = { gridSnapMode = gridSnapMode.cycleNext() },
                            mirrorSymmetry = mirrorSymmetry, onToggleMirrorSymmetry = { mirrorSymmetry = !mirrorSymmetry },
                            liveTestMode = liveTestMode, onToggleLiveTest = { liveTestMode = !liveTestMode; livePressedLabel = null; activeGuides = emptyList() },
                            onResetAll = { setDraftProfile(SnesPrefs.defaultOverlayFor(activeSystem), recordUndo = true); selectedElement = null },
                            onDone = ::saveAllAndExit,
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.line))

        if (liveTestMode) {
            Box(modifier = Modifier.fillMaxWidth().background(colors.surface.copy(alpha = 0.90f)).padding(horizontal = 12.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                val pressed = livePressedLabel
                val text = if (pressed != null) stringResource(R.string.layout_live_test_pressed_fmt, pressed) else stringResource(R.string.layout_live_test_hint)
                Text(text, color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.green.copy(alpha = 0.35f)))
        } else {
            selectedElement?.let { selEl ->
                val selPos = LayoutEditorSnapEngine.posForElement(currentControls, selEl)
                val selLabel = editorElementLabel(selEl, profile)
                LayoutEditorInspectorBar(
                    elementLabel = selLabel,
                    pos = selPos,
                    opacityPercent = profile.opacityPercent,
                    onNudge = { dx, dy ->
                        val nextPos = selPos.copy(
                            xFraction = (selPos.xFraction + dx).coerceIn(0.03f, 0.97f),
                            yFraction = (selPos.yFraction + dy).coerceIn(0.04f, 0.96f),
                        )
                        applyElementMove(selEl, nextPos, recordUndo = true)
                    },
                    onScaleChange = { sc ->
                        applyElementMove(selEl, selPos.copy(scale = sc), recordUndo = false)
                    },
                    onOpacityChange = { op ->
                        setDraftProfile(profile.copy(opacityPercent = op), recordUndo = false)
                    },
                    onHide = {
                        setDraftProfile(hideEditorElement(profile, selEl))
                        selectedElement = null
                    },
                    onResetSelected = {
                        val defaults = if (isLandscape) SnesPrefs.defaultOverlayFor(activeSystem).landscapeControls else SnesPrefs.defaultOverlayFor(activeSystem).portraitControls
                        updateControls(recordUndo = true) { ctrl -> LayoutEditorSnapEngine.resetSelectedElement(ctrl, selEl, defaults) }
                    },
                    onDone = { selectedElement = null },
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current
            val layoutDir = LocalLayoutDirection.current
            val safeInsets = WindowInsets.safeDrawing
            val safeL = safeInsets.getLeft(density, layoutDir).toFloat()
            val safeR = safeInsets.getRight(density, layoutDir).toFloat()
            val safeT = 0f
            val safeB = if (isLandscape) safeInsets.getBottom(density).toFloat() else 0f
            val safeW = (w - safeL - safeR).coerceAtLeast(64f)
            val safeH = (h - safeT - safeB).coerceAtLeast(64f)

            val effectiveSkinEnabled = if (coreCfg.autoSkinBezelOrientation) !isLandscape else coreCfg.consoleSkinEnabled
            val effectiveBezelStyle = if (coreCfg.autoSkinBezelOrientation) {
                if (isLandscape) profile.bezelStyle.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) } ?: "hardware_art" else "none"
            } else {
                profile.bezelStyle
            }
            val activeSkin = if (effectiveSkinEnabled) SnesSkinId.fromKey(SnesPrefs.getSkinKey(activeSystem), activeSystem) else SnesSkinId.NONE
            val bezelCutout = BezelRepository.getCutoutSpec(context, effectiveBezelStyle)
            val solverLayout = PlayfieldLayoutSolver.solve(
                containerW = w.roundToInt(), containerH = h.roundToInt(), nativeW = 256, nativeH = 224,
                skinId = activeSkin, aspectMode = currentScreenCfg.aspectMode, customScreen = currentScreenCfg,
                safeLeftPx = safeL, safeTopPx = safeT, safeRightPx = safeR, safeBottomPx = safeB,
                densityPx = density.density, bezelCutout = bezelCutout,
            )
            val viewportRect = solverLayout.gameRect
            val ctrlRects = computeOverlayControlRects(
                width = w, height = h, system = activeSystem, profile = profile,
                safeLeftPx = safeL, safeTopPx = safeT, safeRightPx = safeR, safeBottomPx = safeB,
                densityPx = density.density, playfieldLayout = solverLayout,
            )
            activeCanvasRects = ctrlRects
            activeCanvasSafe = floatArrayOf(safeL, safeT, safeW, safeH)
            val mirrored = profile.swapDpadAndStick
            val abClusterCenter = Offset(
                (ctrlRects.btnACenter.x + ctrlRects.btnBCenter.x + ctrlRects.btnXCenter.x + ctrlRects.btnYCenter.x) * 0.25f,
                (ctrlRects.btnACenter.y + ctrlRects.btnBCenter.y + ctrlRects.btnXCenter.y + ctrlRects.btnYCenter.y) * 0.25f,
            )
            val gameRectFrac = Rect(
                ((viewportRect.left - safeL) / safeW).coerceIn(0f, 1f),
                ((viewportRect.top - safeT) / safeH).coerceIn(0f, 1f),
                ((viewportRect.right - safeL) / safeW).coerceIn(0f, 1f),
                ((viewportRect.bottom - safeT) / safeH).coerceIn(0f, 1f),
            )
            val lwFrac = if (solverLayout.isLandscape && solverLayout.hasSideWings) ((solverLayout.leftWingRect.center.x - safeL) / safeW) else null
            val rwFrac = if (solverLayout.isLandscape && solverLayout.hasSideWings) ((solverLayout.rightWingRect.center.x - safeL) / safeW) else null

            val hideSkinNow = currentScreenCfg.hideSkinInFullscreen && (
                currentScreenCfg.screenPreset == 1 || currentScreenCfg.screenPreset == 2 ||
                    (currentScreenCfg.useCustom && currentScreenCfg.widthFraction >= 0.96f && currentScreenCfg.heightFraction >= 0.88f)
                )
            if (!hideSkinNow && activeSkin != SnesSkinId.NONE) {
                ConsoleSkinOverlayView(skinId = activeSkin, screenRect = viewportRect, dimmingPercent = SnesPrefs.getSkinDimming(activeSystem), modifier = Modifier.fillMaxSize())
            } else if (!hideSkinNow && SystemBezelStyle.fromKey(effectiveBezelStyle) != SystemBezelStyle.NONE) {
                ConsoleBezelOverlayView(system = activeSystem, profile = if (profile.bezelStyle == effectiveBezelStyle) profile else profile.copy(bezelStyle = effectiveBezelStyle), screenRect = viewportRect, modifier = Modifier.fillMaxSize())
            }

            LayoutEditorRulersAndGridCanvas(
                safeLeftPx = safeL, safeTopPx = safeT, safeW = safeW, safeH = safeH,
                showRulers = showRulers, gridSnapMode = gridSnapMode,
                solverLayout = solverLayout, viewportRect = viewportRect,
                activeGuides = activeGuides, mirrored = mirrored,
            )

            val vpWidthDp = with(density) { viewportRect.width.toDp() }
            val vpHeightDp = with(density) { viewportRect.height.toDp() }
            val latestSafeL by rememberUpdatedState(safeL)
            val latestSafeT by rememberUpdatedState(safeT)
            val latestSafeW by rememberUpdatedState(safeW)
            val latestSafeH by rememberUpdatedState(safeH)
            val latestVp by rememberUpdatedState(viewportRect)
            val latestScr by rememberUpdatedState(currentScreenCfg)
            val latestGridMode by rememberUpdatedState(gridSnapMode)
            val latestLive by rememberUpdatedState(liveTestMode)
            val latestUndo by rememberUpdatedState(::pushUndoSnapshot)
            val latestUpdScr by rememberUpdatedState(::updateScreenCfg)

            Box(
                modifier = Modifier
                    .offset { IntOffset(viewportRect.left.roundToInt(), viewportRect.top.roundToInt()) }
                    .size(width = vpWidthDp, height = vpHeightDp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xBB0F172A))
                    .border(2.dp, colors.green, RoundedCornerShape(8.dp))
                    .pointerInput(activeSystem, isLandscape, liveTestMode) {
                        if (latestLive) return@pointerInput
                        detectDragGestures(onDragStart = { latestUndo() }) { change, drag ->
                            change.consume()
                            val vr = latestVp
                            val sw = latestSafeW; val sh = latestSafeH
                            val curCx = (vr.center.x - latestSafeL) / sw
                            val curCy = (vr.center.y - latestSafeT) / sh
                            var nx = LayoutEditorSnapEngine.snapToGrid(curCx + drag.x / sw, latestGridMode, 0.05f, 0.95f)
                            val ny = LayoutEditorSnapEngine.snapToGrid(curCy + drag.y / sh, latestGridMode, 0.05f, 0.95f)
                            if (abs(nx - 0.5f) < 0.018f) nx = 0.5f
                            latestUpdScr(false) {
                                it.copy(
                                    useCustom = true, screenPreset = 4, centerX = nx, centerY = ny,
                                    widthFraction = if (it.useCustom) it.widthFraction else (vr.width / sw).coerceIn(0.20f, 1.0f),
                                    heightFraction = if (it.useCustom) it.heightFraction else (vr.height / sh).coerceIn(0.20f, 1.0f),
                                )
                            }
                        }
                    },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.align(Alignment.Center).padding(6.dp)) {
                    Icon(Icons.Filled.OpenWith, contentDescription = null, tint = colors.green, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.layout_screen_title_fmt, activeSystem.shortEditorLabel(), stringResource(if (isLandscape) R.string.layout_landscape else R.string.layout_portrait)), color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${viewportRect.width.roundToInt()}x${viewportRect.height.roundToInt()} px | ${currentScreenCfg.rotationDeg}°", color = colors.green, fontFamily = WatermelonMono, fontSize = 10.sp)
                    Text(stringResource(R.string.layout_drag_hint), color = Color.White.copy(alpha = 0.85f), fontSize = 9.5.sp)
                }
                if (!liveTestMode) {
                    Box(
                        modifier = Modifier.align(Alignment.BottomEnd).size(36.dp).clip(RoundedCornerShape(topStart = 10.dp)).background(colors.green)
                            .pointerInput(activeSystem, isLandscape) {
                                detectDragGestures(onDragStart = { latestUndo() }) { change, drag ->
                                    change.consume()
                                    val sw = latestSafeW; val sh = latestSafeH
                                    val vr = latestVp; val snap = latestScr
                                    val curWf = if (snap.useCustom) snap.widthFraction else (vr.width / sw)
                                    val curHf = if (snap.useCustom) snap.heightFraction else (vr.height / sh)
                                    val nwf = LayoutEditorSnapEngine.snapToGrid(curWf + (drag.x * 1.6f) / sw, latestGridMode, 0.20f, 1.0f)
                                    val nhf = LayoutEditorSnapEngine.snapToGrid(curHf + (drag.y * 1.6f) / sh, latestGridMode, 0.20f, 1.0f)
                                    latestUpdScr(false) {
                                        it.copy(useCustom = true, screenPreset = 4, aspectMode = if (it.aspectMode == 1) 1 else 2, widthFraction = nwf, heightFraction = nhf)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("⤡", color = Color(0xFF05060A), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
                }
            }

            val meta = resolvePlatformLayoutMeta(activeSystem, profile)
            fun pressCb(lbl: String): (Boolean) -> Unit = { p -> livePressedLabel = if (p) lbl else if (livePressedLabel == lbl) null else livePressedLabel }
            fun nodeStart(el: EditorElement) { selectedElement = el; pushUndoSnapshot() }
            fun sibsFor(el: EditorElement) = LayoutEditorSnapEngine.collectVisibleSnapSiblings(el, profile, meta, ctrlRects, safeL, safeT, safeW, safeH, mirrored)

            if (profile.showDpad) {
                val lbl = editorElementLabel(EditorElement.DPAD, profile)
                DraggableNode(lbl, currentControls.dpadPos, ctrlRects.dpadCenter, safeL, safeT, safeW, safeH, mirrored, 96, colors.green, gridSnapMode, sibsFor(EditorElement.DPAD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.DPAD, livePressedLabel == lbl, { selectedElement = EditorElement.DPAD }, pressCb(lbl), { nodeStart(EditorElement.DPAD) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.DPAD, n) }
            }
            if (profile.showRightStick) {
                val lbl = stringResource(R.string.layout_rstick)
                DraggableNode(lbl, currentControls.rightStickPos, ctrlRects.rightStickCenter, safeL, safeT, safeW, safeH, mirrored, 88, Color(0xFF00E5FF), gridSnapMode, sibsFor(EditorElement.RIGHT_STICK), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.RIGHT_STICK, livePressedLabel == lbl, { selectedElement = EditorElement.RIGHT_STICK }, pressCb(lbl), { nodeStart(EditorElement.RIGHT_STICK) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.RIGHT_STICK, n) }
            }
            if (profile.showABButtons) {
                if (profile.separateABButtons) {
                    DraggableNode("A", currentControls.btnAPos, ctrlRects.btnACenter, safeL, safeT, safeW, safeH, mirrored, 60, colors.green, gridSnapMode, sibsFor(EditorElement.BTN_A), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_A, livePressedLabel == "A", { selectedElement = EditorElement.BTN_A }, pressCb("A"), { nodeStart(EditorElement.BTN_A) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.BTN_A, n) }
                    DraggableNode("B", currentControls.btnBPos, ctrlRects.btnBCenter, safeL, safeT, safeW, safeH, mirrored, 60, colors.red, gridSnapMode, sibsFor(EditorElement.BTN_B), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_B, livePressedLabel == "B", { selectedElement = EditorElement.BTN_B }, pressCb("B"), { nodeStart(EditorElement.BTN_B) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.BTN_B, n) }
                    DraggableNode("X", currentControls.btnXPos, ctrlRects.btnXCenter, safeL, safeT, safeW, safeH, mirrored, 60, Color(0xFF3B82F6), gridSnapMode, sibsFor(EditorElement.BTN_X), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_X, livePressedLabel == "X", { selectedElement = EditorElement.BTN_X }, pressCb("X"), { nodeStart(EditorElement.BTN_X) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.BTN_X, n) }
                    DraggableNode("Y", currentControls.btnYPos, ctrlRects.btnYCenter, safeL, safeT, safeW, safeH, mirrored, 60, Color(0xFF22C55E), gridSnapMode, sibsFor(EditorElement.BTN_Y), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.BTN_Y, livePressedLabel == "Y", { selectedElement = EditorElement.BTN_Y }, pressCb("Y"), { nodeStart(EditorElement.BTN_Y) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.BTN_Y, n) }
                } else {
                    DraggableNode("Y / X / B / A", currentControls.abPos, abClusterCenter, safeL, safeT, safeW, safeH, mirrored, 102, colors.red, gridSnapMode, sibsFor(EditorElement.AB_CLUSTER), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.AB_CLUSTER, livePressedLabel == "Y / X / B / A", { selectedElement = EditorElement.AB_CLUSTER }, pressCb("Y / X / B / A"), { nodeStart(EditorElement.AB_CLUSTER) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.AB_CLUSTER, n) }
                }
            }
            if (profile.showTurboButtons) {
                DraggableNode("TA", currentControls.turboAPos, ctrlRects.turboACenter, safeL, safeT, safeW, safeH, mirrored, 48, Color(0xFFF59E0B), gridSnapMode, sibsFor(EditorElement.TURBO_A), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.TURBO_A, livePressedLabel == "TA", { selectedElement = EditorElement.TURBO_A }, pressCb("TA"), { nodeStart(EditorElement.TURBO_A) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.TURBO_A, n) }
                DraggableNode("TB", currentControls.turboBPos, ctrlRects.turboBCenter, safeL, safeT, safeW, safeH, mirrored, 48, Color(0xFFF59E0B), gridSnapMode, sibsFor(EditorElement.TURBO_B), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.TURBO_B, livePressedLabel == "TB", { selectedElement = EditorElement.TURBO_B }, pressCb("TB"), { nodeStart(EditorElement.TURBO_B) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.TURBO_B, n) }
            }
            if (meta.showSelectButton) {
                DraggableNode("SELECT", currentControls.selectPos, ctrlRects.selectCenter, safeL, safeT, safeW, safeH, mirrored, 68, colors.green, gridSnapMode, sibsFor(EditorElement.SELECT), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SELECT, livePressedLabel == "SELECT", { selectedElement = EditorElement.SELECT }, pressCb("SELECT"), { nodeStart(EditorElement.SELECT) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.SELECT, n) }
            }
            if (meta.showStartButton) {
                DraggableNode("START", currentControls.startPos, ctrlRects.startCenter, safeL, safeT, safeW, safeH, mirrored, 68, colors.green, gridSnapMode, sibsFor(EditorElement.START), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.START, livePressedLabel == "START", { selectedElement = EditorElement.START }, pressCb("START"), { nodeStart(EditorElement.START) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.START, n) }
            }
            if (meta.showSpecialPill && profile.showStartSelect) {
                DraggableNode("SPECIAL", currentControls.specialBtnPos, ctrlRects.specialCenter, safeL, safeT, safeW, safeH, mirrored, 68, Color(0xFF38BDF8), gridSnapMode, sibsFor(EditorElement.SPECIAL), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SPECIAL, livePressedLabel == "SPECIAL", { selectedElement = EditorElement.SPECIAL }, pressCb("SPECIAL"), { nodeStart(EditorElement.SPECIAL) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.SPECIAL, n) }
            }
            if (meta.showNssPills && profile.showStartSelect) {
                DraggableNode("COIN", currentControls.nssCoinPos, ctrlRects.nssCoinCenter, safeL, safeT, safeW, safeH, mirrored, 64, Color(0xFFFACC15), gridSnapMode, sibsFor(EditorElement.NSS_COIN), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.NSS_COIN, livePressedLabel == "COIN", { selectedElement = EditorElement.NSS_COIN }, pressCb("COIN"), { nodeStart(EditorElement.NSS_COIN) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.NSS_COIN, n) }
                DraggableNode("1P", currentControls.nss1pPos, ctrlRects.nss1pCenter, safeL, safeT, safeW, safeH, mirrored, 64, Color(0xFFFACC15), gridSnapMode, sibsFor(EditorElement.NSS_1P), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.NSS_1P, livePressedLabel == "1P", { selectedElement = EditorElement.NSS_1P }, pressCb("1P"), { nodeStart(EditorElement.NSS_1P) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.NSS_1P, n) }
            }
            if (profile.showShoulders) {
                DraggableNode("L", currentControls.lPos, ctrlRects.shoulderLCenter, safeL, safeT, safeW, safeH, mirrored, 78, colors.green, gridSnapMode, sibsFor(EditorElement.SHOULDER_L), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SHOULDER_L, livePressedLabel == "L", { selectedElement = EditorElement.SHOULDER_L }, pressCb("L"), { nodeStart(EditorElement.SHOULDER_L) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.SHOULDER_L, n) }
                DraggableNode("R", currentControls.rPos, ctrlRects.shoulderRCenter, safeL, safeT, safeW, safeH, mirrored, 78, colors.green, gridSnapMode, sibsFor(EditorElement.SHOULDER_R), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SHOULDER_R, livePressedLabel == "R", { selectedElement = EditorElement.SHOULDER_R }, pressCb("R"), { nodeStart(EditorElement.SHOULDER_R) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.SHOULDER_R, n) }
            }
            if (profile.showQuickStrip && profile.showRewindBtn) {
                val lbl = stringResource(R.string.qbtn_rewind)
                DraggableIconNode(Icons.Filled.History, lbl, currentControls.rewindBtnPos, ctrlRects.rewindCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF94A3B8), gridSnapMode, sibsFor(EditorElement.REWIND), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.REWIND, livePressedLabel == lbl, { selectedElement = EditorElement.REWIND }, pressCb(lbl), { nodeStart(EditorElement.REWIND) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.REWIND, n) }
            }
            if (profile.showQuickStrip && profile.showFastForwardBtn) {
                val lbl = stringResource(R.string.qbtn_ff)
                DraggableIconNode(Icons.Filled.FastForward, lbl, currentControls.fastForwardBtnPos, ctrlRects.fastForwardCenter, safeL, safeT, safeW, safeH, mirrored, colors.green, gridSnapMode, sibsFor(EditorElement.FAST_FORWARD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.FAST_FORWARD, livePressedLabel == lbl, { selectedElement = EditorElement.FAST_FORWARD }, pressCb(lbl), { nodeStart(EditorElement.FAST_FORWARD) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.FAST_FORWARD, n) }
            }
            if (profile.showQuickStrip && profile.showQuickSaveBtn) {
                val lbl = stringResource(R.string.qbtn_qsave)
                DraggableIconNode(Icons.Filled.Save, lbl, currentControls.quickSaveBtnPos, ctrlRects.quickSaveCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF38BDF8), gridSnapMode, sibsFor(EditorElement.QUICK_SAVE), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.QUICK_SAVE, livePressedLabel == lbl, { selectedElement = EditorElement.QUICK_SAVE }, pressCb(lbl), { nodeStart(EditorElement.QUICK_SAVE) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.QUICK_SAVE, n) }
            }
            if (profile.showQuickStrip && profile.showQuickLoadBtn) {
                val lbl = stringResource(R.string.qbtn_qload)
                DraggableIconNode(Icons.Filled.Upload, lbl, currentControls.quickLoadBtnPos, ctrlRects.quickLoadCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFFA855F7), gridSnapMode, sibsFor(EditorElement.QUICK_LOAD), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.QUICK_LOAD, livePressedLabel == lbl, { selectedElement = EditorElement.QUICK_LOAD }, pressCb(lbl), { nodeStart(EditorElement.QUICK_LOAD) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.QUICK_LOAD, n) }
            }
            if (profile.showQuickStrip && profile.showScreenshotBtn) {
                val lbl = stringResource(R.string.qbtn_screenshot)
                DraggableIconNode(Icons.Filled.CameraAlt, lbl, currentControls.screenshotBtnPos, ctrlRects.screenshotCenter, safeL, safeT, safeW, safeH, mirrored, Color(0xFF00E5FF), gridSnapMode, sibsFor(EditorElement.SCREENSHOT), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.SCREENSHOT, livePressedLabel == lbl, { selectedElement = EditorElement.SCREENSHOT }, pressCb(lbl), { nodeStart(EditorElement.SCREENSHOT) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.SCREENSHOT, n) }
            }
            if (profile.showMenuBtn || !profile.showQuickStrip) {
                val lbl = stringResource(R.string.qbtn_menu)
                DraggableIconNode(Icons.Filled.Menu, lbl, currentControls.menuBtnPos, ctrlRects.menuCenter, safeL, safeT, safeW, safeH, mirrored, Color.White, gridSnapMode, sibsFor(EditorElement.MENU), gameRectFrac, lwFrac, rwFrac, liveTestMode, selectedElement == EditorElement.MENU, livePressedLabel == lbl, { selectedElement = EditorElement.MENU }, pressCb(lbl), { nodeStart(EditorElement.MENU) }, { activeGuides = it }) { n -> applyElementMove(EditorElement.MENU, n) }
            }

            if (!liveTestMode) {
                selectedElement?.let { selEl ->
                    val selPos = LayoutEditorSnapEngine.posForElement(currentControls, selEl)
                    LayoutEditorHudPill(
                        label = editorElementLabel(selEl, profile).uppercase(),
                        xFraction = selPos.xFraction,
                        yFraction = selPos.yFraction,
                        scale = selPos.scale,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    )
                }
            }
        }

        if (!isLandscape) {
            StormBottomBackBar(onBack = ::requestExit)
        }
    }

    if (panelExpanded) {
        var editLandscapeScreen by remember(panelExpanded, isLandscape) { mutableStateOf(isLandscape) }
        val editedScreenCfg = if (editLandscapeScreen) profile.landscapeScreen else profile.portraitScreen
        StormDsDialogScaffold(
            onDismiss = { panelExpanded = false },
            title = stringResource(R.string.layout_screen_btn),
            icon = Icons.Filled.Fullscreen,
            maxWidth = 520.dp,
            maxHeightFraction = 0.85f,
            fillHeight = false,
            showBottomBackButton = true,
        ) {
            LayoutEditorScreenPanelBody(
                activeSystem = activeSystem,
                coreCfg = coreCfg,
                editLandscapeScreen = editLandscapeScreen,
                editedScreenCfg = editedScreenCfg,
                onSelectOrientationTab = { editLandscapeScreen = it },
                onUpdateEditedScreen = { transform ->
                    val nextCfg = transform(editedScreenCfg)
                    setDraftProfile(if (editLandscapeScreen) profile.copy(landscapeScreen = nextCfg) else profile.copy(portraitScreen = nextCfg))
                },
            )
        }
    }

    if (elementsPanelExpanded) {
        LayoutEditorElementsDialog(
            system = activeSystem,
            profile = profile,
            dpadScale = currentControls.dpadPos.scale,
            rStickScale = currentControls.rightStickPos.scale,
            onSetProfile = { setDraftProfile(it) },
            onDpadScaleChange = { s -> updateControls(recordUndo = false) { it.copy(dpadPos = it.dpadPos.copy(scale = s)) } },
            onRStickScaleChange = { s -> updateControls(recordUndo = false) { it.copy(rightStickPos = it.rightStickPos.copy(scale = s)) } },
            onDismiss = { elementsPanelExpanded = false },
        )
    }

    if (showExitConfirm) {
        LayoutEditorUnsavedDialog(
            onSaveAndExit = { showExitConfirm = false; saveAllAndExit() },
            onDiscardAndExit = { showExitConfirm = false; onDone() },
            onCancel = { showExitConfirm = false },
        )
    }
}
