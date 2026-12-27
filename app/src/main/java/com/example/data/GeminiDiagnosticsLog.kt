package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeminiDiagnosticEntry(
    val source: String = "",
    val httpCode: Int? = null,
    val detail: String = "",
    val timestampLabel: String = "",
    val lastEngineUsed: String = "",
    val lastEngineTime: String = "",
    val lastLocationStatus: String = "",
    val lastLocationTime: String = "",
    val lastSearchStatus: String = "",
    val lastSearchTime: String = "",
    val lastGestureStatus: String = "",
    val lastGestureTime: String = "",
    val lastCommand: String = "",
    val lastCommandTime: String = "",
    val lastAction: String = "",
    val lastActionTime: String = ""
) {
    val hasError: Boolean get() = detail.isNotBlank()
}

/**
 * Stores the real technical error details, last active AI/Search engine, resolved location,
 * and Gemini Google Search grounding status for debugging inside Settings -> Diagnostics,
 * keeping user-facing voice replies polite and free of raw HTTP/network error codes.
 */
object GeminiDiagnosticsLog {
    private const val PREFS_NAME = "voiceagent_gemini_prefs"
    private const val KEY_DIAG_SOURCE = "diag_last_source"
    private const val KEY_DIAG_CODE = "diag_last_code"
    private const val KEY_DIAG_DETAIL = "diag_last_detail"
    private const val KEY_DIAG_TIME = "diag_last_time"
    private const val KEY_LAST_ENGINE = "diag_last_engine_used"
    private const val KEY_LAST_ENGINE_TIME = "diag_last_engine_time"
    private const val KEY_LAST_LOCATION = "diag_last_location_status"
    private const val KEY_LAST_LOCATION_TIME = "diag_last_location_time"
    private const val KEY_LAST_SEARCH = "diag_last_search_status"
    private const val KEY_LAST_SEARCH_TIME = "diag_last_search_time"
    private const val KEY_LAST_GESTURE = "diag_last_gesture_status"
    private const val KEY_LAST_GESTURE_TIME = "diag_last_gesture_time"
    private const val KEY_LAST_COMMAND = "diag_last_command"
    private const val KEY_LAST_COMMAND_TIME = "diag_last_command_time"
    private const val KEY_LAST_ACTION = "diag_last_action"
    private const val KEY_LAST_ACTION_TIME = "diag_last_action_time"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(GeminiDiagnosticEntry())
    val state: StateFlow<GeminiDiagnosticEntry> = _state.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val detail = sp.getString(KEY_DIAG_DETAIL, "").orEmpty()
        val rawCode = sp.getInt(KEY_DIAG_CODE, -1)
        _state.value = GeminiDiagnosticEntry(
            source = if (detail.isNotBlank()) sp.getString(KEY_DIAG_SOURCE, "Gemini API").orEmpty() else "",
            httpCode = if (detail.isNotBlank()) rawCode.takeIf { it > 0 } else null,
            detail = detail,
            timestampLabel = if (detail.isNotBlank()) sp.getString(KEY_DIAG_TIME, "").orEmpty() else "",
            lastEngineUsed = sp.getString(KEY_LAST_ENGINE, "").orEmpty(),
            lastEngineTime = sp.getString(KEY_LAST_ENGINE_TIME, "").orEmpty(),
            lastLocationStatus = sp.getString(KEY_LAST_LOCATION, "").orEmpty(),
            lastLocationTime = sp.getString(KEY_LAST_LOCATION_TIME, "").orEmpty(),
            lastSearchStatus = sp.getString(KEY_LAST_SEARCH, "").orEmpty(),
            lastSearchTime = sp.getString(KEY_LAST_SEARCH_TIME, "").orEmpty(),
            lastGestureStatus = sp.getString(KEY_LAST_GESTURE, "").orEmpty(),
            lastGestureTime = sp.getString(KEY_LAST_GESTURE_TIME, "").orEmpty(),
            lastCommand = sp.getString(KEY_LAST_COMMAND, "").orEmpty(),
            lastCommandTime = sp.getString(KEY_LAST_COMMAND_TIME, "").orEmpty(),
            lastAction = sp.getString(KEY_LAST_ACTION, "").orEmpty(),
            lastActionTime = sp.getString(KEY_LAST_ACTION_TIME, "").orEmpty()
        )
    }

    fun recordEngineUsed(engineLabel: String) {
        val clean = engineLabel.trim().take(80)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastEngineUsed = clean,
            lastEngineTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_ENGINE, clean)
            ?.putString(KEY_LAST_ENGINE_TIME, timeLabel)
            ?.apply()
    }

    fun recordLocationStatus(status: String) {
        val clean = status.trim().take(180)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastLocationStatus = clean,
            lastLocationTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_LOCATION, clean)
            ?.putString(KEY_LAST_LOCATION_TIME, timeLabel)
            ?.apply()
    }

    fun recordSearchStatus(status: String) {
        val clean = status.trim().take(240)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastSearchStatus = clean,
            lastSearchTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_SEARCH, clean)
            ?.putString(KEY_LAST_SEARCH_TIME, timeLabel)
            ?.apply()
    }

    fun recordGestureStatus(direction: String) {
        val clean = direction.trim().take(180)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastGestureStatus = clean,
            lastGestureTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_GESTURE, clean)
            ?.putString(KEY_LAST_GESTURE_TIME, timeLabel)
            ?.apply()
    }

    fun recordCommand(command: String) {
        val clean = command.trim().take(180)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastCommand = clean,
            lastCommandTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_COMMAND, clean)
            ?.putString(KEY_LAST_COMMAND_TIME, timeLabel)
            ?.apply()
    }

    fun recordAction(actionSummary: String) {
        val clean = actionSummary.trim().take(200)
        if (clean.isBlank()) return
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        _state.value = _state.value.copy(
            lastAction = clean,
            lastActionTime = timeLabel
        )
        prefs?.edit()
            ?.putString(KEY_LAST_ACTION, clean)
            ?.putString(KEY_LAST_ACTION_TIME, timeLabel)
            ?.apply()
    }

    fun recordFailure(source: String, httpCode: Int?, detail: String) {
        val cleanDetail = detail.trim().take(500).ifBlank { "Unknown request failure" }
        val timeLabel = SimpleDateFormat("dd MMM, h:mm:ss a", Locale.US).format(Date())
        val entry = _state.value.copy(
            source = source.trim().ifBlank { "Gemini API" },
            httpCode = httpCode,
            detail = cleanDetail,
            timestampLabel = timeLabel
        )
        _state.value = entry
        prefs?.edit()
            ?.putString(KEY_DIAG_SOURCE, entry.source)
            ?.putInt(KEY_DIAG_CODE, httpCode ?: -1)
            ?.putString(KEY_DIAG_DETAIL, entry.detail)
            ?.putString(KEY_DIAG_TIME, entry.timestampLabel)
            ?.apply()
    }

    fun recordSuccess(source: String) {
        if (source.equals("Test Key", ignoreCase = true)) {
            clear()
        }
    }

    fun clear() {
        _state.value = _state.value.copy(
            source = "",
            httpCode = null,
            detail = "",
            timestampLabel = ""
        )
        prefs?.edit()
            ?.remove(KEY_DIAG_SOURCE)
            ?.remove(KEY_DIAG_CODE)
            ?.remove(KEY_DIAG_DETAIL)
            ?.remove(KEY_DIAG_TIME)
            ?.apply()
    }
}
