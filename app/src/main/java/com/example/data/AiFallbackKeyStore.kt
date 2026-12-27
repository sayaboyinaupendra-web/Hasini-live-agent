package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SearchProviderKind(val code: String, val label: String) {
    AUTO("auto", "Auto"),
    FIRECRAWL("firecrawl", "Firecrawl"),
    TINYSEARCH("tinysearch", "TinySearch");

    companion object {
        fun fromCode(code: String?): SearchProviderKind = when (code?.lowercase()) {
            "firecrawl" -> FIRECRAWL
            "tinysearch" -> TINYSEARCH
            else -> AUTO
        }
    }
}

data class AiFallbackKeysSnapshot(
    val openRouterKey: String = "",
    val openRouterModel: String = AiFallbackKeyStore.DEFAULT_OPENROUTER_MODEL,
    val cloudflareAccountId: String = "",
    val cloudflareApiToken: String = "",
    val cloudflareModel: String = AiFallbackKeyStore.DEFAULT_CLOUDFLARE_MODEL,
    val mistralApiKey: String = "",
    val mistralModel: String = AiFallbackKeyStore.DEFAULT_MISTRAL_MODEL,
    val searchApiKey: String = "",
    val searchProviderKind: SearchProviderKind = SearchProviderKind.AUTO
) {
    val hasOpenRouter: Boolean get() = openRouterKey.isNotBlank()
    val hasCloudflare: Boolean get() = cloudflareAccountId.isNotBlank() && cloudflareApiToken.isNotBlank()
    val hasMistral: Boolean get() = mistralApiKey.isNotBlank()
    val hasSearchFallback: Boolean get() = searchApiKey.isNotBlank()

    val configuredCount: Int
        get() = listOf(hasOpenRouter, hasCloudflare, hasMistral, hasSearchFallback).count { it }
}

/**
 * Stores optional backup AI provider API keys and model preferences locally in private
 * SharedPreferences. All keys are optional, trimmed on save/read, never hardcoded or logged.
 */
class AiFallbackKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun snapshot(): AiFallbackKeysSnapshot = AiFallbackKeysSnapshot(
        openRouterKey = getOpenRouterKey(),
        openRouterModel = getOpenRouterModel(),
        cloudflareAccountId = getCloudflareAccountId(),
        cloudflareApiToken = getCloudflareApiToken(),
        cloudflareModel = getCloudflareModel(),
        mistralApiKey = getMistralApiKey(),
        mistralModel = getMistralModel(),
        searchApiKey = getSearchApiKey(),
        searchProviderKind = getSearchProviderKind()
    )

    fun getOpenRouterKey(): String = prefs.getString(KEY_OPENROUTER_API, "").orEmpty().trim()
    fun getOpenRouterModel(): String = prefs.getString(KEY_OPENROUTER_MODEL, "")
        .orEmpty()
        .trim()
        .ifBlank { DEFAULT_OPENROUTER_MODEL }

    fun getCloudflareAccountId(): String = prefs.getString(KEY_CF_ACCOUNT_ID, "").orEmpty().trim()
    fun getCloudflareApiToken(): String = prefs.getString(KEY_CF_API_TOKEN, "").orEmpty().trim()
    fun getCloudflareModel(): String = prefs.getString(KEY_CF_MODEL, "")
        .orEmpty()
        .trim()
        .ifBlank { DEFAULT_CLOUDFLARE_MODEL }

    fun getMistralApiKey(): String = prefs.getString(KEY_MISTRAL_API, "").orEmpty().trim()
    fun getMistralModel(): String = prefs.getString(KEY_MISTRAL_MODEL, "")
        .orEmpty()
        .trim()
        .ifBlank { DEFAULT_MISTRAL_MODEL }

    fun getSearchApiKey(): String = prefs.getString(KEY_SEARCH_API, "").orEmpty().trim()
    fun getSearchProviderKind(): SearchProviderKind =
        SearchProviderKind.fromCode(prefs.getString(KEY_SEARCH_KIND, SearchProviderKind.AUTO.code))

    fun saveOpenRouter(rawKey: String, rawModel: String) {
        val editor = prefs.edit()
        val cleanedKey = rawKey.trim()
        if (cleanedKey.isNotBlank()) editor.putString(KEY_OPENROUTER_API, cleanedKey)
        val cleanedModel = rawModel.trim().ifBlank { DEFAULT_OPENROUTER_MODEL }
        editor.putString(KEY_OPENROUTER_MODEL, cleanedModel)
        editor.apply()
        publish()
    }

    fun clearOpenRouter() {
        prefs.edit()
            .remove(KEY_OPENROUTER_API)
            .remove(KEY_OPENROUTER_MODEL)
            .apply()
        publish()
    }

    fun saveCloudflare(rawAccountId: String, rawToken: String, rawModel: String = "") {
        val editor = prefs.edit()
        val cleanedAcc = rawAccountId.trim()
        val cleanedTok = rawToken.trim()
        if (cleanedAcc.isNotBlank()) editor.putString(KEY_CF_ACCOUNT_ID, cleanedAcc)
        if (cleanedTok.isNotBlank()) editor.putString(KEY_CF_API_TOKEN, cleanedTok)
        val cleanedModel = rawModel.trim().ifBlank { DEFAULT_CLOUDFLARE_MODEL }
        editor.putString(KEY_CF_MODEL, cleanedModel)
        editor.apply()
        publish()
    }

    fun clearCloudflare() {
        prefs.edit()
            .remove(KEY_CF_ACCOUNT_ID)
            .remove(KEY_CF_API_TOKEN)
            .remove(KEY_CF_MODEL)
            .apply()
        publish()
    }

    fun saveMistral(rawKey: String, rawModel: String = "") {
        val editor = prefs.edit()
        val cleanedKey = rawKey.trim()
        if (cleanedKey.isNotBlank()) editor.putString(KEY_MISTRAL_API, cleanedKey)
        val cleanedModel = rawModel.trim().ifBlank { DEFAULT_MISTRAL_MODEL }
        editor.putString(KEY_MISTRAL_MODEL, cleanedModel)
        editor.apply()
        publish()
    }

    fun clearMistral() {
        prefs.edit()
            .remove(KEY_MISTRAL_API)
            .remove(KEY_MISTRAL_MODEL)
            .apply()
        publish()
    }

    fun saveSearchFallback(rawKey: String, kind: SearchProviderKind) {
        val editor = prefs.edit()
        val cleanedKey = rawKey.trim()
        if (cleanedKey.isNotBlank()) editor.putString(KEY_SEARCH_API, cleanedKey)
        editor.putString(KEY_SEARCH_KIND, kind.code)
        editor.apply()
        publish()
    }

    fun clearSearchFallback() {
        prefs.edit()
            .remove(KEY_SEARCH_API)
            .putString(KEY_SEARCH_KIND, SearchProviderKind.AUTO.code)
            .apply()
        publish()
    }

    fun publish() {
        _sharedState.value = snapshot()
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_ai_fallback_prefs"
        private const val KEY_OPENROUTER_API = "openrouter_api_key"
        private const val KEY_OPENROUTER_MODEL = "openrouter_model"
        private const val KEY_CF_ACCOUNT_ID = "cloudflare_account_id"
        private const val KEY_CF_API_TOKEN = "cloudflare_api_token"
        private const val KEY_CF_MODEL = "cloudflare_model"
        private const val KEY_MISTRAL_API = "mistral_api_key"
        private const val KEY_MISTRAL_MODEL = "mistral_model"
        private const val KEY_SEARCH_API = "search_fallback_api_key"
        private const val KEY_SEARCH_KIND = "search_fallback_kind"

        const val DEFAULT_OPENROUTER_MODEL = "openrouter/free"
        const val DEFAULT_CLOUDFLARE_MODEL = "@cf/meta/llama-3.1-8b-instruct"
        const val DEFAULT_MISTRAL_MODEL = "mistral-small-latest"

        private val _sharedState = MutableStateFlow(AiFallbackKeysSnapshot())
        val sharedState: StateFlow<AiFallbackKeysSnapshot> = _sharedState.asStateFlow()

        fun mask(raw: String): String {
            val clean = raw.trim()
            if (clean.isBlank()) return ""
            return if (clean.length <= 8) {
                "••••" + clean.takeLast(2)
            } else {
                clean.take(4) + "••••••" + clean.takeLast(4)
            }
        }
    }
}
