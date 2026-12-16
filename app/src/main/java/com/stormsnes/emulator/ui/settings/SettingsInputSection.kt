package com.stormsnes.emulator.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stormsnes.emulator.model.PhysicalAction

@Composable
internal fun SettingsInputSection(
    awaitingAction: PhysicalAction?,
    selectedInputPlayer: Int,
    onSelectInputPlayer: (Int) -> Unit,
    onStartBindKey: (PhysicalAction) -> Unit,
    onCancelBindKey: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        PhysicalInputSetupContent(
            awaitingAction = awaitingAction,
            selectedPlayer = selectedInputPlayer,
            onSelectPlayer = onSelectInputPlayer,
            onStartBind = onStartBindKey,
            onCancelBind = onCancelBindKey,
        )
    }
}
