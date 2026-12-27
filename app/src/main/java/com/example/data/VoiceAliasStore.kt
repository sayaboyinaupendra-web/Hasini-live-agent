package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class VoiceAlias(
    val id: String = UUID.randomUUID().toString(),
    val heardPhrase: String,
    val targetCommand: String,
    val targetLabel: String = targetCommand,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class VoiceAliasPreset(
    val label: String,
    val command: String
)

/**
 * Stores user-trained voice phrase -> command mappings for <1ms instant exact lookup
 * inside [com.example.ai.QuickCommandParser]. Ideal for personal Telugu/Tanglish accents
 * where SpeechRecognizer consistently hears a slightly different phrase.
 */
object VoiceAliasStore {
    private const val PREFS_NAME = "hasini_voice_aliases"
    private const val KEY_ALIASES_JSON = "aliases_json"
    private const val MAX_ALIASES = 60

    val PRESETS: List<VoiceAliasPreset> = listOf(
        VoiceAliasPreset("Open Settings", "open settings"),
        VoiceAliasPreset("Torch ON", "torch on"),
        VoiceAliasPreset("Torch OFF", "torch off"),
        VoiceAliasPreset("Open WhatsApp", "open whatsapp"),
        VoiceAliasPreset("Open Wi-Fi", "open wifi settings"),
        VoiceAliasPreset("Stop Mic", "stop listening")
    )

    private val _aliases = MutableStateFlow<List<VoiceAlias>>(emptyList())
    val aliases: StateFlow<List<VoiceAlias>> = _aliases.asStateFlow()

    @Volatile
    private var exactIndex: Map<String, String> = emptyMap()

    @Volatile
    private var initialized = false

    private val stripRegex = Regex("[,.;:!?\"'`()\\[\\]{}।\\u200B-\\u200D\\uFEFF]+")
    private val wsRegex = Regex("\\s+")

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            val raw = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ALIASES_JSON, null)
            val parsed = decodeJson(raw)
            _aliases.value = parsed
            rebuildIndex(parsed)
            initialized = true
        }
    }

    fun warmUp(context: Context) {
        init(context)
    }

    /**
     * O(1) normalized exact lookup (<1ms). Returns the mapped target command or null.
     */
    fun matchExact(rawInput: String): String? {
        val index = exactIndex
        if (index.isEmpty() || rawInput.isBlank()) return null
        val norm = normalize(rawInput)
        if (norm.isEmpty()) return null
        return index[norm]
    }

    /**
     * Also checks after stripping common leading wake words so "hasini <alias>" works in <1ms.
     */
    fun matchExactWithOptionalWake(rawInput: String, strippedInput: String): String? {
        matchExact(rawInput)?.let { return it }
        if (strippedInput != rawInput) {
            matchExact(strippedInput)?.let { return it }
        }
        return null
    }

    fun addOrUpdate(
        context: Context,
        heardPhrase: String,
        targetCommand: String,
        targetLabel: String = targetCommand
    ): Boolean {
        init(context)
        val cleanHeard = heardPhrase.trim()
        val cleanTarget = targetCommand.trim()
        val normHeard = normalize(cleanHeard)
        if (normHeard.length < 2 || cleanTarget.isBlank()) return false

        val current = _aliases.value.toMutableList()
        current.removeAll { normalize(it.heardPhrase) == normHeard }
        current.add(
            0,
            VoiceAlias(
                heardPhrase = cleanHeard,
                targetCommand = cleanTarget,
                targetLabel = targetLabel.ifBlank { cleanTarget }
            )
        )
        val trimmed = current.take(MAX_ALIASES)
        persist(context, trimmed)
        return true
    }

    fun remove(context: Context, id: String) {
        init(context)
        val updated = _aliases.value.filterNot { it.id == id }
        persist(context, updated)
    }

    fun clearAll(context: Context) {
        init(context)
        persist(context, emptyList())
    }

    fun getAll(context: Context): List<VoiceAlias> {
        init(context)
        return _aliases.value
    }

    fun replaceAll(context: Context, list: List<VoiceAlias>) {
        init(context)
        persist(context, list.take(MAX_ALIASES))
    }

    private fun persist(context: Context, list: List<VoiceAlias>) {
        _aliases.value = list
        rebuildIndex(list)
        val json = encodeJson(list)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ALIASES_JSON, json)
            .apply()
    }

    private fun rebuildIndex(list: List<VoiceAlias>) {
        val map = HashMap<String, String>(list.size * 2)
        for (alias in list) {
            val key = normalize(alias.heardPhrase)
            if (key.isNotEmpty()) {
                map[key] = alias.targetCommand
            }
        }
        exactIndex = map
    }

    fun normalize(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(stripRegex, " ")
            .replace(wsRegex, " ")
            .trim()

    private fun encodeJson(list: List<VoiceAlias>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("heardPhrase", item.heardPhrase)
                    .put("targetCommand", item.targetCommand)
                    .put("targetLabel", item.targetLabel)
                    .put("createdAtMs", item.createdAtMs)
            )
        }
        return arr.toString()
    }

    private fun decodeJson(raw: String?): List<VoiceAlias> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val heard = obj.optString("heardPhrase").trim()
                    val target = obj.optString("targetCommand").trim()
                    if (heard.isEmpty() || target.isEmpty()) continue
                    add(
                        VoiceAlias(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            heardPhrase = heard,
                            targetCommand = target,
                            targetLabel = obj.optString("targetLabel").ifBlank { target },
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
