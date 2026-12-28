@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.stormsnes.emulator.ui.emulator.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.CustomControlPos
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.common.UnifiedBackButton
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

private const val NUDGE_STEP_FRACTION = 0.005f

@Composable
internal fun editorElementLabel(el: EditorElement, profile: SystemOverlayProfile): String = when (el) {
    EditorElement.DPAD -> stringResource(if (profile.effectiveLeftControlMode() != 0) R.string.layout_stick else R.string.layout_dpad)
    EditorElement.RIGHT_STICK -> stringResource(R.string.layout_rstick)
    EditorElement.AB_CLUSTER -> "Y / X / B / A"
    EditorElement.BTN_A -> "A"
    EditorElement.BTN_B -> "B"
    EditorElement.BTN_X -> "X"
    EditorElement.BTN_Y -> "Y"
    EditorElement.TURBO_A -> "TA"
    EditorElement.TURBO_B -> "TB"
    EditorElement.SELECT -> "SELECT"
    EditorElement.START -> "START"
    EditorElement.SHOULDER_L -> "L"
    EditorElement.SHOULDER_R -> "R"
    EditorElement.SPECIAL -> "SPECIAL"
    EditorElement.NSS_COIN -> "COIN"
    EditorElement.NSS_1P -> "1P"
    EditorElement.REWIND -> stringResource(R.string.qbtn_rewind)
    EditorElement.FAST_FORWARD -> stringResource(R.string.qbtn_ff)
    EditorElement.QUICK_SAVE -> stringResource(R.string.qbtn_qsave)
    EditorElement.QUICK_LOAD -> stringResource(R.string.qbtn_qload)
    EditorElement.SCREENSHOT -> stringResource(R.string.qbtn_screenshot)
    EditorElement.MENU -> stringResource(R.string.qbtn_menu)
}

internal fun hideEditorElement(profile: SystemOverlayProfile, el: EditorElement): SystemOverlayProfile = when (el) {
    EditorElement.DPAD -> profile.copy(showDpad = false)
    EditorElement.RIGHT_STICK -> profile.copy(showRightStick = false)
    EditorElement.AB_CLUSTER, EditorElement.BTN_A, EditorElement.BTN_B, EditorElement.BTN_X, EditorElement.BTN_Y -> profile.copy(showABButtons = false)
    EditorElement.TURBO_A, EditorElement.TURBO_B -> profile.copy(showTurboButtons = false)
    EditorElement.SELECT, EditorElement.START, EditorElement.SPECIAL, EditorElement.NSS_COIN, EditorElement.NSS_1P -> profile.copy(showStartSelect = false)
    EditorElement.SHOULDER_L, EditorElement.SHOULDER_R -> profile.copy(showShoulders = false)
    EditorElement.REWIND -> profile.copy(showRewindBtn = false)
    EditorElement.FAST_FORWARD -> profile.copy(showFastForwardBtn = false)
    EditorElement.QUICK_SAVE -> profile.copy(showQuickSaveBtn = false)
    EditorElement.QUICK_LOAD -> profile.copy(showQuickLoadBtn = false)
    EditorElement.SCREENSHOT -> profile.copy(showScreenshotBtn = false)
    EditorElement.MENU -> profile.copy(showMenuBtn = false)
}

@Composable
internal fun LayoutEditorInspectorBar(
    elementLabel: String,
    pos: CustomControlPos,
    opacityPercent: Int,
    onNudge: (dxFrac: Float, dyFrac: Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Int) -> Unit,
    onHide: () -> Unit,
    onResetSelected: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = watermelon
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface.copy(alpha = 0.96f))
            .stormHorizontalSafePadding()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = elementLabel,
                color = colors.green,
                fontFamily = WatermelonMono,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
            NudgeArrowBtn(Icons.AutoMirrored.Filled.KeyboardArrowLeft) { onNudge(-NUDGE_STEP_FRACTION, 0f) }
            NudgeArrowBtn(Icons.Filled.KeyboardArrowUp) { onNudge(0f, -NUDGE_STEP_FRACTION) }
            NudgeArrowBtn(Icons.Filled.KeyboardArrowDown) { onNudge(0f, NUDGE_STEP_FRACTION) }
            NudgeArrowBtn(Icons.AutoMirrored.Filled.KeyboardArrowRight) { onNudge(NUDGE_STEP_FRACTION, 0f) }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(7.dp))
                    .clickable(onClick = onResetSelected)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(snesUiStr("layout_reset_selected", "Reset item"), color = colors.text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.red.copy(alpha = 0.18f))
                    .border(1.dp, colors.red.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                    .clickable(onClick = onHide)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = colors.red, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(stringResource(R.string.layout_hide), color = colors.red, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.green)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.layout_done), color = Color(0xFF05060A), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.layout_size_fmt, (pos.scale * 100f).roundToInt()),
                color = colors.text,
                fontFamily = WatermelonMono,
                fontSize = 10.5.sp,
                maxLines = 1,
            )
            Slider(
                value = pos.scale.coerceIn(0.60f, 1.60f),
                onValueChange = { onScaleChange(it.coerceIn(0.60f, 1.60f)) },
                valueRange = 0.60f..1.60f,
                colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                modifier = Modifier.weight(1f).height(26.dp),
            )
            Text(
                "${stringResource(R.string.overlay_opacity)}: $opacityPercent%",
                color = colors.text,
                fontFamily = WatermelonMono,
                fontSize = 10.5.sp,
                maxLines = 1,
            )
            Slider(
                value = opacityPercent.toFloat().coerceIn(20f, 100f),
                onValueChange = { onOpacityChange(it.roundToInt().coerceIn(20, 100)) },
                valueRange = 20f..100f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF)),
                modifier = Modifier.weight(0.9f).height(26.dp),
            )
        }
    }
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.green.copy(alpha = 0.35f)))
}

@Composable
private fun NudgeArrowBtn(icon: ImageVector, onClick: () -> Unit) {
    val colors = watermelon
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surface2)
            .border(1.dp, colors.line, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun LayoutEditorTopToolbar(
    isLandscape: Boolean,
    activeSystem: ConsoleSystem,
    panelExpanded: Boolean,
    elementsPanelExpanded: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    showRulers: Boolean,
    gridSnapMode: GridSnapMode,
    mirrorSymmetry: Boolean,
    liveTestMode: Boolean,
    onRequestExit: () -> Unit,
    onSelectSystem: (ConsoleSystem) -> Unit,
    onTogglePanel: () -> Unit,
    onToggleElements: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleRulers: () -> Unit,
    onCycleGridSnap: () -> Unit,
    onToggleMirrorSymmetry: () -> Unit,
    onToggleLiveTest: () -> Unit,
    onResetAll: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = watermelon
    Surface(color = colors.surface.copy(alpha = 0.98f), elevation = 0.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().stormTopSystemBarPadding().stormHorizontalSafePadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isLandscape) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UnifiedBackButton(onClick = onRequestExit)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                        ConsoleSystem.entries.forEach { sys ->
                            val sel = sys == activeSystem
                            Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) colors.green else colors.surface2).clickable { onSelectSystem(sys) }.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(sys.shortEditorLabel(), color = if (sel) Color(0xFF05060A) else colors.text, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        LayoutEditorActionChips(
                            panelExpanded = panelExpanded, onTogglePanel = onTogglePanel,
                            elementsExpanded = elementsPanelExpanded, onToggleElements = onToggleElements,
                            canUndo = canUndo, onUndo = onUndo, canRedo = canRedo, onRedo = onRedo,
                            showRulers = showRulers, onToggleRulers = onToggleRulers,
                            gridSnapMode = gridSnapMode, onCycleGridSnap = onCycleGridSnap,
                            mirrorSymmetry = mirrorSymmetry, onToggleMirrorSymmetry = onToggleMirrorSymmetry,
                            liveTestMode = liveTestMode, onToggleLiveTest = onToggleLiveTest,
                            onResetAll = onResetAll, onDone = onDone,
                        )
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    ConsoleSystem.entries.forEach { sys ->
                        val sel = sys == activeSystem
                        Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) colors.green else colors.surface2).clickable { onSelectSystem(sys) }.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text(sys.shortEditorLabel(), color = if (sel) Color(0xFF05060A) else colors.text, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    LayoutEditorActionChips(
                        panelExpanded = panelExpanded, onTogglePanel = onTogglePanel,
                        elementsExpanded = elementsPanelExpanded, onToggleElements = onToggleElements,
                        canUndo = canUndo, onUndo = onUndo, canRedo = canRedo, onRedo = onRedo,
                        showRulers = showRulers, onToggleRulers = onToggleRulers,
                        gridSnapMode = gridSnapMode, onCycleGridSnap = onCycleGridSnap,
                        mirrorSymmetry = mirrorSymmetry, onToggleMirrorSymmetry = onToggleMirrorSymmetry,
                        liveTestMode = liveTestMode, onToggleLiveTest = onToggleLiveTest,
                        onResetAll = onResetAll, onDone = onDone,
                    )
                }
            }
        }
    }
}
