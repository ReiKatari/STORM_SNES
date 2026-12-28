package com.stormsnes.emulator.ui.emulator.skin

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.ConsoleSystem
import kotlin.math.roundToInt

object Skin3DRepository {
    val STYLES_3D: List<String> = listOf(
        "classic_3d",
        "pearl_white_3d",
        "cobalt_matte_3d",
        "obsidian_3d",
        "atomic_smoke_3d",
    )

    data class Skin3DCutout(
        val left: Float = 0.0597f,
        val top: Float = 0.1125f,
        val right: Float = 0.9403f,
        val bottom: Float = 0.41f,
    )

    data class Skin3DManifestEntry(
        val id: String,
        val platform: String,
        val style: String,
        val assetFile: String,
        val portraitAssetFile: String,
        val landscapeAssetFile: String,
        val cutout: Skin3DCutout,
        val landscapeCutout: Skin3DCutout,
    )

    private val bitmapCache = object : android.util.LruCache<String, ImageBitmap>(14 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    @Volatile
    private var manifestCache: Map<String, Skin3DManifestEntry>? = null

    fun getManifestMap(context: Context): Map<String, Skin3DManifestEntry> {
        manifestCache?.let { return it }
        synchronized(this) {
            manifestCache?.let { return it }
            val parsed = runCatching {
                val raw = context.assets.open("skins3d/skins3d_manifest.json").bufferedReader().use { it.readText() }
                val root = org.json.JSONObject(raw)
                val arr = root.optJSONArray("skins") ?: return@runCatching emptyMap()
                val map = LinkedHashMap<String, Skin3DManifestEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val platform = obj.optString("platform").trim().lowercase()
                    val style = obj.optString("style").trim().lowercase()
                    if (id.isEmpty() || platform.isEmpty() || style.isEmpty()) continue
                    val cuts = obj.optJSONArray("cutouts")
                    val c0 = if (cuts != null && cuts.length() > 0) cuts.optJSONObject(0) else null
                    val cutout = Skin3DCutout(
                        left = (c0?.optDouble("left", 0.0597) ?: 0.0597).toFloat().coerceIn(0.01f, 0.35f),
                        top = (c0?.optDouble("top", 0.1125) ?: 0.1125).toFloat().coerceIn(0.01f, 0.45f),
                        right = (c0?.optDouble("right", 0.9403) ?: 0.9403).toFloat().coerceIn(0.65f, 0.99f),
                        bottom = (c0?.optDouble("bottom", 0.41) ?: 0.41).toFloat().coerceIn(0.25f, 0.98f),
                    )
                    val lCuts = obj.optJSONArray("landscapeCutouts")
                    val lc0 = if (lCuts != null && lCuts.length() > 0) lCuts.optJSONObject(0) else null
                    val landscapeCutout = Skin3DCutout(
                        left = (lc0?.optDouble("left", 0.185) ?: 0.185).toFloat().coerceIn(0.01f, 0.45f),
                        top = (lc0?.optDouble("top", 0.08) ?: 0.08).toFloat().coerceIn(0.01f, 0.45f),
                        right = (lc0?.optDouble("right", 0.815) ?: 0.815).toFloat().coerceIn(0.55f, 0.99f),
                        bottom = (lc0?.optDouble("bottom", 0.92) ?: 0.92).toFloat().coerceIn(0.25f, 0.98f),
                    )
                    val assetFile = obj.optString("assetFile", "$platform/$style.webp").trim()
                    val portraitAssetFile = obj.optString("portraitAssetFile", obj.optString("portraitFile", assetFile)).trim()
                    val landscapeAssetFile = obj.optString("landscapeAssetFile", obj.optString("file", "${platform}/${style}_landscape.webp")).trim()
                    map["${platform}__${style}"] = Skin3DManifestEntry(id, platform, style, assetFile, portraitAssetFile, landscapeAssetFile, cutout, landscapeCutout)
                }
                map.toMap()
            }.getOrDefault(emptyMap())
            manifestCache = parsed
            return parsed
        }
    }

    fun resolveStyleForSkin(skinId: SnesSkinId): String? {
        val sys = skinId.system ?: return null
        if (skinId == SnesSkinId.NONE) return null
        val sysSkins = SnesSkinId.entries.filter { it.system == sys }
        val idx = sysSkins.indexOf(skinId).coerceAtLeast(0)
        return STYLES_3D[idx % STYLES_3D.size]
    }

    @StringRes
    fun labelResForStyle(styleKey: String?): Int = when (styleKey?.lowercase()) {
        "pearl_white_3d" -> R.string.skin_3d_pearl_white
        "cobalt_matte_3d" -> R.string.skin_3d_cobalt_matte
        "obsidian_3d" -> R.string.skin_3d_obsidian
        "atomic_smoke_3d" -> R.string.skin_3d_atomic_smoke
        else -> R.string.skin_3d_classic
    }

    @StringRes
    fun labelResForSkin(skinId: SnesSkinId): Int =
        labelResForStyle(resolveStyleForSkin(skinId))

    fun getCutout(context: Context, system: ConsoleSystem, styleKey: String, isLandscape: Boolean = false): Skin3DCutout {
        val key = "${system.name.lowercase()}__${styleKey.lowercase()}"
        val entry = getManifestMap(context)[key]
        return if (isLandscape) {
            entry?.landscapeCutout ?: Skin3DCutout(0.185f, 0.08f, 0.815f, 0.92f)
        } else {
            entry?.cutout ?: Skin3DCutout()
        }
    }

    private fun cacheKey(system: ConsoleSystem, styleKey: String, maxW: Int, maxH: Int, isLandscape: Boolean = false): String {
        val bucket = maxOf(maxW, maxH).coerceIn(256, 2400)
        val orient = if (isLandscape) "L" else "P"
        return "${system.name.lowercase()}_${styleKey.lowercase()}_${orient}_$bucket"
    }

    fun getCachedBitmap(system: ConsoleSystem, styleKey: String, maxW: Int, maxH: Int, isLandscape: Boolean = false): ImageBitmap? =
        bitmapCache.get(cacheKey(system, styleKey, maxW, maxH, isLandscape))

    fun loadSkin3DBitmap(
        context: Context,
        system: ConsoleSystem,
        styleKey: String,
        maxW: Int,
        maxH: Int,
        isLandscape: Boolean = false,
    ): ImageBitmap? {
        val sysKey = system.name.lowercase()
        val styleLower = styleKey.lowercase()
        val cKey = cacheKey(system, styleLower, maxW, maxH, isLandscape)
        bitmapCache.get(cKey)?.let { return it }

        val entry = getManifestMap(context)["${sysKey}__${styleLower}"]
        val candidates = if (isLandscape) {
            listOfNotNull(
                entry?.landscapeAssetFile?.takeIf { it.isNotBlank() }?.let { "skins3d/$it" },
                "skins3d/$sysKey/${styleLower}_landscape.webp",
                entry?.assetFile?.takeIf { it.isNotBlank() }?.let { "skins3d/$it" },
                "skins3d/$sysKey/$styleLower.webp",
            ).distinct()
        } else {
            listOfNotNull(
                "skins3d/$sysKey/$styleLower.webp",
                entry?.portraitAssetFile?.takeIf { it.isNotBlank() }?.let { "skins3d/$it" },
                entry?.assetFile?.takeIf { it.isNotBlank() }?.let { "skins3d/$it" },
            ).distinct()
        }

        for (rel in candidates) {
            val bmp = runCatching {
                context.assets.open(rel).use { stream ->
                    val bytes = stream.readBytes()
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val targetMax = maxOf(maxW, maxH).coerceIn(256, 2400)
                    var sample = 1
                    while ((bounds.outWidth / sample) > targetMax || (bounds.outHeight / sample) > targetMax) {
                        sample *= 2
                    }
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                }
            }.getOrNull()
            if (bmp != null) {
                bitmapCache.put(cKey, bmp)
                return bmp
            }
        }
        return null
    }
}

internal fun DrawScope.drawSkin3DWebpFrame(
    bmp: ImageBitmap,
    cw: Int,
    ch: Int,
    screenRect: Rect,
    cutout: Skin3DRepository.Skin3DCutout,
) {
    val bw = bmp.width.coerceAtLeast(4)
    val bh = bmp.height.coerceAtLeast(4)
    val cutL = cutout.left.coerceIn(0.01f, 0.45f)
    val cutR = cutout.right.coerceIn(0.55f, 0.99f)
    val cutT = cutout.top.coerceIn(0.01f, 0.45f)
    val cutB = cutout.bottom.coerceIn(0.25f, 0.98f)

    val srcCutLeft = (bw * cutL).roundToInt().coerceIn(4, bw / 2 - 4)
    val srcCutRight = (bw * cutR).roundToInt().coerceIn(bw / 2 + 4, bw - 4)
    val srcCutTop = (bh * cutT).roundToInt().coerceIn(4, bh / 2)
    val srcCutBot = (bh * cutB).roundToInt().coerceIn(srcCutTop + 4, bh - 4)

    val dstTopH = screenRect.top.roundToInt().coerceIn(0, ch)
    val dstBotY = screenRect.bottom.roundToInt().coerceIn(dstTopH, ch)
    val dstBotH = (ch - dstBotY).coerceAtLeast(0)
    val dstLeftW = screenRect.left.roundToInt().coerceIn(0, cw)
    val dstRightX = screenRect.right.roundToInt().coerceIn(dstLeftW, cw)
    val dstRightW = (cw - dstRightX).coerceAtLeast(0)
    val midDstW = (dstRightX - dstLeftW).coerceAtLeast(0)
    val midSrcW = (srcCutRight - srcCutLeft).coerceAtLeast(1)
    val midDstH = (dstBotY - dstTopH).coerceAtLeast(0)
    val midSrcH = (srcCutBot - srcCutTop).coerceAtLeast(1)

    drawRect(color = Color(0xFF06080E), size = Size(cw.toFloat(), ch.toFloat()))
    if (dstLeftW > 0 && dstTopH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset.Zero, IntSize(srcCutLeft, srcCutTop), androidx.compose.ui.unit.IntOffset.Zero, IntSize(dstLeftW, dstTopH))
    }
    if (midDstW > 0 && dstTopH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(srcCutLeft, 0), IntSize(midSrcW, srcCutTop), androidx.compose.ui.unit.IntOffset(dstLeftW, 0), IntSize(midDstW, dstTopH))
    }
    if (dstRightW > 0 && dstTopH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(srcCutRight, 0), IntSize((bw - srcCutRight).coerceAtLeast(1), srcCutTop), androidx.compose.ui.unit.IntOffset(dstRightX, 0), IntSize(dstRightW, dstTopH))
    }
    if (midDstH > 0 && dstLeftW > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(0, srcCutTop), IntSize(srcCutLeft, midSrcH), androidx.compose.ui.unit.IntOffset(0, dstTopH), IntSize(dstLeftW, midDstH))
    }
    if (midDstH > 0 && dstRightW > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(srcCutRight, srcCutTop), IntSize((bw - srcCutRight).coerceAtLeast(1), midSrcH), androidx.compose.ui.unit.IntOffset(dstRightX, dstTopH), IntSize(dstRightW, midDstH))
    }
    if (dstLeftW > 0 && dstBotH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(0, srcCutBot), IntSize(srcCutLeft, (bh - srcCutBot).coerceAtLeast(1)), androidx.compose.ui.unit.IntOffset(0, dstBotY), IntSize(dstLeftW, dstBotH))
    }
    if (midDstW > 0 && dstBotH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(srcCutLeft, srcCutBot), IntSize(midSrcW, (bh - srcCutBot).coerceAtLeast(1)), androidx.compose.ui.unit.IntOffset(dstLeftW, dstBotY), IntSize(midDstW, dstBotH))
    }
    if (dstRightW > 0 && dstBotH > 0) {
        drawImage(bmp, androidx.compose.ui.unit.IntOffset(srcCutRight, srcCutBot), IntSize((bw - srcCutRight).coerceAtLeast(1), (bh - srcCutBot).coerceAtLeast(1)), androidx.compose.ui.unit.IntOffset(dstRightX, dstBotY), IntSize(dstRightW, dstBotH))
    }
}

