package com.example.data

import android.content.Context

/**
 * Stores the user-provided Gemini API key locally in private SharedPreferences.
 * The key is never hardcoded or logged.
 */
class GeminiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getApiKey(): String = prefs.getString(KEY_GEMINI_API, "").orEmpty().trim()

    fun saveApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        prefs.edit().putString(KEY_GEMINI_API, cleaned).apply()
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_GEMINI_API).apply()
    }

    fun hasApiKey(): Boolean = getApiKey().isNotBlank()

    fun getSelectedModel(): String = prefs.getString(KEY_GEMINI_MODEL, "").orEmpty().trim()

    fun saveSelectedModel(modelId: String) {
        val cleaned = modelId.trim().removePrefix("models/")
        if (cleaned.isNotBlank()) {
            prefs.edit().putString(KEY_GEMINI_MODEL, cleaned).apply()
        }
    }

    fun clearSelectedModel() {
        prefs.edit().remove(KEY_GEMINI_MODEL).apply()
    }

    fun maskedPreview(): String {
        val key = getApiKey()
        if (key.isBlank()) return ""
        return if (key.length <= 8) {
            "••••" + key.takeLast(2)
        } else {
            key.take(4) + "••••••" + key.takeLast(4)
        }
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_gemini_prefs"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_selected_model"
    }
}
