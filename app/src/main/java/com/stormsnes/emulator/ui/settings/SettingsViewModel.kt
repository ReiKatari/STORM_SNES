package com.stormsnes.emulator.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stormsnes.emulator.data.SnesBiosEntryStatus
import com.stormsnes.emulator.data.SnesPrefs
import com.stormsnes.emulator.model.SnesCoreConfig
import com.stormsnes.emulator.vulkandriver.VulkanDriverManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.snes.NativeCore
import java.io.File

class SettingsViewModel : ViewModel() {
    val config: StateFlow<SnesCoreConfig> = SnesPrefs.coreConfigFlow

    private val _biosStatuses = MutableStateFlow<List<SnesBiosEntryStatus>>(emptyList())
    val biosStatuses: StateFlow<List<SnesBiosEntryStatus>> = _biosStatuses.asStateFlow()

    fun syncConfigFromPrefs() {
        // SnesPrefs.coreConfigFlow is updated atomically by SnesPrefs on every config mutation.
    }

    fun updateConfig(transform: (SnesCoreConfig) -> SnesCoreConfig) {
        SnesPrefs.updateCoreConfig(transform)
    }

    fun refreshBiosStatuses(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val statuses = withContext(Dispatchers.IO) {
                SnesPrefs.getBiosStatuses(appContext)
            }
            _biosStatuses.value = statuses
        }
    }

    fun importBios(
        context: Context,
        key: String,
        uri: Uri,
        onResult: (Result<SnesBiosEntryStatus>) -> Unit = {},
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SnesPrefs.importCustomBios(appContext, key, uri)
            }
            result.onSuccess {
                _biosStatuses.value = withContext(Dispatchers.IO) {
                    SnesPrefs.getBiosStatuses(appContext)
                }
            }
            onResult(result)
        }
    }

    fun resetBios(
        context: Context,
        key: String,
        onDone: (SnesBiosEntryStatus) -> Unit = {},
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                SnesPrefs.resetBiosToBuiltIn(appContext, key)
            }
            _biosStatuses.value = withContext(Dispatchers.IO) {
                SnesPrefs.getBiosStatuses(appContext)
            }
            onDone(status)
        }
    }

    fun clearShaderCache(context: Context, onDone: (Int) -> Unit) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) {
                runCatching { NativeCore.nativeClearShaderCache() }
                var count = VulkanDriverManager.clearShaderCache(appContext)
                val cacheDir = File(appContext.cacheDir, "shader_cache")
                if (cacheDir.exists()) {
                    val files = if (cacheDir.isDirectory) {
                        cacheDir.walkTopDown().count { it.isFile }.coerceAtLeast(1)
                    } else 1
                    if (cacheDir.deleteRecursively()) {
                        count += files
                    }
                }
                count
            }
            onDone(removed)
        }
    }
}
