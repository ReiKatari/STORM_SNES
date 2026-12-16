package com.stormsnes.emulator.ui.ra

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.data.RaConnectionDiagnostics
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.ui.common.StormChoiceOption
import com.stormsnes.emulator.ui.common.StormDsCompactConfirmDialog
import com.stormsnes.emulator.ui.common.StormDsDialogScaffold
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsPreferenceCategory
import com.stormsnes.emulator.ui.common.StormDsSwitchPreferenceCard
import com.stormsnes.emulator.ui.common.StormSettingsChoiceDialog
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonColors
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.launch

private enum class RaTestConnState {
    IDLE,
    TESTING,
    RESULT,
}

@Composable
fun RetroAchievementsSettingsContent(
    modifier: Modifier = Modifier,
    onHardcoreChanged: ((Boolean) -> Unit)? = null,
) {
    val colors = watermelon
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val soundOptions = remember {
        listOf(
            "chime" to R.string.ra_sound_chime,
            "trophy" to R.string.ra_sound_trophy,
            "retro" to R.string.ra_sound_retro,
            "none" to R.string.ra_sound_none,
        )
    }

    var profile by remember { mutableStateOf(RetroAchievementsClient.getCachedProfile()) }

    var showLoginModal by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showTestConnModal by remember { mutableStateOf(false) }
    var testConnState by remember { mutableStateOf(RaTestConnState.IDLE) }
    var diagResult by remember { mutableStateOf<RaConnectionDiagnostics?>(null) }

    var showPosChoice by remember { mutableStateOf(false) }
    var showStyleChoice by remember { mutableStateOf(false) }
    var showSoundChoice by remember { mutableStateOf(false) }

    var raEnabled by remember { mutableStateOf(SnesPrefs.isRaEnabled()) }
    var hardcore by remember { mutableStateOf(SnesPrefs.isRaHardcore()) }
    LaunchedEffect(SnesPrefs.raHardcoreState.value) {
        hardcore = SnesPrefs.raHardcoreState.value
    }
    var richPresence by remember { mutableStateOf(SnesPrefs.isRaRichPresence()) }
    var encore by remember { mutableStateOf(SnesPrefs.isRaEncore()) }
    var unofficial by remember { mutableStateOf(SnesPrefs.isRaUnofficial()) }
    var offlineSoftcore by remember { mutableStateOf(SnesPrefs.isRaOfflineSoftcore()) }
    var challengeInd by remember { mutableStateOf(SnesPrefs.isRaChallengeIndicators()) }
    var progressInd by remember { mutableStateOf(SnesPrefs.isRaProgressIndicators()) }
    var leaderboardInd by remember { mutableStateOf(SnesPrefs.isRaLeaderboardIndicators()) }
    var notifPos by remember { mutableStateOf(SnesPrefs.getRaNotifPosition()) }
    var notifStyle by remember { mutableStateOf(SnesPrefs.getRaNotifStyle()) }
    var notifSound by remember { mutableStateOf(SnesPrefs.getRaNotifSound()) }
    var pendingCount by remember { mutableIntStateOf(SnesPrefs.getRaPendingQueueCount()) }

    LaunchedEffect(profile.connected) {
        if (profile.connected) {
            profile = RetroAchievementsClient.refreshProfileWithToken()
        }
    }

    fun runConnectionTest() {
        testConnState = RaTestConnState.TESTING
        diagResult = null
        scope.launch {
            diagResult = RetroAchievementsClient.testConnection()
            testConnState = RaTestConnState.RESULT
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        if (profile.connected) {
            RetroAchievementsProfileCard(
                profile = profile,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (profile.connected) {
            StormDsPreferenceCard(
                title = stringResource(R.string.ra_sign_out),
                summary = stringResource(R.string.ra_connected_as, profile.username),
                onClick = { showLogoutConfirm = true },
            )
        } else {
            StormDsPreferenceCard(
                title = stringResource(R.string.ra_login_title),
                summary = stringResource(R.string.ra_not_connected),
                onClick = { showLoginModal = true },
            )
        }

        if (profile.connected) {
            StormDsSwitchPreferenceCard(
                title = stringResource(R.string.ra_enable),
                summary = stringResource(R.string.ra_enable_sub),
                checked = raEnabled,
                onCheckedChange = {
                    raEnabled = it
                    SnesPrefs.setRaEnabled(it)
                },
            )

            if (raEnabled) {
                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_hardcore),
                    summary = stringResource(R.string.ra_hardcore_sub),
                    checked = hardcore,
                    onCheckedChange = { wantsHardcore ->
                        if (onHardcoreChanged != null && wantsHardcore) {
                            onHardcoreChanged.invoke(true)
                        } else {
                            hardcore = wantsHardcore
                            SnesPrefs.setRaHardcore(wantsHardcore)
                            if (wantsHardcore) {
                                richPresence = true
                                SnesPrefs.setRaRichPresence(true)
                            }
                            onHardcoreChanged?.invoke(wantsHardcore)
                        }
                    },
                )

                if (!hardcore) {
                    StormDsSwitchPreferenceCard(
                        title = stringResource(R.string.ra_rich_presence),
                        summary = stringResource(R.string.ra_rich_presence_sub),
                        checked = richPresence,
                        onCheckedChange = {
                            richPresence = it
                            SnesPrefs.setRaRichPresence(it)
                        },
                    )
                }

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_unofficial),
                    summary = stringResource(R.string.ra_unofficial_sub),
                    checked = unofficial,
                    onCheckedChange = {
                        unofficial = it
                        SnesPrefs.setRaUnofficial(it)
                    },
                )

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_encore),
                    summary = stringResource(R.string.ra_encore_sub),
                    checked = encore,
                    onCheckedChange = {
                        encore = it
                        SnesPrefs.setRaEncore(it)
                    },
                )

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_offline_casual),
                    summary = stringResource(R.string.ra_offline_casual_sub),
                    checked = offlineSoftcore,
                    onCheckedChange = {
                        offlineSoftcore = it
                        SnesPrefs.setRaOfflineSoftcore(it)
                    },
                )

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_challenge_ind),
                    checked = challengeInd,
                    onCheckedChange = {
                        challengeInd = it
                        SnesPrefs.setRaChallengeIndicators(it)
                    },
                )

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_progress_ind),
                    checked = progressInd,
                    onCheckedChange = {
                        progressInd = it
                        SnesPrefs.setRaProgressIndicators(it)
                    },
                )

                StormDsSwitchPreferenceCard(
                    title = stringResource(R.string.ra_lb_ind),
                    checked = leaderboardInd,
                    onCheckedChange = {
                        leaderboardInd = it
                        SnesPrefs.setRaLeaderboardIndicators(it)
                    },
                )
            }
        }

        StormDsPreferenceCategory(title = stringResource(R.string.ra_notif_section))

        val posLabel = stringResource(if (notifPos == "bottom") R.string.ra_pos_bottom else R.string.ra_pos_top)
        StormDsPreferenceCard(
            title = stringResource(R.string.ra_notif_pos),
            summary = posLabel,
            onClick = { showPosChoice = true },
        )

        val styleLabel = stringResource(if (notifStyle == "compact") R.string.ra_style_compact else R.string.ra_style_detailed)
        StormDsPreferenceCard(
            title = stringResource(R.string.ra_notif_style),
            summary = styleLabel,
            onClick = { showStyleChoice = true },
        )

        val soundLabel = stringResource(soundOptions.firstOrNull { it.first == notifSound }?.second ?: R.string.ra_sound_chime)
        StormDsPreferenceCard(
            title = stringResource(R.string.ra_notif_sound),
            summary = soundLabel,
            onClick = { showSoundChoice = true },
        )

        StormDsPreferenceCategory(title = stringResource(R.string.ra_cat_sync_and_diagnostics))

        StormDsPreferenceCard(
            title = stringResource(R.string.ra_sync_pending),
            summary = if (pendingCount == 0) {
                stringResource(R.string.ra_sync_all_synced)
            } else {
                stringResource(R.string.ra_pending_count_fmt, pendingCount)
            },
            onClick = {
                scope.launch {
                    val synced = RetroAchievementsClient.syncPendingSubmissions()
                    pendingCount = SnesPrefs.getRaPendingQueueCount()
                    val msg = if (synced > 0) {
                        resources.getString(R.string.ra_synced_pending_fmt, synced)
                    } else {
                        resources.getString(R.string.ra_sync_all_synced)
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
        )

        StormDsPreferenceCard(
            title = stringResource(R.string.ra_test_connection),
            summary = stringResource(R.string.ra_test_connection_sub),
            onClick = {
                showTestConnModal = true
                runConnectionTest()
            },
        )
    }

    if (showLoginModal) {
        RetroAchievementsLoginModal(
            existingUsername = SnesPrefs.getRaUsername(),
            onLoginSuccess = { loggedProfile ->
                profile = loggedProfile
                showLoginModal = false
            },
            onDismiss = { showLoginModal = false },
        )
    }

    if (showLogoutConfirm) {
        StormDsCompactConfirmDialog(
            onDismiss = { showLogoutConfirm = false },
            onConfirm = {
                SnesPrefs.clearRaAccount()
                profile = RetroAchievementsClient.getCachedProfile()
                showLogoutConfirm = false
            },
            title = stringResource(R.string.ra_sign_out),
            message = stringResource(R.string.ra_logout_confirm_msg),
            icon = Icons.Filled.EmojiEvents,
            iconTint = colors.green,
            cancelLabel = stringResource(R.string.cancel),
            confirmLabel = stringResource(R.string.ra_sign_out),
            confirmColor = colors.red,
        )
    }

    if (showTestConnModal) {
        StormDsDialogScaffold(
            onDismiss = { showTestConnModal = false },
            title = stringResource(R.string.ra_test_connection),
            icon = Icons.Filled.Wifi,
            maxWidth = 420.dp,
            maxHeightFraction = 0.85f,
            fillHeight = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (testConnState) {
                    RaTestConnState.IDLE,
                    RaTestConnState.TESTING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                        ) {
                            CircularProgressIndicator(
                                color = colors.green,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.ra_diag_checking),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    RaTestConnState.RESULT -> {
                        val current = diagResult
                        if (current != null) {
                            val reachValue = if (current.serverReachable) {
                                "retroachievements.org - ${stringResource(R.string.ra_diag_reachable_fmt, current.latencyMs)}"
                            } else {
                                "retroachievements.org - ${stringResource(R.string.ra_diag_unreachable_fmt, current.message)}"
                            }
                            ConnectionDiagnosticRow(
                                label = stringResource(R.string.ra_diag_reachability),
                                value = reachValue,
                                statusIcon = if (current.serverReachable) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                statusColor = if (current.serverReachable) colors.green else colors.red,
                            )

                            val (authText, authIcon, authColor) = if (current.authenticated) {
                                Triple(
                                    stringResource(R.string.ra_diag_auth_ok_fmt, current.username),
                                    Icons.Filled.CheckCircle,
                                    colors.green,
                                )
                            } else {
                                Triple(
                                    stringResource(R.string.ra_diag_auth_none),
                                    Icons.Filled.Warning,
                                    WatermelonColors.gold,
                                )
                            }
                            ConnectionDiagnosticRow(
                                label = stringResource(R.string.ra_diag_account),
                                value = authText,
                                statusIcon = authIcon,
                                statusColor = authColor,
                            )

                            val queueText = if (pendingCount == 0) {
                                stringResource(R.string.ra_sync_all_synced)
                            } else {
                                stringResource(R.string.ra_pending_count_fmt, pendingCount)
                            }
                            ConnectionDiagnosticRow(
                                label = stringResource(R.string.ra_sync_pending),
                                value = queueText,
                                statusIcon = if (pendingCount == 0) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                statusColor = if (pendingCount == 0) colors.green else WatermelonColors.gold,
                            )

                            Spacer(Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.surface2)
                                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                                        .clickable { runConnectionTest() }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.ra_diag_retest),
                                        color = colors.text,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                val onAccent = if (colors.green.luminance() > 0.45f) Color(0xFF0B0F14) else Color.White
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.green)
                                        .clickable { showTestConnModal = false }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.ra_test_connection_close),
                                        color = onAccent,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPosChoice) {
        val posKeys = listOf("top", "bottom")
        StormSettingsChoiceDialog(
            title = stringResource(R.string.ra_notif_pos),
            icon = Icons.Filled.EmojiEvents,
            options = listOf(
                StormChoiceOption(stringResource(R.string.ra_pos_top)),
                StormChoiceOption(stringResource(R.string.ra_pos_bottom)),
            ),
            selectedIndex = posKeys.indexOf(notifPos).coerceAtLeast(0),
            onSelect = { idx ->
                val chosen = posKeys.getOrElse(idx) { "top" }
                notifPos = chosen
                SnesPrefs.setRaNotifPosition(chosen)
            },
            onDismiss = { showPosChoice = false },
        )
    }

    if (showStyleChoice) {
        val styleKeys = listOf("detailed", "compact")
        StormSettingsChoiceDialog(
            title = stringResource(R.string.ra_notif_style),
            icon = Icons.Filled.EmojiEvents,
            options = listOf(
                StormChoiceOption(stringResource(R.string.ra_style_detailed)),
                StormChoiceOption(stringResource(R.string.ra_style_compact)),
            ),
            selectedIndex = styleKeys.indexOf(notifStyle).coerceAtLeast(0),
            onSelect = { idx ->
                val chosen = styleKeys.getOrElse(idx) { "detailed" }
                notifStyle = chosen
                SnesPrefs.setRaNotifStyle(chosen)
            },
            onDismiss = { showStyleChoice = false },
        )
    }

    if (showSoundChoice) {
        StormSettingsChoiceDialog(
            title = stringResource(R.string.ra_notif_sound),
            icon = Icons.Filled.EmojiEvents,
            options = soundOptions.map { StormChoiceOption(stringResource(it.second)) },
            selectedIndex = soundOptions.indexOfFirst { it.first == notifSound }.coerceAtLeast(0),
            onSelect = { idx ->
                val chosen = soundOptions.getOrElse(idx) { soundOptions.first() }.first
                notifSound = chosen
                SnesPrefs.setRaNotifSound(chosen)
            },
            onDismiss = { showSoundChoice = false },
        )
    }
}

