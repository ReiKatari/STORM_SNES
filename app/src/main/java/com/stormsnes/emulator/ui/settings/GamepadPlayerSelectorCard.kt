package com.stormsnes.emulator.ui.settings

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.emulator.isPhysicalGamepadDevice
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

internal data class ConnectedGamepadSummary(
    val slot: Int,
    val name: String,
    val connected: Boolean,
)

private fun scanConnectedGamepadsBySlot(context: Context, swapP1P2: Boolean): Map<Int, String> {
    val im = context.getSystemService(InputManager::class.java) ?: return emptyMap()
    val rawSlots = LinkedHashMap<Int, String>()
    val unassigned = ArrayList<String>()
    for (id in im.inputDeviceIds) {
        val dev = im.getInputDevice(id) ?: continue
        if (!isPhysicalGamepadDevice(dev)) continue
        val cn = dev.controllerNumber
        val label = dev.name?.trim().orEmpty().ifBlank { "Gamepad #${dev.id}" }
        if (cn in 1..SnesGamepadPortPrefs.MAX_PLAYERS && !rawSlots.containsKey(cn - 1)) {
            rawSlots[cn - 1] = label
        } else {
            unassigned.add(label)
        }
    }
    for (lbl in unassigned) {
        val free = (0 until SnesGamepadPortPrefs.MAX_PLAYERS).firstOrNull { !rawSlots.containsKey(it) } ?: 0
        rawSlots[free] = lbl
    }
    if (!swapP1P2) return rawSlots
    val swapped = LinkedHashMap<Int, String>(rawSlots)
    val n0 = rawSlots[0]
    val n1 = rawSlots[1]
    if (n0 != null) swapped[1] = n0 else swapped.remove(1)
    if (n1 != null) swapped[0] = n1 else swapped.remove(0)
    return swapped
}

@Composable
internal fun GamepadPlayerSelectorCard(
    activePlayer: Int,
    onSelectPlayer: (Int) -> Unit,
) {
    val context = LocalContext.current
    val colors = watermelon
    var scanTick by remember { mutableIntStateOf(0) }
    var swapped by remember { mutableStateOf(SnesGamepadPortPrefs.isP1P2Swapped(context)) }

    DisposableEffect(context) {
        val im = context.getSystemService(InputManager::class.java)
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) { scanTick++ }
            override fun onInputDeviceRemoved(deviceId: Int) { scanTick++ }
            override fun onInputDeviceChanged(deviceId: Int) { scanTick++ }
        }
        im?.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
        onDispose { im?.unregisterInputDeviceListener(listener) }
    }

    val slotNames = remember(scanTick, swapped) { scanConnectedGamepadsBySlot(context, swapped) }
    val p1Accent = Color(0xFF00E5FF)
    val p2Accent = Color(0xFF22C55E)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple(0, stringResource(R.string.player_1), p1Accent),
                Triple(1, stringResource(R.string.player_2), p2Accent),
            ).forEach { (slot, title, accent) ->
                val isSelected = activePlayer == slot
                val deviceName = slotNames[slot]
                val isConnected = !deviceName.isNullOrBlank()
                val shape = RoundedCornerShape(14.dp)
                val cardSrc = remember(slot) { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    if (isSelected) accent.copy(alpha = 0.22f) else colors.surface2,
                                    colors.surface,
                                ),
                            ),
                        )
                        .border(if (isSelected) 1.6.dp else 1.dp, if (isSelected) accent else colors.line, shape)
                        .stormTvFocusRing(cardSrc, shape = shape)
                        .clickable(interactionSource = cardSrc, indication = LocalIndication.current) { onSelectPlayer(slot) }
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = title,
                            color = if (isSelected) accent else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) accent else colors.text3.copy(alpha = 0.4f)),
                        )
                    }
                    Text(
                        text = deviceName ?: stringResource(R.string.gamepad_waiting),
                        color = if (isConnected) colors.text else colors.text3,
                        fontFamily = WatermelonMono,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(if (isConnected) R.string.gamepad_connected else R.string.gamepad_waiting),
                        color = if (isConnected) accent else colors.text3,
                        fontFamily = WatermelonMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        val swapSrc = remember { MutableInteractionSource() }
        val swapShape = RoundedCornerShape(10.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(swapShape)
                .background(if (swapped) p2Accent.copy(alpha = 0.14f) else colors.surface2)
                .border(1.dp, if (swapped) p2Accent.copy(alpha = 0.65f) else colors.line, swapShape)
                .stormTvFocusRing(swapSrc, shape = swapShape)
                .clickable(interactionSource = swapSrc, indication = LocalIndication.current) {
                    val next = !swapped
                    swapped = next
                    SnesGamepadPortPrefs.setP1P2Swapped(context, next)
                    scanTick++
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = if (swapped) p2Accent else p1Accent, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.gamepad_swap_players),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (slot in 2 until SnesGamepadPortPrefs.MAX_PLAYERS) {
                val isSelected = activePlayer == slot
                val slotSrc = remember(slot) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) colors.greenDim else colors.surface2)
                        .border(1.dp, if (isSelected) colors.green else colors.line, RoundedCornerShape(9.dp))
                        .stormTvFocusRing(slotSrc, shape = RoundedCornerShape(9.dp))
                        .clickable(interactionSource = slotSrc, indication = LocalIndication.current) { onSelectPlayer(slot) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${slot + 1}P",
                        color = if (isSelected) colors.green else colors.text2,
                        fontFamily = SpaceGrotesk,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
