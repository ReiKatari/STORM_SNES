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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.stormsnes.emulator.ui.common.StormHintTrigger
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
import com.stormsnes.emulator.ui.ra.RaMeasuredProgress
import com.stormsnes.emulator.ui.settings.computeVideoInterlockState
import com.stormsnes.emulator.ui.settings.readDisplayRefreshHz
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
internal enum class PauseSubDialog { NONE, SLOTS, VIDEO, AUDIO_MIXER, CHEATS, SENSORS, NETPLAY, ACHIEVEMENTS, CUSTOMIZER }
private enum class ConfirmAction { NONE, RESET, EXIT }
@Composable
fun PauseMenuOverlay(
    rom: RomEntry,
    system: ConsoleSystem,
    boxArtPath: String?,
    sessionStartMs: Long,
    activeCoreName: String,
    activeBackendLabel: String,
    fastForwardActive: Boolean,
    rewindAvailableFrames: Int,
    raSession: RaGameSession?,
    raHardcoreActive: Boolean = false,
    raRichPresence: String = "",
    raPrimedIds: Set<Int> = emptySet(),
    raMeasuredMap: Map<Int, RaMeasuredProgress> = emptyMap(),
    linkStatus: LinkStatusInfo,
    nativeHandle: Long = 0L,
    isMsu1Active: Boolean = false,
    onResume: () -> Unit,
    onQuickSave: (Int) -> Unit,
    onQuickLoad: (Int) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onLoadSlot: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit = {},
    onRewindStep: () -> Unit,
    onToggleFastForward: () -> Unit,
    onToggleHardcoreMode: (Boolean) -> Unit = {},
    onHardcoreBlocked: (String) -> Unit = {},
    onOpenSkinPicker: () -> Unit,
    onOpenOverlayPicker: () -> Unit,
    onOpenLayoutEditor: () -> Unit,
    onOpenRamFinder: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenRaAccount: () -> Unit,
    onConfigApplied: () -> Unit,
    onCheatsUpdated: (List<CheatItem>) -> Unit,
    onApplySoftPatch: () -> Unit,
    onPickSufamiSlotB: () -> Unit = {},
    onTakeScreenshot: () -> Unit,
    onOpenSettings: () -> Unit,
    onReset: () -> Unit,
    onExit: () -> Unit,
    liveFrameBitmap: Bitmap? = null,
) {
    val colors = watermelon; val context = LocalContext.current; val resources = LocalResources.current; val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp; val cfg = SnesPrefs.coreConfigState.value
    LaunchedEffect(Unit) { SnesOverlayExtras.ensureInit(context) }
    var subDialog by remember { mutableStateOf(PauseSubDialog.NONE) }
    var confirmAction by remember { mutableStateOf(ConfirmAction.NONE) }
    val activeQuickSlot = SnesPrefs.activeQuickSlotState.intValue; val hiddenKeys = SnesPrefs.hiddenPauseTilesState.value
    val tileOrder = SnesPrefs.pauseTileOrderState.value; val isExtended = cfg.extendedPauseMenu
    val isLandscapePauseSplit = isLandscape; val leftPaneWeight = 0.42f; val excludeSpeedTiles = isLandscapePauseSplit
    val batteryManager = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }
    var batteryLevel by remember { mutableStateOf<Int?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var currentTimeStr by remember { mutableStateOf(timeFmt.format(Date())) }
    var sessionDurationMs by remember { mutableStateOf((System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)) }
    LaunchedEffect(batteryManager) {
        while (true) {
            val level = withContext(Dispatchers.IO) {
                batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            }
            batteryLevel = if (level in 0..100) level else null
            currentTimeStr = timeFmt.format(Date())
            sessionDurationMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
            delay(15_000L)
        }
    }
    val hoursUnit = stringResource(R.string.unit_hours_short); val minutesUnit = stringResource(R.string.unit_minutes_short)
    val formattedSession = remember(sessionDurationMs, hoursUnit, minutesUnit) { val mins = (sessionDurationMs / 1000L) / 60L
        val hrs = mins / 60L; val rem = mins % 60L
        when {
            mins < 1L -> resources.getString(R.string.pause_session_lt_min)
            hrs > 0L -> "${hrs}${hoursUnit} ${rem}${minutesUnit}"
            else -> "${mins}${minutesUnit}"
        }
    }
    BackHandler {
        when {
            subDialog != PauseSubDialog.NONE -> subDialog = PauseSubDialog.NONE
            confirmAction != ConfirmAction.NONE -> confirmAction = ConfirmAction.NONE
            else -> onResume()
        }
    }
    val activeSkinKey = SnesPrefs.skinStateFor(system).value; val activeSkinLabel = if (cfg.consoleSkinEnabled) {
        SnesSkinId.fromKey(activeSkinKey, system).localizedLabel()
    } else {
        stringResource(R.string.off_label)
    }
    val allTiles = buildPauseTiles(
        activeQuickSlot = activeQuickSlot,
        fastForwardActive = fastForwardActive,
        fastForwardMultiplier = cfg.fastForwardMultiplier,
        peripheralMode = SnesOverlayExtras.peripheralModeState.intValue,
        resolutionScale = cfg.resolutionScale,
        activeSkinLabel = activeSkinLabel,
        rewindAvailableFrames = rewindAvailableFrames,
        raSession = raSession,
        raHardcoreActive = raHardcoreActive,
        onQuickSave = onQuickSave,
        onQuickLoad = onQuickLoad,
        onToggleFastForward = onToggleFastForward,
        onRewindStep = onRewindStep,
        onOpenMultiplayer = onOpenMultiplayer,
        onTakeScreenshot = onTakeScreenshot,
        onOpenSkinPicker = onOpenSkinPicker,
        onOpenOverlayPicker = onOpenOverlayPicker,
        onOpenLayoutEditor = onOpenLayoutEditor,
        onOpenVideo = { subDialog = PauseSubDialog.VIDEO },
        onOpenAudio = { subDialog = PauseSubDialog.AUDIO_MIXER },
        onOpenCheats = { subDialog = PauseSubDialog.CHEATS },
        onOpenRamFinder = onOpenRamFinder,
        onApplySoftPatch = onApplySoftPatch,
        onOpenSensors = { subDialog = PauseSubDialog.SENSORS },
        onOpenAchievements = { subDialog = PauseSubDialog.ACHIEVEMENTS },
        onOpenSettings = onOpenSettings,
        onConfirmReset = { confirmAction = ConfirmAction.RESET },
        onConfirmExit = { confirmAction = ConfirmAction.EXIT },
        onHardcoreBlocked = onHardcoreBlocked,
        onResume = onResume,
    )
    val orderedTiles = remember(allTiles, tileOrder) {
        if (tileOrder.isEmpty()) allTiles else {
            val rank = tileOrder.withIndex().associate { it.value to it.index }
            allTiles.sortedWith(compareBy { rank[it.key] ?: Int.MAX_VALUE })
        }
    }
    val displayedTiles = remember(orderedTiles, isExtended, hiddenKeys, excludeSpeedTiles) {
        orderedTiles.filter {
            (!excludeSpeedTiles || (it.key != "fast_forward" && it.key != "rewind")) &&
                (isExtended || !it.extendedOnly) &&
                (it.key == "settings" || !hiddenKeys.contains(it.key))
        }
    }
    val gridColumns = if (isLandscape) {
        when {
            displayedTiles.size <= 9 -> 3
            displayedTiles.size <= 12 -> 4
            else -> 5
        }
    } else 3
    val panelMaxWidth = if (isLandscape) when (gridColumns) { 3 -> 480.dp; 4 -> 560.dp; else -> 650.dp } else 460.dp
    val horizontalEdge = if (isLandscape) 16.dp else 12.dp; val compactHeight = displayedTiles.size > 12
    val isTv = LocalIsTvMode.current; val firstTileFocus = remember { FocusRequester() }
    if (subDialog == PauseSubDialog.NONE && confirmAction == ConfirmAction.NONE) {
        StormRequestInitialFocus(firstTileFocus, displayedTiles.size to isExtended)
    }
    val pauseOverlayProf = SnesPrefs.overlayStateFor(system).value
    val isVulkanActive = activeBackendLabel.startsWith("Vulkan", ignoreCase = true) || cfg.graphicsBackend == 1
    val pauseRefreshHz = remember { readDisplayRefreshHz(context) }; val pauseVideoInterlock = computeVideoInterlockState(
        cfg = cfg,
        activeSlangpPath = pauseOverlayProf.retroArchShaderPath,
        effectiveFilter = pauseOverlayProf.shaderOverlay,
        isVulkan = isVulkanActive,
        displayRefreshHz = pauseRefreshHz,
        fsrQualityMode = cfg.fsrQualityMode,
        fsrSharpness = cfg.fsrSharpness,
    )
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (colors.isDark) 0.84f else 0.68f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onResume() },
    ) {
        val backReserved = stormModalBackBarReservedHeight(isLandscape)
        Box(
            modifier = Modifier.fillMaxSize().stormTopSystemBarPadding().stormHorizontalSafePadding().tvOverscanPadding(isTv)
                .padding(top = if (isLandscape) 4.dp else 8.dp, bottom = backReserved),
            contentAlignment = if (isLandscape) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            if (isLandscapePauseSplit) {
                val pauseFocusCycle = rememberStormBlockFocusCycle(2)
                Row(
                    modifier = Modifier.fillMaxWidth().then(if (isLandscape) Modifier.fillMaxHeight() else Modifier).padding(horizontal = horizontalEdge)
                        .stormBlockFocusCycle(pauseFocusCycle).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(leftPaneWeight).fillMaxHeight().focusRequester(pauseFocusCycle.blocks[0])
                            .onFocusChanged { if (it.hasFocus) pauseFocusCycle.syncActiveBlock(0) }.focusGroup().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PauseTopTelemetryCard(
                    rom = rom,
                    boxArtPath = boxArtPath,
                    activeCoreName = activeCoreName,
                    activeBackendLabel = activeBackendLabel,
                    isLandscape = isLandscape,
                    horizontalEdge = if (isLandscapePauseSplit) 0.dp else horizontalEdge,
                    raSession = raSession,
                    raHardcoreActive = raHardcoreActive,
                    raRichPresence = raRichPresence,
                    currentTimeStr = currentTimeStr,
                    batteryLevel = batteryLevel,
                    formattedSession = formattedSession,
                    hoursUnit = hoursUnit,
                    minutesUnit = minutesUnit,
                    onToggleHardcoreMode = onToggleHardcoreMode,
                    onResume = onResume,
                )
                        PauseNetplayStatusBanner(
                    linkStatus = linkStatus,
                    onOpenMultiplayer = { subDialog = PauseSubDialog.NETPLAY },
                    modifier = Modifier.padding(horizontal = if (isLandscapePauseSplit) 0.dp else horizontalEdge, vertical = 2.dp),
                )
                        PauseSpeedSelectorBar(cfg = cfg, horizontalEdge = 0.dp, onConfigApplied = onConfigApplied)
                        Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (isLandscapePauseSplit) 0.dp else horizontalEdge, vertical = if (isLandscape) 2.dp else 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isLandscape) {
                        val landSlotSrc = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier.height(36.dp).clip(RoundedCornerShape(11.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                                .stormTvFocusRing(landSlotSrc, shape = RoundedCornerShape(11.dp))
                                .clickable(interactionSource = landSlotSrc, indication = LocalIndication.current) { subDialog = PauseSubDialog.SLOTS }.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val extSrc = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier.weight(1f).height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                            .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp)).stormTvFocusRing(extSrc, shape = RoundedCornerShape(11.dp))
                            .clickable(interactionSource = extSrc, indication = LocalIndication.current) { SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = !isExtended) } }.padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                            Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = if (isExtended) colors.green else colors.text2, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_extended_menu), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = isExtended,
                            onCheckedChange = { v -> SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = v) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.green, checkedTrackColor = colors.greenDim, uncheckedThumbColor = colors.text, uncheckedTrackColor = colors.line),
                        )
                    }
                    val custSrc = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier.height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                            .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp)).stormTvFocusRing(custSrc, shape = RoundedCornerShape(11.dp))
                            .bouncingClickable(interactionSource = custSrc) { subDialog = PauseSubDialog.CUSTOMIZER }.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_customize), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    StormHintTrigger(
                        title = stringResource(R.string.pause_paused_label),
                        message = stringResource(R.string.pause_confirm_exit),
                    )
                }
                    }
                    Column(
                        modifier = Modifier.weight(1f - leftPaneWeight).fillMaxHeight().focusRequester(pauseFocusCycle.blocks[1])
                            .onFocusChanged { if (it.hasFocus) pauseFocusCycle.syncActiveBlock(1) }.focusGroup(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.pause_landscape_actions_header),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.gamepad_block_switch_hint),
                                color = colors.text2,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            LazyVerticalGrid(
                    columns = GridCells.Fixed(if (displayedTiles.size > 12) 4 else 3),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxSize().padding(vertical = 2.dp),
                ) {
                    itemsIndexed(displayedTiles, key = { _, tile -> tile.key }) { idx, tile ->
                        PauseTileCard(
                            tile = tile,
                            compactHeight = compactHeight,
                            modifier = if (idx == 0) Modifier.focusRequester(firstTileFocus) else Modifier,
                        )
                    }
                }
                        }
                    }
                }
            } else {
                Column(
                modifier = Modifier.widthIn(max = panelMaxWidth).fillMaxWidth()
                    .let { if (isLandscape) it.fillMaxHeight() else it }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PauseTopTelemetryCard(
                    rom = rom,
                    boxArtPath = boxArtPath,
                    activeCoreName = activeCoreName,
                    activeBackendLabel = activeBackendLabel,
                    isLandscape = isLandscape,
                    horizontalEdge = horizontalEdge,
                    raSession = raSession,
                    raHardcoreActive = raHardcoreActive,
                    raRichPresence = raRichPresence,
                    currentTimeStr = currentTimeStr,
                    batteryLevel = batteryLevel,
                    formattedSession = formattedSession,
                    hoursUnit = hoursUnit,
                    minutesUnit = minutesUnit,
                    onToggleHardcoreMode = onToggleHardcoreMode,
                    onResume = onResume,
                )
                if (!isLandscape) {
                    val slotSrc = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalEdge, vertical = 3.dp)
                            .clip(RoundedCornerShape(11.dp)).background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                            .stormTvFocusRing(slotSrc, shape = RoundedCornerShape(11.dp))
                            .clickable(interactionSource = slotSrc, indication = LocalIndication.current) { subDialog = PauseSubDialog.SLOTS }.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(stringResource(R.string.pause_quick_slot_title), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                PauseNetplayStatusBanner(
                    linkStatus = linkStatus,
                    onOpenMultiplayer = { subDialog = PauseSubDialog.NETPLAY },
                    modifier = Modifier.padding(horizontal = horizontalEdge, vertical = 2.dp),
                )
                PauseSpeedSelectorBar(cfg = cfg, horizontalEdge = horizontalEdge, onConfigApplied = onConfigApplied)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                        .let { if (isLandscape) it.weight(1f) else it.weight(1f, fill = false).heightIn(max = 520.dp) }
                        .padding(horizontal = horizontalEdge, vertical = if (isLandscape) 2.dp else 4.dp),
                ) {
                    itemsIndexed(displayedTiles, key = { _, tile -> tile.key }) { idx, tile ->
                        PauseTileCard(
                            tile = tile,
                            compactHeight = compactHeight,
                            modifier = if (idx == 0) Modifier.focusRequester(firstTileFocus) else Modifier,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalEdge, vertical = if (isLandscape) 2.dp else 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isLandscape) {
                        val landSlotSrc = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier.height(36.dp).clip(RoundedCornerShape(11.dp)).background(colors.surface2)
                                .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                                .stormTvFocusRing(landSlotSrc, shape = RoundedCornerShape(11.dp))
                                .clickable(interactionSource = landSlotSrc, indication = LocalIndication.current) { subDialog = PauseSubDialog.SLOTS }.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val extSrc = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier.weight(1f).height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                            .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                            .stormTvFocusRing(extSrc, shape = RoundedCornerShape(11.dp))
                            .clickable(interactionSource = extSrc, indication = LocalIndication.current) { SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = !isExtended) } }.padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                            Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = if (isExtended) colors.green else colors.text2, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_extended_menu), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = isExtended,
                            onCheckedChange = { v -> SnesPrefs.updateCoreConfig { it.copy(extendedPauseMenu = v) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.green, checkedTrackColor = colors.greenDim, uncheckedThumbColor = colors.text, uncheckedTrackColor = colors.line),
                        )
                    }
                    val custSrc = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier.height(if (isLandscape) 36.dp else 40.dp).clip(RoundedCornerShape(11.dp))
                            .background(colors.surface2).border(1.dp, colors.line, RoundedCornerShape(11.dp))
                            .stormTvFocusRing(custSrc, shape = RoundedCornerShape(11.dp))
                            .bouncingClickable(interactionSource = custSrc) { subDialog = PauseSubDialog.CUSTOMIZER }.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.pause_customize), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    StormHintTrigger(
                        title = stringResource(R.string.pause_paused_label),
                        message = stringResource(R.string.pause_confirm_exit),
                    )
                }
            }
            }
        }
        Box(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().stormHorizontalSafePadding().padding(bottom = StormBackButtonBottomPadding),
            contentAlignment = Alignment.Center,
        ) { UnifiedBackButton(onClick = onResume) }
    }
    if (confirmAction != ConfirmAction.NONE) {
        PauseConfirmationModal(
            isReset = confirmAction == ConfirmAction.RESET,
            onCancel = { confirmAction = ConfirmAction.NONE },
            onConfirm = { val act = confirmAction; confirmAction = ConfirmAction.NONE; if (act == ConfirmAction.RESET) onReset() else onExit() },
        )
    }
    PauseSubDialogHost(
        subDialog = subDialog, onDismiss = { subDialog = PauseSubDialog.NONE }, onResume = onResume,
        context = context, rom = rom, system = system, nativeHandle = nativeHandle,
        isVulkanActive = isVulkanActive, liveFrameBitmap = liveFrameBitmap, activeQuickSlot = activeQuickSlot,
        raHardcoreActive = raHardcoreActive, raSession = raSession, raRichPresence = raRichPresence,
        raPrimedIds = raPrimedIds, raMeasuredMap = raMeasuredMap, linkStatus = linkStatus,
        isMsu1Active = isMsu1Active, onPickSufamiSlotB = onPickSufamiSlotB,
        orderedTiles = orderedTiles, hiddenKeys = hiddenKeys, isExtended = isExtended,
        onHardcoreBlocked = onHardcoreBlocked, onSaveSlot = onSaveSlot, onLoadSlot = onLoadSlot,
        onDeleteSlot = onDeleteSlot, onConfigApplied = onConfigApplied, onCheatsUpdated = onCheatsUpdated,
        onOpenMultiplayer = onOpenMultiplayer, onToggleHardcoreMode = onToggleHardcoreMode, onOpenRaAccount = onOpenRaAccount,
    )
}
