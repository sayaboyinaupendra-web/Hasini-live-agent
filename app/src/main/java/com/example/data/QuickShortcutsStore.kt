package com.example.data

import android.content.Context
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.VoiceLanguage
import com.example.service.AppLauncher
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

enum class ShortcutActionKind(val code: String, val label: String) {
    CALL("call", "Call"),
    SMS("sms", "SMS"),
    MAP("map", "Map Link"),
    URL("url", "Website"),
    APP("app", "App");

    companion object {
        fun fromCode(code: String?): ShortcutActionKind =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CALL
    }
}

data class QuickShortcut(
    val id: String = UUID.randomUUID().toString(),
    val triggerPhrase: String,
    val actionKind: ShortcutActionKind,
    val targetValue: String
)

/**
 * Local 0ms custom voice shortcuts stored privately in SharedPreferences.
 * Example: "Amma" -> phone number, "Office" -> map link.
 */
class QuickShortcutsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val _shortcuts = MutableStateFlow(loadAll())
    val shortcuts: StateFlow<List<QuickShortcut>> = _shortcuts.asStateFlow()

    fun getAll(): List<QuickShortcut> = _shortcuts.value

    fun replaceAll(list: List<QuickShortcut>) {
        persist(list)
    }

    fun addOrUpdate(triggerPhrase: String, actionKind: ShortcutActionKind, targetValue: String): Boolean {
        val cleanTrigger = triggerPhrase.trim()
        val cleanTarget = targetValue.trim()
        if (cleanTrigger.length < 2 || cleanTarget.isBlank()) return false

        val updated = _shortcuts.value.toMutableList()
        val existingIndex = updated.indexOfFirst {
            normalize(it.triggerPhrase) == normalize(cleanTrigger)
        }
        val entry = QuickShortcut(
            id = if (existingIndex >= 0) updated[existingIndex].id else UUID.randomUUID().toString(),
            triggerPhrase = cleanTrigger,
            actionKind = actionKind,
            targetValue = cleanTarget
        )
        if (existingIndex >= 0) {
            updated[existingIndex] = entry
        } else {
            updated.add(0, entry)
        }
        persist(updated)
        return true
    }

    fun remove(id: String) {
        val updated = _shortcuts.value.filterNot { it.id == id }
        persist(updated)
    }

    fun clearAll() {
        persist(emptyList())
    }

    /**
     * Checks whether [rawTranscript] matches a saved local shortcut in 0ms.
     * Supports exact phrase ("Amma", "Office") as well as natural Telugu/English/Hindi
     * wrappers ("call Amma", "Amma ki call chey", "open Office", "Office route", etc.).
     */
    fun matchAsPlan(rawTranscript: String, language: VoiceLanguage): ParsedCommandPlan? {
        val list = _shortcuts.value
        if (list.isEmpty()) return null
        val norm = normalize(rawTranscript)
        if (norm.length < 2) return null

        val match = list
            .sortedByDescending { it.triggerPhrase.length }
            .firstOrNull { shortcut ->
                val trigger = normalize(shortcut.triggerPhrase)
                if (trigger.isBlank()) return@firstOrNull false
                if (norm == trigger) return@firstOrNull true
                // Allow concise wrapped utterances containing the trigger as a standalone token/phrase.
                val paddedNorm = " $norm "
                val isContained = paddedNorm.contains(" $trigger ")
                val wordCount = norm.split(' ').size
                if (!isContained || wordCount > 6) return@firstOrNull false
                when (shortcut.actionKind) {
                    ShortcutActionKind.CALL -> containsAny(norm, "call", "phone", "dial", "ring", "కాల్", "ఫోన్", "कॉल")
                    ShortcutActionKind.SMS -> containsAny(norm, "sms", "message", "text", "msg", "మెసేజ్", "मैसेज")
                    ShortcutActionKind.MAP -> containsAny(norm, "map", "route", "direction", "navigate", "go to", "open", "location", "దారి", "ఓపెన్", "మ్యాప్", "नक्शा", "रास्ता")
                    ShortcutActionKind.URL -> containsAny(norm, "open", "go to", "show", "website", "site", "ఓపెన్", "తెరువు", "खोलो")
                    ShortcutActionKind.APP -> containsAny(norm, "open", "launch", "start", "ఓపెన్", "తెరువు", "खोलो")
                }
            } ?: return null

        return buildPlanForShortcut(match, language)
    }

    private fun buildPlanForShortcut(
        shortcut: QuickShortcut,
        language: VoiceLanguage
    ): ParsedCommandPlan {
        val name = shortcut.triggerPhrase
        val (action, reply, intent) = when (shortcut.actionKind) {
            ShortcutActionKind.CALL -> Triple(
                AgentAction(AgentActionType.CALL_CONTACT, target = shortcut.targetValue, description = "Call $name"),
                when (language) {
                    VoiceLanguage.TELUGU -> "$name కు కాల్ చేస్తున్నాను."
                    VoiceLanguage.ENGLISH -> "Calling $name."
                },
                "Shortcut: Call $name"
            )
            ShortcutActionKind.SMS -> Triple(
                AgentAction(AgentActionType.SEND_SMS, target = shortcut.targetValue, description = "Send SMS to $name"),
                when (language) {
                    VoiceLanguage.TELUGU -> "$name కు మెసేజ్ సిద్ధం చేస్తున్నాను."
                    VoiceLanguage.ENGLISH -> "Preparing SMS for $name."
                },
                "Shortcut: SMS $name"
            )
            ShortcutActionKind.MAP -> {
                val targetUrl = buildMapTargetUrl(shortcut.targetValue)
                Triple(
                    AgentAction(AgentActionType.OPEN_URL, target = targetUrl, description = "Open map for $name"),
                    when (language) {
                        VoiceLanguage.TELUGU -> "$name మ్యాప్ తెరుస్తున్నాను."
                        VoiceLanguage.ENGLISH -> "Opening $name on Maps."
                    },
                    "Shortcut: Map $name"
                )
            }
            ShortcutActionKind.URL -> {
                val targetUrl = AppLauncher.normalizeUrl(shortcut.targetValue) ?: shortcut.targetValue
                Triple(
                    AgentAction(AgentActionType.OPEN_URL, target = targetUrl, description = "Open $name"),
                    when (language) {
                        VoiceLanguage.TELUGU -> "$name తెరుస్తున్నాను."
                        VoiceLanguage.ENGLISH -> "Opening $name."
                    },
                    "Shortcut: Open $name"
                )
            }
            ShortcutActionKind.APP -> Triple(
                AgentAction(AgentActionType.OPEN_APP, target = shortcut.targetValue, description = "Open $name"),
                when (language) {
                    VoiceLanguage.TELUGU -> "$name తెరుస్తున్నాను."
                    VoiceLanguage.ENGLISH -> "Opening $name."
                },
                "Shortcut: Launch $name"
            )
        }

        val rawJson = JSONObject()
            .put("action", action.type.jsonName)
            .put("target", action.target ?: JSONObject.NULL)
            .put("reply", reply)
            .toString(2)

        return ParsedCommandPlan(
            intent = intent,
            language = language,
            reply = reply,
            actions = listOf(action),
            rawJson = rawJson,
            source = CommandSource.QUICK,
            modelUsed = "local-shortcut"
        )
    }

    private fun buildMapTargetUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", true) ||
            trimmed.startsWith("https://", true) ||
            trimmed.startsWith("geo:", true)
        ) {
            trimmed
        } else {
            val encoded = android.net.Uri.encode(trimmed)
            "https://www.google.com/maps/search/?api=1&query=$encoded"
        }
    }

    private fun loadAll(): List<QuickShortcut> {
        val raw = prefs.getString(KEY_SHORTCUTS_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trigger = obj.optString("trigger", "").trim()
                    val target = obj.optString("target", "").trim()
                    if (trigger.isBlank() || target.isBlank()) continue
                    add(
                        QuickShortcut(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            triggerPhrase = trigger,
                            actionKind = ShortcutActionKind.fromCode(obj.optString("kind")),
                            targetValue = target
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<QuickShortcut>) {
        val snapshot = list.toList()
        _shortcuts.value = snapshot
        ioScope.launch {
            val arr = JSONArray()
            for (item in snapshot) {
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("trigger", item.triggerPhrase)
                        .put("kind", item.actionKind.code)
                        .put("target", item.targetValue)
                )
            }
            prefs.edit().putString(KEY_SHORTCUTS_JSON, arr.toString()).commit()
        }
    }

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it, ignoreCase = true) }

    private fun normalize(raw: String): String =
        raw.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`()\\[\\]{}—–\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    companion object {
        private const val PREFS_NAME = "voiceagent_quick_shortcuts"
        private const val KEY_SHORTCUTS_JSON = "shortcuts_json"
    }
}
