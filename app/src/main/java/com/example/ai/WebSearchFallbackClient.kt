package com.example.ai

import android.util.Log
import com.example.data.GeminiDiagnosticsLog
import com.example.data.SearchProviderKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class WebSearchSnippetsResult(
    val providerName: String,
    val snippetsText: String
)

/**
 * Optional live web search fallback using Firecrawl (`POST /v1/search`) or TinySearch REST API.
 * Uses the shared OkHttpClient (5s connect, 10s read) strictly on [Dispatchers.IO].
 * Logs errors only to [GeminiDiagnosticsLog] and returns null on failure so the LLM chain proceeds smoothly.
 */
class WebSearchFallbackClient(
    private val client: OkHttpClient = HttpClientProvider.sharedClient
) {
    suspend fun fetchSnippets(
        query: String,
        apiKey: String,
        kind: SearchProviderKind,
        locationContext: String? = null,
        maxResults: Int = 5
    ): WebSearchSnippetsResult? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanQuery = buildString {
            append(query.trim())
            if (!locationContext.isNullOrBlank()) {
                append(" near ")
                append(locationContext.trim())
            }
        }.trim()
        if (cleanKey.isBlank() || cleanQuery.isBlank()) return@withContext null

        val resolvedKind = when (kind) {
            SearchProviderKind.FIRECRAWL -> SearchProviderKind.FIRECRAWL
            SearchProviderKind.TINYSEARCH -> SearchProviderKind.TINYSEARCH
            SearchProviderKind.AUTO -> {
                if (cleanKey.startsWith("fc-", ignoreCase = true)) {
                    SearchProviderKind.FIRECRAWL
                } else {
                    SearchProviderKind.FIRECRAWL
                }
            }
        }

        if (kind == SearchProviderKind.AUTO && !cleanKey.startsWith("fc-", ignoreCase = true)) {
            // Try Firecrawl first, then TinySearch silently in AUTO mode for non-fc keys
            fetchFromFirecrawl(cleanQuery, cleanKey, maxResults)?.let { return@withContext it }
            return@withContext fetchFromTinySearch(cleanQuery, cleanKey, maxResults)
        }

        when (resolvedKind) {
            SearchProviderKind.FIRECRAWL -> fetchFromFirecrawl(cleanQuery, cleanKey, maxResults)
            SearchProviderKind.TINYSEARCH -> fetchFromTinySearch(cleanQuery, cleanKey, maxResults)
            SearchProviderKind.AUTO -> fetchFromFirecrawl(cleanQuery, cleanKey, maxResults)
        }
    }

    private fun fetchFromFirecrawl(
        query: String,
        apiKey: String,
        maxResults: Int
    ): WebSearchSnippetsResult? = runCatching {
        val payload = JSONObject()
            .put("query", query)
            .put("limit", maxResults.coerceIn(1, 8))
        val request = Request.Builder()
            .url(FIRECRAWL_SEARCH_URL)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                GeminiDiagnosticsLog.recordFailure(
                    "Firecrawl Search",
                    response.code,
                    "Firecrawl HTTP ${response.code}: ${extractErrorMessage(body)}"
                )
                return null
            }
            val snippets = extractSnippets(body, arrayKey = "data")
            if (snippets.isBlank()) return null
            WebSearchSnippetsResult(providerName = "Firecrawl", snippetsText = snippets)
        }
    }.onFailure { e ->
        Log.d(TAG, "Firecrawl search skipped: ${e.javaClass.simpleName}")
        GeminiDiagnosticsLog.recordFailure("Firecrawl Search", null, e.message ?: e.javaClass.simpleName)
    }.getOrNull()

    private fun fetchFromTinySearch(
        query: String,
        apiKeyOrUrl: String,
        maxResults: Int
    ): WebSearchSnippetsResult? = runCatching {
        val isCustomUrl = apiKeyOrUrl.startsWith("http://", ignoreCase = true) ||
            apiKeyOrUrl.startsWith("https://", ignoreCase = true)
        val url = if (isCustomUrl) {
            apiKeyOrUrl.trimEnd('/') + if (apiKeyOrUrl.contains("/search")) "" else "/search"
        } else {
            TINYSEARCH_DEFAULT_URL
        }
        val payload = JSONObject()
            .put("query", query)
            .put("limit", maxResults.coerceIn(1, 8))

        val builder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (!isCustomUrl) {
            builder.addHeader("Authorization", "Bearer $apiKeyOrUrl")
        }

        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                GeminiDiagnosticsLog.recordFailure(
                    "TinySearch",
                    response.code,
                    "TinySearch HTTP ${response.code}: ${extractErrorMessage(body)}"
                )
                return null
            }
            val snippets = extractSnippets(body, arrayKey = "results")
                .ifBlank { extractSnippets(body, arrayKey = "data") }
            if (snippets.isBlank()) return null
            WebSearchSnippetsResult(providerName = "TinySearch", snippetsText = snippets)
        }
    }.onFailure { e ->
        Log.d(TAG, "TinySearch skipped: ${e.javaClass.simpleName}")
        GeminiDiagnosticsLog.recordFailure("TinySearch", null, e.message ?: e.javaClass.simpleName)
    }.getOrNull()

    private fun extractSnippets(rawJson: String, arrayKey: String): String {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return ""
        val arr: JSONArray = root.optJSONArray(arrayKey) ?: return ""
        val lines = mutableListOf<String>()
        for (i in 0 until arr.length().coerceAtMost(6)) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val desc = item.optString("description")
                .ifBlank { item.optString("snippet") }
                .ifBlank { item.optString("content") }
                .ifBlank { item.optString("markdown") }
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(260)
            if (title.isBlank() && desc.isBlank()) continue
            val combined = listOf(title, desc).filter { it.isNotBlank() }.joinToString(": ")
            lines.add("${i + 1}. $combined")
        }
        return lines.joinToString("\n").take(1600)
    }

    private fun extractErrorMessage(body: String): String = runCatching {
        val obj = JSONObject(body)
        obj.optString("error").ifBlank { obj.optString("message") }
    }.getOrDefault(body.take(180))

    companion object {
        private const val TAG = "WebSearchFallback"
        private const val FIRECRAWL_SEARCH_URL = "https://api.firecrawl.dev/v1/search"
        private const val TINYSEARCH_DEFAULT_URL = "https://api.tinysearch.dev/v1/search"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
