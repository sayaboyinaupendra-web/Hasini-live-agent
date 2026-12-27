package com.example.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FloatingOrbMode {
    IDLE,
    LISTENING,
    THINKING,
    ACTING,
    PAUSED
}

data class AgentOverlayState(
    val isActive: Boolean = false,
    val stepIndex: Int = 0,
    val maxSteps: Int = 10,
    val statusText: String = "",
    val detailText: String = "",
    val awaitingConfirmation: Boolean = false,
    val isConversationalListening: Boolean = false,
    val orbMode: FloatingOrbMode = FloatingOrbMode.IDLE
)

/**
 * Shared live progress bridge driving the in-app status pill.
 */
object AgentOverlayBridge {
    private val _state = MutableStateFlow(AgentOverlayState())
    val state: StateFlow<AgentOverlayState> = _state.asStateFlow()

    fun update(
        isActive: Boolean,
        stepIndex: Int = 0,
        maxSteps: Int = 10,
        statusText: String = "",
        detailText: String = "",
        awaitingConfirmation: Boolean = false,
        isConversationalListening: Boolean = false,
        orbMode: FloatingOrbMode = when {
            isConversationalListening -> FloatingOrbMode.LISTENING
            isActive && stepIndex > 0 -> FloatingOrbMode.ACTING
            isActive -> FloatingOrbMode.THINKING
            else -> FloatingOrbMode.IDLE
        }
    ) {
        _state.value = AgentOverlayState(
            isActive = isActive,
            stepIndex = stepIndex,
            maxSteps = maxSteps,
            statusText = statusText,
            detailText = detailText,
            awaitingConfirmation = awaitingConfirmation,
            isConversationalListening = isConversationalListening,
            orbMode = orbMode
        )
    }

    fun hide() {
        _state.value = AgentOverlayState()
    }
}
