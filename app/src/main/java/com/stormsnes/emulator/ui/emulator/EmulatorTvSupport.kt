package com.stormsnes.emulator.ui.emulator

import android.net.Uri
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.ui.common.StormDsSwitch
import com.stormsnes.emulator.ui.common.StormFolderPickerDialog
import com.stormsnes.emulator.ui.common.StormPickerMode
import com.stormsnes.emulator.ui.common.StormTvInputDispatcher
import com.stormsnes.emulator.ui.common.WatermelonSwitch
import com.stormsnes.emulator.ui.common.stormBottomSystemBarPadding
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.OverlayPickerDialog
import com.stormsnes.emulator.ui.emulator.skin.ConsoleSkinPickerDialog
import com.stormsnes.emulator.ui.ra.RaLeaderboardTrackerPill
import com.stormsnes.emulator.ui.ra.RaStartupSessionBanner
import com.stormsnes.emulator.ui.ra.RaSwitchToHardcoreConfirmDialog
import com.stormsnes.emulator.ui.ra.RaUnlockToastCard
import com.stormsnes.emulator.ui.ra.RetroAchievementsAccountDialog
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import ru.stormgames.snes.NativeCore
import java.util.UUID
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

internal fun createEmulatorTvDispatcher(
    focusManagerProvider: () -> FocusManager?,
    isGameplayPassthrough: () -> Boolean,
    canToggleMenuClosed: () -> Boolean,
    onBack: () -> Unit,
    onCloseMenu: () -> Unit,
): StormTvInputDispatcher = StormTvInputDispatcher(
    focusManagerProvider = focusManagerProvider,
    isGameplayPassthrough = isGameplayPassthrough,
    onBack = {
        onBack()
        true
    },
    onMenu = {
        if (canToggleMenuClosed()) {
            onCloseMenu()
            true
        } else {
            false
        }
    },
)

internal fun handleGameplayAirMouseRightClick(
    event: MotionEvent,
    prevRightDown: Boolean,
    isMenuClosed: Boolean,
    onUpdatePrevRightDown: (Boolean) -> Unit,
    onTogglePauseMenu: () -> Unit,
): Boolean {
    val isMouse = (event.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
        (event.source and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD
    if (!isMouse || !isMenuClosed) return false
    val secMask = MotionEvent.BUTTON_SECONDARY or MotionEvent.BUTTON_BACK
    val secNow = (event.buttonState and secMask) != 0
    val pressed = (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
        (event.actionButton == MotionEvent.BUTTON_SECONDARY || event.actionButton == MotionEvent.BUTTON_BACK)) ||
        (event.actionMasked == MotionEvent.ACTION_DOWN && secNow && !prevRightDown)
    onUpdatePrevRightDown(secNow)
    if (pressed) {
        onTogglePauseMenu()
        return true
    }
    return false
}

@Composable
internal fun EmulatorTvFilePickersHost(
    showPatchPicker: Boolean,
    showSufamiSlotBPicker: Boolean,
    onSelectPatch: (Uri) -> Unit,
    onSelectSufamiSlotB: (Uri) -> Unit,
    onDismissPatch: () -> Unit,
    onDismissSufamiSlotB: () -> Unit,
) {
    if (showPatchPicker) {
        StormFolderPickerDialog(
            mode = StormPickerMode.FILE,
            allowedExtensions = setOf("ips", "ups", "bps"),
            onSelectUri = onSelectPatch,
            onDismiss = onDismissPatch,
        )
    }
    if (showSufamiSlotBPicker) {
        StormFolderPickerDialog(
            mode = StormPickerMode.FILE,
            allowedExtensions = setOf("st", "sfc", "smc", "bin", "zip", "7z"),
            onSelectUri = onSelectSufamiSlotB,
            onDismiss = onDismissSufamiSlotB,
        )
    }
}

@Composable
internal fun EmulatorAuxiliaryDialogsHost(
    rom: RomEntry,
    controller: EmulatorController,
    surfaceHost: EmulatorSurfaceHost,
    saveManager: EmulatorSaveStateManager,
    raBridge: EmulatorRaBridge,
    showMultiplayer: Boolean,
    showSkinPicker: Boolean,
    showOverlayPicker: Boolean,
    showRamFinder: Boolean,
    showRaAccount: Boolean,
    onDismissMultiplayer: () -> Unit,
    onDismissSkinPicker: () -> Unit,
    onDismissOverlayPicker: () -> Unit,
    onDismissRamFinder: () -> Unit,
    onDismissRaAccount: () -> Unit,
) {
    val activeSystem = controller.activeSystem
    if (showMultiplayer) {
        MultiplayerDialog(
            nativeHandle = controller.nativeHandle,
            romTitle = rom.displayTitle,
            onConfigChanged = { controller.applyCoreConfig() },
            onDismiss = onDismissMultiplayer,
        )
    }
    if (showSkinPicker) ConsoleSkinPickerDialog(activeSystem) { onDismissSkinPicker() }
    if (showOverlayPicker) {
        OverlayPickerDialog(
            initialSystem = activeSystem,
            liveFrameBitmap = saveManager.livePauseFrameState.value,
            onShaderChanged = { sys, path ->
                if (sys == activeSystem) {
                    NativeCore.nativeSetRetroArchShader(path)
                    surfaceHost.requestVideoRender()
                }
            },
            onDismiss = onDismissOverlayPicker,
        )
    }
    if (showRamFinder) {
        val romKey = remember(rom) { RomRepository.getRomStorageKey(rom) }
        RamCheatFinderDialog(
            system = activeSystem,
            onResetSearch = { r, s -> controller.coreLock.withLock { if (controller.nativeHandle != 0L) NativeCore.nativeMemSearchReset(controller.nativeHandle, r, s) else 0 } },
            onFilterSearch = { op, t -> controller.coreLock.withLock { if (controller.nativeHandle != 0L) NativeCore.nativeMemSearchFilter(controller.nativeHandle, op, t) else 0 } },
            onFetchResults = {
                controller.coreLock.withLock {
                    val h = controller.nativeHandle
                    if (h == 0L) emptyList() else {
                        val a = IntArray(64); val v = IntArray(64)
                        (0 until NativeCore.nativeMemSearchGetResults(h, a, v)).map { RamSearchHit(a[it], v[it]) }
                    }
                }
            },
            onWriteValue = { r, off, v, s -> controller.coreLock.withLock { controller.nativeHandle != 0L && NativeCore.nativeWriteMemory(controller.nativeHandle, r, off, v, s) == 0 } },
            onAddAsCheat = { name, code ->
                val next = SnesPrefs.getCheatsForRom(romKey) + CheatItem(UUID.randomUUID().toString(), name, code, true)
                SnesPrefs.saveCheatsForRom(romKey, next)
                controller.applyCheats(next)
            },
            onDismiss = onDismissRamFinder,
        )
    }
    if (showRaAccount) {
        RetroAchievementsAccountDialog(
            onHardcoreChanged = { wantsHc ->
                if (raBridge.raSessionState.value != null || RetroAchievementsClient.isLoggedIn()) raBridge.requestRaModeSwitch(wantsHc)
                else {
                    SnesPrefs.setRaHardcore(wantsHc)
                    if (wantsHc) SnesPrefs.setRaRichPresence(true)
                }
            },
            onDismiss = { onDismissRaAccount(); raBridge.refreshRaSessionAsync() },
        )
    }
    if (raBridge.showSwitchToHardcoreDialogState.value) {
        RaSwitchToHardcoreConfirmDialog(
            onConfirm = { raBridge.showSwitchToHardcoreDialogState.value = false; raBridge.executeSwitchToHardcore() },
            onDismiss = { raBridge.showSwitchToHardcoreDialogState.value = false; SnesPrefs.setRaHardcore(false) },
        )
    }
}

@Composable
internal fun PauseMenuTvBezelPickerHost(
    visible: Boolean,
    onSelectUri: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    if (visible) {
        StormFolderPickerDialog(
            mode = StormPickerMode.FILE,
            allowedExtensions = setOf("png", "webp", "jpg", "jpeg"),
            onSelectUri = onSelectUri,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun PauseVideoSwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    enabled: Boolean = true,
    subtitleColor: Color? = null,
    useWatermelonSwitch: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = watermelon
    val src = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .clip(RoundedCornerShape(10.dp))
            .stormTvFocusRing(src, shape = RoundedCornerShape(10.dp))
            .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = if (enabled || subtitle != null) colors.text else colors.text2, fontSize = 13.sp, fontWeight = if (subtitle != null) FontWeight.SemiBold else FontWeight.Normal)
            if (subtitle != null) Text(subtitle, color = subtitleColor ?: colors.text2, fontSize = 10.5.sp)
        }
        if (useWatermelonSwitch) WatermelonSwitch(checked = checked, onCheckedChange = onCheckedChange)
        else StormDsSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun PauseVideoChoiceChip(
    label: String,
    selected: Boolean,
    filledWhenSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = watermelon
    val bg = if (selected) (if (filledWhenSelected) colors.green else colors.greenDim) else colors.surface2
    val fg = if (selected) (if (filledWhenSelected) Color(0xFF05060A) else colors.green) else colors.text
    val src = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(9.dp))
            .stormTvFocusRing(src, shape = RoundedCornerShape(9.dp))
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = fg,
            fontFamily = if (filledWhenSelected) WatermelonMono else null,
            fontWeight = FontWeight.Bold,
            fontSize = if (filledWhenSelected) 12.sp else 11.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PauseVideoFilterRow(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    showMaxPerfLock: Boolean,
    onClick: () -> Unit,
) {
    val colors = watermelon
    val src = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) colors.greenDim else colors.surface2)
            .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(9.dp))
            .stormTvFocusRing(src, shape = RoundedCornerShape(9.dp))
            .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(title, color = if (selected) colors.green else colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (showMaxPerfLock) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xFFF59E0B).copy(alpha = 0.2f)).padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(10.dp))
                Text(stringResource(R.string.video_interlock_locked_by_max_perf_tag), color = Color(0xFFF59E0B), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun PauseAudioSlider(
    label: String,
    value: Float,
    labelColor: Color,
    fontSizeSp: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1.5f,
    onValueChangeFinished: (Float) -> Unit,
) {
    val colors = watermelon
    var sliderVal by remember(value) { mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive)) }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = labelColor, fontSize = fontSizeSp.sp)
        Text("${(sliderVal * 100).roundToInt()}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
    }
    Slider(
        value = sliderVal,
        onValueChange = { sliderVal = it },
        onValueChangeFinished = { onValueChangeFinished(sliderVal.coerceIn(valueRange.start, valueRange.endInclusive)) },
        valueRange = valueRange,
        colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
    )
}

@Composable
internal fun BoxScope.EmulatorToastsAndBannersHost(
    isLandscape: Boolean,
    raBridge: EmulatorRaBridge,
    statusToast: String?,
) {
    AnimatedVisibility(
        visible = raBridge.raStartupBannerState.value != null,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .stormTopSystemBarPadding()
            .stormHorizontalSafePadding()
            .padding(top = 12.dp, start = 16.dp, end = 16.dp),
    ) { raBridge.raStartupBannerState.value?.let { (sess, hc) -> RaStartupSessionBanner(sess, hc) } }
    val raRev = SnesPrefs.raRevisionState.intValue
    val notifAlign = if (raRev >= 0 && SnesPrefs.getRaNotifPosition() == "bottom") Alignment.BottomCenter else Alignment.TopCenter
    AnimatedVisibility(
        visible = raBridge.raUnlockToastState.value != null,
        enter = fadeIn() + slideInVertically { if (notifAlign == Alignment.TopCenter) -it else it },
        exit = fadeOut() + slideOutVertically { if (notifAlign == Alignment.TopCenter) -it else it },
        modifier = Modifier
            .align(notifAlign)
            .then(if (notifAlign == Alignment.TopCenter) Modifier.stormTopSystemBarPadding() else Modifier.stormBottomSystemBarPadding())
            .stormHorizontalSafePadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) { raBridge.raUnlockToastState.value?.let { RaUnlockToastCard(it) } }
    if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
        raBridge.raActiveLeaderboardState.value?.let { lbData ->
            RaLeaderboardTrackerPill(
                lb = lbData,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .stormBottomSystemBarPadding()
                    .stormHorizontalSafePadding()
                    .padding(end = 12.dp, bottom = 14.dp),
            )
        }
    }
    AnimatedVisibility(
        visible = !statusToast.isNullOrBlank(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .stormBottomSystemBarPadding()
            .stormHorizontalSafePadding()
            .padding(bottom = 22.dp, start = 16.dp, end = 16.dp),
    ) {
        if (!statusToast.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xEB1D5FD6), Color(0xEB2563EB))))
                    .border(1.5.dp, Color(0xCC60A5FA), RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = statusToast,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
