package com.stormsnes.emulator.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.stormsnes.emulator.R
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.update.UpdateContentProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

object RomSaveFileManager {
    private const val MAX_SAVE_BYTES = 2 * 1024 * 1024 // 2 MB max (SNES SRAM / BS-X MPAK max)

    enum class ImportResult {
        SUCCESS,
        INVALID_FILE,
        FAILED,
    }

    fun getSaveFile(context: Context, rom: RomEntry): File =
        RomRepository.getSramFile(context, rom)

    fun hasSaveFile(context: Context, rom: RomEntry): Boolean {
        val file = getSaveFile(context, rom)
        return file.isFile && file.length() > 0L
    }

    fun shareSaveFile(context: Context, rom: RomEntry): Boolean {
        val src = getSaveFile(context, rom)
        if (!src.isFile || src.length() <= 0L) {
            Toast.makeText(context, context.getString(R.string.rom_save_file_missing), Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            val shareDir = File(context.cacheDir, "shared_saves").apply { mkdirs() }
            val safeBase = rom.cleanTitleBeforeYear
                .replace(Regex("""[^\w\-. ]+"""), "_")
                .trim()
                .ifBlank { RomRepository.getRomStorageKey(rom) }
            val outFile = File(shareDir, "$safeBase.sav")
            src.copyTo(outFile, overwrite = true)

            val uri = UpdateContentProvider.getUpdateFileUri(context, outFile)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, outFile.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                sendIntent,
                context.getString(R.string.rom_save_file_share_chooser),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrElse {
            Toast.makeText(context, context.getString(R.string.rom_save_file_share_failed), Toast.LENGTH_SHORT).show()
            false
        }
    }

    suspend fun validateAndImportSaveFile(
        context: Context,
        rom: RomEntry,
        sourceUri: Uri,
    ): ImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (total <= MAX_SAVE_BYTES) {
                    val toRead = minOf(chunk.size, MAX_SAVE_BYTES + 1 - total)
                    val read = input.read(chunk, 0, toRead)
                    if (read <= 0) break
                    out.write(chunk, 0, read)
                    total += read
                }
                out.toByteArray()
            } ?: return@withContext ImportResult.FAILED

            if (bytes.isEmpty() || bytes.size > MAX_SAVE_BYTES) {
                return@withContext ImportResult.INVALID_FILE
            }

            val dest = getSaveFile(context, rom)
            if (!StormAtomicFile.writeBytesAtomic(dest, bytes)) {
                return@withContext ImportResult.FAILED
            }
            ImportResult.SUCCESS
        }.getOrElse {
            ImportResult.FAILED
        }
    }
}
