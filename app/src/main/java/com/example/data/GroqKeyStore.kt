package com.example.data

import android.content.Context

/**
 * Stores the optional user-provided Groq API key locally in private SharedPreferences.
 * Trimmed on both save and read; never hardcoded or logged.
 */
class GroqKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getApiKey(): String = prefs.getString(KEY_GROQ_API, "").orEmpty().trim()

    fun saveApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        val previous = getApiKey()
        val editor = prefs.edit().putString(KEY_GROQ_API, cleaned)
        if (cleaned != previous) {
            editor.remove(KEY_SELECTED_MODEL)
        }
        editor.apply()
    }

    fun getSelectedModel(): String = prefs.getString(KEY_SELECTED_MODEL, "").orEmpty().trim()

    fun saveSelectedModel(modelId: String) {
        val cleaned = modelId.trim()
        if (cleaned.isNotBlank()) {
            prefs.edit().putString(KEY_SELECTED_MODEL, cleaned).apply()
        }
    }

    fun clearApiKey() {
        prefs.edit()
            .remove(KEY_GROQ_API)
            .remove(KEY_SELECTED_MODEL)
            .apply()
    }

    fun hasApiKey(): Boolean = getApiKey().isNotBlank()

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
        private const val PREFS_NAME = "voiceagent_groq_prefs"
        private const val KEY_GROQ_API = "groq_api_key"
        private const val KEY_SELECTED_MODEL = "groq_selected_model"
    }
}
