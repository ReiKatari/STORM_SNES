package com.stormsnes.emulator.ui.emulator

import android.content.Context
import com.stormsnes.emulator.netplay.UnifiedNetplay4ModeSection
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.bouncingClickable
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

data class LinkStatusInfo(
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
    @Suppress("UNUSED_PARAMETER") nativeHandle: Long = 0L,
    @Suppress("UNUSED_PARAMETER") romTitle: String? = null,
) {
    val colors = watermelon
    var portMode by remember { mutableIntStateOf(0) } // 0=1P Standard, 1=2P Co-Op, 2=Super Multitap (5P)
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
            0 to stringResource(R.string.mp_mode_1p),
            1 to stringResource(R.string.mp_mode_2p),
            2 to stringResource(R.string.mp_mode_multitap),
        ).forEach { (idx, label) ->
            val sel = portMode == idx
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) colors.greenDim else colors.surface2)
                    .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(12.dp))
                    .bouncingClickable { portMode = idx }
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
                    Text("ACTIVE", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun MultiplayerDialog(
    @Suppress("UNUSED_PARAMETER") nativeHandle: Long,
    @Suppress("UNUSED_PARAMETER") onStartLink: ((mode: Int, ip: String, port: Int, clockPort: Int, roomName: String) -> Int)? = null,
    @Suppress("UNUSED_PARAMETER") onStopLink: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onStatusRefresh: (() -> LinkStatusInfo)? = null,
    romTitle: String? = null,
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
        MultiplayerPanelContent(nativeHandle = nativeHandle, romTitle = romTitle)
    }
}
