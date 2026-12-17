package com.stormsnes.emulator.ui.settings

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.PhysicalAction
import android.hardware.input.InputManager
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsSeekBarPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.emulator.isPhysicalGamepadDevice
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.overlay.ButtonThemeManager
import com.stormsnes.emulator.ui.emulator.overlay.SnesButtonStyle
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.watermelon

internal val CONSOLE_ACTIONS = listOf(
    PhysicalAction.UP,
    PhysicalAction.DOWN,
    PhysicalAction.LEFT,
    PhysicalAction.RIGHT,
    PhysicalAction.A,
    PhysicalAction.B,
    PhysicalAction.X,
    PhysicalAction.Y,
    PhysicalAction.L,
    PhysicalAction.R,
    PhysicalAction.START,
    PhysicalAction.SELECT,
)

internal val TURBO_ACTIONS = listOf(
    PhysicalAction.TURBO_A,
    PhysicalAction.TURBO_B,
    PhysicalAction.TURBO_X,
    PhysicalAction.TURBO_Y,
    PhysicalAction.TURBO_L,
    PhysicalAction.TURBO_R,
)

internal val ARCADE_ACTIONS = listOf(
    PhysicalAction.COIN,
    PhysicalAction.START_1P,
    PhysicalAction.INST,
)

internal val HOTKEY_ACTIONS = listOf(
    PhysicalAction.OPEN_MENU,
    PhysicalAction.FAST_FORWARD,
    PhysicalAction.HOLD_FAST_FORWARD,
    PhysicalAction.REWIND,
    PhysicalAction.SLOW_MOTION,
    PhysicalAction.FRAME_ADVANCE,
    PhysicalAction.QUICK_SAVE,
    PhysicalAction.QUICK_LOAD,
    PhysicalAction.SAVE_SLOT_PREV,
    PhysicalAction.SAVE_SLOT_NEXT,
    PhysicalAction.TAKE_SCREENSHOT,
    PhysicalAction.TOGGLE_SOFT_INPUT,
    PhysicalAction.SCREEN_VIEW_LOCK,
    PhysicalAction.LOCK_ROTATION,
    PhysicalAction.CYCLE_LAYOUT,
    PhysicalAction.RESET_ROM,
)

@Composable
fun PhysicalInputSetupContent(
    awaitingAction: PhysicalAction?,
    selectedPlayer: Int = 0,
    onSelectPlayer: (Int) -> Unit = {},
    onStartBind: (PhysicalAction) -> Unit,
    onCancelBind: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var activePlayer by remember { mutableIntStateOf(selectedPlayer.coerceIn(0, SnesGamepadPortPrefs.MAX_PLAYERS - 1)) }
    LaunchedEffect(selectedPlayer) {
        activePlayer = selectedPlayer.coerceIn(0, SnesGamepadPortPrefs.MAX_PLAYERS - 1)
    }
    val activeStyle = remember(SnesPrefs.snesOverlayState.value.buttonStyle) {
        ButtonThemeManager.resolve(SnesPrefs.snesOverlayState.value.buttonStyle)
    }

    val playerActions = if (activePlayer == 0) PhysicalAction.entries else CONSOLE_ACTIONS + TURBO_ACTIONS
    val mappedCount = remember(refreshTick, awaitingAction, activePlayer) {
        playerActions.count { SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, activePlayer, it) != 0 }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GamepadPlayerSelectorCard(
            activePlayer = activePlayer,
            onSelectPlayer = { slot ->
                if (activePlayer != slot) {
                    activePlayer = slot
                    onSelectPlayer(slot)
                    refreshTick++
                }
            },
        )

        val connectedPads = remember(refreshTick, activePlayer) {
            val im = context.getSystemService(InputManager::class.java)
            im?.inputDeviceIds?.toList()?.mapNotNull { id ->
                val dev = im.getInputDevice(id) ?: return@mapNotNull null
                if (!isPhysicalGamepadDevice(dev)) return@mapNotNull null
                dev.descriptor to (dev.name?.trim().orEmpty().ifBlank { "Gamepad #${dev.id}" })
            } ?: emptyList()
        }
        val assignedDesc = remember(refreshTick, activePlayer) {
            SnesGamepadPortPrefs.getPlayerDeviceDescriptor(context, activePlayer)
        }
        val assignedLabel = remember(assignedDesc, connectedPads) {
            if (assignedDesc.isBlank()) "Auto"
            else connectedPads.firstOrNull { it.first == assignedDesc }?.second ?: assignedDesc.take(18)
        }
        StormDsPreferenceCard(
            title = "${stringResource(R.string.input_assigned_controller)} (${activePlayer + 1}P)",
            summary = assignedLabel,
            horizontalPadding = 0.dp,
            onClick = {
                val options = listOf("") + connectedPads.map { it.first }
                val curIdx = options.indexOf(assignedDesc).coerceAtLeast(0)
                val nextDesc = options[(curIdx + 1) % options.size]
                SnesGamepadPortPrefs.setPlayerDeviceDescriptor(context, activePlayer, nextDesc)
                refreshTick++
            },
        )
        val playerVib = remember(refreshTick, activePlayer) {
            SnesGamepadPortPrefs.isPlayerVibrationEnabled(context, activePlayer)
        }
        StormDsSwitchPreferenceCard(
            title = "${stringResource(R.string.overlay_haptics)} (${activePlayer + 1}P)",
            summary = stringResource(R.string.sensor_rumble),
            checked = playerVib,
            horizontalPadding = 0.dp,
            onCheckedChange = {
                SnesGamepadPortPrefs.setPlayerVibrationEnabled(context, activePlayer, it)
                refreshTick++
            },
        )
        val playerDeadzone = remember(refreshTick, activePlayer) {
            SnesGamepadPortPrefs.getPlayerDeadzone(context, activePlayer)
        }
        StormDsSeekBarPreferenceCard(
            title = "${stringResource(R.string.gamepad_deadzone_title)} (${activePlayer + 1}P)",
            valueText = "${kotlin.math.round(playerDeadzone * 100f).toInt()}%",
            value = playerDeadzone,
            valueRange = 0.15f..0.75f,
            steps = 11,
            formatValue = { "${kotlin.math.round(it * 100f).toInt()}%" },
            horizontalPadding = 0.dp,
            onValueChangeFinished = { dz ->
                SnesGamepadPortPrefs.setPlayerDeadzone(context, activePlayer, dz)
                refreshTick++
            },
        )

        if (awaitingAction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.greenDim)
                    .border(1.5.dp, colors.green, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                ConsoleButtonCap3D(
                    action = awaitingAction,
                    style = activeStyle,
                    size = 38.dp,
                    isHighlighted = true,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${actionLabel(awaitingAction)}: ${stringResource(R.string.input_press_any)}",
                        color = colors.green,
                        fontFamily = SpaceGrotesk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.input_waiting_sub),
                        color = colors.text2,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val cancelSrc = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                        .stormTvFocusRing(cancelSrc, shape = RoundedCornerShape(8.dp))
                        .clickable(interactionSource = cancelSrc, indication = LocalIndication.current, onClick = onCancelBind)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.cancel), color = colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        InputSummaryCard3D(
            mappedCount = mappedCount,
            totalCount = playerActions.size,
            style = activeStyle,
            onAutoMap = {
                SnesGamepadPortPrefs.resetPlayerKeyMappings(context, activePlayer)
                refreshTick++
            },
            onClearAll = {
                SnesGamepadPortPrefs.clearAllPlayerKeyMappings(context, activePlayer)
                refreshTick++
            },
        )

        InputSectionHeader(
            title = "${stringResource(R.string.input_group_console)} (${activePlayer + 1}P)",
            icon = Icons.Filled.SportsEsports,
            accent = activeStyle.glow,
        )
        CONSOLE_ACTIONS.forEach { action ->
            val keyCode = remember(refreshTick, awaitingAction, activePlayer) {
                SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, activePlayer, action)
            }
            InputRow3D(
                action = action,
                keyCode = keyCode,
                style = activeStyle,
                isBeingConfigured = awaitingAction == action,
                onClick = { onStartBind(action) },
                onClearClick = {
                    SnesGamepadPortPrefs.clearPlayerKeyCodeForAction(context, activePlayer, action)
                    refreshTick++
                },
            )
        }

        Spacer(Modifier.height(4.dp))

        InputSectionHeader(
            title = stringResource(R.string.ctrl_turbo_section),
            icon = Icons.Filled.Bolt,
            accent = Color(0xFFF59E0B),
        )
        val playerTurboHz = remember(refreshTick, activePlayer, SnesPrefs.coreConfigState.value.turboRateHz) {
            SnesGamepadPortPrefs.getPlayerTurboRateHz(context, activePlayer)
        }
        StormDsSeekBarPreferenceCard(
            title = "${stringResource(R.string.ctrl_turbo_rate)} (${activePlayer + 1}P)",
            valueText = "$playerTurboHz Hz",
            value = playerTurboHz.toFloat(),
            valueRange = 5f..30f,
            steps = 24,
            formatValue = { "${kotlin.math.round(it).toInt()} Hz" },
            horizontalPadding = 0.dp,
            onValueChangeFinished = { raw ->
                val hz = kotlin.math.round(raw).toInt().coerceIn(5, 30)
                SnesGamepadPortPrefs.setPlayerTurboRateHz(context, activePlayer, hz)
                refreshTick++
            },
        )
        TURBO_ACTIONS.forEach { action ->
            val keyCode = remember(refreshTick, awaitingAction, activePlayer) {
                SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, activePlayer, action)
            }
            InputRow3D(
                action = action,
                keyCode = keyCode,
                style = activeStyle,
                isBeingConfigured = awaitingAction == action,
                onClick = { onStartBind(action) },
                onClearClick = {
                    SnesGamepadPortPrefs.clearPlayerKeyCodeForAction(context, activePlayer, action)
                    refreshTick++
                },
            )
        }

        if (activePlayer == 0) {
            Spacer(Modifier.height(4.dp))

            InputSectionHeader(
                title = stringResource(R.string.input_group_nss_arcade),
                icon = Icons.Filled.SportsEsports,
                accent = activeStyle.glow,
            )
            ARCADE_ACTIONS.forEach { action ->
                val keyCode = remember(refreshTick, awaitingAction, activePlayer) {
                    SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, activePlayer, action)
                }
                InputRow3D(
                    action = action,
                    keyCode = keyCode,
                    style = activeStyle,
                    isBeingConfigured = awaitingAction == action,
                    onClick = { onStartBind(action) },
                    onClearClick = {
                        SnesGamepadPortPrefs.clearPlayerKeyCodeForAction(context, activePlayer, action)
                        refreshTick++
                    },
                )
            }

            Spacer(Modifier.height(4.dp))

            InputSectionHeader(
                title = stringResource(R.string.input_group_hotkeys),
                icon = Icons.Filled.Bolt,
                accent = colors.green,
            )
            HOTKEY_ACTIONS.forEach { action ->
                val keyCode = remember(refreshTick, awaitingAction, activePlayer) {
                    SnesGamepadPortPrefs.getPlayerKeyCodeForAction(context, activePlayer, action)
                }
                InputRow3D(
                    action = action,
                    keyCode = keyCode,
                    style = activeStyle,
                    isBeingConfigured = awaitingAction == action,
                    onClick = { onStartBind(action) },
                    onClearClick = {
                        SnesGamepadPortPrefs.clearPlayerKeyCodeForAction(context, activePlayer, action)
                        refreshTick++
                    },
                )
            }
        }
    }
}

@Composable
internal fun InputSummaryCard3D(
    mappedCount: Int,
    totalCount: Int,
    style: SnesButtonStyle,
    onAutoMap: () -> Unit,
    onClearAll: () -> Unit,
) {
    val colors = watermelon
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.14f))
            .padding(bottom = 3.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(colors.surface2, colors.surface)))
                .border(1.2.dp, style.glow.copy(alpha = 0.45f), shape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Mini3DCap("A", style.btnATop to style.btnABottom, style.glow)
                    Mini3DCap("B", style.btnBTop to style.btnBBottom, style.glow)
                    Mini3DCap("X", style.btnXTop to style.btnXBottom, style.glow)
                    Mini3DCap("Y", style.btnYTop to style.btnYBottom, style.glow)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ctrl_gamepad),
                        color = colors.text,
                        fontFamily = SpaceGrotesk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.greenDim)
                            .border(1.dp, colors.green.copy(alpha = 0.40f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.input_mapped_count_fmt, mappedCount, totalCount),
                            color = colors.green,
                            fontFamily = SpaceGrotesk,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Elevated3DActionButton(
                    label = stringResource(R.string.input_auto_map),
                    icon = Icons.Filled.AutoFixHigh,
                    accent = colors.green,
                    onClick = onAutoMap,
                    modifier = Modifier.weight(1f),
                )
                Elevated3DActionButton(
                    label = stringResource(R.string.input_clear_all),
                    icon = Icons.Filled.DeleteOutline,
                    accent = colors.red,
                    onClick = onClearAll,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Elevated3DActionButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val shape = RoundedCornerShape(11.dp)
    val btnSrc = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(shape)
            .background(accent.copy(alpha = if (colors.isDark) 0.25f else 0.16f))
            .padding(bottom = 2.5.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.18f), colors.surface2)))
                .border(1.1.dp, accent.copy(alpha = 0.55f), shape)
                .stormTvFocusRing(btnSrc, shape = shape)
                .clickable(interactionSource = btnSrc, indication = LocalIndication.current, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
