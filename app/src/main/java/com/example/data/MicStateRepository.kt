package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.micStateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hasini_continuous_mic_state"
)

/**
 * Internal microphone lifecycle states kept strictly separate from the user's manual ON/OFF lock
 * ([MicStateSnapshot.isMicManuallyEnabled]).
 */
enum class ContinuousMicInternalState {
    IDLE_OFF,
    LISTENING,
    PAUSED_FOR_TTS,
    PAUSED_FOR_CALL,
    RESTARTING
}

data class MicStateSnapshot(
    val isMicManuallyEnabled: Boolean = false,
    val internalState: ContinuousMicInternalState = ContinuousMicInternalState.IDLE_OFF,
    val partialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val rmsDb: Float = 0f,
    val statusDetail: String = "MIC OFF",
    val offlineVoiceWarning: String? = null,
    val isServiceRunning: Boolean = false,
    val isListeningActive: Boolean = false
)

/**
 * Single shared source of truth (`StateFlow` + `DataStore`) for Continuous Hands-Free Mic state,
 * observed simultaneously by `AgentScreen`, `SettingsScreen`, `FloatingAssistantService`,
 * `VoiceAgentViewModel`, and `ContinuousMicService`.
 *
 * CRITICAL INVARIANT:
 * Only explicit manual user actions (Main Mic OFF button, Settings switch OFF,
 * Floating Bubble OFF, or Notification "Stop Mic" button) may call [setManualEnabled] with `false`.
 */
object MicStateRepository {
    private val KEY_MANUAL_MIC_ENABLED = booleanPreferencesKey("is_mic_manually_enabled")
    private const val TTS_RESUME_DELAY_MS = 150L

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var initialized = false
    private var ttsResumeJob: Job? = null

    private val _state = MutableStateFlow(MicStateSnapshot())
    val state: StateFlow<MicStateSnapshot> = _state.asStateFlow()

    private val _capturedCommands = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val capturedCommands: SharedFlow<String> = _capturedCommands.asSharedFlow()

    @Volatile
    var hasActiveUiCollector: Boolean = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val appCtx = context.applicationContext
            repoScope.launch {
                // Safe default on fresh install is false (Strict Manual Start).
                val persisted = runCatching {
                    appCtx.micStateDataStore.data.first()[KEY_MANUAL_MIC_ENABLED] ?: false
                }.getOrDefault(false)
                // On cold app launch without an active foreground service, keep manual start strictly OFF
                // so opening the app never auto-starts the mic unless the sticky service is already alive.
                if (!_state.value.isServiceRunning && persisted) {
                    runCatching {
                        appCtx.micStateDataStore.edit { it[KEY_MANUAL_MIC_ENABLED] = false }
                    }
                    _state.value = _state.value.copy(
                        isMicManuallyEnabled = false,
                        internalState = ContinuousMicInternalState.IDLE_OFF,
                        statusDetail = "MIC OFF"
                    )
                }
            }
        }
    }

    /**
     * Call ONLY from explicit manual user actions (UI buttons, Settings toggle, Floating Bubble,
     * or Foreground Notification "Stop Mic").
     */
    fun setManualEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        ttsResumeJob?.cancel()
        ttsResumeJob = null
        _state.value = _state.value.copy(
            isMicManuallyEnabled = enabled,
            internalState = if (enabled) {
                ContinuousMicInternalState.RESTARTING
            } else {
                ContinuousMicInternalState.IDLE_OFF
            },
            statusDetail = if (enabled) "Starting mic…" else "MIC OFF",
            partialTranscript = if (enabled) _state.value.partialTranscript else "",
            rmsDb = 0f,
            isListeningActive = if (enabled) _state.value.isListeningActive else false
        )
        repoScope.launch {
            runCatching {
                appCtx.micStateDataStore.edit { it[KEY_MANUAL_MIC_ENABLED] = enabled }
            }
        }
    }

    fun isManualEnabled(): Boolean = _state.value.isMicManuallyEnabled

    fun getInternalState(): ContinuousMicInternalState = _state.value.internalState

    fun setServiceRunning(running: Boolean) {
        val cur = _state.value
        _state.value = cur.copy(
            isServiceRunning = running,
            isListeningActive = if (running) cur.isListeningActive else false,
            internalState = if (!running && !cur.isMicManuallyEnabled) {
                ContinuousMicInternalState.IDLE_OFF
            } else {
                cur.internalState
            }
        )
    }

    fun updateInternalState(
        internalState: ContinuousMicInternalState,
        statusDetail: String = _state.value.statusDetail,
        isListeningActive: Boolean = (internalState == ContinuousMicInternalState.LISTENING),
        partialTranscript: String = _state.value.partialTranscript,
        rmsDb: Float = if (isListeningActive) _state.value.rmsDb else 0f
    ) {
        // Never alters isMicManuallyEnabled!
        _state.value = _state.value.copy(
            internalState = internalState,
            statusDetail = statusDetail,
            isListeningActive = isListeningActive,
            partialTranscript = partialTranscript,
            rmsDb = rmsDb
        )
    }

    fun updatePartial(partial: String) {
        if (!_state.value.isMicManuallyEnabled) return
        _state.value = _state.value.copy(partialTranscript = partial)
    }

    fun updateRms(rmsDb: Float) {
        if (!_state.value.isMicManuallyEnabled) return
        _state.value = _state.value.copy(rmsDb = rmsDb.coerceAtLeast(0f))
    }

    fun updateOfflineWarning(warning: String?) {
        _state.value = _state.value.copy(offlineVoiceWarning = warning)
    }

    fun emitCapturedCommand(transcript: String) {
        val clean = transcript.trim()
        if (clean.isBlank()) return
        _state.value = _state.value.copy(
            lastFinalTranscript = clean,
            partialTranscript = clean
        )
        _capturedCommands.tryEmit(clean)
    }

    /**
     * Temporarily transitions internal state to [ContinuousMicInternalState.PAUSED_FOR_TTS]
     * while keeping [MicStateSnapshot.isMicManuallyEnabled] strictly untouched.
     */
    fun pauseForTts() {
        ttsResumeJob?.cancel()
        ttsResumeJob = null
        val cur = _state.value
        if (!cur.isMicManuallyEnabled) return
        if (cur.internalState == ContinuousMicInternalState.PAUSED_FOR_CALL) return
        _state.value = cur.copy(
            internalState = ContinuousMicInternalState.PAUSED_FOR_TTS,
            isListeningActive = false,
            rmsDb = 0f,
            statusDetail = "Speaking…"
        )
    }

    /**
     * Automatically resumes [ContinuousMicInternalState.RESTARTING] -> LISTENING within 150ms
     * after TTS `onDone` or `onError`, provided manual mic lock is still ON.
     */
    fun resumeAfterTts(delayMs: Long = TTS_RESUME_DELAY_MS) {
        ttsResumeJob?.cancel()
        ttsResumeJob = repoScope.launch {
            delay(delayMs.coerceIn(50L, 400L))
            val cur = _state.value
            if (cur.isMicManuallyEnabled && cur.internalState == ContinuousMicInternalState.PAUSED_FOR_TTS) {
                _state.value = cur.copy(
                    internalState = ContinuousMicInternalState.RESTARTING,
                    statusDetail = "Resuming mic…"
                )
            }
        }
    }

    /**
     * Temporarily transitions internal state to [ContinuousMicInternalState.PAUSED_FOR_CALL]
     * while keeping [MicStateSnapshot.isMicManuallyEnabled] strictly untouched.
     */
    fun pauseForCall() {
        ttsResumeJob?.cancel()
        ttsResumeJob = null
        val cur = _state.value
        if (!cur.isMicManuallyEnabled) return
        _state.value = cur.copy(
            internalState = ContinuousMicInternalState.PAUSED_FOR_CALL,
            isListeningActive = false,
            rmsDb = 0f,
            statusDetail = "Call Paused"
        )
    }

    /**
     * Resumes after a phone/VoIP call finishes, provided manual mic lock is still ON.
     */
    fun resumeAfterCall() {
        val cur = _state.value
        if (!cur.isMicManuallyEnabled) return
        if (cur.internalState == ContinuousMicInternalState.PAUSED_FOR_CALL) {
            _state.value = cur.copy(
                internalState = ContinuousMicInternalState.RESTARTING,
                statusDetail = "Resuming after call…"
            )
        }
    }
}
