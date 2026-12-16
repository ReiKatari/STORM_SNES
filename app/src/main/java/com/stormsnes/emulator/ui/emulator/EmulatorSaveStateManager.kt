package com.stormsnes.emulator.ui.emulator

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.stormsnes.emulator.R
import com.stormsnes.emulator.data.RomRepository
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.data.StormAtomicFile
import com.stormsnes.emulator.model.RomEntry
import ru.stormgames.snes.NativeCore
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.withLock

/**
 * Manages save/load/delete state slots, RA progress snapshots (cleaning .raprog on delete),
 * live pause thumbnails, screenshots, soft patching, Sufami Slot B URIs, and SRAM flushes/reloads.
 */
internal class EmulatorSaveStateManager(
    private val context: Context,
    private val controller: EmulatorController,
) {
    val rewindFramesState = mutableIntStateOf(0)
    val livePauseFrameState = mutableStateOf<Bitmap?>(null)

    private var reusablePauseBitmap: Bitmap? = null
    private var reusablePausePixels: IntArray? = null
    @Volatile private var cachedSlotBUri: String = ""
    @Volatile private var cachedSlotBFile: String = ""

    fun saveStateSlot(slot: Int) {
        val rom = controller.romEntry ?: return
        val file = RomRepository.getStateFile(context, rom, slot)
        val thumbFile = RomRepository.getStateThumbFile(context, rom, slot)
        controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h == 0L) return
            if (NativeCore.nativeSaveStateFile(h, file.absolutePath) == 0) {
                val progFile = File("${file.absolutePath}.raprog")
                if (controller.raBridge.raSessionState.value != null) {
                    val progBytes = NativeCore.raSerializeProgress(h)
                    if (progBytes != null && progBytes.isNotEmpty()) {
                        StormAtomicFile.writeBytesWithCrc32(progFile, progBytes)
                    } else if (progFile.exists()) {
                        progFile.delete()
                    }
                }
                captureFrameIntoBitmap(h)?.let { bmp ->
                    StormAtomicFile.writeAtomic(thumbFile) { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                    bmp.recycle()
                }
                controller.showToast(
                    if (slot == 0) context.getString(R.string.toast_quicksave_ok)
                    else context.getString(R.string.toast_slot_saved_fmt, slot),
                )
            }
        }
    }

    fun loadStateSlot(slot: Int) {
        if (controller.raBridge.raHardcoreActive.get()) {
            controller.showToast(context.getString(R.string.ra_hardcore_blocked_load_state))
            return
        }
        val rom = controller.romEntry ?: return
        val file = RomRepository.getStateFile(context, rom, slot)
        if (!file.exists()) {
            controller.showToast(context.getString(R.string.toast_slot_empty_fmt, slot))
            return
        }
        controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h == 0L) return
            val rc = NativeCore.nativeLoadStateFile(h, file.absolutePath)
            if (rc == NativeCore.STORM_ERR_HARDCORE_BLOCKED) {
                controller.showToast(context.getString(R.string.ra_hardcore_blocked_load_state))
            } else if (rc == 0) {
                val progFile = File("${file.absolutePath}.raprog")
                if (progFile.exists() && controller.raBridge.raSessionState.value != null) {
                    runCatching {
                        val bytes = StormAtomicFile.readBytesVerifyCrc32(progFile)
                        if (bytes != null && bytes.isNotEmpty()) NativeCore.raDeserializeProgress(h, bytes)
                    }
                }
                controller.surfaceHost.requestVideoRender()
                controller.showToast(
                    if (slot == 0) context.getString(R.string.toast_quickload_ok)
                    else context.getString(R.string.toast_slot_loaded_fmt, slot),
                )
            }
        }
    }

    fun deleteStateSlot(slot: Int) {
        val rom = controller.romEntry ?: return
        val file = RomRepository.getStateFile(context, rom, slot)
        val thumbFile = RomRepository.getStateThumbFile(context, rom, slot)
        val progFile = File("${file.absolutePath}.raprog")
        runCatching { if (file.exists()) file.delete() }
        runCatching { if (thumbFile.exists()) thumbFile.delete() }
        runCatching { if (progFile.exists()) progFile.delete() }
    }

    fun captureLiveFrameBitmap(): Bitmap? {
        return controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h == 0L) return@withLock null
            val wh = IntArray(2)
            NativeCore.nativeGetVideoInfo(h, wh)
            val w = wh[0].coerceAtLeast(160)
            val height = wh[1].coerceAtLeast(144)
            val needed = w * height
            val px = reusablePausePixels?.takeIf { it.size == needed } ?: IntArray(needed).also { reusablePausePixels = it }
            if (NativeCore.nativeCopyFrame(h, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) != 0) return@withLock null
            convertRgbaToArgb(px, needed)
            runCatching {
                val existing = reusablePauseBitmap
                val bmp = if (existing != null && !existing.isRecycled && existing.width == w && existing.height == height) {
                    existing
                } else {
                    existing?.let { if (!it.isRecycled) it.recycle() }
                    Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888).also { reusablePauseBitmap = it }
                }
                bmp.setPixels(px, 0, w, 0, 0, w, height)
                bmp
            }.getOrNull()
        }
    }

    fun captureScreenshot() {
        val rom = controller.romEntry ?: return
        controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h == 0L) return
            val bmp = captureFrameIntoBitmap(h) ?: return
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "STORM_SNES").apply { mkdirs() }
            val safeTitle = rom.displayTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "shot" }
            val outFile = File(dir, "${safeTitle}_${System.currentTimeMillis()}.png")
            val saved = StormAtomicFile.writeAtomic(outFile) { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            controller.showToast(
                if (saved) context.getString(R.string.toast_screenshot_saved_fmt, outFile.name)
                else context.getString(R.string.toast_screenshot_fail),
            )
        }
    }

    fun applySoftPatchFromUri(uri: Uri, keepOverlayBitmap: Boolean = false) {
        if (controller.raBridge.raHardcoreActive.get()) {
            controller.showToast(context.getString(R.string.ra_hardcore_blocked_patch))
            return
        }
        val cachePatch = File(context.cacheDir, "active_soft_patch_${System.currentTimeMillis()}.patch")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cachePatch).use { output -> input.copyTo(output) }
            }
            cachePatch.exists() && cachePatch.length() > 4L
        }.getOrDefault(false)
        if (!copied) {
            cachePatch.delete()
            controller.showToast(context.getString(R.string.toast_patch_read_fail))
            return
        }
        val rc = controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h == 0L) -1 else NativeCore.nativeApplyPatchFile(h, cachePatch.absolutePath)
        }
        cachePatch.delete()
        if (rc == 0) {
            controller.setPaused(false, keepOverlayBitmap)
            controller.showToast(context.getString(R.string.toast_patch_applied))
        } else {
            controller.showToast(context.getString(R.string.toast_patch_incompatible))
        }
    }

    fun resolvePathOrMaterializeSync(rawPathOrUri: String): String {
        if (rawPathOrUri.isBlank()) return ""
        if (!rawPathOrUri.startsWith("content://")) return rawPathOrUri
        if (rawPathOrUri == cachedSlotBUri && cachedSlotBFile.isNotBlank() && File(cachedSlotBFile).isFile) {
            return cachedSlotBFile
        }
        val dst = File(File(context.cacheDir, "sufami_slot_b").apply { mkdirs() }, "slot_b.st")
        val ok = runCatching {
            context.contentResolver.openInputStream(Uri.parse(rawPathOrUri))?.use { input ->
                FileOutputStream(dst).use { output -> input.copyTo(output) }
            }
            dst.isFile && dst.length() > 0L
        }.getOrDefault(false)
        return if (ok) {
            cachedSlotBUri = rawPathOrUri
            cachedSlotBFile = dst.absolutePath
            dst.absolutePath
        } else ""
    }

    fun loadSramLocked(h: Long, rom: RomEntry) {
        val sramFile = RomRepository.getSramFile(context, rom)
        if (sramFile.exists() && sramFile.length() > 0L) {
            NativeCore.nativeLoadSramFile(h, sramFile.absolutePath)
        }
    }

    fun loadSramAndPatchLocked(h: Long, rom: RomEntry, patchFile: File?) {
        if (patchFile != null) NativeCore.nativeApplyPatchFile(h, patchFile.absolutePath)
        loadSramLocked(h, rom)
    }

    suspend fun materializeRomToCache(rom: RomEntry): File? = RomRepository.materializeRomToCache(context, rom)

    suspend fun materializePatchToCache(rom: RomEntry): File? = rom.softPatchUri.takeIf { it.isNotBlank() }?.let {
        RomRepository.materializeUriToCache(context, Uri.parse(it), "patches")
    }

    fun flushSramIfDirty() {
        val rom = controller.romEntry ?: return
        controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h != 0L && NativeCore.nativeIsSramDirty(h)) {
                NativeCore.nativeSaveSramFile(h, RomRepository.getSramFile(context, rom).absolutePath)
            }
        }
    }

    fun flushSram() {
        val rom = controller.romEntry ?: return
        controller.coreLock.withLock {
            val h = controller.nativeHandle
            if (h != 0L) {
                NativeCore.nativeSaveSramFile(h, RomRepository.getSramFile(context, rom).absolutePath)
            }
        }
        val startMs = controller.sessionStartMs
        if (startMs > 0L) {
            val nowMs = System.currentTimeMillis()
            val deltaSec = ((nowMs - startMs) / 1000L).coerceAtLeast(0L)
            controller.sessionStartMs = nowMs
            val list = SnesPrefs.getCachedRoms().map {
                if (it.uriString == rom.uriString) {
                    it.copy(lastPlayedEpochMs = nowMs, totalPlaySeconds = it.totalPlaySeconds + deltaSec)
                } else it
            }
            SnesPrefs.saveCachedRoms(list)
        }
    }

    fun recycle() {
        livePauseFrameState.value = null
        reusablePauseBitmap?.let { if (!it.isRecycled) it.recycle() }
        reusablePauseBitmap = null
        reusablePausePixels = null
    }

    private fun captureFrameIntoBitmap(h: Long): Bitmap? {
        val wh = IntArray(2)
        NativeCore.nativeGetVideoInfo(h, wh)
        val w = wh[0].coerceAtLeast(160)
        val height = wh[1].coerceAtLeast(144)
        val px = IntArray(w * height)
        if (NativeCore.nativeCopyFrame(h, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) != 0) return null
        convertRgbaToArgb(px, px.size)
        return Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, height)
        }
    }

    private fun convertRgbaToArgb(px: IntArray, count: Int) {
        for (i in 0 until count) {
            val v = px[i]
            val r = v and 0xFF
            val g = (v ushr 8) and 0xFF
            val b = (v ushr 16) and 0xFF
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}
