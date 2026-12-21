package com.stormsnes.emulator.ui.ra

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.data.RaAchievementBadge
import com.stormsnes.emulator.data.RaGameSession
import com.stormsnes.emulator.data.RaLeaderboard
import com.stormsnes.emulator.data.RaLeaderboardEntry
import com.stormsnes.emulator.data.RetroAchievementsClient
import com.stormsnes.emulator.ui.theme.Manrope
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonColors
import com.stormsnes.emulator.ui.theme.WatermelonMono
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.stormsnes.emulator.ui.common.StormRequestInitialFocus
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.theme.watermelon
import kotlinx.coroutines.launch

@Composable
fun WatermelonAchievementList(
    session: RaGameSession,
    modifier: Modifier = Modifier,
    raHardcoreActive: Boolean = SnesPrefs.isRaHardcore(),
    primedIds: Set<Int> = emptySet(),
    measuredMap: Map<Int, RaMeasuredProgress> = emptyMap(),
    onAchievementSelected: (RaAchievementBadge) -> Unit,
    onOpenWeb: (() -> Unit)? = null,
    onBackHandlingChanged: (((() -> Unit)?) -> Unit)? = null,
) {
    val colors = watermelon
    val scope = rememberCoroutineScope()

    val listInitialFocus = remember { FocusRequester() }
    StormRequestInitialFocus(listInitialFocus, key = session.gameId)
    var selectedTypeFilter by rememberSaveable { mutableStateOf(RaTypeFilter.ALL) }
    var selectedStateFilter by rememberSaveable { mutableStateOf(RaStateFilter.ALL) }
    var missableOnly by rememberSaveable { mutableStateOf(false) }

    var selectedLb by remember { mutableStateOf<RaLeaderboard?>(null) }
    var lbEntries by remember { mutableStateOf<List<RaLeaderboardEntry>>(emptyList()) }
    var lbLoading by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedLb != null) {
        selectedLb = null
    }
    DisposableEffect(selectedLb, onBackHandlingChanged) {
        onBackHandlingChanged?.invoke(if (selectedLb != null) ({ selectedLb = null }) else null)
        onDispose { onBackHandlingChanged?.invoke(null) }
    }

    val activeLb = selectedLb
    if (activeLb != null) {
        RaLeaderboardDetailView(
            leaderboard = activeLb,
            entries = lbEntries,
            isLoading = lbLoading,
            showBottomBackButton = onBackHandlingChanged == null,
            onOpenWeb = onOpenWeb,
            onBack = { selectedLb = null },
            modifier = modifier,
        )
        return
    }

    val availableTypeFilters = remember(session) {
        buildList {
            add(RaTypeFilter.ALL)
            add(RaTypeFilter.CORE)
            if (session.leaderboards.isNotEmpty()) {
                add(RaTypeFilter.LEADERBOARDS)
            }
            if (session.achievements.any { it.isUnofficial }) {
                add(RaTypeFilter.UNOFFICIAL)
            }
        }
    }
    LaunchedEffect(availableTypeFilters) {
        if (selectedTypeFilter !in availableTypeFilters) {
            selectedTypeFilter = RaTypeFilter.ALL
        }
    }

    val filteredAchievements = remember(session.achievements, selectedTypeFilter, selectedStateFilter, missableOnly) {
        if (selectedTypeFilter == RaTypeFilter.LEADERBOARDS) {
            emptyList()
        } else {
            session.achievements.filter { ach ->
                val unlocked = ach.unlocked || ach.unlockedCasual || ach.unlockedHardcore
                val stateOk = when (selectedStateFilter) {
                    RaStateFilter.ALL -> true
                    RaStateFilter.UNLOCKED -> unlocked
                    RaStateFilter.LOCKED -> !unlocked
                }
                val typeOk = when (selectedTypeFilter) {
                    RaTypeFilter.ALL -> true
                    RaTypeFilter.CORE -> !ach.isUnofficial
                    RaTypeFilter.UNOFFICIAL -> ach.isUnofficial
                    RaTypeFilter.LEADERBOARDS -> false
                }
                val missOk = !missableOnly || ach.type.equals("missable", ignoreCase = true)
                stateOk && typeOk && missOk
            }
        }
    }

    val primingBucket = remember(filteredAchievements, primedIds) {
        filteredAchievements.filter { ach ->
            val unlocked = ach.unlocked || ach.unlockedCasual || ach.unlockedHardcore
            !unlocked && primedIds.contains(ach.id)
        }
    }
    val unlockedBucket = remember(filteredAchievements) {
        filteredAchievements.filter { it.unlocked || it.unlockedCasual || it.unlockedHardcore }
    }
    val lockedBucket = remember(filteredAchievements, primedIds) {
        filteredAchievements.filter { ach ->
            val unlocked = ach.unlocked || ach.unlockedCasual || ach.unlockedHardcore
            !unlocked && !primedIds.contains(ach.id)
        }
    }
    val showLeaderboards = session.leaderboards.isNotEmpty() &&
        (selectedTypeFilter == RaTypeFilter.LEADERBOARDS || (selectedTypeFilter == RaTypeFilter.ALL && session.achievements.isEmpty()))

    Column(modifier = modifier.fillMaxSize()) {
        AchievementsHeader(
            session = session,
            raHardcoreActive = raHardcoreActive,
            typeFilter = selectedTypeFilter,
            availableTypeFilters = availableTypeFilters,
            onTypeFilterChanged = { selectedTypeFilter = it },
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
        ) {
            if (selectedTypeFilter != RaTypeFilter.LEADERBOARDS) {
                item(key = "state_filters") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        ConsoleChipRow(
                            options = RaStateFilter.entries,
                            selected = selectedStateFilter,
                            onSelected = { selectedStateFilter = it },
                            label = { stringResource(it.labelRes) },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(5.dp))
                        MissableToggleChip(
                            active = missableOnly,
                            onToggle = { missableOnly = !missableOnly },
                        )
                    }
                }
            }

            if (filteredAchievements.isEmpty() && !showLeaderboards) {
                item(key = "empty_filtered") {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        text = stringResource(R.string.ra_not_found_title),
                        textAlign = TextAlign.Center,
                        color = colors.text3,
                        fontFamily = Manrope,
                        fontSize = 13.sp,
                    )
                }
            }

            if (primingBucket.isNotEmpty()) {
                item(key = "bucket_priming") {
                    BucketLabel(stringResource(R.string.ra_bucket_priming))
                }
                items(primingBucket, key = { "prime_${it.id}" }) { ach ->
                    WatermelonAchievementCard(
                        achievement = ach,
                        measured = measuredMap[ach.id],
                        onClick = { onAchievementSelected(ach) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                }
            }

            if (unlockedBucket.isNotEmpty()) {
                item(key = "bucket_unlocked") {
                    BucketLabel(stringResource(R.string.ra_tab_unlocked))
                }
                items(unlockedBucket, key = { "unl_${it.id}" }) { ach ->
                    WatermelonAchievementCard(
                        achievement = ach,
                        measured = measuredMap[ach.id],
                        onClick = { onAchievementSelected(ach) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                }
            }

            if (lockedBucket.isNotEmpty()) {
                item(key = "bucket_locked") {
                    BucketLabel(stringResource(R.string.ra_tab_locked))
                }
                items(lockedBucket, key = { "loc_${it.id}" }) { ach ->
                    WatermelonAchievementCard(
                        achievement = ach,
                        measured = measuredMap[ach.id],
                        onClick = { onAchievementSelected(ach) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                }
            }

            if (showLeaderboards) {
                item(key = "bucket_leaderboards") {
                    BucketLabel(stringResource(R.string.ra_tab_leaderboards))
                }
                items(session.leaderboards, key = { "lb_${it.id}" }) { lb ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.surface2)
                            .clickable {
                                selectedLb = lb
                                lbEntries = emptyList()
                                lbLoading = true
                                scope.launch {
                                    lbEntries = RetroAchievementsClient.fetchLeaderboardEntries(lb.id)
                                    lbLoading = false
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface3)
                                .border(1.dp, colors.line, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Leaderboard,
                                contentDescription = null,
                                tint = WatermelonColors.gold,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lb.title,
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (lb.description.isNotBlank()) {
                                Text(
                                    text = lb.description,
                                    color = colors.text3,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementsHeader(
    session: RaGameSession,
    raHardcoreActive: Boolean,
    typeFilter: RaTypeFilter,
    availableTypeFilters: List<RaTypeFilter>,
    onTypeFilterChanged: (RaTypeFilter) -> Unit,
) {
    val colors = watermelon
    val softcoreColor = Color(0xFF38BDF8)
    val hardcoreColor = Color(0xFFFBBF24)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ConsoleChipRow(
            options = availableTypeFilters,
            selected = typeFilter,
            onSelected = onTypeFilterChanged,
            label = { stringResource(it.labelRes) },
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Softcore Metric Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface)
                    .border(
                        1.dp,
                        if (!raHardcoreActive) softcoreColor.copy(alpha = 0.45f) else colors.line,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(softcoreColor),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.ra_mode_softcore),
                            fontFamily = SpaceGrotesk,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = softcoreColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${session.unlockedCount}/${session.totalCount}",
                            fontFamily = WatermelonMono,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${stringResource(R.string.unit_pts_fmt, session.earnedPoints)} (${session.completionPercent}%)",
                        fontFamily = WatermelonMono,
                        fontSize = 9.sp,
                        color = colors.text3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Hardcore 2x Metric Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface)
                    .border(
                        1.dp,
                        if (raHardcoreActive || session.hardcoreUnlockedCount > 0) hardcoreColor.copy(alpha = 0.60f) else colors.line,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(hardcoreColor),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${stringResource(R.string.ra_mode_hardcore)} 2x",
                            fontFamily = SpaceGrotesk,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = hardcoreColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${session.hardcoreUnlockedCount}/${session.totalCount}",
                            fontFamily = WatermelonMono,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val hcPts = session.hardcoreEarnedPoints * 2
                    Text(
                        text = "${stringResource(R.string.unit_pts_fmt, hcPts)} (${session.hardcorePercent}%)",
                        fontFamily = WatermelonMono,
                        fontSize = 9.sp,
                        color = if (session.hardcoreUnlockedCount > 0) hardcoreColor else colors.text3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Divider(color = colors.line)
    }
}

