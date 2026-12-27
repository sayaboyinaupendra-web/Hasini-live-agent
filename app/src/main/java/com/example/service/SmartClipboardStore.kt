package com.example.service

import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class ClipboardSnippet(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Privacy-first in-memory Smart Clipboard History (last 10 snippets).
 * Never polls the clipboard in the background: captures only when the user explicitly
 * taps Capture or runs a clipboard voice command while the helper is enabled.
 */
object SmartClipboardStore {
    private const val MAX_SNIPPETS = 10

    private val _snippets = MutableStateFlow<List<ClipboardSnippet>>(emptyList())
    val snippets: StateFlow<List<ClipboardSnippet>> = _snippets.asStateFlow()

    private val _helperEnabled = MutableStateFlow(false)
    val helperEnabled: StateFlow<Boolean> = _helperEnabled.asStateFlow()

    fun setHelperEnabled(enabled: Boolean) {
        _helperEnabled.value = enabled
        if (!enabled) {
            _snippets.value = emptyList()
        }
    }

    /**
     * Reads current system clipboard text on demand (never in background) and adds it
     * to the top of the 10-item in-memory history.
     */
    fun captureCurrentClipboard(context: Context): ClipboardSnippet? {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
        val text = runCatching {
            val clip = cm.primaryClip ?: return@runCatching ""
            if (clip.itemCount <= 0) return@runCatching ""
            clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        }.getOrDefault("")

        if (text.isBlank()) return null
        return addSnippet(text)
    }

    fun addSnippet(rawText: String): ClipboardSnippet? {
        val clean = rawText.trim().take(2000)
        if (clean.isBlank()) return null
        val current = _snippets.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.text == clean }
        if (existingIdx >= 0) current.removeAt(existingIdx)
        val entry = ClipboardSnippet(text = clean, timestampMs = System.currentTimeMillis())
        current.add(0, entry)
        if (current.size > MAX_SNIPPETS) {
            current.subList(MAX_SNIPPETS, current.size).clear()
        }
        _snippets.value = current
        return entry
    }

    fun getLatest(context: Context, captureIfEnabled: Boolean = true): String? {
        if (captureIfEnabled && _helperEnabled.value) {
            captureCurrentClipboard(context)?.let { return it.text }
        }
        return _snippets.value.firstOrNull()?.text
    }

    fun remove(id: String) {
        _snippets.value = _snippets.value.filterNot { it.id == id }
    }

    fun clear() {
        _snippets.value = emptyList()
    }
}
