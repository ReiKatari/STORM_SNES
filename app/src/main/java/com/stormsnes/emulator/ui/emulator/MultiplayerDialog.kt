package com.stormsnes.emulator.ui.emulator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.netplay.UnifiedNetplay4ModeSection
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.bouncingClickable
import com.stormsnes.emulator.ui.emulator.overlay.SnesOverlayExtras
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

data class LinkStatusInfo(
    val active: Boolean = false,
    val mode: Int = 0,
    val connected: Boolean = false,
    val playerId: Int = 0,
    val playerCount: Int = 1,
    val pingMs: Int = 0,
    val port: Int = 0,
    val roomName: String = "",
    val peerInfo: String = "",
    val statusText: String = "",
)

@Composable
fun MultiplayerHubOverlay(
    onDismiss: () -> Unit,
) {
    MultiplayerDialog(
        nativeHandle = 0L,
        onDismiss = onDismiss,
    )
}

@Composable
fun MultiplayerPanelContent(
    nativeHandle: Long = 0L,
    romTitle: String? = null,
    onConfigChanged: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = watermelon
    LaunchedEffect(Unit) { SnesOverlayExtras.ensureInit(context) }
    val portMode = SnesOverlayExtras.peripheralModeState.intValue
    val selectedPortMode = portMode.coerceIn(0, 5)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UnifiedNetplay4ModeSection(nativeHandle = nativeHandle, romTitle = romTitle)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = colors.green, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.mp_snes_ports_title),
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    text = stringResource(R.string.mp_snes_ports_sub),
                    color = colors.text2,
                    fontSize = 11.5.sp,
                )
            }
        }

        listOf(
            SnesOverlayExtras.PERIPH_STANDARD_1P to stringResource(R.string.mp_mode_1p),
            SnesOverlayExtras.PERIPH_COOP_2P to stringResource(R.string.mp_mode_2p),
            SnesOverlayExtras.PERIPH_MULTITAP_5P to stringResource(R.string.mp_mode_multitap),
            SnesOverlayExtras.PERIPH_SUPER_SCOPE to "Super Scope",
            SnesOverlayExtras.PERIPH_SNES_MOUSE to "SNES Mouse",
            SnesOverlayExtras.PERIPH_JUSTIFIER to "Konami Justifier",
        ).forEach { (idx, label) ->
            val sel = selectedPortMode == idx
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) colors.greenDim else colors.surface2)
                    .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(12.dp))
                    .bouncingClickable {
                        SnesOverlayExtras.setPeripheralMode(context, idx)
                        onConfigChanged?.invoke()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = label,
                    color = if (sel) colors.green else colors.text,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (sel) {
                    Text(stringResource(R.string.enabled), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun MultiplayerDialog(
    nativeHandle: Long,
    @Suppress("UNUSED_PARAMETER") onStartLink: ((mode: Int, ip: String, port: Int, clockPort: Int, roomName: String) -> Int)? = null,
    @Suppress("UNUSED_PARAMETER") onStopLink: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onStatusRefresh: (() -> LinkStatusInfo)? = null,
    romTitle: String? = null,
    onConfigChanged: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.mp_title),
        subtitle = romTitle,
        icon = Icons.Filled.People,
        maxWidth = 540.dp,
        fillHeight = false,
        showBottomBackButton = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            MultiplayerPanelContent(
                nativeHandle = nativeHandle,
                romTitle = romTitle,
                onConfigChanged = onConfigChanged,
            )
        }
    }
}
