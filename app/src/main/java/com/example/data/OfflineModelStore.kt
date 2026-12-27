package com.example.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class OfflineModelConfigSnapshot(
    val enabled: Boolean = false,
    val modelPath: String = "",
    val fileName: String = "",
    val sizeMb: Long = 0L,
    val statusNote: String = ""
) {
    val hasConfiguredPath: Boolean get() = modelPath.isNotBlank()
}

/**
 * Persists the optional on-device Gemma offline model selection, fallback toggle,
 * and basic file metadata in private SharedPreferences.
 *
 * Models are stored externally under `getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)/models/`
 * so the APK stays small.
 */
class OfflineModelStore(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun getModelPath(): String = prefs.getString(KEY_MODEL_PATH, "").orEmpty().trim()

    fun getFileName(): String = prefs.getString(KEY_FILE_NAME, "").orEmpty().trim()

    fun getSizeMb(): Long = prefs.getLong(KEY_SIZE_MB, 0L)

    fun getStatusNote(): String = prefs.getString(KEY_STATUS_NOTE, "").orEmpty().trim()

    fun snapshot(): OfflineModelConfigSnapshot = OfflineModelConfigSnapshot(
        enabled = isEnabled(),
        modelPath = getModelPath(),
        fileName = getFileName(),
        sizeMb = getSizeMb(),
        statusNote = getStatusNote()
    )

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        publish()
    }

    fun saveModelFile(file: File, statusNote: String = "Ready") {
        val sizeMb = (file.length() / (1024L * 1024L)).coerceAtLeast(if (file.length() > 0L) 1L else 0L)
        prefs.edit()
            .putString(KEY_MODEL_PATH, file.absolutePath)
            .putString(KEY_FILE_NAME, file.name)
            .putLong(KEY_SIZE_MB, sizeMb)
            .putString(KEY_STATUS_NOTE, statusNote)
            .apply()
        publish()
    }

    fun updateStatusNote(note: String) {
        prefs.edit().putString(KEY_STATUS_NOTE, note).apply()
        publish()
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_MODEL_PATH)
            .remove(KEY_FILE_NAME)
            .remove(KEY_SIZE_MB)
            .remove(KEY_STATUS_NOTE)
            .putBoolean(KEY_ENABLED, false)
            .apply()
        publish()
    }

    fun publish() {
        _sharedState.value = snapshot()
    }

    companion object {
        private const val PREFS_NAME = "hasini_offline_gemma_prefs"
        private const val KEY_ENABLED = "gemma_enabled"
        private const val KEY_MODEL_PATH = "gemma_model_path"
        private const val KEY_FILE_NAME = "gemma_file_name"
        private const val KEY_SIZE_MB = "gemma_size_mb"
        private const val KEY_STATUS_NOTE = "gemma_status_note"

        private val _sharedState = MutableStateFlow(OfflineModelConfigSnapshot())
        val sharedState: StateFlow<OfflineModelConfigSnapshot> = _sharedState.asStateFlow()

        fun getModelsDirectory(context: Context): File {
            val base = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.applicationContext.filesDir, "downloads")
            return File(base, "models").apply {
                if (!exists()) mkdirs()
            }
        }

        fun discoverDownloadedModel(context: Context): File? {
            val dir = getModelsDirectory(context)
            val candidates = dir.listFiles()?.filter { file ->
                file.isFile &&
                    file.length() > 0L &&
                    (file.name.endsWith(".task", ignoreCase = true) ||
                        file.name.endsWith(".bin", ignoreCase = true))
            }.orEmpty()
            return candidates.maxByOrNull { it.lastModified() }
        }
    }
}
