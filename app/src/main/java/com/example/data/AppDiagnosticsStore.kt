package com.example.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticEvent(
    val timestampMs: Long,
    val module: String,
    val message: String,
    val stackTraceSnippet: String = ""
)

/**
 * Lightweight crash recovery & system health log storing the last 20 events/crashes locally
 * in private SharedPreferences. Automatically scrubs API key patterns before saving or exporting.
 */
object AppDiagnosticsStore {
    private const val PREFS_NAME = "hasini_app_diagnostics"
    private const val KEY_EVENTS_JSON = "events_json"
    private const val MAX_EVENTS = 20

    private val lock = Any()
    private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

    @Volatile
    private var handlerInstalled = false

    @Volatile
    private var initialized = false

    private val secretPatterns = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{20,}"),
        Regex("gsk_[0-9A-Za-z_\\-]{16,}"),
        Regex("sk-[0-9A-Za-z_\\-]{16,}"),
        Regex("(?i)Bearer\\s+[0-9A-Za-z._\\-]{16,}"),
        Regex("(?i)(api[_\\-]?key|token|secret)\\s*[:=]\\s*[^\\s,;\"']+")
    )

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val loaded = readEventsLocked(context.applicationContext)
            _events.value = loaded
            initialized = true
        }
    }

    fun installGlobalHandler(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        if (handlerInstalled) return
        synchronized(this) {
            if (handlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordEventSync(
                        context = appCtx,
                        module = "Crash:${thread.name}",
                        message = throwable.javaClass.simpleName + ": " + (throwable.message ?: "Uncaught exception"),
                        throwable = throwable
                    )
                }
                previous?.uncaughtException(thread, throwable)
            }
            handlerInstalled = true
        }
    }

    fun recordEvent(
        context: Context,
        module: String,
        message: String,
        throwable: Throwable? = null
    ) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            val current = readEventsLocked(appCtx).toMutableList()
            val snippet = throwable?.let { formatShortStackTrace(it) }.orEmpty()
            current.add(
                0,
                DiagnosticEvent(
                    timestampMs = System.currentTimeMillis(),
                    module = sanitize(module).take(36),
                    message = sanitize(message).take(220),
                    stackTraceSnippet = sanitize(snippet).take(500)
                )
            )
            val trimmed = current.take(MAX_EVENTS)
            writeEventsLocked(appCtx, trimmed, synchronous = false)
            _events.value = trimmed
        }
    }

    private fun recordEventSync(
        context: Context,
        module: String,
        message: String,
        throwable: Throwable? = null
    ) {
        synchronized(lock) {
            val current = readEventsLocked(context).toMutableList()
            val snippet = throwable?.let { formatShortStackTrace(it) }.orEmpty()
            current.add(
                0,
                DiagnosticEvent(
                    timestampMs = System.currentTimeMillis(),
                    module = sanitize(module).take(36),
                    message = sanitize(message).take(220),
                    stackTraceSnippet = sanitize(snippet).take(500)
                )
            )
            val trimmed = current.take(MAX_EVENTS)
            writeEventsLocked(context, trimmed, synchronous = true)
            _events.value = trimmed
        }
    }

    fun clear(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_EVENTS_JSON)
                .apply()
            _events.value = emptyList()
        }
    }

    fun sanitize(raw: String): String {
        var result = raw
        for (pattern in secretPatterns) {
            result = result.replace(pattern, "[REDACTED]")
        }
        return result
    }

    fun exportText(context: Context, healthSummary: String = ""): String {
        init(context)
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val list = _events.value
        return buildString {
            appendLine("=== Hasini Diagnostics Report ===")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT})")
            appendLine("Generated: ${df.format(Date())}")
            if (healthSummary.isNotBlank()) {
                appendLine()
                appendLine("--- System Health ---")
                appendLine(sanitize(healthSummary))
            }
            appendLine()
            appendLine("--- Recent Events (${list.size}/$MAX_EVENTS) ---")
            if (list.isEmpty()) {
                appendLine("No crashes or warning events recorded.")
            } else {
                for (ev in list) {
                    appendLine("[${df.format(Date(ev.timestampMs))}] ${ev.module}: ${ev.message}")
                    if (ev.stackTraceSnippet.isNotBlank()) {
                        appendLine("  ${ev.stackTraceSnippet.replace("\n", "\n  ")}")
                    }
                }
            }
        }
    }

    private fun formatShortStackTrace(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return sw.toString()
            .lineSequence()
            .take(6)
            .joinToString("\n")
    }

    private fun readEventsLocked(context: Context): List<DiagnosticEvent> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EVENTS_JSON, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DiagnosticEvent(
                            timestampMs = obj.optLong("ts", 0L),
                            module = obj.optString("module", "App"),
                            message = sanitize(obj.optString("msg", "")),
                            stackTraceSnippet = sanitize(obj.optString("trace", ""))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeEventsLocked(context: Context, items: List<DiagnosticEvent>, synchronous: Boolean) {
        val arr = JSONArray()
        for (ev in items) {
            arr.put(
                JSONObject()
                    .put("ts", ev.timestampMs)
                    .put("module", ev.module)
                    .put("msg", ev.message)
                    .put("trace", ev.stackTraceSnippet)
            )
        }
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EVENTS_JSON, arr.toString())
        if (synchronous) {
            editor.commit()
        } else {
            editor.apply()
        }
    }
}
