package com.stormsnes.emulator.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.Os
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import com.stormsnes.emulator.R
import com.stormsnes.emulator.StormSnesApplication
import com.stormsnes.emulator.model.ConsoleSystem
import com.stormsnes.emulator.model.RomEntry
import com.stormsnes.emulator.sgw.SgwDirectPlayManager
import com.stormsnes.emulator.utils.RemovableStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import ru.stormgames.snes.NativeCore
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object RomRepository {
    private const val ACTIVE_ROMS_MAX_BYTES = 512L * 1024L * 1024L
    private const val ARCHIVE_META_FILE = ".storm_archive_meta"
    private const val MAX_SNES_ROM_BYTES = 32 * 1024 * 1024

    private val storageKeyCache = ConcurrentHashMap<String, String>()
    private val archiveSizeFingerprints = ConcurrentHashMap<String, Long>()
    @Volatile private var archiveFpLoaded = false

    private fun ensureArchiveFingerprintsLoaded(context: Context) {
        if (archiveFpLoaded) return
        synchronized(archiveSizeFingerprints) {
            if (archiveFpLoaded) return
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences("storm_snes_archive_fp", Context.MODE_PRIVATE)
                for ((k, v) in prefs.all) {
                    if (v is Long) archiveSizeFingerprints[k] = v
                }
            }
            archiveFpLoaded = true
        }
    }

    private fun saveArchiveFingerprint(context: Context, uriStr: String, fp: Long) {
        archiveSizeFingerprints[uriStr] = fp
        runCatching {
            context.applicationContext
                .getSharedPreferences("storm_snes_archive_fp", Context.MODE_PRIVATE)
                .edit()
                .putLong(uriStr, fp)
                .apply()
        }
    }

    // .msu and .pcm are MSU-1 companion data/audio files, NEVER standalone ROM entries
    private val ROM_EXTENSIONS = setOf("sfc", "smc", "swc", "fig", "mgd", "bs", "st")
    private val ARCHIVE_EXTENSIONS = setOf("zip", "7z", "rar")
    private val AUTO_DISCOVERY_SUBDIRS = listOf(
        "CONSOLES/Super Nintendo Entertainment System",
        "CONSOLES/Nintendo Super Famicom",
        "CONSOLES/Nintendo Satellaview",
        "CONSOLES/Bandai Sufami Turbo",
        "CONSOLES/Nintendo Super System",
        "CONSOLES/Super Nintendo Entertainment System (MSU-1)",
        "CONSOLES/SNES MSU-1",
        "SNES",
        "Super Famicom",
    )
    private val VALID_PLATFORMS = setOf(
        NativeCore.PLATFORM_SNES,
        NativeCore.PLATFORM_SFC,
        NativeCore.PLATFORM_SATELLAVIEW,
        NativeCore.PLATFORM_SUFAMI_TURBO,
        NativeCore.PLATFORM_NSS,
        NativeCore.PLATFORM_MSU1,
    )

    fun getDefaultFallbackRomsDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "roms").apply { mkdirs() }

    fun hasLocalFallbackRoms(context: Context): Boolean {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "roms")
        if (!dir.isDirectory) return false
        return dir.listFiles()?.any { f ->
            f.isFile && f.extension.lowercase() in (ROM_EXTENSIONS + ARCHIVE_EXTENSIONS)
        } == true
    }

    fun getAutoDiscoveredDirs(): List<File> {
        val gamesRoots = buildList {
            add(File("/storage/emulated/0/GAMES"))
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { ext ->
                add(File(ext, "GAMES"))
            }
        }.distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

        val out = mutableListOf<File>()
        val seenPaths = HashSet<String>()
        for (root in gamesRoots) {
            if (!root.isDirectory || !root.canRead()) continue
            for (rel in AUTO_DISCOVERY_SUBDIRS) {
                val dir = File(root, rel)
                if (dir.isDirectory && dir.canRead()) {
                    val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (seenPaths.add(key)) {
                        out.add(dir)
                    }
                }
            }
        }
        return out
    }

    fun hasAnyScanSource(context: Context): Boolean =
        SnesPrefs.getRomFolders().isNotEmpty() ||
            hasLocalFallbackRoms(context) ||
            getAutoDiscoveredDirs().isNotEmpty()

    private fun extractVolumePrefix(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme == "file") {
            return uri.path
        }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val treeOrDoc = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                ?: runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                ?: return null
            return treeOrDoc.substringBefore(':')
        }
        return uri.authority
    }

    internal fun belongsToUnreachableFolder(entryUriStr: String, unreachableFolders: List<String>): Boolean {
        for (folderStr in unreachableFolders) {
            if (folderStr.isBlank()) continue
            if (entryUriStr.startsWith("file:", ignoreCase = true) && folderStr.startsWith("file:", ignoreCase = true)) {
                val ePath = runCatching { File(java.net.URI(entryUriStr)).path }.getOrElse { entryUriStr.removePrefix("file://") }
                val fPath = runCatching { File(java.net.URI(folderStr)).path }.getOrElse { folderStr.removePrefix("file://") }
                val eNorm = ePath.replace('\\', '/')
                val fNorm = fPath.replace('\\', '/').trimEnd('/')
                if (eNorm == fNorm || eNorm.startsWith("$fNorm/")) return true
                continue
            }
            if (entryUriStr.startsWith("content://", ignoreCase = true) && folderStr.startsWith("content://", ignoreCase = true)) {
                if (entryUriStr.startsWith(folderStr)) return true
            }
        }
        val entryUri = runCatching { Uri.parse(entryUriStr) }.getOrNull() ?: return false
        for (folderStr in unreachableFolders) {
            val folderUri = runCatching { Uri.parse(folderStr) }.getOrNull() ?: continue
            if (entryUri.scheme == "file" && folderUri.scheme == "file") {
                val ePath = entryUri.path ?: continue
                val fPath = folderUri.path ?: continue
                if (ePath.startsWith(fPath.trimEnd('/') + "/") || ePath == fPath) return true
            } else if (entryUri.scheme == "content" && folderUri.scheme == "content") {
                if (entryUriStr.startsWith(folderStr)) return true
                if (entryUri.authority == folderUri.authority) {
                    val fTreeId = runCatching { DocumentsContract.getTreeDocumentId(folderUri) }.getOrNull()
                    val eDocId = runCatching { DocumentsContract.getDocumentId(entryUri) }.getOrNull()
                    if (fTreeId != null && eDocId != null) {
                        val fPrefix = fTreeId.trimEnd('/', ':')
                        if (eDocId == fTreeId || eDocId.startsWith("$fPrefix/") || eDocId.startsWith("$fPrefix:")) {
                            return true
                        }
                    } else {
                        val fVol = extractVolumePrefix(folderStr)
                        val eVol = extractVolumePrefix(entryUriStr)
                        if (fVol != null && eVol != null && fVol.equals(eVol, ignoreCase = true)) {
                            return true
                        }
                    }
                }
            }
        }
        return false
    }

    suspend fun scanFolders(context: Context, forceRescan: Boolean = false): List<RomEntry> = withContext(Dispatchers.IO) {
        val existingCached = SnesPrefs.getCachedRoms()
        val existingByUri = existingCached.associateBy { it.uriString }
        val existingByStorageKey = existingCached.associateBy { getRomStorageKey(it) }
        val result = mutableListOf<RomEntry>()
        val folders = SnesPrefs.getRomFolders()
        val scannedLocalDirKeys = HashSet<String>()
        val unreachableFolders = ArrayList<String>()

        for (folderStr in folders) {
            val treeUri = runCatching { Uri.parse(folderStr) }.getOrNull()
            if (treeUri == null) {
                unreachableFolders.add(folderStr)
                continue
            }
            if (treeUri.scheme == "file") {
                val dir = treeUri.path?.let { File(it) }
                if (dir != null && dir.isDirectory && dir.canRead()) {
                    val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (scannedLocalDirKeys.add(canonical)) {
                        scanLocalDir(context, dir, existingByUri, existingByStorageKey, result, depth = 0, forceRescan = forceRescan)
                    }
                } else {
                    unreachableFolders.add(folderStr)
                }
                continue
            }
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            if (rootDoc == null || !rootDoc.exists() || !rootDoc.isDirectory) {
                unreachableFolders.add(folderStr)
                continue
            }
            scanDocumentDir(
                context = context,
                dir = rootDoc,
                existingByUri = existingByUri,
                existingByStorageKey = existingByStorageKey,
                out = result,
                depth = 0,
                forceRescan = forceRescan,
            )
        }

        val fallbackDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "roms")
        if (fallbackDir.isDirectory && fallbackDir.canRead()) {
            val canonical = runCatching { fallbackDir.canonicalPath }.getOrDefault(fallbackDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, fallbackDir, existingByUri, existingByStorageKey, result, depth = 0, forceRescan = forceRescan)
            }
        }

        for (autoDir in getAutoDiscoveredDirs()) {
            val canonical = runCatching { autoDir.canonicalPath }.getOrDefault(autoDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, autoDir, existingByUri, existingByStorageKey, result, depth = 0, forceRescan = forceRescan)
            }
        }

        // Preserve cached ROMs (with favorites, play stats, soft patches) from temporarily unreachable SAF/OTG folders
        if (unreachableFolders.isNotEmpty()) {
            val alreadyScannedUris = result.mapTo(HashSet(result.size)) { it.uriString }
            for (cached in existingCached) {
                if (cached.uriString !in alreadyScannedUris && belongsToUnreachableFolder(cached.uriString, unreachableFolders)) {
                    result.add(cached)
                }
            }
        }

        val seenUris = HashSet<String>(result.size)
        val seenPhysicalKeys = HashSet<String>(result.size)
        val dedupedByPath = ArrayList<RomEntry>(result.size)
        // Prefer uncompressed files over archives when deduplicating physical/MD5 duplicates
        val sortedCandidates = result.sortedBy { entry ->
            val ext = entry.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext in ARCHIVE_EXTENSIONS) 1 else 0
        }
        val seenContentKeys = HashSet<String>(result.size)
        for (entry in sortedCandidates) {
            if (!seenUris.add(entry.uriString)) continue
            val physicalKey = resolvePhysicalPathKey(context, entry.uriString)
            if (physicalKey != null && !seenPhysicalKeys.add(physicalKey)) continue
            if (entry.md5.isNotBlank()) {
                val contentKey = "${entry.md5.lowercase(Locale.ROOT)}_${entry.consoleSystem.linkedGroup}"
                if (!seenContentKeys.add(contentKey)) continue
            }
            dedupedByPath.add(entry)
        }

        val finalSorted = dedupedByPath.sortedBy { it.displayTitle.lowercase(Locale.ROOT) }
        SnesPrefs.saveCachedRoms(finalSorted)
        finalSorted
    }

    private fun resolvePhysicalFile(context: Context, uri: Uri): File? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it) }
        }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            val colonIdx = docId.indexOf(':')
            if (colonIdx > 0) {
                val volumeId = docId.substring(0, colonIdx)
                val rel = docId.substring(colonIdx + 1).trimStart('/')
                val rootPath = if (volumeId.equals("primary", ignoreCase = true)) {
                    Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0"
                } else {
                    RemovableStorageHelper.getRemovableStoragePath(context, volumeId)
                }
                if (!rootPath.isNullOrBlank()) {
                    return if (rel.isEmpty()) File(rootPath) else File(rootPath, rel)
                }
            }
        }
        return null
    }

    private fun resolvePhysicalPathKey(context: Context, uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val f = resolvePhysicalFile(context, uri) ?: return null
        return runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
    }

    private fun hasMsu1CompanionsInSet(fileName: String, siblingLowerNames: Set<String>): Boolean {
        val stem = fileName.substringBeforeLast('.').lowercase(Locale.ROOT)
        if (stem.isBlank() || siblingLowerNames.isEmpty()) return false
        return "$stem.msu" in siblingLowerNames ||
            "msu1.rom" in siblingLowerNames ||
            "$stem.msu1" in siblingLowerNames
    }

    private fun normalizeMsu1Tagging(
        entry: RomEntry,
        hasRealCompanions: Boolean,
        folderHintPath: String = "",
    ): RomEntry {
        val inMsuFolder = folderHintPath.contains("msu-1", ignoreCase = true) ||
            folderHintPath.contains("msu1", ignoreCase = true)
        val allowMsu1 = hasRealCompanions || (inMsuFolder && (entry.hasMsu1 || entry.platform == NativeCore.PLATFORM_MSU1))
        return if (allowMsu1) {
            entry.copy(
                platform = NativeCore.PLATFORM_MSU1,
                hwFlags = entry.hwFlags or NativeCore.HW_MSU1,
            )
        } else {
            val cleanedFlags = entry.hwFlags and NativeCore.HW_MSU1.inv()
            val cleanedPlat = if (entry.platform == NativeCore.PLATFORM_MSU1) {
                NativeCore.PLATFORM_SNES
            } else {
                entry.platform
            }
            entry.copy(
                platform = cleanedPlat,
                hwFlags = cleanedFlags,
            )
        }
    }

    private fun mergeUserMetadata(fresh: RomEntry, prev: RomEntry?): RomEntry {
        if (prev == null) return fresh
        return fresh.copy(
            isFavorite = prev.isFavorite,
            coreOverride = prev.coreOverride,
            softPatchUri = prev.softPatchUri,
            customName = prev.customName,
            lastPlayedEpochMs = prev.lastPlayedEpochMs,
            totalPlaySeconds = prev.totalPlaySeconds,
        )
    }

    private fun scanLocalDir(
        context: Context,
        dir: File,
        existingByUri: Map<String, RomEntry>,
        existingByStorageKey: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        ensureArchiveFingerprintsLoaded(context)
        val children = dir.listFiles() ?: return
        val siblingLowerNames = HashSet<String>(children.size)
        for (c in children) {
            if (c.isFile) siblingLowerNames.add(c.name.lowercase(Locale.ROOT))
        }
        val dirPath = dir.absolutePath

        for (child in children) {
            if (child.isDirectory) {
                scanLocalDir(context, child, existingByUri, existingByStorageKey, out, depth + 1, forceRescan)
                continue
            }
            val name = child.name
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue
            val uri = Uri.fromFile(child)
            val uriStr = uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val childSize = child.length()
            val fingerprint = childSize xor (child.lastModified() shl 20)
            val prev = existingByUri[uriStr]
            val hasMsuSiblings = hasMsu1CompanionsInSet(name, siblingLowerNames)
            val savedFp = archiveSizeFingerprints[uriStr]
            val archiveCacheHit = isArchive && prev != null && (savedFp == fingerprint || (savedFp == null && prev.md5.isNotBlank()))
            if (prev != null && !forceRescan && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank() &&
                (if (isArchive) archiveCacheHit else (childSize <= 0L || prev.romSize == childSize))
            ) {
                if (isArchive && savedFp == null) saveArchiveFingerprint(context, uriStr, fingerprint)
                out.add(normalizeMsu1Tagging(prev, hasMsuSiblings || prev.hasMsu1, dirPath))
                continue
            }
            val hasMsuCompanions = hasMsuSiblings ||
                (isArchive && prev?.hasMsu1 != true && hasMsu1EntriesInArchive(context, uri, ext))
            val inspected = inspectUri(context, uri, name)?.let { fresh ->
                val tagged = normalizeMsu1Tagging(fresh, hasMsuCompanions, dirPath)
                val metaPrev = prev ?: existingByStorageKey[getRomStorageKey(tagged)]
                mergeUserMetadata(tagged, metaPrev)
            }
            if (inspected != null) {
                if (isArchive) saveArchiveFingerprint(context, uriStr, fingerprint)
                out.add(inspected)
            }
        }
    }

    private fun scanDocumentDir(
        context: Context,
        dir: DocumentFile,
        existingByUri: Map<String, RomEntry>,
        existingByStorageKey: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        ensureArchiveFingerprintsLoaded(context)
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        val childNames = arrayOfNulls<String>(children.size)
        val childIsDir = BooleanArray(children.size)
        val siblingLowerNames = HashSet<String>(children.size)
        for (i in children.indices) {
            val c = children[i]
            val n = c.name
            val isDir = c.isDirectory
            childNames[i] = n
            childIsDir[i] = isDir
            if (!isDir && !n.isNullOrBlank()) {
                siblingLowerNames.add(n.lowercase(Locale.ROOT))
            }
        }
        val dirNameHint = dir.name.orEmpty()

        for (i in children.indices) {
            val child = children[i]
            val childName = childNames[i] ?: continue
            if (childIsDir[i]) {
                scanDocumentDir(context, child, existingByUri, existingByStorageKey, out, depth + 1, forceRescan)
                continue
            }
            val ext = childName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue

            val uriStr = child.uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val prev = existingByUri[uriStr]
            val hasMsuSiblings = hasMsu1CompanionsInSet(childName, siblingLowerNames)
            if (prev != null && !forceRescan && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank()) {
                val savedFp = archiveSizeFingerprints[uriStr]
                if (isArchive) {
                    if (savedFp != null) {
                        val childSize = child.length()
                        val fingerprint = childSize xor (child.lastModified() shl 20)
                        if (savedFp == fingerprint) {
                            out.add(normalizeMsu1Tagging(prev, hasMsuSiblings || prev.hasMsu1, dirNameHint))
                            continue
                        }
                    } else {
                        val childSize = child.length()
                        val fingerprint = childSize xor (child.lastModified() shl 20)
                        saveArchiveFingerprint(context, uriStr, fingerprint)
                        out.add(normalizeMsu1Tagging(prev, hasMsuSiblings || prev.hasMsu1, dirNameHint))
                        continue
                    }
                } else {
                    val childSize = child.length()
                    if (childSize <= 0L || prev.romSize == childSize) {
                        out.add(normalizeMsu1Tagging(prev, hasMsuSiblings || prev.hasMsu1, dirNameHint))
                        continue
                    }
                }
            }

            val hasMsuCompanions = hasMsuSiblings ||
                (isArchive && prev?.hasMsu1 != true && hasMsu1EntriesInArchive(context, child.uri, ext))
            val inspected = inspectUri(context, child.uri, childName)?.let { fresh ->
                val tagged = normalizeMsu1Tagging(fresh, hasMsuCompanions, dirNameHint)
                val metaPrev = prev ?: existingByStorageKey[getRomStorageKey(tagged)]
                mergeUserMetadata(tagged, metaPrev)
            }
            if (inspected != null) {
                if (isArchive) {
                    val childSize = child.length()
                    saveArchiveFingerprint(context, uriStr, childSize xor (child.lastModified() shl 20))
                }
                out.add(inspected)
            }
        }
    }

    fun inspectUri(
        context: Context,
        uri: Uri,
        fileNameHint: String? = null,
    ): RomEntry? {
        val name = fileNameHint ?: resolveFileName(context, uri)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) return null
        val romBytesPair = runCatching { extractRomBytes(context, uri, name, ext) }.getOrNull() ?: return null
        val (bytes, innerName) = romBytesPair
        val info = NativeCore.inspectRomBuffer(bytes, innerName) ?: return null
        if (info.platform == NativeCore.PLATFORM_NONE) return null

        val hasMsuFromSiblings = checkMsu1CompanionsForSingleUri(context, uri, name) ||
            (ext in ARCHIVE_EXTENSIONS && hasMsu1EntriesInArchive(context, uri, ext))
        val rawEntry = RomEntry(
            uriString = uri.toString(),
            fileName = name,
            internalTitle = info.title.ifBlank { name.substringBeforeLast('.') },
            platform = info.platform,
            gameCode = info.gameCode,
            region = resolveNormalizedRomRegion(info.region, name),
            crc32 = info.crc32,
            md5 = info.md5,
            romSize = info.romSize,
            hwFlags = info.hwFlags,
        )
        return normalizeMsu1Tagging(rawEntry, hasMsuFromSiblings, uri.path.orEmpty())
    }

    fun resolveFileName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            uri.path?.let { File(it).name }?.takeIf { it.isNotBlank() }?.let { return it }
        }
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        DocumentFile.fromSingleUri(context, uri)?.name?.takeIf { it.isNotBlank() }?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() } ?: "game.sfc"
    }

    private fun resolvePhysicalParentDir(context: Context, uri: Uri): File? {
        return resolvePhysicalFile(context, uri)?.parentFile?.takeIf { it.isDirectory && it.canRead() }
    }

    private fun findSafParentDir(context: Context, childUri: Uri): DocumentFile? {
        val childDocId = runCatching { DocumentsContract.getDocumentId(childUri) }.getOrNull()
        val parentDocId = childDocId?.substringBeforeLast('/', missingDelimiterValue = "")?.takeIf { it.isNotBlank() && ':' in it }
        for (folderStr in SnesPrefs.getRomFoldersList()) {
            val treeUri = runCatching { Uri.parse(folderStr) }.getOrNull() ?: continue
            if (treeUri.scheme == "file") continue
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: continue
            if (!rootDoc.exists() || !rootDoc.isDirectory) continue

            if (parentDocId != null) {
                val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                if (treeDocId != null && parentDocId == treeDocId) return rootDoc
                if (treeDocId != null && parentDocId.startsWith(treeDocId.substringBefore(':') + ":")) {
                    val parentUri = runCatching {
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                    }.getOrNull()
                    val parentDoc = parentUri?.let { runCatching { DocumentFile.fromTreeUri(context, it) }.getOrNull() }
                    if (parentDoc != null && parentDoc.exists() && parentDoc.isDirectory) {
                        return parentDoc
                    }
                    // Walk relative path from treeDocId
                    val rel = parentDocId.removePrefix(treeDocId).trimStart('/', ':')
                    if (rel.isNotEmpty()) {
                        var cur: DocumentFile? = rootDoc
                        for (seg in rel.split('/').filter { it.isNotEmpty() }) {
                            cur = cur?.findFile(seg)?.takeIf { it.isDirectory }
                            if (cur == null) break
                        }
                        if (cur != null && cur.exists()) return cur
                    }
                }
            }
        }
        return null
    }

    private fun checkMsu1CompanionsForSingleUri(context: Context, uri: Uri, fileName: String): Boolean {
        val physicalDir = resolvePhysicalParentDir(context, uri)
        if (physicalDir != null) {
            val names = physicalDir.listFiles()?.filter { it.isFile }?.mapTo(HashSet()) { it.name.lowercase(Locale.ROOT) }.orEmpty()
            return hasMsu1CompanionsInSet(fileName, names)
        }
        val safDir = findSafParentDir(context, uri) ?: return false
        val names = safDir.listFiles().mapNotNull { it.name?.takeIf { _ -> it.isFile }?.lowercase(Locale.ROOT) }.toSet()
        return hasMsu1CompanionsInSet(fileName, names)
    }

    private fun extractPcmTrackSuffix(candidateName: String, origStemsLower: List<String>): String? {
        val lower = candidateName.lowercase(Locale.ROOT)
        if (!lower.endsWith(".pcm")) return null
        for (stem in origStemsLower) {
            if (stem.isBlank()) continue
            if (lower.startsWith("$stem-") || lower.startsWith("${stem}_")) {
                val suffix = candidateName.substring(stem.length + 1).substringBeforeLast('.')
                if (suffix.isNotBlank()) return suffix
            }
        }
        return null
    }

    private fun hasMsu1EntriesInArchive(context: Context, uri: Uri, ext: String): Boolean {
        if (ext != "zip") return false
        val physical = resolvePhysicalFile(context, uri)
        if (physical != null && physical.isFile && physical.canRead()) {
            return runCatching {
                ZipFile(physical).use { zf ->
                    val entries = zf.entries()
                    while (entries.hasMoreElements()) {
                        val e = entries.nextElement()
                        if (!e.isDirectory) {
                            val base = e.name.replace('\\', '/').substringAfterLast('/')
                            if (isMsu1DataFileName(base)) return@use true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
        }
        return false
    }

    private fun isMsu1DataFileName(candidateName: String): Boolean {
        val lower = candidateName.lowercase(Locale.ROOT)
        return lower.endsWith(".msu") || lower == "msu1.rom"
    }

    private fun isMsu1ManifestFileName(candidateName: String): Boolean {
        val lower = candidateName.lowercase(Locale.ROOT)
        return lower.endsWith(".bml") || lower.endsWith(".xml")
    }

    private fun isMsu1CompanionFileName(candidateName: String): Boolean {
        val lower = candidateName.lowercase(Locale.ROOT)
        return isMsu1DataFileName(lower) || lower.endsWith(".pcm") || isMsu1ManifestFileName(lower)
    }

    private fun <T> selectMsu1Companions(
        candidates: List<Pair<T, String>>,
        origStemsLower: List<String>,
        outStem: String,
    ): List<Pair<T, String>> {
        if (candidates.isEmpty() || outStem.isBlank()) return emptyList()
        val selected = ArrayList<Pair<T, String>>()

        // Select best .msu / msu1.rom data file: <origStem>.msu > msu1.rom > single unambiguous *.msu
        var bestMsu: T? = null
        for (stem in origStemsLower) {
            if (stem.isBlank()) continue
            val hit = candidates.firstOrNull { (_, name) ->
                name.lowercase(Locale.ROOT) == "$stem.msu"
            }
            if (hit != null) {
                bestMsu = hit.first
                break
            }
        }
        if (bestMsu == null) {
            bestMsu = candidates.firstOrNull { (_, name) ->
                name.lowercase(Locale.ROOT) == "msu1.rom"
            }?.first
        }
        if (bestMsu == null) {
            val allMsu = candidates.filter { (_, name) ->
                name.lowercase(Locale.ROOT).endsWith(".msu")
            }
            if (allMsu.size == 1) {
                bestMsu = allMsu[0].first
            }
        }
        if (bestMsu != null) {
            selected.add(bestMsu to "$outStem.msu")
        }

        // Select optional .bml / .xml manifest sibling matching stem or single unambiguous file
        fun selectSingleManifest(ext: String, fallbackExact: String?) {
            var match: T? = null
            for (stem in origStemsLower) {
                if (stem.isBlank()) continue
                val hit = candidates.firstOrNull { (_, name) ->
                    name.lowercase(Locale.ROOT) == "$stem$ext"
                }
                if (hit != null) {
                    match = hit.first
                    break
                }
            }
            if (match == null && fallbackExact != null) {
                match = candidates.firstOrNull { (_, name) ->
                    name.lowercase(Locale.ROOT) == fallbackExact
                }?.first
            }
            if (match == null) {
                val all = candidates.filter { (_, name) -> name.lowercase(Locale.ROOT).endsWith(ext) }
                if (all.size == 1) match = all[0].first
            }
            if (match != null) {
                selected.add(match to "$outStem$ext")
            }
        }
        selectSingleManifest(".bml", "manifest.bml")
        selectSingleManifest(".xml", null)

        // Select all matching .pcm tracks, preferring '-' separator over '_' if both exist
        val pcmByTarget = LinkedHashMap<String, Pair<T, Boolean>>()
        for ((item, name) in candidates) {
            val trackSuffix = extractPcmTrackSuffix(name, origStemsLower) ?: continue
            val targetName = "$outStem-$trackSuffix.pcm"
            val isDash = name.dropLast(trackSuffix.length + 4).endsWith("-")
            val existing = pcmByTarget[targetName]
            if (existing == null || (!existing.second && isDash)) {
                pcmByTarget[targetName] = item to isDash
            }
        }
        for ((targetName, pair) in pcmByTarget) {
            selected.add(pair.first to targetName)
        }
        return selected
    }

    private fun stageCompanionFile(src: File, dst: File) {
        if (dst.exists()) {
            val dstSize = runCatching { dst.length() }.getOrDefault(-1L)
            if (dstSize == src.length()) return
            runCatching { dst.delete() }
        }
        val linked = runCatching {
            Os.symlink(src.absolutePath, dst.absolutePath)
            true
        }.getOrDefault(false)
        if (linked && dst.exists()) return

        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        try {
            src.inputStream().use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun stageSafCompanion(context: Context, srcDoc: DocumentFile, dst: File) {
        val srcLen = srcDoc.length()
        val allowEmpty = dst.name.endsWith(".msu", ignoreCase = true)
        if (dst.isFile && (srcLen > 0L || allowEmpty) && dst.length() == srcLen) return
        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        try {
            val copied = context.contentResolver.openInputStream(srcDoc.uri)?.use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
                true
            } ?: false
            if (copied && (allowEmpty || tmp.length() > 0L)) {
                if (dst.exists()) runCatching { dst.delete() }
                if (!tmp.renameTo(dst)) {
                    tmp.copyTo(dst, overwrite = true)
                    tmp.delete()
                }
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun stageMsu1CompanionsIfPresent(
        context: Context,
        sourceUri: Uri,
        origStemsLower: List<String>,
        romOutFile: File,
        romCacheDir: File,
    ) {
        val outStem = romOutFile.nameWithoutExtension
        val cleanStems = origStemsLower.filter { it.isNotBlank() }.distinct()
        if (outStem.isBlank() || cleanStems.isEmpty()) return

        val physicalDir = resolvePhysicalParentDir(context, sourceUri)
        if (physicalDir != null) {
            val files = physicalDir.listFiles()?.filter { it.isFile }?.map { it to it.name }.orEmpty()
            for ((src, targetName) in selectMsu1Companions(files, cleanStems, outStem)) {
                runCatching { stageCompanionFile(src, File(romCacheDir, targetName)) }
            }
            return
        }

        val safDir = findSafParentDir(context, sourceUri) ?: return
        val docs = safDir.listFiles().mapNotNull { doc ->
            val name = doc.name
            if (doc.isFile && !name.isNullOrBlank()) doc to name else null
        }
        for ((doc, targetName) in selectMsu1Companions(docs, cleanStems, outStem)) {
            runCatching { stageSafCompanion(context, doc, File(romCacheDir, targetName)) }
        }
    }

    private fun readArchiveSourceFingerprint(context: Context, uri: Uri): String {
        val physical = resolvePhysicalFile(context, uri)
        if (physical != null && physical.isFile) {
            return "${physical.length()}:${physical.lastModified()}"
        }
        val doc = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
        val len = doc?.length()?.takeIf { it > 0L } ?: runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) c.getLong(idx) else -1L
                } else -1L
            }
        }.getOrNull() ?: -1L
        val mtime = doc?.lastModified() ?: 0L
        return "$len:$mtime"
    }

    private fun isArchiveCacheValid(
        romCacheDir: File,
        existingRom: File,
        expectedFingerprint: String,
    ): Boolean {
        val metaFile = File(romCacheDir, ARCHIVE_META_FILE)
        if (!metaFile.isFile) return false
        val lines = runCatching { metaFile.readLines(Charsets.UTF_8) }.getOrNull() ?: return false
        if (lines.size < 2) return false
        val cachedFp = lines[0].trim()
        val cachedRomName = lines[1].trim()
        if (cachedRomName != existingRom.name) return false
        val expectedLen = expectedFingerprint.substringBefore(':').toLongOrNull() ?: -1L
        if (expectedLen > 0L && cachedFp != expectedFingerprint) return false
        for (i in 2 until lines.size) {
            val compName = lines[i].trim()
            if (compName.isNotEmpty() && !File(romCacheDir, compName).isFile) {
                return false
            }
        }
        return true
    }

    private fun writeArchiveCacheManifest(
        romCacheDir: File,
        fingerprint: String,
        romFileName: String,
        companionNames: List<String>,
    ) {
        val metaFile = File(romCacheDir, ARCHIVE_META_FILE)
        val payload = buildString {
            append(fingerprint).append('\n')
            append(romFileName).append('\n')
            for (name in companionNames) {
                append(name).append('\n')
            }
        }
        runCatching { metaFile.writeText(payload, Charsets.UTF_8) }
    }

    suspend fun materializeRomToCache(context: Context, rom: RomEntry): File? = withContext(Dispatchers.IO) {
        if (rom.isCloudSgw) {
            return@withContext SgwDirectPlayManager.getCachedPlayableFile(context, rom)
        }
        val uri = runCatching { Uri.parse(rom.uriString) }.getOrNull() ?: return@withContext null
        val ext = rom.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val rawStemLower = rom.fileName.substringBeforeLast('.').lowercase(Locale.ROOT)

        // Direct physical ROM fast-path: avoids copying large .msu/.pcm sets and keeps real path/dir intact
        if (ext !in ARCHIVE_EXTENSIONS) {
            val physicalFile = resolvePhysicalFile(context, uri)
            if (physicalFile != null && physicalFile.isFile && physicalFile.canRead() && physicalFile.length() > 0L) {
                return@withContext physicalFile
            }
        }

        val key = getRomStorageKey(rom)
        val activeRoot = File(context.cacheDir, "active_roms").apply { mkdirs() }
        val romCacheDir = File(activeRoot, key).apply { mkdirs() }
        val archiveFingerprint = if (ext in ARCHIVE_EXTENSIONS) readArchiveSourceFingerprint(context, uri) else ""

        val existing = romCacheDir.listFiles()?.firstOrNull { f ->
            val fExt = f.extension.lowercase(Locale.ROOT)
            f.isFile && fExt in ROM_EXTENSIONS && f.length() > 0L &&
                (ext in ARCHIVE_EXTENSIONS || rom.romSize <= 0L || f.length() == rom.romSize)
        }
        val cacheValid = existing != null &&
            (ext !in ARCHIVE_EXTENSIONS || isArchiveCacheValid(romCacheDir, existing, archiveFingerprint))
        if (existing != null && cacheValid) {
            runCatching { existing.setLastModified(System.currentTimeMillis()) }
            val stems = listOf(rawStemLower, existing.nameWithoutExtension.lowercase(Locale.ROOT)).distinct()
            stageMsu1CompanionsIfPresent(context, uri, stems, existing, romCacheDir)
            trimActiveRomsCache(activeRoot, ACTIVE_ROMS_MAX_BYTES, romCacheDir)
            return@withContext existing
        }
        if (ext in ARCHIVE_EXTENSIONS) {
            romCacheDir.listFiles()?.forEach { f ->
                runCatching { if (f.isDirectory) f.deleteRecursively() else f.delete() }
            }
        }

        val tmpFile = File.createTempFile("rom_stage_", ".tmp", romCacheDir)
        val archivePendingCompanions = ArrayList<Pair<File, String>>()
        var innerName: String? = null
        val ok = runCatching {
            when (ext) {
                "zip" -> {
                    val streamed = extractZipToFile(context, uri, rom.fileName, tmpFile, romCacheDir, archivePendingCompanions)
                    innerName = streamed
                    innerName != null && tmpFile.length() > 0L
                }
                "7z" -> {
                    val streamed = extractSevenZToFile(context, uri, tmpFile, romCacheDir, archivePendingCompanions)
                    innerName = streamed
                    innerName != null && tmpFile.length() > 0L
                }
                "rar" -> {
                    val streamed = extractRarToFile(context, uri, tmpFile)
                    innerName = streamed
                    innerName != null && tmpFile.length() > 0L
                }
                else -> {
                    innerName = rom.fileName
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmpFile).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
                    } ?: return@runCatching false
                    tmpFile.length() > 0L
                }
            }
        }.getOrDefault(false)

        if (!ok) {
            runCatching { tmpFile.delete() }
            for ((f, _) in archivePendingCompanions) runCatching { f.delete() }
            return@withContext null
        }

        val cleanInnerName = (innerName ?: rom.fileName)
            .substringAfterLast('/')
            .substringAfterLast('\\')
        val safeName = cleanInnerName.replace(Regex("[^A-Za-z0-9._ ()\\[\\]-]"), "_")
        val outFile = File(romCacheDir, safeName)
        if (outFile.exists()) runCatching { outFile.delete() }
        if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
        }
        runCatching { outFile.setLastModified(System.currentTimeMillis()) }

        val outStem = outFile.nameWithoutExtension
        val innerStemLower = cleanInnerName.substringBeforeLast('.').lowercase(Locale.ROOT)
        val origStems = listOf(rawStemLower, innerStemLower).filter { it.isNotBlank() }.distinct()
        val materializedCompanions = ArrayList<String>()

        if (archivePendingCompanions.isNotEmpty()) {
            val selected = selectMsu1Companions(archivePendingCompanions, origStems, outStem)
            val usedFiles = HashSet<File>(selected.size)
            for ((srcTmp, targetName) in selected) {
                usedFiles.add(srcTmp)
                val dst = File(romCacheDir, targetName)
                if (dst.exists()) runCatching { dst.delete() }
                val moved = if (!srcTmp.renameTo(dst)) {
                    runCatching {
                        srcTmp.copyTo(dst, overwrite = true)
                        srcTmp.delete()
                        true
                    }.getOrDefault(false)
                } else true
                if (moved && dst.isFile) {
                    materializedCompanions.add(targetName)
                }
            }
            for ((srcTmp, _) in archivePendingCompanions) {
                if (srcTmp !in usedFiles && srcTmp.exists()) {
                    runCatching { srcTmp.delete() }
                }
            }
        }

        stageMsu1CompanionsIfPresent(context, uri, origStems, outFile, romCacheDir)
        if (ext in ARCHIVE_EXTENSIONS) {
            writeArchiveCacheManifest(romCacheDir, archiveFingerprint, outFile.name, materializedCompanions.distinct())
        }
        trimActiveRomsCache(activeRoot, ACTIVE_ROMS_MAX_BYTES, romCacheDir)
        outFile
    }

    private fun trimActiveRomsCache(activeRoot: File, maxBytes: Long, keepDir: File) {
        val children = activeRoot.listFiles() ?: return
        fun entrySize(f: File): Long = if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        fun isSymlink(f: File): Boolean = runCatching { f.canonicalPath != f.absolutePath }.getOrDefault(false)
        fun effectiveDiskSize(f: File): Long {
            if (f.isFile) return if (isSymlink(f)) 0L else f.length()
            return f.walkTopDown().filter { it.isFile && !isSymlink(it) }.sumOf { it.length() }
        }

        var total = children.sumOf { effectiveDiskSize(it) }
        if (total <= maxBytes) return
        val keepCanon = runCatching { keepDir.canonicalPath }.getOrDefault(keepDir.absolutePath)
        val victims = children
            .filter { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) != keepCanon }
            .sortedBy { it.lastModified() }
        for (victim in victims) {
            if (total <= maxBytes) break
            val sz = effectiveDiskSize(victim)
            val deleted = if (victim.isDirectory) victim.deleteRecursively() else victim.delete()
            if (deleted) {
                total -= sz.coerceAtLeast(entrySize(victim).takeIf { sz == 0L } ?: sz)
            }
        }
    }

    suspend fun materializeUriToCache(context: Context, uri: Uri, prefix: String): File? = withContext(Dispatchers.IO) {
        val name = resolveFileName(context, uri).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(context.cacheDir, prefix).apply { mkdirs() }
        val outFile = File(dir, name)
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: return@withContext null
            outFile
        }.getOrNull()
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total <= maxBytes) {
            val toRead = minOf(buf.size, maxBytes + 1 - total)
            val rd = input.read(buf, 0, toRead)
            if (rd <= 0) break
            out.write(buf, 0, rd)
            total += rd
        }
        return if (total in 1..maxBytes) out.toByteArray() else null
    }

    private fun extractZipToFile(
        context: Context,
        uri: Uri,
        archiveName: String,
        dst: File,
        romCacheDir: File,
        pendingCompanions: MutableList<Pair<File, String>>,
    ): String? {
        var foundRomName: String? = null
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(BufferedInputStream(stream, 64 * 1024)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val innerName = entry.name.replace('\\', '/').substringAfterLast('/')
                    val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (foundRomName == null && eExt in ROM_EXTENSIONS) {
                        FileOutputStream(dst).use { out -> zis.copyTo(out, bufferSize = 64 * 1024) }
                        foundRomName = innerName
                    } else if (isMsu1CompanionFileName(innerName)) {
                        val compTmp = File.createTempFile("msu_zip_", ".tmp", romCacheDir)
                        FileOutputStream(compTmp).use { out -> zis.copyTo(out, bufferSize = 64 * 1024) }
                        pendingCompanions.add(compTmp to innerName)
                    }
                }
            }
        }
        if (foundRomName != null) return foundRomName
        for ((f, _) in pendingCompanions) runCatching { f.delete() }
        pendingCompanions.clear()
        val nssFallback = extractRomBytes(context, uri, archiveName, "zip") ?: return null
        dst.writeBytes(nssFallback.first)
        return nssFallback.second
    }

    private fun extractSevenZToFile(
        context: Context,
        uri: Uri,
        dst: File,
        romCacheDir: File,
        pendingCompanions: MutableList<Pair<File, String>>,
    ): String? {
        val tmpArchive = File.createTempFile("storm_snes_", ".7z", context.cacheDir)
        var foundRomName: String? = null
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpArchive).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
            } ?: return null
            SevenZFile.builder().setFile(tmpArchive).get().use { sz ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val entry = sz.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val innerName = entry.name.replace('\\', '/').substringAfterLast('/')
                    val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val isRom = (foundRomName == null && eExt in ROM_EXTENSIONS)
                    val isMsuComp = !isRom && isMsu1CompanionFileName(innerName)
                    if (isRom || isMsuComp) {
                        val targetTmp = if (isRom) dst else File.createTempFile("msu_7z_", ".tmp", romCacheDir)
                        FileOutputStream(targetTmp).use { out ->
                            var remaining = entry.size
                            while (remaining > 0L) {
                                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                val rd = sz.read(buf, 0, toRead)
                                if (rd <= 0) break
                                out.write(buf, 0, rd)
                                remaining -= rd
                            }
                        }
                        if (isRom) {
                            foundRomName = innerName
                        } else {
                            pendingCompanions.add(targetTmp to innerName)
                        }
                    }
                }
            }
        } finally {
            tmpArchive.delete()
        }
        if (foundRomName == null) {
            for ((f, _) in pendingCompanions) runCatching { f.delete() }
            pendingCompanions.clear()
        }
        return foundRomName
    }

    private fun extractRarToFile(context: Context, uri: Uri, dst: File): String? {
        val tmpArchive = File.createTempFile("storm_snes_", ".rar", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpArchive).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
            } ?: return null
            val archiveClass = runCatching { Class.forName("com.github.junrar.Archive") }.getOrNull() ?: return null
            val headerClass = runCatching { Class.forName("com.github.junrar.rarfile.FileHeader") }.getOrNull() ?: return null
            val archive = archiveClass.getConstructor(File::class.java).newInstance(tmpArchive)
            try {
                val nextMethod = archiveClass.getMethod("nextFileHeader")
                val extractMethod = archiveClass.getMethod("extractFile", headerClass, java.io.OutputStream::class.java)
                while (true) {
                    val header = nextMethod.invoke(archive) ?: break
                    val isDir = header.javaClass.getMethod("isDirectory").invoke(header) as? Boolean ?: false
                    if (isDir) continue
                    val rawName = (header.javaClass.getMethod("getFileName").invoke(header) as? String).orEmpty()
                    val innerName = rawName.replace('\\', '/').substringAfterLast('/')
                    val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (eExt in ROM_EXTENSIONS) {
                        FileOutputStream(dst).use { out -> extractMethod.invoke(archive, header, out) }
                        return innerName
                    }
                }
            } finally {
                runCatching { archiveClass.getMethod("close").invoke(archive) }
            }
        } finally {
            tmpArchive.delete()
        }
        return null
    }

    private fun extractRomBytes(context: Context, uri: Uri, name: String, ext: String): Pair<ByteArray, String>? {
        if (ext == "zip") {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val innerName = entry.name.substringAfterLast('/')
                        val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (eExt in ROM_EXTENSIONS) {
                            val bytes = readBoundedBytes(zis, MAX_SNES_ROM_BYTES) ?: return null
                            return bytes to innerName
                        }
                    }
                }
            }
            // Fallback for Nintendo Super System (NSS) MAME archives (e.g. nss-fz-0.ic2, nss-mw-0_prg.ic1)
            var bestBytes: ByteArray? = null
            var bestName: String? = null
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val base = entry.name.substringAfterLast('/')
                        val low = base.lowercase(Locale.ROOT)
                        if (low.endsWith(".prm") || low.endsWith(".txt") || low.endsWith(".nv")) continue
                        val data = readBoundedBytes(zis, MAX_SNES_ROM_BYTES) ?: continue
                        val currentBest = bestBytes
                        if (data.size >= 65536 && (currentBest == null || data.size > currentBest.size)) {
                            bestBytes = data
                            bestName = "$name/$base"
                        }
                    }
                }
            }
            val finalBestBytes = bestBytes
            val finalBestName = bestName
            if (finalBestBytes != null && finalBestName != null) {
                return finalBestBytes to finalBestName
            }
            return null
        }

        if (ext == "7z") {
            val tmpArchive = File.createTempFile("storm_snes_", ".7z", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpArchive).use { output -> input.copyTo(output) }
                } ?: return null
                SevenZFile.builder().setFile(tmpArchive).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val innerName = entry.name.substringAfterLast('/')
                        val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (eExt in ROM_EXTENSIONS) {
                            val entrySize = entry.size
                            if (entrySize <= 0L || entrySize > MAX_SNES_ROM_BYTES.toLong()) return null
                            val bytes = ByteArray(entrySize.toInt())
                            var offset = 0
                            while (offset < bytes.size) {
                                val rd = sz.read(bytes, offset, bytes.size - offset)
                                if (rd <= 0) break
                                offset += rd
                            }
                            return bytes to innerName
                        }
                    }
                }
            } finally {
                tmpArchive.delete()
            }
            return null
        }

        if (ext == "rar") {
            val tmpArchive = File.createTempFile("storm_snes_", ".rar", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpArchive).use { output -> input.copyTo(output) }
                } ?: return null
                val archiveClass = runCatching { Class.forName("com.github.junrar.Archive") }.getOrNull() ?: return null
                val headerClass = runCatching { Class.forName("com.github.junrar.rarfile.FileHeader") }.getOrNull() ?: return null
                val archive = archiveClass.getConstructor(File::class.java).newInstance(tmpArchive)
                try {
                    val nextMethod = archiveClass.getMethod("nextFileHeader")
                    val extractMethod = archiveClass.getMethod("extractFile", headerClass, java.io.OutputStream::class.java)
                    while (true) {
                        val header = nextMethod.invoke(archive) ?: break
                        val isDir = header.javaClass.getMethod("isDirectory").invoke(header) as? Boolean ?: false
                        if (isDir) continue
                        val rawName = (header.javaClass.getMethod("getFileName").invoke(header) as? String).orEmpty()
                        val innerName = rawName.replace('\\', '/').substringAfterLast('/')
                        val eExt = innerName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (eExt in ROM_EXTENSIONS) {
                            val out = ByteArrayOutputStream()
                            extractMethod.invoke(archive, header, out)
                            val bytes = out.toByteArray()
                            if (bytes.isEmpty() || bytes.size > MAX_SNES_ROM_BYTES) return null
                            return bytes to innerName
                        }
                    }
                } finally {
                    runCatching { archiveClass.getMethod("close").invoke(archive) }
                }
            } finally {
                tmpArchive.delete()
            }
            return null
        }

        val bytes = context.contentResolver.openInputStream(uri)?.use {
            readBoundedBytes(it, MAX_SNES_ROM_BYTES)
        } ?: return null
        return bytes to name
    }

    fun getRomStorageKey(rom: RomEntry): String {
        rom.cachedStorageKey?.takeIf { it.isNotBlank() }?.let { return it }
        val seed = when {
            rom.isCloudSgw -> "sgw:${rom.platform}:${rom.sgwGameId}"
            rom.md5.isNotBlank() -> rom.md5
            else -> rom.uriString
        }
        val cached = storageKeyCache[seed]
        if (cached != null) {
            rom.cachedStorageKey = cached
            return cached
        }
        val md = MessageDigest.getInstance("SHA-1").digest(seed.toByteArray())
        val computed = md.take(12).joinToString("") { "%02x".format(it) }
        storageKeyCache[seed] = computed
        rom.cachedStorageKey = computed
        return computed
    }

    fun getSaveDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "saves").apply { mkdirs() }

    fun getStateDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "states").apply { mkdirs() }

    fun getSramFile(context: Context, rom: RomEntry): File =
        File(getSaveDir(context), "${getRomStorageKey(rom)}.sav")

    fun getStateFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.ss")

    fun getStateThumbFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.png")

    fun updateRomInCache(uriString: String, transform: (RomEntry) -> RomEntry): List<RomEntry> {
        val current = SnesPrefs.getCachedRoms()
        val updated = current.map { entry ->
            if (entry.uriString == uriString) transform(entry) else entry
        }
        SnesPrefs.saveCachedRoms(updated)
        return updated
    }

    @StringRes
    fun regionRes(rawRegion: String): Int? = when (rawRegion.trim().lowercase()) {
        "usa", "us", "u" -> R.string.region_usa
        "europe", "eur", "eu", "e" -> R.string.region_europe
        "japan", "jpn", "jp", "j" -> R.string.region_japan
        "russia", "rus", "ru" -> R.string.region_russia
        "world", "ww", "wld", "w" -> R.string.region_world
        else -> null
    }

    private fun canonicalRegionCode(rawRegion: String): String = when (rawRegion.trim().uppercase()) {
        "USA", "US", "U" -> "USA"
        "EUROPE", "EUR", "EU", "E" -> "EUR"
        "JAPAN", "JPN", "JP", "J" -> "JPN"
        "RUSSIA", "RUS", "RU", "R" -> "RUS"
        "KOREA", "KOR", "KR" -> "KOR"
        "CHINA", "CHN", "CN" -> "CHN"
        "GERMANY", "GER", "DE" -> "GER"
        "FRANCE", "FRA", "FR" -> "FRA"
        "ITALY", "ITA", "IT" -> "ITA"
        "SPAIN", "SPA", "ES" -> "SPA"
        "AUSTRALIA", "AUS", "AU" -> "AUS"
        "TAIWAN", "TWN", "TW" -> "TWN"
        "WORLD", "WW", "WLD", "W", "" -> "WW"
        else -> rawRegion.trim().uppercase()
    }

    fun localizeRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) StormSnesApplication.appString(resId) else canonicalRegionCode(rawRegion)
    }

    @Composable
    fun localizedRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) stringResource(resId) else canonicalRegionCode(rawRegion)
    }

    internal fun resolveNormalizedRomRegion(headerRegion: String, fileName: String): String {
        val u = fileName.uppercase()
        if ("[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUSSIA)" in u) {
            return "RUS"
        }
        val clean = headerRegion.trim()
        if (clean.isBlank() || clean.equals("WW", ignoreCase = true) ||
            clean.equals("WLD", ignoreCase = true) || clean.equals("World", ignoreCase = true)
        ) {
            return detectRegionFallback(fileName)
        }
        return clean
    }

    private fun detectRegionFallback(fileName: String): String {
        val u = fileName.uppercase()
        return when {
            "[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUS" in u || "(RUSSIA" in u -> "RUS"
            "(USA" in u || "(U)" in u || "[U]" in u || "[US]" in u -> "USA"
            "(EUR" in u || "(E)" in u || "[E]" in u || "[EU]" in u || "(EUROPE" in u -> "EUR"
            "(JPN" in u || "(JAPAN" in u || "(J)" in u || "[J]" in u || "[JP]" in u -> "JPN"
            "(AUS" in u || "(AUSTRALIA" in u || "(A)" in u -> "AUS"
            "(GER" in u || "(GERMANY" in u -> "GER"
            "(FRA" in u || "(FRANCE" in u -> "FRA"
            "(ITA" in u || "(ITALY" in u -> "ITA"
            "(SPA" in u || "(SPAIN" in u -> "SPA"
            else -> "WW"
        }
    }
}
