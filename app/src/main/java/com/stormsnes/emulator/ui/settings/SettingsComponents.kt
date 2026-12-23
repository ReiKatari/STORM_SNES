package com.stormsnes.emulator.ui.settings

import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.BuildConfig
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.PhysicalAction
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.ui.common.StormDsPreferenceCard
import com.stormsnes.emulator.ui.common.StormDsPreferenceCategory
import com.stormsnes.emulator.ui.common.StormHintTrigger
import com.stormsnes.emulator.ui.common.stormHorizontalSafePadding
import com.stormsnes.emulator.ui.common.stormTopSystemBarPadding
import com.stormsnes.emulator.ui.common.stormTvFocusRing
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.Theme
import com.stormsnes.emulator.ui.theme.watermelon
import ru.stormgames.snes.NativeCore

internal enum class SettingsPage {
    HOME,
    SYSTEM,
    VIDEO,
    AUDIO,
    CONTROLS,
    GAMEPAD,
    SAVE_FILES,
    MULTIPLAYER,
    RETROACHIEVEMENTS,
    LIBRARY,
    GENERAL,
    ABOUT,
}

internal data class SettingsSearchEntry(
    val title: String,
    val summary: String,
    val categoryTitle: String,
    val page: SettingsPage,
    val icon: ImageVector,
)

internal enum class SettingsChoiceKind {
    STORM_COMPILER_MODE,
    OPTIMIZATION_PROFILE,
    SHADER_SYSTEM,
    SHADER_PRESET,
    CONTROLS_SYSTEM,
    COLOR_CORRECTION,
    REGION_OVERRIDE,
    PERIPHERAL_DEVICE,
    NSS_DIP_SWITCHES,
    FRAME_SKIP,
    RUN_AHEAD,
    RESOLUTION_SCALE,
    ASPECT_MODE,
    AUDIO_HIGHPASS,
    RENDERER,
    FSR_QUALITY,
    DEPTH3D_MODE,
    DEPTH3D_STRENGTH,
    VIDEO_FILTER,
    UPSCALER,
    AUDIO_LATENCY,
    AUDIO_STEREO_PANORAMA,
    AUDIO_INTERP,
    RIGHT_STICK_MAPPING,
    FF_SPEED,
    REWIND_SPEED,
    PERIODIC_SAVE,
    CARD_STYLE,
    DISPLAY_NAME,
    THEME,
    ACCENT,
    LANGUAGE,
    ORIENTATION,
    FPS_POSITION,
    UPDATE_CHANNEL,
    UPDATE_SOURCE,
}

internal val SNES_RESOLUTION_SCALES = listOf(
    1 to "256x224",
    2 to "512x448",
    3 to "768x672",
    4 to "1024x896",
)

@Composable
internal fun buildLanguageDisplayOptions(): List<Triple<String, String, String>> = listOf(
    Triple("system", "\uD83C\uDF10", stringResource(R.string.language_system)),
    Triple("en", "\uD83C\uDDFA\uD83C\uDDF8", "English"),
    Triple("ru", "\uD83C\uDDF7\uD83C\uDDFA", "Русский"),
    Triple("de", "\uD83C\uDDE9\uD83C\uDDEA", "Deutsch"),
    Triple("fr", "\uD83C\uDDEB\uD83C\uDDF7", "Français"),
    Triple("es", "\uD83C\uDDEA\uD83C\uDDF8", "Español"),
    Triple("it", "\uD83C\uDDEE\uD83C\uDDF9", "Italiano"),
    Triple("pt-BR", "\uD83C\uDDE7\uD83C\uDDF7", "Português (BR)"),
    Triple("id", "\uD83C\uDDEE\uD83C\uDDE9", "Bahasa Indonesia"),
    Triple("ja", "\uD83C\uDDEF\uD83C\uDDF5", "日本語"),
    Triple("zh-Hans", "\uD83C\uDDE8\uD83C\uDDF3", "简体中文"),
    Triple("ko", "\uD83C\uDDF0\uD83C\uDDF7", "한국어"),
    Triple("hi", "\uD83C\uDDEE\uD83C\uDDF3", "हिन्दी"),
)

@Composable
internal fun compilerModeLabel(cfg: SnesCoreConfig): String = stringResource(
    when (if (cfg.enableStormCompiler) cfg.stormCompilerMode.coerceIn(0, 4) else NativeCore.COMPILER_COMPATIBILITY) {
        NativeCore.COMPILER_COMPATIBILITY -> R.string.storm_compiler_mode_compatibility
        NativeCore.COMPILER_BALANCED -> R.string.storm_compiler_mode_balanced
        NativeCore.COMPILER_PERFORMANCE -> R.string.storm_compiler_mode_performance
        NativeCore.COMPILER_ULTRA -> R.string.storm_compiler_mode_ultra
        else -> R.string.storm_compiler_mode_auto
    },
)

@Composable
internal fun peripheralDeviceLabel(device: Int): String = stringResource(
    when (device) {
        NativeCore.EXP_DEVICE_MOUSE -> R.string.peripheral_mouse
        NativeCore.EXP_DEVICE_SUPERSCOPE -> R.string.peripheral_superscope
        NativeCore.EXP_DEVICE_JUSTIFIER -> R.string.peripheral_justifier
        NativeCore.EXP_DEVICE_MULTITAP -> R.string.peripheral_multitap
        else -> R.string.peripheral_pad
    },
)

@Composable
internal fun themeOptionLabel(theme: Theme): String = stringResource(
    when (theme) {
        Theme.STORM_NIGHT -> R.string.theme_opt_night
        Theme.STORM_DAY -> R.string.theme_opt_day
        Theme.MIDNIGHT -> R.string.theme_opt_midnight
        Theme.CYBERPUNK -> R.string.theme_opt_cyberpunk
        Theme.GOTHIC -> R.string.theme_opt_gothic
        Theme.MATRIX -> R.string.theme_opt_matrix
        Theme.SOLAR -> R.string.theme_opt_solar
        Theme.SAKURA -> R.string.theme_opt_sakura
        Theme.CLASSIC_OLED -> R.string.theme_opt_classic_oled
        Theme.SYSTEM -> R.string.theme_sub_system
    },
)

@Composable
internal fun SettingsHeaderBar(
    currentPage: SettingsPage,
    launchedInGame: Boolean,
    onReturnToGame: () -> Unit,
    onOpenSearch: () -> Unit,
    transparentBackground: Boolean = false,
) {
    val colors = watermelon
    val pageTitle = when (currentPage) {
        SettingsPage.HOME -> stringResource(R.string.settings)
        SettingsPage.SYSTEM -> stringResource(R.string.set_system_title)
        SettingsPage.VIDEO -> stringResource(R.string.set_video_title)
        SettingsPage.AUDIO -> stringResource(R.string.set_audio_title)
        SettingsPage.CONTROLS -> stringResource(R.string.set_controls_title)
        SettingsPage.GAMEPAD -> stringResource(R.string.ctrl_gamepad)
        SettingsPage.SAVE_FILES -> stringResource(R.string.set_save_files)
        SettingsPage.MULTIPLAYER -> stringResource(R.string.set_multiplayer_title)
        SettingsPage.RETROACHIEVEMENTS -> stringResource(R.string.set_ra_title)
        SettingsPage.LIBRARY -> stringResource(R.string.set_library_title)
        SettingsPage.GENERAL -> stringResource(R.string.set_general_title)
        SettingsPage.ABOUT -> stringResource(R.string.set_about_title)
    }
    val pageSubtitle = when (currentPage) {
        SettingsPage.HOME -> stringResource(R.string.settings_sub_home)
        SettingsPage.SYSTEM -> stringResource(R.string.settings_sub_system)
        SettingsPage.VIDEO -> stringResource(R.string.settings_sub_video)
        SettingsPage.AUDIO -> stringResource(R.string.settings_sub_audio)
        SettingsPage.CONTROLS -> stringResource(R.string.settings_sub_controls)
        SettingsPage.GAMEPAD -> stringResource(R.string.settings_sub_gamepad)
        SettingsPage.SAVE_FILES -> stringResource(R.string.settings_sub_save_files)
        SettingsPage.MULTIPLAYER -> stringResource(R.string.settings_sub_multiplayer)
        SettingsPage.RETROACHIEVEMENTS -> stringResource(R.string.settings_sub_ra)
        SettingsPage.LIBRARY -> stringResource(R.string.settings_sub_library)
        SettingsPage.GENERAL -> stringResource(R.string.settings_sub_general)
        SettingsPage.ABOUT -> stringResource(R.string.settings_sub_about)
    }
    val pageIcon = when (currentPage) {
        SettingsPage.HOME -> Icons.Filled.Settings
        SettingsPage.SYSTEM -> Icons.Filled.Memory
        SettingsPage.VIDEO -> Icons.Filled.Videocam
        SettingsPage.AUDIO -> Icons.Filled.GraphicEq
        SettingsPage.CONTROLS, SettingsPage.GAMEPAD -> Icons.Filled.Gamepad
        SettingsPage.SAVE_FILES -> Icons.Filled.Description
        SettingsPage.MULTIPLAYER -> Icons.Filled.Cable
        SettingsPage.RETROACHIEVEMENTS -> Icons.Filled.EmojiEvents
        SettingsPage.LIBRARY -> Icons.Filled.Folder
        SettingsPage.GENERAL -> Icons.Filled.Settings
        SettingsPage.ABOUT -> Icons.Filled.Info
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (transparentBackground) Color.Transparent else colors.bg)
            .stormTopSystemBarPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .stormHorizontalSafePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = pageIcon,
                contentDescription = null,
                tint = colors.green,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = pageTitle,
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pageSubtitle,
                    color = colors.text2,
                    fontSize = 11.sp,
                )
            }
            StormHintTrigger(
                title = pageTitle,
                message = pageSubtitle,
            )
            if (launchedInGame) {
                Spacer(Modifier.width(8.dp))
                val returnSrc = remember { MutableInteractionSource() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.greenDim)
                        .border(1.dp, colors.green, RoundedCornerShape(8.dp))
                        .stormTvFocusRing(returnSrc, shape = RoundedCornerShape(8.dp))
                        .clickable(interactionSource = returnSrc, indication = LocalIndication.current, onClick = onReturnToGame)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.settings_return_to_game),
                        color = colors.green,
                        fontFamily = SpaceGrotesk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            if (currentPage == SettingsPage.HOME) {
                Spacer(Modifier.width(4.dp))
                val searchSrc = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onOpenSearch,
                    interactionSource = searchSrc,
                    modifier = Modifier.size(36.dp).stormTvFocusRing(searchSrc, shape = RoundedCornerShape(10.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.settings_search_hint),
                        tint = colors.text2,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}

@Composable
internal fun SettingsHomeContent(
    cfg: SnesCoreConfig,
    vkSupported: Boolean,
    isTabletTwoCol: Boolean,
    firstCardFocusRequester: FocusRequester? = null,
    onNavigatePage: (SettingsPage) -> Unit,
) {
    val cleanAppVer = BuildConfig.VERSION_NAME.trim().removePrefix("v").removePrefix("V")
    val cModeLabel = compilerModeLabel(cfg)
    val systemLiveSub = "STORM CORE \u2022 ${if (cfg.enableStormCompiler) cModeLabel else "${cfg.cpuOverclockPct}%"}"
    val rendererShort = if (cfg.graphicsBackend == 1 && vkSupported) "Vulkan" else "OpenGL"
    val activeResDim = SNES_RESOLUTION_SCALES.firstOrNull { it.first == cfg.resolutionScale.coerceIn(1, 4) }?.second ?: "256x224"
    val videoLiveSub = "$rendererShort \u2022 ${stringResource(R.string.vid_scale_native_res_fmt, cfg.resolutionScale, activeResDim)}"
    val audioInterpShort = stringResource(
        when (cfg.audioInterpMode) {
            NativeCore.INTERP_NEAREST -> R.string.aud_interp_nearest
            NativeCore.INTERP_HERMITE -> R.string.aud_interp_hermite
            else -> R.string.aud_interp_linear
        },
    )
    val audioStateLabel = if (cfg.audioMuted) stringResource(R.string.off_label) else stringResource(R.string.aud_latency_ms_fmt, cfg.audioLatencyMs)
    val audioLiveSub = "$audioStateLabel \u2022 $audioInterpShort"
    val controlsLiveSub = "${stringResource(R.string.ctrl_gamepad)} \u2022 ${stringResource(R.string.skin_title)}"
    val periodicSub = if (cfg.periodicAutoSaveMin <= 0) {
        stringResource(R.string.off_label)
    } else {
        stringResource(R.string.save_periodic_min_fmt, cfg.periodicAutoSaveMin)
    }
    val saveFilesLiveSub = "${if (cfg.autoSaveOnExit) stringResource(R.string.save_auto_exit_title) else stringResource(R.string.off_label)} \u2022 $periodicSub"
    val folderCount = SnesPrefs.romFoldersState.value.size
    val cardStyleLabel = when (AppThemeManager.cardStyleState.value) {
        "3d_boxart" -> stringResource(R.string.card_style_3d)
        "flat_minimal" -> stringResource(R.string.card_style_minimal)
        else -> stringResource(R.string.card_style_glass)
    }
    val libraryLiveSub = "${stringResource(R.string.rom_folders_count_fmt, folderCount)} \u2022 $cardStyleLabel"
    val activeThemeName = themeOptionLabel(AppThemeManager.themeState.value)
    val langTagLabel = when (cfg.appLanguage) {
        "system", "" -> stringResource(R.string.language_system)
        else -> cfg.appLanguage
    }
    val generalLiveSub = "$activeThemeName \u2022 $langTagLabel"
    val channelLabel = stringResource(R.string.update_channel_stable)
    val aboutLiveSub = "STORM SNES $cleanAppVer \u2022 $channelLabel"
    val raRev = SnesPrefs.raRevisionState.intValue
    val raUser = if (raRev >= 0) SnesPrefs.getRaUsername() else ""
    val raLiveSub = if (raUser.isNotBlank() && SnesPrefs.getRaToken().isNotBlank()) {
        stringResource(R.string.ra_connected_as, "$raUser (${stringResource(R.string.unit_pts_fmt, SnesPrefs.getRaPoints())})")
    } else {
        stringResource(R.string.ra_not_connected)
    }

    val renderCategory: @Composable (
        title: String,
        items: List<Triple<ImageVector, String, Pair<String, () -> Unit>>>,
        focusFirst: Boolean,
    ) -> Unit = { catTitle, items, focusFirst ->
        StormDsPreferenceCategory(catTitle)
        if (isTabletTwoCol) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                items.chunked(2).forEachIndexed { rIdx, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEachIndexed { cIdx, (icon, title, subAndClick) ->
                            val reqMod = if (focusFirst && rIdx == 0 && cIdx == 0 && firstCardFocusRequester != null) {
                                Modifier.weight(1f).focusRequester(firstCardFocusRequester)
                            } else {
                                Modifier.weight(1f)
                            }
                            Box(modifier = reqMod) {
                                StormDsPreferenceCard(
                                    title = title,
                                    summary = subAndClick.first,
                                    icon = icon,
                                    horizontalPadding = 0.dp,
                                    onClick = subAndClick.second,
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items.forEachIndexed { idx, (icon, title, subAndClick) ->
                val reqMod = if (focusFirst && idx == 0 && firstCardFocusRequester != null) {
                    Modifier.focusRequester(firstCardFocusRequester)
                } else {
                    Modifier
                }
                Box(modifier = reqMod) {
                    StormDsPreferenceCard(title = title, summary = subAndClick.first, icon = icon, onClick = subAndClick.second)
                }
            }
        }
    }

    renderCategory(
        stringResource(R.string.cat_emulation_hardware),
        listOf(
            Triple(Icons.Filled.Memory, stringResource(R.string.set_system_title), systemLiveSub to { onNavigatePage(SettingsPage.SYSTEM) }),
            Triple(Icons.Filled.Videocam, stringResource(R.string.set_video_title), videoLiveSub to { onNavigatePage(SettingsPage.VIDEO) }),
            Triple(Icons.Filled.GraphicEq, stringResource(R.string.set_audio_title), audioLiveSub to { onNavigatePage(SettingsPage.AUDIO) }),
            Triple(Icons.Filled.Gamepad, stringResource(R.string.set_controls_title), controlsLiveSub to { onNavigatePage(SettingsPage.CONTROLS) }),
        ),
        true,
    )
    renderCategory(
        stringResource(R.string.cat_features_tools),
        listOf(
            Triple(Icons.Filled.EmojiEvents, stringResource(R.string.set_ra_title), raLiveSub to { onNavigatePage(SettingsPage.RETROACHIEVEMENTS) }),
            Triple(Icons.Filled.Cable, stringResource(R.string.set_multiplayer_title), stringResource(R.string.set_multiplayer_summary) to { onNavigatePage(SettingsPage.MULTIPLAYER) }),
        ),
        false,
    )
    renderCategory(
        stringResource(R.string.cat_library_saves),
        listOf(
            Triple(Icons.Filled.Folder, stringResource(R.string.set_library_title), libraryLiveSub to { onNavigatePage(SettingsPage.LIBRARY) }),
            Triple(Icons.Filled.Description, stringResource(R.string.set_save_files), saveFilesLiveSub to { onNavigatePage(SettingsPage.SAVE_FILES) }),
        ),
        false,
    )
    renderCategory(
        stringResource(R.string.cat_interface_info),
        listOf(
            Triple(Icons.Filled.Settings, stringResource(R.string.set_general_title), generalLiveSub to { onNavigatePage(SettingsPage.GENERAL) }),
            Triple(Icons.Filled.Info, stringResource(R.string.set_about_title), aboutLiveSub to { onNavigatePage(SettingsPage.ABOUT) }),
        ),
        false,
    )
}

internal fun actionLabelRes(action: PhysicalAction): Int = when (action) {
    PhysicalAction.UP -> R.string.key_up
    PhysicalAction.DOWN -> R.string.key_down
    PhysicalAction.LEFT -> R.string.key_left
    PhysicalAction.RIGHT -> R.string.key_right
    PhysicalAction.A -> R.string.key_a
    PhysicalAction.B -> R.string.key_b
    PhysicalAction.X -> R.string.key_x
    PhysicalAction.Y -> R.string.key_y
    PhysicalAction.L -> R.string.key_l
    PhysicalAction.R -> R.string.key_r
    PhysicalAction.TURBO_A -> R.string.action_turbo_a
    PhysicalAction.TURBO_B -> R.string.action_turbo_b
    PhysicalAction.TURBO_X -> R.string.action_turbo_x
    PhysicalAction.TURBO_Y -> R.string.action_turbo_y
    PhysicalAction.TURBO_L -> R.string.action_turbo_l
    PhysicalAction.TURBO_R -> R.string.action_turbo_r
    PhysicalAction.START -> R.string.key_start
    PhysicalAction.SELECT -> R.string.key_select
    PhysicalAction.COIN -> R.string.key_coin
    PhysicalAction.START_1P -> R.string.key_1p
    PhysicalAction.INST -> R.string.key_inst
    PhysicalAction.FAST_FORWARD -> R.string.key_ff
    PhysicalAction.REWIND -> R.string.key_rewind
    PhysicalAction.QUICK_SAVE -> R.string.key_qsave
    PhysicalAction.QUICK_LOAD -> R.string.key_qload
    PhysicalAction.HOLD_FAST_FORWARD -> R.string.hotkey_hold_fast_forward
    PhysicalAction.SLOW_MOTION -> R.string.hotkey_slow_motion
    PhysicalAction.FRAME_ADVANCE -> R.string.hotkey_frame_advance
    PhysicalAction.SAVE_SLOT_PREV -> R.string.hotkey_slot_prev
    PhysicalAction.SAVE_SLOT_NEXT -> R.string.hotkey_slot_next
    PhysicalAction.TAKE_SCREENSHOT -> R.string.hotkey_screenshot
    PhysicalAction.OPEN_MENU, PhysicalAction.PAUSE_TOGGLE -> R.string.hotkey_open_menu
    PhysicalAction.TOGGLE_SOFT_INPUT -> R.string.hotkey_toggle_touch
    PhysicalAction.SCREEN_VIEW_LOCK -> R.string.input_lock_screen_view
    PhysicalAction.LOCK_ROTATION -> R.string.hotkey_lock_rotation
    PhysicalAction.CYCLE_LAYOUT -> R.string.hotkey_cycle_layout
    PhysicalAction.RESET_ROM -> R.string.hotkey_reset_rom
}

internal fun formatSafFolderLabel(
    uriString: String,
    internalLabel: String,
    sdLabel: String,
): Pair<String, String> {
    val decoded = Uri.decode(uriString)
    val afterTree = decoded.substringAfter("/tree/", decoded).substringBefore("/document/")
    val colonIdx = afterTree.indexOf(':')
    if (colonIdx >= 0) {
        val volume = afterTree.substring(0, colonIdx)
        val relPath = afterTree.substring(colonIdx + 1).trim('/')
        val storageLabel = if (volume.equals("primary", ignoreCase = true)) internalLabel else sdLabel
        if (relPath.isEmpty()) {
            return storageLabel to storageLabel
        }
        val segments = relPath.split('/').filter { it.isNotBlank() }
        val title = segments.lastOrNull() ?: storageLabel
        val fullPath = (listOf(storageLabel) + segments).joinToString(" / ")
        return title to fullPath
    }
    val fallback = afterTree.substringAfterLast('/').ifBlank { decoded }
    return fallback to afterTree
}
