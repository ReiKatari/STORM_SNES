package com.stormsnes.emulator.ui.emulator.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.SystemOverlayProfile
import com.stormsnes.emulator.ui.emulator.overlay.BezelCutoutSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import com.stormsnes.emulator.data.StormUserStorage

enum class SystemBezelStyle(
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
) {
    NONE("none", R.string.bezel_style_none, R.string.bezel_style_none_desc),
    HARDWARE_ART("hardware_art", R.string.bezel_style_hardware_art, R.string.bezel_style_hardware_art_desc),
    CLASSIC_CARTRIDGE("classic_cartridge", R.string.bezel_style_cartridge, R.string.bezel_style_cartridge_desc),
    SUPER_BORDER("super_border", R.string.bezel_style_super_border, R.string.bezel_style_super_border_desc),
    CYBER_ARCADE("cyber_arcade", R.string.bezel_style_cyber_arcade, R.string.bezel_style_cyber_arcade_desc),
    MUSEUM_DARK("museum_dark", R.string.bezel_style_museum_dark, R.string.bezel_style_museum_dark_desc),
    RETRO_MAGAZINE("retro_magazine", R.string.bezel_style_retro_magazine, R.string.bezel_style_retro_magazine_desc),
    CUSTOM("custom", R.string.bezel_style_custom, R.string.bezel_style_custom_desc);

    companion object {
        fun fromKey(key: String?): SystemBezelStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

object BezelRepository {
    data class BezelManifestEntry(
        val id: String,
        val assetFile: String,
        val portraitAssetFile: String,
        val cutout: BezelCutoutSpec,
    )

    fun bezelsDir(context: Context): File = StormUserStorage.resolveSubdir(context, "bezels")

    private val studioCache = object : LruCache<String, ImageBitmap>(14 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val customCache = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    @Volatile
    private var manifestCache: Map<String, BezelManifestEntry>? = null

    private val platformManifestCache = ConcurrentHashMap<String, Map<String, BezelManifestEntry>>()

    private fun parseManifestAsset(context: Context, assetPath: String): Map<String, BezelManifestEntry> =
        runCatching {
            val raw = context.assets.open(assetPath).bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val arr = root.optJSONArray("bezels") ?: return@runCatching emptyMap()
            val map = LinkedHashMap<String, BezelManifestEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val entry = BezelManifestEntry(
                    id = id,
                    assetFile = obj.optString("assetFile", "${id}.webp"),
                    portraitAssetFile = obj.optString("portraitAssetFile", "${id}_portrait.webp"),
                    cutout = BezelCutoutSpec(
                        left = obj.optDouble("cutoutLeft", 0.1589).toFloat().coerceIn(0.02f, 0.45f),
                        top = obj.optDouble("cutoutTop", 0.0454).toFloat().coerceIn(0.0f, 0.30f),
                        right = obj.optDouble("cutoutRight", 0.8411).toFloat().coerceIn(0.55f, 0.98f),
                        bottom = obj.optDouble("cutoutBottom", 0.9546).toFloat().coerceIn(0.70f, 1.0f),
                        portraitLeft = obj.optDouble("portraitCutoutLeft", 0.0602).toFloat().coerceIn(0.01f, 0.30f),
                        portraitTop = obj.optDouble("portraitCutoutTop", 0.1917).toFloat().coerceIn(0.02f, 0.45f),
                        portraitRight = obj.optDouble("portraitCutoutRight", 0.9398).toFloat().coerceIn(0.70f, 0.99f),
                        portraitBottom = obj.optDouble("portraitCutoutBottom", 0.4883).toFloat().coerceIn(0.35f, 0.85f),
                    ),
                )
                map[id.lowercase()] = entry
            }
            map.toMap()
        }.getOrDefault(emptyMap())

    fun getManifestMap(context: Context, system: ConsoleSystem? = null): Map<String, BezelManifestEntry> {
        val base = manifestCache ?: synchronized(this) {
            manifestCache ?: parseManifestAsset(context, "bezels/bezel_manifest.json").also { manifestCache = it }
        }
        if (system == null) return base
        val sysKey = system.name.lowercase()
        val perPlat = platformManifestCache.getOrPut(sysKey) {
            parseManifestAsset(context, "bezels/$sysKey/bezel_manifest.json")
        }
        return if (perPlat.isEmpty()) base else base + perPlat
    }

    fun getCutoutSpec(context: Context, styleKey: String, system: ConsoleSystem? = null): BezelCutoutSpec? {
        if (styleKey.isBlank() || styleKey == "none" || styleKey == "custom") return null
        return getManifestMap(context, system)[styleKey.lowercase()]?.cutout
    }

    fun loadStudioBezelBitmap(
        context: Context,
        styleKey: String,
        isPortrait: Boolean,
        maxW: Int,
        maxH: Int,
        system: ConsoleSystem = ConsoleSystem.SNES,
    ): ImageBitmap? {
        if (styleKey.isBlank() || styleKey == "none" || styleKey == "custom") return null
        val systemKey = system.name.lowercase()
        val entry = getManifestMap(context, system)[styleKey.lowercase()]
        val suffix = if (isPortrait) "_portrait.webp" else ".webp"
        val cacheKey = "${systemKey}_${styleKey}${suffix}_${maxW.coerceAtLeast(64)}x${maxH.coerceAtLeast(64)}"
        studioCache.get(cacheKey)?.let { return it }

        val candidates = if (isPortrait) {
            listOfNotNull(
                "bezels/${systemKey}/${styleKey}${suffix}",
                "bezels/${systemKey}/${styleKey}.webp",
                entry?.portraitAssetFile?.let { "bezels/${systemKey}/$it" },
                entry?.portraitAssetFile?.let { "bezels/$it" },
                "bezels/${styleKey}${suffix}",
                entry?.assetFile?.let { "bezels/$it" },
                "bezels/${styleKey}.webp",
            ).distinct()
        } else {
            listOfNotNull(
                "bezels/${systemKey}/${styleKey}${suffix}",
                entry?.assetFile?.let { "bezels/${systemKey}/$it" },
                entry?.assetFile?.let { "bezels/$it" },
                "bezels/${styleKey}${suffix}",
            ).distinct()
        }
        for (rel in candidates) {
            val bmp = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(rel).use { BitmapFactory.decodeStream(it, null, bounds) }
                val targetMax = maxOf(maxW, maxH).coerceIn(256, 2400)
                var sample = 1
                while ((bounds.outWidth / sample) > targetMax || (bounds.outHeight / sample) > targetMax) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.assets.open(rel).use { BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
            }.getOrNull()
            if (bmp != null) {
                studioCache.put(cacheKey, bmp)
                return bmp
            }
        }
        return null
    }

    suspend fun importCustomBezel(
        context: Context,
        uri: Uri,
        system: ConsoleSystem,
    ): String? = withContext(Dispatchers.IO) {
        val dst = File(bezelsDir(context), "custom_${system.name.lowercase()}.png")
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
            FileOutputStream(dst).use { it.write(bytes) }
            customCache.evictAll()
            dst.absolutePath
        }.getOrNull()
    }

    fun loadScaledBitmap(path: String, maxW: Int, maxH: Int): ImageBitmap? {
        if (path.isBlank()) return null
        val f = File(path)
        if (!f.isFile) return null
        val key = "${f.absolutePath}_${f.lastModified()}_${maxW.coerceAtLeast(64)}x${maxH.coerceAtLeast(64)}"
        customCache.get(key)?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            val targetMax = maxOf(maxW, maxH).coerceIn(256, 2048)
            var sample = 1
            while ((bounds.outWidth / sample) > targetMax || (bounds.outHeight / sample) > targetMax) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()?.also { customCache.put(key, it) }
        }.getOrNull()
    }
}

@Composable
fun ConsoleBezelOverlayView(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    screenRect: Rect,
    modifier: Modifier = Modifier,
) {
    val style = SystemBezelStyle.fromKey(profile.bezelStyle)
    if (style == SystemBezelStyle.NONE) return
    val context = LocalContext.current
    val dimFactor = (profile.bezelDimmingPercent.coerceIn(30, 100) / 100f)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wInt = constraints.maxWidth
        val hInt = constraints.maxHeight
        if (wInt <= 1 || hInt <= 1) return@BoxWithConstraints

        val isPortraitLayout = hInt > wInt
        val studioLoadResult by produceState<Pair<ImageBitmap?, BezelCutoutSpec?>?>(
            initialValue = null,
            system,
            style,
            isPortraitLayout,
            profile.customBezelPath,
            wInt,
            hInt,
        ) {
            value = withContext(Dispatchers.IO) {
                val bmp = if (style == SystemBezelStyle.CUSTOM) {
                    BezelRepository.loadScaledBitmap(profile.customBezelPath, wInt, hInt)
                        ?: BezelRepository.loadStudioBezelBitmap(context, SystemBezelStyle.HARDWARE_ART.key, isPortraitLayout, wInt, hInt, system)
                } else {
                    BezelRepository.loadStudioBezelBitmap(context, style.key, isPortraitLayout, wInt, hInt, system)
                }
                val cutout = if (style == SystemBezelStyle.CUSTOM) {
                    if (profile.customBezelPath.isNotBlank()) null else BezelRepository.getCutoutSpec(context, SystemBezelStyle.HARDWARE_ART.key, system)
                } else {
                    BezelRepository.getCutoutSpec(context, style.key, system)
                }
                bmp to cutout
            }
        }
        val loadReady = studioLoadResult != null
        val studioBmp = studioLoadResult?.first
        val manifestCutout = studioLoadResult?.second

        var cachedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var renderedW by remember { mutableIntStateOf(0) }
        var renderedH by remember { mutableIntStateOf(0) }

        LaunchedEffect(wInt, hInt, system, style, loadReady, studioBmp, manifestCutout, screenRect) {
            if (!loadReady) return@LaunchedEffect
            if (renderedW != 0 && (renderedW != wInt || renderedH != hInt)) {
                delay(45L)
            }
            val built = withContext(Dispatchers.Default) {
                val imageBitmap = ImageBitmap(wInt, hInt, ImageBitmapConfig.Argb8888)
                val offscreenCanvas = ComposeCanvas(imageBitmap)
                CanvasDrawScope().draw(
                    density = density,
                    layoutDirection = layoutDirection,
                    canvas = offscreenCanvas,
                    size = Size(wInt.toFloat(), hInt.toFloat()),
                ) {
                    val holePath = Path().apply {
                        addRoundRect(RoundRect(rect = screenRect, cornerRadius = CornerRadius(6f, 6f)))
                    }
                    clipPath(holePath, clipOp = ClipOp.Difference) {
                        if (studioBmp != null) {
                            drawStudioImageBezelFrame(studioBmp, wInt, hInt, screenRect, 1f, manifestCutout)
                        } else {
                            val effectiveStyle = if (style == SystemBezelStyle.CUSTOM) SystemBezelStyle.HARDWARE_ART else style
                            drawProceduralBezelArtwork(size.width, size.height, screenRect, system, effectiveStyle, 1f)
                        }
                    }
                    drawBezelInnerFrame(screenRect, bezelThemeFor(system), 1f)
                }
                imageBitmap.prepareToDraw()
                imageBitmap
            }
            cachedBitmap = built
            renderedW = wInt
            renderedH = hInt
        }

        val activeBmp = cachedBitmap
        if (activeBmp != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dw = size.width.roundToInt().coerceAtLeast(1)
                val dh = size.height.roundToInt().coerceAtLeast(1)
                if (activeBmp.width == dw && activeBmp.height == dh) {
                    drawImage(activeBmp, alpha = dimFactor)
                } else {
                    drawImage(activeBmp, dstSize = IntSize(dw, dh), alpha = dimFactor)
                }
            }
        }
    }
}
