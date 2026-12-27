package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores the user's customizable agent name / wake word (default: "Hasini")
 * and custom greeting (default: "Sare mama") in private SharedPreferences with
 * an observable process-wide StateFlow so all UI, services, and AI prompts stay in sync.
 */
object AgentNameStore {
    const val DEFAULT_NAME = "Hasini"
    const val DEFAULT_GREETING = "Sare mama"
    private const val PREFS_NAME = "voiceagent_agent_name_prefs"
    private const val KEY_AGENT_NAME = "agent_name"
    private const val KEY_CUSTOM_GREETING = "custom_greeting"
    private const val MAX_NAME_LENGTH = 24
    private const val MAX_GREETING_LENGTH = 60

    private val _agentName = MutableStateFlow(DEFAULT_NAME)
    val agentName: StateFlow<String> = _agentName.asStateFlow()

    private val _agentGreeting = MutableStateFlow(DEFAULT_GREETING)
    val agentGreeting: StateFlow<String> = _agentGreeting.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = sanitize(prefs.getString(KEY_AGENT_NAME, DEFAULT_NAME))
            val savedGreeting = sanitizeGreeting(prefs.getString(KEY_CUSTOM_GREETING, DEFAULT_GREETING))
            _agentName.value = saved
            _agentGreeting.value = savedGreeting
            initialized = true
        }
    }

    fun getName(context: Context): String {
        if (!initialized) init(context)
        return _agentName.value
    }

    fun saveName(context: Context, rawName: String): String {
        val clean = sanitize(rawName)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_AGENT_NAME, clean).apply()
        _agentName.value = clean
        initialized = true
        return clean
    }

    fun resetToDefault(context: Context): String = saveName(context, DEFAULT_NAME)

    fun getGreeting(context: Context): String {
        if (!initialized) init(context)
        return _agentGreeting.value
    }

    fun saveGreeting(context: Context, rawGreeting: String): String {
        val clean = sanitizeGreeting(rawGreeting)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_GREETING, clean).apply()
        _agentGreeting.value = clean
        initialized = true
        return clean
    }

    fun resetGreeting(context: Context): String = saveGreeting(context, DEFAULT_GREETING)

    fun sanitize(raw: String?): String {
        val trimmed = raw.orEmpty()
            .replace(Regex("[\\u200B-\\u200D\\uFEFF\\r\\n\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_NAME_LENGTH)
        return if (trimmed.length >= 2) trimmed else DEFAULT_NAME
    }

    fun sanitizeGreeting(raw: String?): String {
        val trimmed = raw.orEmpty()
            .replace(Regex("[\\u200B-\\u200D\\uFEFF\\r\\n\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_GREETING_LENGTH)
        return if (trimmed.isNotBlank()) trimmed else DEFAULT_GREETING
    }
}
