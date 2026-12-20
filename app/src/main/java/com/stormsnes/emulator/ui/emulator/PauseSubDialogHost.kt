package com.stormsnes.emulator.ui.emulator

import android.content.Context
import android.graphics.Bitmap
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import com.stormsnes.emulator.ui.theme.stormBlockFocusCycle
import com.stormsnes.emulator.ui.theme.rememberStormBlockFocusCycle
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RaGameSession
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.ui.common.LocalIsTvMode
import com.stormsnes.emulator.ui.common.StormBackButtonBottomPadding
import com.stormsnes.emulator.ui.common.StormRequestInitialFocus
import com.stormsnes.emulator.ui.common.UnifiedBackButton
import com.stormsnes.emulator.ui.common.bouncingClickable
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormModalBackBarReservedHeight
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.common.tvOverscanPadding
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.emulator.overlay.overlayStateFor
import com.stormsnes.emulator.ui.emulator.overlay.skinStateFor
import com.stormsnes.emulator.ui.emulator.skin.SnesSkinId
import com.stormsnes.emulator.ui.ra.GameAchievementsDialog
import com.stormsnes.emulator.ui.ra.RaMeasuredProgress
import com.stormsnes.emulator.ui.settings.VideoInterlockCompactLine
import com.stormsnes.emulator.ui.settings.computeVideoInterlockState
import com.stormsnes.emulator.ui.settings.readDisplayRefreshHz
import com.stormsnes.emulator.ui.theme.Manrope
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PauseSubDialogHost(
    subDialog: PauseSubDialog,
    onDismiss: () -> Unit,
    onResume: () -> Unit,
    context: Context,
    rom: RomEntry,
    system: ConsoleSystem,
    nativeHandle: Long,
    isVulkanActive: Boolean,
    liveFrameBitmap: Bitmap?,
    activeQuickSlot: Int,
    raHardcoreActive: Boolean,
    raSession: RaGameSession?,
    raRichPresence: String,
    raPrimedIds: Set<Int>,
    raMeasuredMap: Map<Int, RaMeasuredProgress>,
    linkStatus: LinkStatusInfo,
    isMsu1Active: Boolean,
    onPickSufamiSlotB: () -> Unit,
    orderedTiles: List<PauseTileItem>,
    hiddenKeys: Set<String>,
    isExtended: Boolean,
    onHardcoreBlocked: (String) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onLoadSlot: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onConfigApplied: () -> Unit,
    onCheatsUpdated: (List<CheatItem>) -> Unit,
    onOpenMultiplayer: () -> Unit,
    onToggleHardcoreMode: (Boolean) -> Unit,
    onOpenRaAccount: () -> Unit,
) {
    when (subDialog) {
        PauseSubDialog.SLOTS -> SaveSlotsDialog(
            rom = rom, activeSlot = activeQuickSlot, raHardcoreActive = raHardcoreActive, onHardcoreBlocked = onHardcoreBlocked,
            onSelectActive = { slot -> SnesPrefs.setActiveQuickSlot(slot) },
            onSaveSlot = { slot -> SnesPrefs.setActiveQuickSlot(slot); onSaveSlot(slot) },
            onLoadSlot = { slot -> SnesPrefs.setActiveQuickSlot(slot); onLoadSlot(slot); onDismiss(); onResume() },
            onDeleteSlot = onDeleteSlot,
            onDismiss = { onDismiss() },
        )
        PauseSubDialog.VIDEO -> VideoSettingsDialog(
            system = system, isVulkanActive = isVulkanActive, liveFrameBitmap = liveFrameBitmap,
            onConfigApplied = onConfigApplied, onDismiss = { onDismiss() },
        )
        PauseSubDialog.AUDIO_MIXER -> AudioMixerDialog(
            isMsu1Active = isMsu1Active,
            onConfigApplied = onConfigApplied,
            onDismiss = { onDismiss() },
        )
        PauseSubDialog.CHEATS -> CheatsDialog(rom = rom, onCheatsUpdated = onCheatsUpdated, onDismiss = { onDismiss() })
        PauseSubDialog.SENSORS -> SensorsDialog(
            system = system,
            nativeHandle = nativeHandle,
            isMsu1Active = isMsu1Active,
            onPickSufamiSlotB = onPickSufamiSlotB,
            onConfigApplied = onConfigApplied,
            onDismiss = { onDismiss() },
        )
        PauseSubDialog.NETPLAY -> PauseNetplayTabSheet(linkStatus = linkStatus, onOpenMultiplayer = onOpenMultiplayer, onDismiss = { onDismiss() })
        PauseSubDialog.ACHIEVEMENTS -> GameAchievementsDialog(
            gameTitleFallback = rom.displayTitle, session = raSession, raHardcoreActive = raHardcoreActive,
            richPresenceText = raRichPresence, primedIds = raPrimedIds, measuredMap = raMeasuredMap,
            onToggleHardcoreMode = onToggleHardcoreMode, onOpenLogin = { onDismiss(); onOpenRaAccount() },
            onDismiss = { onDismiss() },
        )
        PauseSubDialog.CUSTOMIZER -> PauseCustomizerDialog(
            allTiles = orderedTiles,
            onToggleHidden = { key ->
                if (key == "settings") return@PauseCustomizerDialog
                val next = SnesPrefs.hiddenPauseTilesState.value.toMutableSet().apply {
                    if (contains(key)) remove(key) else add(key)
                }
                SnesPrefs.setHiddenPauseTiles(next)
            },
            onMoveTile = { fromIndex, delta ->
                val curOrder = orderedTiles.map { it.key }
                val targetIndex = fromIndex + delta
                if (fromIndex in curOrder.indices && targetIndex in curOrder.indices) {
                    val keys = curOrder.toMutableList().apply { add(targetIndex, removeAt(fromIndex)) }
                    SnesPrefs.setPauseTileOrder(keys)
                }
            },
            onResetAll = { SnesPrefs.setHiddenPauseTiles(emptySet()); SnesPrefs.setPauseTileOrder(emptyList()) },
            onDismiss = { onDismiss() },
        )
        PauseSubDialog.NONE -> {}
    }
}
