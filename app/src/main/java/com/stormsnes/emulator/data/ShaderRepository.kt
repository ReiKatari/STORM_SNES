package com.stormsnes.emulator.data

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.stormsnes.emulator.BuildConfig
import com.stormsnes.emulator.R
import com.stormsnes.emulator.StormSnesApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class RetroArchShaderPreset(
    val id: String,
    val name: String,
    val description: String,
    val path: String,
    val isBuiltIn: Boolean = true,
    @StringRes val displayNameRes: Int = 0,
    @StringRes val descriptionRes: Int = 0,
    val category: String = "pixel",
    val featured: Boolean = false,
) {
    val displayName: String
        get() = if (displayNameRes != 0) StormSnesApplication.appString(displayNameRes) else name

    fun localizedName(@Suppress("UNUSED_PARAMETER") context: Context): String =
        if (displayNameRes != 0) StormSnesApplication.appString(displayNameRes) else name

    @Composable
    fun localizedName(): String =
        if (displayNameRes != 0) stringResource(displayNameRes) else name

    @Composable
    fun localizedDescription(): String =
        if (descriptionRes != 0) stringResource(descriptionRes) else description
}

object ShaderRepository {
    private data class BuiltInDef(
        val file: String,
        @StringRes val displayNameRes: Int,
        @StringRes val descRes: Int,
        val category: String,
        val featured: Boolean,
    )

    private val BUILT_INS = listOf(
        BuiltInDef("crt-lottes.slangp", R.string.shader_name_crt_lottes, R.string.shader_desc_crt_lottes, "crt", featured = true),
        BuiltInDef("crt-geom.slangp", R.string.shader_name_crt_geom, R.string.shader_desc_crt_geom, "crt", featured = true),
        BuiltInDef("crt-scanlines.slangp", R.string.shader_name_crt, R.string.shader_desc_crt, "crt", featured = true),
        BuiltInDef("sharp-bilinear.slangp", R.string.shader_name_sharp_bilinear, R.string.shader_desc_sharp_bilinear, "pixel", featured = true),
        BuiltInDef("pixellate.slangp", R.string.shader_name_pixellate, R.string.shader_desc_pixellate, "pixel", featured = false),
        BuiltInDef("sabr-v3.slangp", R.string.shader_name_sabr, R.string.shader_desc_sabr, "upscaling", featured = false),
        BuiltInDef("xbrz-smooth.slangp", R.string.shader_name_xbrz, R.string.shader_desc_xbrz, "upscaling", featured = false),
        BuiltInDef("vibrant-hd.slangp", R.string.shader_name_vibrant, R.string.shader_desc_vibrant, "analog", featured = false),
        BuiltInDef("grayscale-pocket.slangp", R.string.shader_name_pocket, R.string.shader_desc_pocket, "analog", featured = false),
        BuiltInDef("fsr1-easu-rcas.slangp", R.string.filter_fsr1, R.string.shader_desc_fsr1, "upscaling", featured = true),
        BuiltInDef("fsr3-temporal-rcas.slangp", R.string.filter_fsr3, R.string.shader_desc_fsr3, "upscaling", featured = true),
    )

    private val extractLock = Any()
    private val extractMutex = Mutex()

    @Volatile
    private var extractedVersion: Int = -1

    private const val SHADER_EXTRACT_REVISION = 2

    fun shadersDir(context: Context): File = File(context.filesDir, "shaders").apply { mkdirs() }
    fun customShadersDir(context: Context): File = File(shadersDir(context), "custom").apply { mkdirs() }

    suspend fun ensureExtractedAsync(context: Context) = withContext(Dispatchers.IO) {
        if (extractedVersion == BuildConfig.VERSION_CODE) return@withContext
        extractMutex.withLock {
            ensureExtracted(context)
        }
    }

    fun ensureExtracted(context: Context) {
        val curVerCode = BuildConfig.VERSION_CODE
        if (extractedVersion == curVerCode) return
        synchronized(extractLock) {
            if (extractedVersion == curVerCode) return
            val dir = shadersDir(context)
            val result = runCatching {
                val verFile = File(dir, ".extracted_ver")
                val curVer = "${curVerCode}_r$SHADER_EXTRACT_REVISION"
                val forceRefresh = !verFile.isFile || verFile.readText().trim() != curVer

                fun writeAtomically(target: File, copyBlock: (File) -> Unit) {
                    target.parentFile?.mkdirs()
                    val tmp = File(target.parentFile, "${target.name}.tmp")
                    try {
                        copyBlock(tmp)
                        if (target.exists() && !tmp.renameTo(target)) {
                            tmp.copyTo(target, overwrite = true)
                            tmp.delete()
                        } else if (!target.exists() && !tmp.renameTo(target)) {
                            tmp.copyTo(target, overwrite = true)
                            tmp.delete()
                        }
                    } finally {
                        if (tmp.exists()) runCatching { tmp.delete() }
                    }
                }

                fun copyShaderAssetTree(assetRelDir: String, dstDir: File) {
                    val entries = context.assets.list(assetRelDir) ?: emptyArray()
                    for (name in entries) {
                        val childRel = "$assetRelDir/$name"
                        val childDst = File(dstDir, name)
                        val subEntries = context.assets.list(childRel)
                        if (!subEntries.isNullOrEmpty()) {
                            childDst.mkdirs()
                            copyShaderAssetTree(childRel, childDst)
                        } else if (forceRefresh || !childDst.exists() || childDst.length() == 0L) {
                            writeAtomically(childDst) { tmp ->
                                context.assets.open(childRel).use { input ->
                                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                                }
                            }
                        }
                    }
                }

                copyShaderAssetTree("shaders", dir)
                writeAtomically(verFile) { tmp -> tmp.writeText(curVer) }
            }
            if (result.isSuccess) {
                extractedVersion = curVerCode
            }
        }
    }

    /**
     * Resolves any legacy or imported .glsl / .glslp / .slang path into a playable librashader .slangp path.
     */
    fun resolvePlayableSlangpPath(context: Context, path: String): String {
        if (path.isBlank()) return ""
        val f = File(path)
        if (!f.isFile) return path
        val lower = f.name.lowercase()
        val parent = f.parentFile ?: customShadersDir(context)
        return when {
            lower.endsWith(".slangp") -> path
            lower.endsWith(".glslp") -> {
                val target = File(parent, "${f.nameWithoutExtension}.slangp")
                if (target.isFile) target.absolutePath
                else RetroArchGlslToSlangConverter.convertGlslpPreset(f, parent).absolutePath
            }
            lower.endsWith(".glsl") -> {
                val target = File(parent, "${f.nameWithoutExtension}.slangp")
                if (target.isFile) target.absolutePath
                else RetroArchGlslToSlangConverter.convertGlslFile(f, parent).absolutePath
            }
            lower.endsWith(".slang") -> {
                val wrapper = File(parent, "${f.nameWithoutExtension}.slangp")
                if (!wrapper.isFile) {
                    wrapper.writeText("shaders = \"1\"\nshader0 = \"${f.name}\"\nfilter_linear0 = \"false\"\nscale_type0 = \"viewport\"\n")
                }
                wrapper.absolutePath
            }
            else -> path
        }
    }

    fun canonicalDedupeKey(preset: RetroArchShaderPreset): String {
        val rawPath = preset.path.replace('\\', '/').trim().lowercase()
        val fileStem = rawPath.substringAfterLast('/').substringBeforeLast('.')
        val rawId = preset.id.trim().lowercase()
        val token = fileStem.ifBlank { rawId }
        return when (token) {
            "dot", "dot_glsl", "dot_matrix_slang" -> "alias:dot_matrix"
            "lcd3x", "lcd3x-sharp", "ra_lcd3x", "storm_lcd3x_sharp" -> "alias:lcd3x"
            "lcd-grid-v2", "ra_lcd_grid_v2", "ds_builtin_lcd" -> "alias:lcd_grid_v2"
            "hq2x", "hq4x", "ra_hq2x", "ds_builtin_hq4x" -> "alias:hqx"
            "xbrz-freescale", "xbrz-smooth", "super-xbr" -> "alias:$token"
            "crt-lottes", "crt-geom", "crt-easymode", "crt-lottes-fast", "zfast-crt" -> "alias:$token"
            "crt-scanlines", "storm_crt_scanlines", "ds_builtin_scanlines" -> "alias:crt_scanlines"
            "fsr1-easu-rcas", "storm_fsr1" -> "alias:fsr1"
            "fsr3-temporal-rcas", "storm_fsr3" -> "alias:fsr3"
            "fsr31-super-quality", "storm_fsr31_super_quality" -> "alias:fsr31"
            "sabr", "sabr-v3", "ra_sabr" -> "alias:sabr"
            "vhs", "vhs-retro", "ra_vhs" -> "alias:vhs"
            "adaptive-sharpen", "ra_adaptive_sharpen", "ds_builtin_ai_upscale" -> "alias:adaptive_sharpen"
            "nearest", "ra_nearest" -> "alias:nearest"
            "bilinear", "ra_bilinear" -> "alias:bilinear"
            "sharp-bilinear", "storm_sharp_bilinear" -> "alias:sharp_bilinear"
            else -> if (rawPath.isNotBlank()) "path:$rawPath" else "id:$rawId"
        }
    }

    fun normalizeShaderPath(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching { File(trimmed).canonicalPath }.getOrDefault(trimmed)
            .replace('\\', '/')
            .lowercase()
    }

    fun deduplicatePresets(presets: List<RetroArchShaderPreset>): List<RetroArchShaderPreset> {
        val out = ArrayList<RetroArchShaderPreset>(presets.size)
        val seenIds = HashSet<String>()
        val seenPaths = HashSet<String>()
        val seenCanonical = HashSet<String>()
        for (p in presets) {
            if (p.id.isBlank() && p.path.isBlank()) {
                if (seenIds.add("")) out.add(p)
                continue
            }
            val normId = p.id.trim().lowercase()
            val normPath = normalizeShaderPath(p.path)
            val canon = canonicalDedupeKey(p)
            if (normId.isNotBlank() && !seenIds.add(normId)) continue
            if (normPath.isNotBlank() && !seenPaths.add(normPath)) continue
            if (p.isBuiltIn && !seenCanonical.add(canon)) continue
            out.add(p)
        }
        return out
    }

    fun listPresets(context: Context): List<RetroArchShaderPreset> {
        ensureExtracted(context)
        val dir = shadersDir(context)
        val result = ArrayList<RetroArchShaderPreset>()
        result.add(
            RetroArchShaderPreset(
                id = "",
                name = StormSnesApplication.appString(R.string.shader_off_name),
                description = StormSnesApplication.appString(R.string.shader_off_desc),
                path = "",
                isBuiltIn = true,
                displayNameRes = R.string.shader_off_name,
                descriptionRes = R.string.shader_off_desc,
            ),
        )
        val builtInByFile = BUILT_INS.associateBy { it.file }
        val addedPaths = HashSet<String>()
        runCatching {
            val catJson = context.assets.open("shaders/shaders_catalog.json").bufferedReader().use { it.readText() }
            val arr = org.json.JSONArray(catJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val rel = obj.optString("slangpFallback").ifBlank { obj.optString("presetPath") }
                if (rel.isBlank()) continue
                val f = File(dir, rel)
                if (!f.isFile) continue
                val match = builtInByFile[rel] ?: builtInByFile[f.name]
                val rawGrp = obj.optString("group", obj.optString("category", "pixel")).ifBlank { "pixel" }
                val grp = match?.category ?: rawGrp
                val lowerRel = rel.lowercase()
                val isHandheldOrLcd = rawGrp.contains("handheld", ignoreCase = true) ||
                    lowerRel.contains("gba") ||
                    lowerRel.contains("gbc") ||
                    lowerRel.contains("dmg") ||
                    lowerRel.contains("lcd") ||
                    lowerRel.contains("3ds")
                if (isHandheldOrLcd && match == null) {
                    continue
                }
                val isCrtOrNtsc = grp.contains("crt", ignoreCase = true) ||
                    lowerRel.contains("ntsc") ||
                    lowerRel.contains("crt")
                val featured = match?.featured ?: (obj.optBoolean("featured", false) && !isHandheldOrLcd && (isCrtOrNtsc || grp.contains("upscal", ignoreCase = true) || grp.contains("pixel", ignoreCase = true)))
                addedPaths.add(f.absolutePath)
                result.add(
                    RetroArchShaderPreset(
                        id = obj.optString("id").ifBlank { rel },
                        name = if (match != null) StormSnesApplication.appString(match.displayNameRes) else obj.optString("name", f.nameWithoutExtension),
                        description = if (match != null) StormSnesApplication.appString(match.descRes) else "",
                        path = f.absolutePath,
                        isBuiltIn = true,
                        displayNameRes = match?.displayNameRes ?: 0,
                        descriptionRes = match?.descRes ?: 0,
                        category = grp,
                        featured = featured,
                    ),
                )
            }
        }
        val seenCanonical = HashSet<String>()
        for (p in result) {
            if (p.path.isNotBlank()) seenCanonical.add(canonicalDedupeKey(p))
        }
        for (def in BUILT_INS) {
            val f = File(dir, def.file)
            if (!f.exists()) continue
            val candidate = RetroArchShaderPreset(
                id = def.file,
                name = StormSnesApplication.appString(def.displayNameRes),
                description = StormSnesApplication.appString(def.descRes),
                path = f.absolutePath,
                isBuiltIn = true,
                displayNameRes = def.displayNameRes,
                descriptionRes = def.descRes,
                category = def.category,
                featured = def.featured,
            )
            if (seenCanonical.add(canonicalDedupeKey(candidate)) && addedPaths.add(f.absolutePath)) {
                result.add(candidate)
            }
        }
        val customRoot = customShadersDir(context)
        customRoot.walkTopDown().maxDepth(3)
            .filter { it.isFile && it.name.endsWith(".slangp", ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
            .forEach { f ->
                result.add(
                    RetroArchShaderPreset(
                        id = "custom/${f.relativeTo(customRoot).path.replace('\\', '/')}",
                        name = f.nameWithoutExtension,
                        description = StormSnesApplication.appString(R.string.shader_custom_desc),
                        path = f.absolutePath,
                        isBuiltIn = false,
                        displayNameRes = 0,
                        descriptionRes = R.string.shader_custom_desc,
                        category = "custom",
                    ),
                )
            }
        return deduplicatePresets(result)
    }

    suspend fun importCustomShader(context: Context, uri: Uri, displayName: String?): RetroArchShaderPreset? =
        withContext(Dispatchers.IO) {
            val safe = (displayName ?: "custom_${System.currentTimeMillis()}.slangp")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val customRoot = customShadersDir(context)
            val lower = safe.lowercase()

            runCatching {
                when {
                    lower.endsWith(".zip") -> {
                        val packDir = File(customRoot, File(safe).nameWithoutExtension.ifBlank { "pack_${System.currentTimeMillis()}" }).apply { mkdirs() }
                        val canonicalPrefix = packDir.canonicalPath + File.separator
                        context.contentResolver.openInputStream(uri)?.use { rawIn ->
                            ZipInputStream(rawIn).use { zis ->
                                var entry = zis.nextEntry
                                while (entry != null) {
                                    if (!entry.isDirectory) {
                                        val dst = File(packDir, entry.name)
                                        if (dst.canonicalPath.startsWith(canonicalPrefix)) {
                                            dst.parentFile?.mkdirs()
                                            FileOutputStream(dst).use { zis.copyTo(it) }
                                        }
                                    }
                                    zis.closeEntry()
                                    entry = zis.nextEntry
                                }
                            }
                        }
                        var firstPreset: File? = null
                        packDir.walkTopDown().forEach { f ->
                            if (f.isFile && f.name.endsWith(".glslp", ignoreCase = true)) {
                                val converted = RetroArchGlslToSlangConverter.convertGlslpPreset(f, f.parentFile ?: packDir)
                                if (firstPreset == null) firstPreset = converted
                            } else if (f.isFile && f.name.endsWith(".slangp", ignoreCase = true)) {
                                if (firstPreset == null) firstPreset = f
                            }
                        }
                        if (firstPreset == null) {
                            packDir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".glsl", ignoreCase = true) }?.let { g ->
                                firstPreset = RetroArchGlslToSlangConverter.convertGlslFile(g, g.parentFile ?: packDir)
                            }
                        }
                        if (firstPreset == null) {
                            packDir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".slang", ignoreCase = true) }?.let { s ->
                                val w = File(s.parentFile ?: packDir, "${s.nameWithoutExtension}.slangp")
                                w.writeText("shaders = \"1\"\nshader0 = \"${s.name}\"\nfilter_linear0 = \"false\"\nscale_type0 = \"viewport\"\n")
                                firstPreset = w
                            }
                        }
                        val chosen = firstPreset ?: return@runCatching null
                        RetroArchShaderPreset(
                            id = "custom/${chosen.relativeTo(customRoot).path.replace('\\', '/')}",
                            name = chosen.nameWithoutExtension,
                            description = StormSnesApplication.appString(R.string.shader_imported_preset),
                            path = chosen.absolutePath,
                            isBuiltIn = false,
                            displayNameRes = 0,
                            descriptionRes = R.string.shader_imported_preset,
                            category = "custom",
                        )
                    }

                    lower.endsWith(".glsl") -> {
                        val dst = File(customRoot, safe)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                        val preset = RetroArchGlslToSlangConverter.convertGlslFile(dst, customRoot)
                        RetroArchShaderPreset(
                            id = "custom/${preset.name}",
                            name = preset.nameWithoutExtension,
                            description = StormSnesApplication.appString(R.string.shader_imported_shader),
                            path = preset.absolutePath,
                            isBuiltIn = false,
                            displayNameRes = 0,
                            descriptionRes = R.string.shader_imported_shader,
                            category = "custom",
                        )
                    }

                    lower.endsWith(".glslp") -> {
                        val dst = File(customRoot, safe)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                        val preset = RetroArchGlslToSlangConverter.convertGlslpPreset(dst, customRoot)
                        RetroArchShaderPreset(
                            id = "custom/${preset.name}",
                            name = preset.nameWithoutExtension,
                            description = StormSnesApplication.appString(R.string.shader_imported_preset),
                            path = preset.absolutePath,
                            isBuiltIn = false,
                            displayNameRes = 0,
                            descriptionRes = R.string.shader_imported_preset,
                            category = "custom",
                        )
                    }

                    lower.endsWith(".slang") -> {
                        val dst = File(customRoot, safe)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                        val wrapper = File(customRoot, "${dst.nameWithoutExtension}.slangp")
                        wrapper.writeText(
                            "shaders = \"1\"\nshader0 = \"${dst.name}\"\nfilter_linear0 = \"false\"\nscale_type0 = \"viewport\"\n",
                        )
                        RetroArchShaderPreset(
                            id = "custom/${wrapper.name}",
                            name = wrapper.nameWithoutExtension,
                            description = StormSnesApplication.appString(R.string.shader_imported_shader),
                            path = wrapper.absolutePath,
                            isBuiltIn = false,
                            displayNameRes = 0,
                            descriptionRes = R.string.shader_imported_shader,
                            category = "custom",
                        )
                    }

                    else -> {
                        val fileName = if (lower.endsWith(".slangp")) safe else "$safe.slangp"
                        val dst = File(customRoot, fileName)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                        RetroArchShaderPreset(
                            id = "custom/${dst.name}",
                            name = dst.nameWithoutExtension,
                            description = StormSnesApplication.appString(R.string.shader_imported_preset),
                            path = dst.absolutePath,
                            isBuiltIn = false,
                            displayNameRes = 0,
                            descriptionRes = R.string.shader_imported_preset,
                            category = "custom",
                        )
                    }
                }
            }.getOrNull()
        }

    suspend fun importCustomShaderFolder(
        context: Context,
        treeUri: Uri,
    ): List<RetroArchShaderPreset> = withContext(Dispatchers.IO) {
        ensureExtractedAsync(context)
        val rootDoc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext emptyList()
        val customRoot = customShadersDir(context)
        val folderName = (rootDoc.name ?: "folder").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetBase = File(customRoot, folderName).apply { mkdirs() }
        val imported = ArrayList<RetroArchShaderPreset>()

        fun copyTree(doc: androidx.documentfile.provider.DocumentFile, dstDir: File, depth: Int) {
            if (depth > 4) return
            for (child in doc.listFiles()) {
                val rawName = child.name ?: continue
                val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (child.isDirectory) {
                    val subDir = File(dstDir, safeName).apply { mkdirs() }
                    copyTree(child, subDir, depth + 1)
                } else if (child.isFile) {
                    val lower = rawName.lowercase()
                    val allowed = lower.endsWith(".slangp") || lower.endsWith(".slang") ||
                        lower.endsWith(".glslp") || lower.endsWith(".glsl") ||
                        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".lut")
                    if (!allowed) continue
                    val dst = File(dstDir, safeName)
                    runCatching {
                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                    }
                    if (dst.isFile && lower.endsWith(".slangp")) {
                        val rel = dst.relativeTo(customRoot).path.replace('\\', '/')
                        imported.add(
                            RetroArchShaderPreset(
                                id = "custom/$rel",
                                name = dst.nameWithoutExtension,
                                description = StormSnesApplication.appString(R.string.shader_custom_desc),
                                path = dst.absolutePath,
                                isBuiltIn = false,
                                displayNameRes = 0,
                                descriptionRes = R.string.shader_custom_desc,
                                category = "custom",
                            ),
                        )
                    }
                }
            }
        }

        copyTree(rootDoc, targetBase, 0)
        imported
    }
}
