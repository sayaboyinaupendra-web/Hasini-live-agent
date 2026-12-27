package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BusyModeSettings(
    val enabled: Boolean = false,
    val autoDecline: Boolean = false,
    val replyMessage: String = BusyModeStore.DEFAULT_REPLY_MESSAGE
)

/**
 * Persists Busy Mode Auto-Reply settings in SharedPreferences with reactive StateFlow updates.
 */
object BusyModeStore {
    private const val PREFS_NAME = "voiceagent_busy_mode_prefs"
    private const val KEY_ENABLED = "busy_mode_enabled"
    private const val KEY_AUTO_DECLINE = "busy_mode_auto_decline"
    private const val KEY_REPLY_MESSAGE = "busy_mode_reply_message"

    const val DEFAULT_REPLY_MESSAGE = "Sir busy ga unnaru, taruvatha call chestaru"
    const val MAX_MESSAGE_LENGTH = 160

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(BusyModeSettings())
    val state: StateFlow<BusyModeSettings> = _state.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _state.value = BusyModeSettings(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            autoDecline = sp.getBoolean(KEY_AUTO_DECLINE, false),
            replyMessage = sp.getString(KEY_REPLY_MESSAGE, DEFAULT_REPLY_MESSAGE)
                ?.trim()
                ?.ifBlank { DEFAULT_REPLY_MESSAGE }
                ?: DEFAULT_REPLY_MESSAGE
        )
    }

    fun getSettings(context: Context): BusyModeSettings {
        init(context)
        return _state.value
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        init(context)
        _state.value = _state.value.copy(enabled = enabled)
        prefs?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
    }

    fun setAutoDecline(context: Context, autoDecline: Boolean) {
        init(context)
        _state.value = _state.value.copy(autoDecline = autoDecline)
        prefs?.edit()?.putBoolean(KEY_AUTO_DECLINE, autoDecline)?.apply()
    }

    fun setReplyMessage(context: Context, message: String) {
        init(context)
        val clean = message.trim().take(MAX_MESSAGE_LENGTH).ifBlank { DEFAULT_REPLY_MESSAGE }
        _state.value = _state.value.copy(replyMessage = clean)
        prefs?.edit()?.putString(KEY_REPLY_MESSAGE, clean)?.apply()
    }
}
