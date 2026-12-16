package com.stormsnes.emulator.ui.library

import android.net.Uri
import androidx.compose.runtime.Composable
import com.stormsnes.emulator.model.RomFilter
import com.stormsnes.emulator.ui.common.StormFolderPickerDialog
import com.stormsnes.emulator.ui.common.StormPickerMode

internal val LIBRARY_TV_FILTER_ORDER: List<RomFilter> = listOf(
    RomFilter.ALL,
    RomFilter.FAVORITES,
    RomFilter.RECENTLY_PLAYED,
    RomFilter.UNPLAYED,
    RomFilter.HAS_SAVES,
    RomFilter.SNES,
    RomFilter.SFC,
    RomFilter.SATELLAVIEW,
    RomFilter.SUFAMI_TURBO,
    RomFilter.NSS,
    RomFilter.MSU1,
    RomFilter.RUS_TRANSLATIONS,
    RomFilter.RETRO_ACHIEVEMENTS,
)

private val SNES_SINGLE_ROM_EXTENSIONS: Set<String> = setOf(
    "sfc", "smc", "swc", "fig", "mgd", "bs", "st", "zip", "7z", "rar",
)

@Composable
internal fun LibraryTvFolderPickerHost(
    pickerMode: StormPickerMode,
    initialPath: String?,
    onSelectFolderUri: (Uri) -> Unit,
    onSelectRomUri: (Uri) -> Unit,
    onOpenSystemFolderPicker: () -> Unit,
    onOpenSystemFilePicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isFolder = pickerMode == StormPickerMode.FOLDER
    StormFolderPickerDialog(
        mode = pickerMode,
        allowedExtensions = if (isFolder) emptySet() else SNES_SINGLE_ROM_EXTENSIONS,
        initialPath = initialPath,
        onSelectUri = { uri ->
            if (isFolder) onSelectFolderUri(uri) else onSelectRomUri(uri)
        },
        onOpenSystemPicker = {
            if (isFolder) onOpenSystemFolderPicker() else onOpenSystemFilePicker()
        },
        onDismiss = onDismiss,
    )
}
