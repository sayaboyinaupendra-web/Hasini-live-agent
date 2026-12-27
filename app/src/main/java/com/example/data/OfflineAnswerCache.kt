package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class CachedOfflineAnswer(
    val id: String,
    val question: String,
    val normalizedQuestion: String,
    val answer: String,
    val sourceEngine: String,
    val languageCode: String,
    val updatedAtMillis: Long
)

data class CustomOfflineFact(
    val id: String,
    val question: String,
    val answer: String,
    val category: String = "Personal",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class OfflineCacheSnapshot(
    val cachedAnswersCount: Int = 0,
    val customFacts: List<CustomOfflineFact> = emptyList(),
    val lastUpdatedAtMillis: Long = 0L
)

/**
 * Local JSON-backed cache (private SharedPreferences) storing:
 * 1) Automatically cached successful Groq/Gemini/AI answers so repeated questions
 *    work instantly offline with zero API calls.
 * 2) User-authored custom offline Q&A facts (tech, legal, personal, Telugu/English)
 *    that persist permanently even when the auto-cache is cleared.
 */
class OfflineAnswerCache private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    private val _state = MutableStateFlow(OfflineCacheSnapshot())
    val state: StateFlow<OfflineCacheSnapshot> = _state.asStateFlow()

    init {
        publishLockedState()
    }

    fun cacheAnswer(
        question: String,
        answer: String,
        sourceEngine: String,
        languageCode: String
    ) {
        val cleanQ = question.trim()
        val cleanA = answer.trim()
        if (cleanQ.length < 3 || cleanA.length < 4) return
        // Avoid caching generic error/fallback messages or super huge temporary payloads
        if (sourceEngine.contains("Offline", ignoreCase = true)) return
        val normalized = normalizeQuery(cleanQ)
        if (normalized.isBlank()) return

        synchronized(lock) {
            val current = readCachedAnswersLocked().toMutableList()
            val existingIdx = current.indexOfFirst { it.normalizedQuestion == normalized }
            val now = System.currentTimeMillis()
            val entry = CachedOfflineAnswer(
                id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
                question = cleanQ.take(240),
                normalizedQuestion = normalized.take(240),
                answer = cleanA.take(MAX_ANSWER_CHARS),
                sourceEngine = sourceEngine.ifBlank { "AI" },
                languageCode = languageCode.ifBlank { "te" },
                updatedAtMillis = now
            )
            if (existingIdx >= 0) {
                current[existingIdx] = entry
            } else {
                current.add(0, entry)
            }
            // Keep the most recent MAX_CACHED_ENTRIES
            val trimmed = current
                .sortedByDescending { it.updatedAtMillis }
                .take(MAX_CACHED_ENTRIES)
            writeCachedAnswersLocked(trimmed)
            publishLockedState(trimmed, readCustomFactsLocked())
        }
    }

    fun findBestMatch(query: String): Pair<String, String>? {
        val normQuery = normalizeQuery(query)
        if (normQuery.isBlank()) return null
        val queryTokens = tokenize(normQuery)

        synchronized(lock) {
            // 1) User-taught custom offline Q&A facts ALWAYS win first!
            val customFacts = readCustomFactsLocked()
            val customMatch = scoreCustomFacts(normQuery, queryTokens, customFacts)
            if (customMatch != null) {
                return customMatch.answer to "Custom Fact: ${customMatch.category}"
            }

            // 2) Previously cached successful Groq/Gemini answers
            val cached = readCachedAnswersLocked()
            val cachedMatch = scoreCachedAnswers(normQuery, queryTokens, cached)
            if (cachedMatch != null) {
                return cachedMatch.answer to "Cached (${cachedMatch.sourceEngine})"
            }
        }
        return null
    }

    fun saveCustomFact(
        question: String,
        answer: String,
        category: String = "Personal",
        editingId: String? = null
    ): CustomOfflineFact? {
        val cleanQ = question.trim()
        val cleanA = answer.trim()
        val cleanCat = category.trim().ifBlank { "Personal" }
        if (cleanQ.isBlank() || cleanA.isBlank()) return null

        synchronized(lock) {
            val current = readCustomFactsLocked().toMutableList()
            val now = System.currentTimeMillis()
            val existingIdx = if (!editingId.isNullOrBlank()) {
                current.indexOfFirst { it.id == editingId }
            } else {
                current.indexOfFirst { normalizeQuery(it.question) == normalizeQuery(cleanQ) }
            }
            val fact = CustomOfflineFact(
                id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
                question = cleanQ.take(240),
                answer = cleanA.take(MAX_ANSWER_CHARS),
                category = cleanCat.take(40),
                updatedAtMillis = now
            )
            if (existingIdx >= 0) {
                current[existingIdx] = fact
            } else {
                current.add(0, fact)
            }
            writeCustomFactsLocked(current)
            publishLockedState(readCachedAnswersLocked(), current)
            return fact
        }
    }

    fun deleteCustomFact(id: String) {
        synchronized(lock) {
            val updated = readCustomFactsLocked().filterNot { it.id == id }
            writeCustomFactsLocked(updated)
            publishLockedState(readCachedAnswersLocked(), updated)
        }
    }

    /** Clears only auto-cached AI answers; keeps manually taught custom Q&A facts safe. */
    fun clearCachedAnswers() {
        synchronized(lock) {
            prefs.edit().remove(KEY_CACHED_ANSWERS).apply()
            publishLockedState(emptyList(), readCustomFactsLocked())
        }
    }

    fun getSnapshot(): OfflineCacheSnapshot = _state.value

    fun getCustomFacts(): List<CustomOfflineFact> = synchronized(lock) {
        readCustomFactsLocked()
    }

    fun replaceCustomFacts(facts: List<CustomOfflineFact>) {
        synchronized(lock) {
            writeCustomFactsLocked(facts)
            publishLockedState(readCachedAnswersLocked(), facts)
        }
    }

    private fun scoreCustomFacts(
        normQuery: String,
        queryTokens: Set<String>,
        facts: List<CustomOfflineFact>
    ): CustomOfflineFact? {
        var bestFact: CustomOfflineFact? = null
        var bestScore = 0.0
        for (fact in facts) {
            val normFact = normalizeQuery(fact.question)
            if (normFact.isBlank()) continue
            val score = computeSimilarity(normQuery, queryTokens, normFact)
            if (score > bestScore && score >= CUSTOM_MATCH_THRESHOLD) {
                bestScore = score
                bestFact = fact
            }
        }
        return bestFact
    }

    private fun scoreCachedAnswers(
        normQuery: String,
        queryTokens: Set<String>,
        entries: List<CachedOfflineAnswer>
    ): CachedOfflineAnswer? {
        var bestEntry: CachedOfflineAnswer? = null
        var bestScore = 0.0
        for (entry in entries) {
            val score = computeSimilarity(normQuery, queryTokens, entry.normalizedQuestion)
            if (score > bestScore && score >= CACHE_MATCH_THRESHOLD) {
                bestScore = score
                bestEntry = entry
            }
        }
        return bestEntry
    }

    private fun computeSimilarity(
        normQuery: String,
        queryTokens: Set<String>,
        normTarget: String
    ): Double {
        if (normQuery == normTarget) return 1.0
        if (normQuery.length >= 6 && normTarget.length >= 6) {
            if (normQuery.contains(normTarget) || normTarget.contains(normQuery)) {
                val ratio = minOf(normQuery.length, normTarget.length).toDouble() /
                    maxOf(normQuery.length, normTarget.length).toDouble()
                if (ratio >= 0.55) return 0.85
            }
        }
        if (queryTokens.isEmpty()) return 0.0
        val targetTokens = tokenize(normTarget)
        if (targetTokens.isEmpty()) return 0.0
        val overlap = queryTokens.intersect(targetTokens).size.toDouble()
        if (overlap == 0.0) return 0.0
        val union = queryTokens.union(targetTokens).size.toDouble()
        val jaccard = overlap / union
        val recall = overlap / queryTokens.size.toDouble()
        return (jaccard * 0.55) + (recall * 0.45)
    }

    private fun readCachedAnswersLocked(): List<CachedOfflineAnswer> {
        val raw = prefs.getString(KEY_CACHED_ANSWERS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("question").trim()
                    val a = obj.optString("answer").trim()
                    if (q.isBlank() || a.isBlank()) continue
                    add(
                        CachedOfflineAnswer(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            question = q,
                            normalizedQuestion = obj.optString("norm").ifBlank { normalizeQuery(q) },
                            answer = a,
                            sourceEngine = obj.optString("engine").ifBlank { "AI" },
                            languageCode = obj.optString("lang").ifBlank { "te" },
                            updatedAtMillis = obj.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeCachedAnswersLocked(items: List<CachedOfflineAnswer>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("question", item.question)
                    .put("norm", item.normalizedQuestion)
                    .put("answer", item.answer)
                    .put("engine", item.sourceEngine)
                    .put("lang", item.languageCode)
                    .put("ts", item.updatedAtMillis)
            )
        }
        prefs.edit().putString(KEY_CACHED_ANSWERS, arr.toString()).apply()
    }

    private fun readCustomFactsLocked(): List<CustomOfflineFact> {
        val raw = prefs.getString(KEY_CUSTOM_FACTS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("question").trim()
                    val a = obj.optString("answer").trim()
                    if (q.isBlank() || a.isBlank()) continue
                    add(
                        CustomOfflineFact(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            question = q,
                            answer = a,
                            category = obj.optString("category").ifBlank { "Personal" },
                            updatedAtMillis = obj.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeCustomFactsLocked(items: List<CustomOfflineFact>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("question", item.question)
                    .put("answer", item.answer)
                    .put("category", item.category)
                    .put("ts", item.updatedAtMillis)
            )
        }
        prefs.edit().putString(KEY_CUSTOM_FACTS, arr.toString()).apply()
    }

    private fun publishLockedState(
        cached: List<CachedOfflineAnswer> = readCachedAnswersLocked(),
        facts: List<CustomOfflineFact> = readCustomFactsLocked()
    ) {
        _state.value = OfflineCacheSnapshot(
            cachedAnswersCount = cached.size,
            customFacts = facts,
            lastUpdatedAtMillis = maxOf(
                cached.maxOfOrNull { it.updatedAtMillis } ?: 0L,
                facts.maxOfOrNull { it.updatedAtMillis } ?: 0L
            )
        )
    }

    companion object {
        private const val PREFS_NAME = "hasini_offline_answer_cache"
        private const val KEY_CACHED_ANSWERS = "cached_answers_json"
        private const val KEY_CUSTOM_FACTS = "custom_facts_json"
        private const val MAX_CACHED_ENTRIES = 150
        private const val MAX_ANSWER_CHARS = 3500
        private const val CUSTOM_MATCH_THRESHOLD = 0.50
        private const val CACHE_MATCH_THRESHOLD = 0.68

        private val STOP_WORDS = setOf(
            "the", "is", "are", "was", "were", "a", "an", "in", "on", "at", "of", "for", "to",
            "and", "or", "what", "how", "why", "when", "where", "who", "can", "you", "me", "my",
            "please", "tell", "give", "about", "mama", "hasini", "cheppu", "enti", "ela", "cheyali"
        )

        @Volatile
        private var instance: OfflineAnswerCache? = null

        fun getInstance(context: Context): OfflineAnswerCache =
            instance ?: synchronized(this) {
                instance ?: OfflineAnswerCache(context.applicationContext).also { instance = it }
            }

        fun normalizeQuery(raw: String): String = raw
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        fun tokenize(normalized: String): Set<String> = normalized
            .split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }
}
