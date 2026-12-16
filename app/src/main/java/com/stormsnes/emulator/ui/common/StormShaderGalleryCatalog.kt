package com.stormsnes.emulator.ui.common

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.documentfile.provider.DocumentFile
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RetroArchShaderPreset
import com.stormsnes.emulator.data.ShaderRepository
import com.stormsnes.emulator.utils.DirectoryPickerContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore

enum class ShaderGalleryCategory(@StringRes val labelRes: Int, val key: String) {
    ALL(R.string.shader_cat_all, "all"),
    BUILTIN(R.string.shader_cat_builtin, "builtin"),
    FEATURED(R.string.shader_cat_featured, "featured"),
    CRT(R.string.shader_cat_crt_short, "crt"),
    PIXEL(R.string.shader_cat_pixel_short, "pixel"),
    UPSCALE(R.string.shader_cat_upscale_short, "upscale"),
    ANALOG(R.string.shader_cat_analog_short, "analog"),
    HANDHELD(R.string.shader_cat_handheld_short, "handheld"),
    CUSTOM(R.string.shader_cat_custom_short, "custom"),
}

enum class ShaderPreviewMode(@StringRes val labelRes: Int) {
    SPLIT(R.string.shader_preview_split),
    AFTER(R.string.shader_preview_mode_after),
    BEFORE(R.string.shader_preview_mode_before),
}

data class BuiltinDisplayFilterDef(
    val mode: Int,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val category: ShaderGalleryCategory,
    val featured: Boolean = false,
)

val BUILTIN_DISPLAY_FILTERS = listOf(
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_CRT_SCANLINES,
        titleRes = R.string.filter_crt_scanlines,
        descRes = R.string.filter_crt_scanlines_desc,
        category = ShaderGalleryCategory.CRT,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_CRT_MASK,
        titleRes = R.string.filter_crt_mask,
        descRes = R.string.filter_crt_mask_desc,
        category = ShaderGalleryCategory.CRT,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_SHARP_BILINEAR,
        titleRes = R.string.filter_sharp_bilinear,
        descRes = R.string.filter_sharp_bilinear_desc,
        category = ShaderGalleryCategory.PIXEL,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_FSR1,
        titleRes = R.string.filter_fsr1,
        descRes = R.string.filter_fsr1_desc,
        category = ShaderGalleryCategory.UPSCALE,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_FSR3,
        titleRes = R.string.filter_fsr3,
        descRes = R.string.filter_fsr3_desc,
        category = ShaderGalleryCategory.UPSCALE,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_XBRZ_LITE,
        titleRes = R.string.filter_xbrz_lite,
        descRes = R.string.filter_xbrz_lite_desc,
        category = ShaderGalleryCategory.UPSCALE,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_NEAREST,
        titleRes = R.string.filter_nearest,
        descRes = R.string.filter_nearest_desc,
        category = ShaderGalleryCategory.PIXEL,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_BILINEAR,
        titleRes = R.string.filter_bilinear,
        descRes = R.string.filter_bilinear_desc,
        category = ShaderGalleryCategory.PIXEL,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_RGB_SUBPIXEL,
        titleRes = R.string.filter_rgb_subpixel,
        descRes = R.string.filter_rgb_subpixel_desc,
        category = ShaderGalleryCategory.HANDHELD,
        featured = false,
    ),
)

internal sealed interface GalleryEntry {
    val entryId: String
    val stableKey: String

    data class BuiltinFilter(val def: BuiltinDisplayFilterDef) : GalleryEntry {
        override val entryId: String = "builtin:${def.mode}"
        override val stableKey: String = "builtin_${def.mode}"
    }

    data class SlangpPreset(val preset: RetroArchShaderPreset) : GalleryEntry {
        override val entryId: String = preset.id.ifBlank { "slangp:${ShaderRepository.normalizeShaderPath(preset.path)}" }
        override val stableKey: String = "slangp_${entryId}_${preset.path}"
    }
}

internal fun resolveSelectedGalleryEntryId(
    entries: List<GalleryEntry>,
    stagedFilter: Int,
    stagedSlangpPath: String,
    selectedEntryId: String? = null,
): String? {
    if (!selectedEntryId.isNullOrBlank() && entries.any { it.entryId == selectedEntryId }) {
        return selectedEntryId
    }
    val normPath = ShaderRepository.normalizeShaderPath(stagedSlangpPath)
    if (normPath.isNotEmpty()) {
        val byPath = entries.firstOrNull { entry ->
            entry is GalleryEntry.SlangpPreset &&
                ShaderRepository.normalizeShaderPath(entry.preset.path) == normPath
        }
        if (byPath != null) return byPath.entryId
        val byId = entries.firstOrNull { entry ->
            entry is GalleryEntry.SlangpPreset && entry.preset.id == stagedSlangpPath
        }
        return byId?.entryId
    }
    return entries.firstOrNull { entry ->
        entry is GalleryEntry.BuiltinFilter && entry.def.mode == stagedFilter
    }?.entryId
}

private val BUILTIN_DUPLICATE_CANONICAL_KEYS = setOf(
    "alias:crt_scanlines",
    "alias:fsr1",
    "alias:fsr3",
    "alias:nearest",
    "alias:bilinear",
    "alias:sharp_bilinear",
)

private fun presetMatchesCategory(preset: RetroArchShaderPreset, cat: ShaderGalleryCategory): Boolean {
    if (cat == ShaderGalleryCategory.ALL) return true
    if (cat == ShaderGalleryCategory.BUILTIN) return false
    if (cat == ShaderGalleryCategory.FEATURED) return preset.featured
    if (cat == ShaderGalleryCategory.CUSTOM) return !preset.isBuiltIn || preset.category.equals("custom", ignoreCase = true)
    val c = preset.category.lowercase()
    return when (cat) {
        ShaderGalleryCategory.HANDHELD -> c.contains("handheld") || c.contains("lcd")
        ShaderGalleryCategory.CRT -> c.contains("crt")
        ShaderGalleryCategory.PIXEL -> c.contains("pixel") || c.contains("sharp")
        ShaderGalleryCategory.UPSCALE -> c.contains("upscale") || c.contains("fsr") || c.contains("aa")
        ShaderGalleryCategory.ANALOG -> c.contains("analog") || c.contains("color") || c.contains("fx")
        else -> true
    }
}

internal class ShaderGalleryCatalogState(
    val activeLabel: String,
    val filteredEntries: List<GalleryEntry>,
    val activeCategory: ShaderGalleryCategory,
    val onCategoryChange: (ShaderGalleryCategory) -> Unit,
    val searchQuery: String,
    val onSearchQueryChange: (String) -> Unit,
    val onImportFile: () -> Unit,
    val onImportFolder: () -> Unit,
)

@Composable
internal fun rememberShaderGalleryCatalogState(
    stagedFilter: Int,
    stagedSlangpPath: String,
    isMaxPerformance: Boolean,
    initialCategory: ShaderGalleryCategory,
    onSelectSlangpPreset: (RetroArchShaderPreset) -> Unit,
): ShaderGalleryCatalogState {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var activeCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var raPresets by remember { mutableStateOf<List<RetroArchShaderPreset>>(emptyList()) }

    LaunchedEffect(refreshTick) {
        raPresets = withContext(Dispatchers.IO) {
            ShaderRepository.listPresets(context)
        }
    }

    val fileImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val docName = runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
                val imported = ShaderRepository.importCustomShader(context, uri, docName)
                if (imported != null) {
                    refreshTick++
                    activeCategory = ShaderGalleryCategory.CUSTOM
                    onSelectSlangpPreset(imported)
                    Toast.makeText(context, resources.getString(R.string.overlay_shader_added_fmt, imported.name), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, resources.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val folderImportLauncher = rememberLauncherForActivityResult(DirectoryPickerContract()) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = ShaderRepository.importCustomShaderFolder(context, uri)
                if (imported.isNotEmpty()) {
                    refreshTick++
                    activeCategory = ShaderGalleryCategory.CUSTOM
                    onSelectSlangpPreset(imported.first())
                    Toast.makeText(context, resources.getString(R.string.overlay_shader_added_fmt, "${imported.size} .slangp"), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, resources.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var tvPickerMode by remember { mutableStateOf<StormPickerMode?>(null) }
    tvPickerMode?.let { pMode ->
        StormFolderPickerDialog(
            mode = pMode,
            allowedExtensions = if (pMode == StormPickerMode.FILE) setOf("slangp", "slang", "glslp", "glsl", "zip") else emptySet(),
            onSelectUri = { uri ->
                scope.launch {
                    if (pMode == StormPickerMode.FOLDER) {
                        val imported = ShaderRepository.importCustomShaderFolder(context, uri)
                        if (imported.isNotEmpty()) {
                            refreshTick++
                            activeCategory = ShaderGalleryCategory.CUSTOM
                            onSelectSlangpPreset(imported.first())
                            Toast.makeText(context, resources.getString(R.string.overlay_shader_added_fmt, "${imported.size} .slangp"), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, resources.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        val imported = ShaderRepository.importCustomShader(context, uri, uri.lastPathSegment)
                        if (imported != null) {
                            refreshTick++
                            activeCategory = ShaderGalleryCategory.CUSTOM
                            onSelectSlangpPreset(imported)
                            Toast.makeText(context, resources.getString(R.string.overlay_shader_added_fmt, imported.name), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, resources.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = { tvPickerMode = null },
        )
    }

    val activeLabel = remember(stagedFilter, stagedSlangpPath, raPresets) {
        if (stagedSlangpPath.isNotBlank()) {
            raPresets.firstOrNull { it.path == stagedSlangpPath }?.localizedName(context)
                ?: stagedSlangpPath.substringAfterLast('/').substringAfterLast('\\')
        } else {
            val def = BUILTIN_DISPLAY_FILTERS.firstOrNull { it.mode == stagedFilter }
            if (def != null) resources.getString(def.titleRes) else resources.getString(R.string.filter_nearest)
        }
    }

    val queryLower = searchQuery.trim().lowercase()
    val filteredEntries = remember(activeCategory, queryLower, raPresets, isMaxPerformance, stagedSlangpPath) {
        val list = ArrayList<GalleryEntry>()
        for (def in BUILTIN_DISPLAY_FILTERS) {
            val catMatch = when (activeCategory) {
                ShaderGalleryCategory.ALL, ShaderGalleryCategory.BUILTIN -> true
                ShaderGalleryCategory.FEATURED -> def.featured
                else -> def.category == activeCategory
            }
            if (!catMatch) continue
            val name = resources.getString(def.titleRes)
            val desc = resources.getString(def.descRes)
            if (queryLower.isBlank() || name.lowercase().contains(queryLower) || desc.lowercase().contains(queryLower)) {
                list.add(GalleryEntry.BuiltinFilter(def))
            }
        }
        val activeCanon = ShaderRepository.normalizeShaderPath(stagedSlangpPath)
        val seenIds = HashSet<String>()
        for (preset in raPresets) {
            if (preset.path.isBlank()) continue
            val isActivelySelected = activeCanon.isNotEmpty() &&
                ShaderRepository.normalizeShaderPath(preset.path) == activeCanon
            if (preset.isBuiltIn && !isActivelySelected &&
                ShaderRepository.canonicalDedupeKey(preset) in BUILTIN_DUPLICATE_CANONICAL_KEYS
            ) {
                continue
            }
            if (!presetMatchesCategory(preset, activeCategory)) continue
            val name = preset.localizedName(context)
            val desc = if (preset.descriptionRes != 0) resources.getString(preset.descriptionRes) else preset.description
            if (queryLower.isBlank() || name.lowercase().contains(queryLower) || desc.lowercase().contains(queryLower) || preset.id.lowercase().contains(queryLower)) {
                val ge = GalleryEntry.SlangpPreset(preset)
                if (seenIds.add(ge.entryId)) {
                    list.add(ge)
                }
            }
        }
        list
    }

    return ShaderGalleryCatalogState(
        activeLabel = activeLabel,
        filteredEntries = filteredEntries,
        activeCategory = activeCategory,
        onCategoryChange = { activeCategory = it },
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onImportFile = {
            if (StormTvMode.isTv(context)) tvPickerMode = StormPickerMode.FILE
            else StormFolderPickerLogic.safeLaunchSaf(fileImportLauncher, arrayOf("*/*")) { tvPickerMode = StormPickerMode.FILE }
        },
        onImportFolder = {
            if (StormTvMode.isTv(context)) tvPickerMode = StormPickerMode.FOLDER
            else StormFolderPickerLogic.safeLaunchSaf(folderImportLauncher, null) { tvPickerMode = StormPickerMode.FOLDER }
        },
    )
}
