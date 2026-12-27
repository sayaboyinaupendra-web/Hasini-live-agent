package com.example.service

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.data.AppDiagnosticsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Monitors phone and VoIP calls purely via [AudioManager.getMode] and audio focus loss
 * (zero invasive `READ_CALL_LOG` permissions).
 *
 * When a call starts, [onCallStarted] pauses `SpeechRecognizer` WITHOUT turning off
 * `isMicManuallyEnabled`. One second after the call ends, [onCallEnded] resumes the
 * continuous listening loop smoothly on [Dispatchers.Main].
 */
object CallStateGuard {
    private const val TAG = "CallStateGuard"
    private const val POLL_INTERVAL_MS = 500L
    private const val RESUME_DELAY_MS = 1_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isCallActive = MutableStateFlow(false)
    val isCallActive: StateFlow<Boolean> = _isCallActive.asStateFlow()

    private var pollJob: Job? = null
    private var resumeJob: Job? = null
    private var appContext: Context? = null
    private var audioManager: AudioManager? = null
    private var modeChangedListener: Any? = null

    private var onCallStartedCb: (() -> Unit)? = null
    private var onCallEndedCb: (() -> Unit)? = null

    fun start(
        context: Context,
        onCallStarted: () -> Unit,
        onCallEnded: () -> Unit
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        onCallStartedCb = onCallStarted
        onCallEndedCb = onCallEnded
        audioManager = ctx.getSystemService(AudioManager::class.java)

        if (pollJob?.isActive == true || modeChangedListener != null) return

        // Reflect current state immediately
        if (isAudioModeInCall()) {
            handleCallStateChanged(inCall = true, reason = "initial_mode")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = audioManager
            if (am != null) {
                val listener = AudioManager.OnModeChangedListener { mode ->
                    val active = isCallMode(mode)
                    handleCallStateChanged(inCall = active, reason = "mode_changed_$mode")
                }
                modeChangedListener = listener
                runCatching {
                    am.addOnModeChangedListener(ctx.mainExecutor, listener)
                }.onFailure {
                    modeChangedListener = null
                }
            }
        }

        // Also run a lightweight check loop so VoIP transitions that skip callbacks are always caught.
        pollJob = scope.launch {
            while (isActive) {
                val active = isAudioModeInCall()
                if (active != _isCallActive.value) {
                    handleCallStateChanged(inCall = active, reason = "audio_mode_poll")
                }
                delay(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1_000L else POLL_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        resumeJob?.cancel()
        resumeJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeChangedListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                runCatching { audioManager?.removeOnModeChangedListener(listener) }
            }
        }
        modeChangedListener = null
        onCallStartedCb = null
        onCallEndedCb = null
        _isCallActive.value = false
    }

    private fun isAudioModeInCall(): Boolean =
        isCallMode(audioManager?.mode ?: AudioManager.MODE_NORMAL)

    private fun isCallMode(mode: Int): Boolean =
        mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE

    private fun handleCallStateChanged(inCall: Boolean, reason: String) {
        if (inCall) {
            resumeJob?.cancel()
            resumeJob = null
            if (!_isCallActive.value) {
                _isCallActive.value = true
                Log.i(TAG, "Call detected ($reason) — pausing SpeechRecognizer temporarily")
                com.example.data.MicStateRepository.pauseForCall()
                appContext?.let {
                    AppDiagnosticsStore.recordEvent(it, "CallGuard", "Call active ($reason) — mic paused")
                }
                onCallStartedCb?.invoke()
            }
        } else {
            if (_isCallActive.value && resumeJob?.isActive != true) {
                resumeJob = scope.launch {
                    delay(RESUME_DELAY_MS)
                    if (!isAudioModeInCall()) {
                        _isCallActive.value = false
                        Log.i(TAG, "Call ended ($reason) — resuming continuous mic after 1s")
                        com.example.data.MicStateRepository.resumeAfterCall()
                        appContext?.let {
                            AppDiagnosticsStore.recordEvent(it, "CallGuard", "Call ended — mic resumed")
                        }
                        onCallEndedCb?.invoke()
                    }
                }
            }
        }
    }
}
