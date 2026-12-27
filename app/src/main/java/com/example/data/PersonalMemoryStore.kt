package com.example.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val keywords: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Lightweight local long-term personal memory stored privately in SharedPreferences JSON.
 * Writes are serialized strictly off the main thread on [Dispatchers.IO].
 * Supports fast keyword search for prompt injection and offline exact recall.
 */
class PersonalMemoryStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val _facts = MutableStateFlow(loadAll())
    val facts: StateFlow<List<MemoryFact>> = _facts.asStateFlow()

    fun getAll(): List<MemoryFact> = _facts.value

    fun addFact(rawText: String): MemoryFact? {
        val clean = rawText.trim()
        if (clean.length < 2) return null
        val keywords = extractKeywords(clean)
        val updated = _facts.value.toMutableList()
        val dupIdx = updated.indexOfFirst { it.text.equals(clean, ignoreCase = true) }
        val entry = MemoryFact(
            id = if (dupIdx >= 0) updated[dupIdx].id else UUID.randomUUID().toString(),
            text = clean,
            keywords = keywords,
            timestampMs = System.currentTimeMillis()
        )
        if (dupIdx >= 0) updated.removeAt(dupIdx)
        updated.add(0, entry)
        persist(updated.take(MAX_FACTS))
        return entry
    }

    fun remove(id: String) {
        persist(_facts.value.filterNot { it.id == id })
    }

    fun clearAll() {
        persist(emptyList())
    }

    /**
     * Quickly ranks stored personal facts matching [query] using keyword overlap.
     * Executes purely in memory in <1ms with zero disk/network overhead.
     */
    fun searchRelevant(query: String, maxResults: Int = 4): List<MemoryFact> {
        val list = _facts.value
        if (list.isEmpty()) return emptyList()
        val queryTokens = extractKeywords(query)
        val normQuery = query.lowercase(Locale.ROOT)
        if (queryTokens.isEmpty() && normQuery.length < 3) return emptyList()

        return list
            .map { fact ->
                val overlap = fact.keywords.count { it in queryTokens }
                val subBonus = if (fact.keywords.any { it.length >= 3 && normQuery.contains(it) }) 2 else 0
                val score = overlap * 2 + subBonus
                fact to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<MemoryFact, Int>> { it.second }.thenByDescending { it.first.timestampMs })
            .take(maxResults)
            .map { it.first }
    }

    /**
     * Returns an offline direct match when the user explicitly asks to recall a saved fact
     * and one fact clearly matches strongly.
     */
    fun findDirectOfflineRecall(query: String): MemoryFact? {
        val lower = query.lowercase(Locale.ROOT)
        val isRecallCue = listOf(
            "remember", "what is my", "what's my", "where is my", "where's my",
            "gurtunda", "gurtu", "naa ", "ekkada", "entidhi", "గుర్తుందా", "ఎక్కడ", "ఏంటి", "याद है", "कहाँ है"
        ).any { lower.contains(it) }
        if (!isRecallCue) return null
        return searchRelevant(query, maxResults = 1).firstOrNull()
    }

    fun formatForPrompt(query: String, maxResults: Int = 4): String {
        val matches = searchRelevant(query, maxResults = maxResults)
        if (matches.isEmpty()) return ""
        return matches.joinToString("\n") { "- ${it.text}" }
    }

    private fun loadAll(): List<MemoryFact> {
        val raw = prefs.getString(KEY_FACTS_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "").trim()
                    if (text.isBlank()) continue
                    val kwArr = obj.optJSONArray("keywords")
                    val kws = if (kwArr != null) {
                        List(kwArr.length()) { idx -> kwArr.optString(idx) }.filter { it.isNotBlank() }
                    } else {
                        extractKeywords(text)
                    }
                    add(
                        MemoryFact(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            text = text,
                            keywords = kws,
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<MemoryFact>) {
        val snapshot = list.take(MAX_FACTS)
        _facts.value = snapshot
        ioScope.launch {
            val arr = JSONArray()
            for (fact in snapshot) {
                val kwArr = JSONArray()
                fact.keywords.forEach { kwArr.put(it) }
                arr.put(
                    JSONObject()
                        .put("id", fact.id)
                        .put("text", fact.text)
                        .put("keywords", kwArr)
                        .put("timestampMs", fact.timestampMs)
                )
            }
            prefs.edit().putString(KEY_FACTS_JSON, arr.toString()).commit()
        }
    }

    private fun extractKeywords(text: String): List<String> {
        val cleaned = text.lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`()\\[\\]{}—–\\-:/]+"), " ")
        return cleaned.split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()
            .take(16)
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_personal_memory"
        private const val KEY_FACTS_JSON = "facts_json"
        private const val MAX_FACTS = 100
        private val STOP_WORDS = setOf(
            "the", "and", "for", "that", "this", "with", "from", "are", "was", "have",
            "has", "had", "not", "but", "what", "when", "where", "who", "how", "can",
            "will", "you", "your", "my", "me", "is", "in", "on", "at", "to", "of", "it",
            "be", "as", "an", "am", "do", "did", "idi", "oka", "nenu", "naa"
        )

        @Volatile
        private var instance: PersonalMemoryStore? = null

        fun getInstance(context: Context): PersonalMemoryStore {
            return instance ?: synchronized(this) {
                instance ?: PersonalMemoryStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
