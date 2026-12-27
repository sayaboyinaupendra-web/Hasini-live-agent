package com.example.service

import com.example.data.AgentNameStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WakeWordPhase(val label: String) {
    STOPPED("Off"),
    LISTENING_WAKE("Listening for wake word"),
    ACKNOWLEDGING("Yes, cheppandi…"),
    LISTENING_COMMAND("Listening for command…"),
    EXECUTING("Executing command…"),
    SPEAKING("Speaking reply…"),
    PAUSED("Paused for manual mic"),
    ERROR("Needs attention")
}

data class WakeWordServiceState(
    val isRunning: Boolean = false,
    val phase: WakeWordPhase = WakeWordPhase.STOPPED,
    val statusDetail: String = "Off",
    val lastHeard: String = "",
    val lastPartialHeard: String = "",
    val liveCommandText: String = "",
    val isConversationActive: Boolean = false,
    val agentName: String = AgentNameStore.DEFAULT_NAME,
    val offlineVoicePackWarning: String? = null
)

object WakeWordBridge {
    private val _state = MutableStateFlow(WakeWordServiceState())
    val state: StateFlow<WakeWordServiceState> = _state.asStateFlow()

    fun update(
        isRunning: Boolean,
        phase: WakeWordPhase,
        detail: String = phase.label,
        lastHeard: String? = null,
        lastPartialHeard: String? = null,
        liveCommandText: String? = null,
        isConversationActive: Boolean = _state.value.isConversationActive,
        agentName: String = _state.value.agentName,
        offlineVoicePackWarning: String? = _state.value.offlineVoicePackWarning
    ) {
        val current = _state.value
        _state.value = WakeWordServiceState(
            isRunning = isRunning,
            phase = phase,
            statusDetail = detail,
            lastHeard = lastHeard ?: current.lastHeard,
            lastPartialHeard = lastPartialHeard ?: current.lastPartialHeard,
            liveCommandText = liveCommandText ?: current.liveCommandText,
            isConversationActive = isConversationActive,
            agentName = agentName,
            offlineVoicePackWarning = offlineVoicePackWarning
        )
    }

    fun updateOfflineVoiceWarning(warning: String?) {
        val current = _state.value
        if (current.offlineVoicePackWarning == warning) return
        _state.value = current.copy(offlineVoicePackWarning = warning)
    }

    fun updatePartialHeard(text: String) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return
        val current = _state.value
        if (current.lastPartialHeard == cleaned) return
        _state.value = current.copy(lastPartialHeard = cleaned)
    }

    fun updateLiveCommandText(text: String) {
        val cleaned = text.trim()
        val current = _state.value
        if (current.liveCommandText == cleaned) return
        _state.value = current.copy(
            liveCommandText = cleaned,
            lastPartialHeard = cleaned.ifBlank { current.lastPartialHeard }
        )
    }

    fun reset() {
        _state.value = WakeWordServiceState(agentName = AgentNameStore.agentName.value)
    }
}
