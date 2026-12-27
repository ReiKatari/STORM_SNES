package com.stormsnes.emulator.ui.emulator

import androidx.compose.runtime.Composable
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.CheatItem
import com.stormsnes.emulator.model.RomEntry

@Composable
internal fun EmulatorWalkthroughHost(
    rom: RomEntry,
    raBridge: EmulatorRaBridge,
    controller: EmulatorController,
) {
    StormWalkthroughHudHost(
        gameTitle = rom.displayTitle,
        platformName = "SNES",
        sgwPlatformId = 197,
        isRaHardcore = raBridge.raHardcoreActiveState.value,
        onApplyCheat = { chTitle, chCode ->
            if (raBridge.raHardcoreActive.get()) false
            else {
                val rKey = RomRepository.getRomStorageKey(rom)
                val list = SnesPrefs.getCheatsForRom(rKey).toMutableList()
                val existingIdx = list.indexOfFirst { it.code.trim().equals(chCode.trim(), ignoreCase = true) }
                if (existingIdx >= 0) {
                    list[existingIdx] = list[existingIdx].copy(enabled = true)
                } else {
                    list.add(CheatItem(id = "wt_${System.currentTimeMillis()}", name = chTitle, code = chCode.trim(), enabled = true))
                }
                SnesPrefs.saveCheatsForRom(rKey, list)
                controller.applyCheats(list)
                true
            }
        },
    )
}
