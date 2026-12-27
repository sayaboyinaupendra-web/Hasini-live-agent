package com.example.ai

import java.util.ArrayDeque
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ConversationRole {
    USER,
    ASSISTANT
}

data class ConversationTurn(
    val role: ConversationRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Thread-safe short-term conversation memory (last 10 turns) shared across
 * the in-app agent and the hands-free Jarvis WakeWordService.
 */
object ConversationMemory {
    private const val MAX_TURNS = 10
    private const val MAX_TURN_CHARS = 1000

    private val lock = Any()
    private val buffer = ArrayDeque<ConversationTurn>()

    private val _turns = MutableStateFlow<List<ConversationTurn>>(emptyList())
    val turns: StateFlow<List<ConversationTurn>> = _turns.asStateFlow()

    fun addUserTurn(text: String) {
        append(ConversationRole.USER, text)
    }

    fun addAssistantTurn(text: String) {
        append(ConversationRole.ASSISTANT, text)
    }

    fun recentTurns(): List<ConversationTurn> = synchronized(lock) {
        buffer.toList()
    }

    fun formatForPrompt(): String = synchronized(lock) {
        if (buffer.isEmpty()) return@synchronized ""
        buffer.joinToString("\n") { turn ->
            val speaker = if (turn.role == ConversationRole.USER) "User" else "Assistant"
            "$speaker: ${turn.text.replace(Regex("\\s+"), " ").take(240)}"
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _turns.value = emptyList()
        }
    }

    private fun append(role: ConversationRole, rawText: String) {
        val cleaned = rawText.trim().take(MAX_TURN_CHARS)
        if (cleaned.isBlank()) return
        synchronized(lock) {
            if (buffer.size >= MAX_TURNS) {
                buffer.removeFirst()
            }
            buffer.addLast(ConversationTurn(role = role, text = cleaned))
            _turns.value = buffer.toList()
        }
    }
}
