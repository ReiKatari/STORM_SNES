package com.stormsnes.emulator.data

import android.content.Context
import android.os.Environment
import androidx.preference.PreferenceManager
import com.stormsnes.emulator.ui.theme.AppThemeManager
import com.stormsnes.emulator.ui.theme.Theme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

object StormEcosystemProfileSync {
    private const val PREF_UPDATED_MS = "ecosystem_profile_updated_ms"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncing = AtomicBoolean(false)

    private val ACCENT_KEY_TO_HEX = mapOf(
        "electric_cyan" to "#00E5FF",
        "matrix_emerald" to "#00E676",
        "amber_gold" to "#FBBF24",
        "cyber_red" to "#FF2A55",
        "neon_magenta" to "#F50057",
        "royal_violet" to "#A855F7",
        "deep_sapphire" to "#3B82F6",
        "solar_orange" to "#FF6D00",
        "mint_frost" to "#00BFA5",
        "toxic_lime" to "#AEEA00",
        "hot_pink" to "#FF4081",
        "oled_white" to "#E2E8F0",
    )

    private fun resolveProfileFiles(context: Context): List<File> {
        val list = ArrayList<File>(2)
        runCatching {
            val ext = Environment.getExternalStorageDirectory()
            if (ext != null) list.add(File(File(ext, "STORM"), "ecosystem_profile.json"))
        }
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        list.add(File(File(base, "STORM"), "ecosystem_profile.json"))
        return list
    }

    private fun isoUtcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun syncFromDiskAsync(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!syncing.compareAndSet(false, true)) return
        ioScope.launch {
            try {
                val file = resolveProfileFiles(appCtx).firstOrNull { it.isFile && it.canRead() && it.length() in 2L..65536L }
                    ?: return@launch
                val raw = runCatching { file.readText() }.getOrNull() ?: return@launch
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@launch
                val sp = PreferenceManager.getDefaultSharedPreferences(appCtx)
                val localTs = sp.getLong(PREF_UPDATED_MS, 0L)
                val fileTs = file.lastModified()
                if (fileTs <= localTs && localTs > 0L) return@launch

                val themeVal = json.optString("theme", "").trim()
                val accentHex = json.optString("accent", "").trim()
                val edit = sp.edit()
                var changed = false
                if (themeVal.isNotEmpty()) {
                    val mapped = Theme.fromPreference(themeVal)
                    edit.putString("theme", mapped.preferenceValue)
                    AppThemeManager.themeState.value = mapped
                    changed = true
                }
                if (accentHex.startsWith("#")) {
                    val matchedKey = ACCENT_KEY_TO_HEX.entries.firstOrNull {
                        it.value.equals(accentHex, ignoreCase = true)
                    }?.key
                    if (matchedKey != null) {
                        edit.putString("theme_accent_color", matchedKey)
                        AppThemeManager.accentColorState.value = matchedKey
                        changed = true
                    }
                }
                if (changed) {
                    edit.putLong(PREF_UPDATED_MS, fileTs).apply()
                }
            } catch (_: Throwable) {
            } finally {
                syncing.set(false)
            }
        }
    }

    fun exportToDiskAsync(context: Context) {
        val appCtx = context.applicationContext ?: context
        ioScope.launch {
            runCatching {
                val sp = PreferenceManager.getDefaultSharedPreferences(appCtx)
                val themeVal = sp.getString("theme", "storm_night") ?: "storm_night"
                val accentKey = sp.getString("theme_accent_color", AppThemeManager.DEFAULT_ACCENT_KEY)
                    ?: AppThemeManager.DEFAULT_ACCENT_KEY
                val accentHex = ACCENT_KEY_TO_HEX[accentKey] ?: ""
                val payload = JSONObject().apply {
                    put("theme", themeVal)
                    if (accentHex.isNotEmpty()) put("accent", accentHex)
                    put("updated_at", isoUtcNow())
                    put("updated_by", "STORM SNES")
                }.toString(2)
                val now = System.currentTimeMillis()
                sp.edit().putLong(PREF_UPDATED_MS, now).apply()
                for (f in resolveProfileFiles(appCtx)) {
                    runCatching {
                        f.parentFile?.mkdirs()
                        f.writeText(payload)
                    }
                }
            }
        }
    }
}
