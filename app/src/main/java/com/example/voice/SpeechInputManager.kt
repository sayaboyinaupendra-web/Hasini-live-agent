package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.ai.QuickCommandParser
import com.example.data.VoiceAliasStore
import com.example.model.SpeechRecognitionMode
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechRecognitionState(
    val isListening: Boolean = false,
    val partialText: String = "",
    val rmsDb: Float = 0f,
    val isAvailable: Boolean = true,
    val isContinuousMode: Boolean = false,
    val offlineVoiceWarning: String? = null
)

/**
 * Manages on-screen [SpeechRecognizer] strictly on the Main thread with zero leaks or overlaps.
 * Supports both single-shot listening and **Continuous Hands-Free Mic Mode**, where the
 * recognizer auto-restarts after each command, TTS reply, silence, or transient error until
 * the user taps Stop or speaks a stop phrase (e.g. "stop listening", "mic off chey").
 */
class SpeechInputManager(
    private val context: Context,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onSessionFinished: (() -> Unit)? = null
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeningFocus = VoiceListeningAudioFocusHelper(context)
    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var preferOfflineSpeech: Boolean = false

    @Volatile
    private var forceEnglishOfflineFallback: Boolean = false

    @Volatile
    private var didRetryOfflineOnError: Boolean = false

    @Volatile
    private var continuousModeActive: Boolean = false

    @Volatile
    private var lastLanguage: VoiceLanguage = VoiceLanguage.TELUGU

    @Volatile
    private var lastSpeechMode: SpeechRecognitionMode = SpeechRecognitionMode.AUTO

    @Volatile
    private var rawCaptureOnly: Boolean = false

    @Volatile
    private var didDispatchPartial: Boolean = false

    @Volatile
    private var didPulseOnSpeechStart: Boolean = false

    @Volatile
    private var pendingPartialCommand: String? = null

    @Volatile
    private var pendingPartialCanonicalKey: String? = null

    private val _state = MutableStateFlow(
        SpeechRecognitionState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    private val partialExecRunnable = Runnable {
        val candidate = pendingPartialCommand ?: return@Runnable
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
        if (didDispatchPartial || rawCaptureOnly) return@Runnable
        if (TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()) return@Runnable
        didDispatchPartial = true
        mainHandler.removeCallbacks(watchdogRunnable)
        listeningFocus.abandonFocus()
        Log.i(TAG, "Instant partial-result execution (200ms stabilized): \"$candidate\"")
        destroyRecognizerInternal()
        _state.value = _state.value.copy(isListening = false, rmsDb = 0f, partialText = candidate)
        onFinalResult(candidate)
        if (continuousModeActive) {
            scheduleContinuousRestart(RESUME_AFTER_TTS_MS)
        } else {
            onSessionFinished?.invoke()
        }
    }

    private val watchdogRunnable = Runnable {
        if (!_state.value.isListening) return@Runnable
        Log.w(TAG, "Manual SpeechRecognizer watchdog (${LISTENER_WATCHDOG_MS}ms) fired — resetting recognizer")
        destroyRecognizerInternal()
        _state.value = _state.value.copy(isListening = false, rmsDb = 0f, partialText = "")
        if (continuousModeActive) {
            scheduleContinuousRestart(delayMs = RESTART_AFTER_SILENCE_MS)
        } else {
            onError("Microphone timed out. Please tap the orb and try again.")
            onSessionFinished?.invoke()
        }
    }

    private val restartRunnable = object : Runnable {
        override fun run() {
            if (!continuousModeActive || pausedForCall) return
            if (TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()) {
                // Wait quietly until TTS / task execution completes so we never capture our own voice.
                mainHandler.postDelayed(this, 350L)
                return
            }
            if (_state.value.isListening) return
            startListeningInternal(lastLanguage, isLoopRestart = true)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun isContinuousActive(): Boolean = continuousModeActive

    fun setSpeechRecognitionMode(mode: SpeechRecognitionMode) {
        lastSpeechMode = mode
        lastLanguage = mode.fallbackVoiceLanguage
    }

    fun setRawCaptureMode(enabled: Boolean) {
        rawCaptureOnly = enabled
    }

    private var manualWakeLock: android.os.PowerManager.WakeLock? = null

    @android.annotation.SuppressLint("WakelockTimeout")
    private fun acquireManualWakeLock() {
        runCatching {
            val pm = context.getSystemService(android.os.PowerManager::class.java) ?: return
            if (manualWakeLock == null) {
                manualWakeLock = pm.newWakeLock(
                    android.os.PowerManager.PARTIAL_WAKE_LOCK,
                    "VoiceAgent:StrictManualMicLock"
                ).apply { setReferenceCounted(false) }
            }
            if (manualWakeLock?.isHeld == false) {
                manualWakeLock?.acquire()
            }
        }
    }

    private fun releaseManualWakeLock() {
        runCatching {
            manualWakeLock?.let { if (it.isHeld) it.release() }
        }
    }

    /**
     * Strict manual ON/OFF control for continuous infinite-wait listening.
     * - ON: holds partial WakeLock and loops indefinitely until manually turned OFF.
     * - OFF: destroys recognizer cleanly, releases WakeLock, restores muted beep streams.
     */
    fun setContinuousMode(
        enabled: Boolean,
        language: VoiceLanguage = lastLanguage,
        speechMode: SpeechRecognitionMode = lastSpeechMode
    ) {
        runOnMain {
            lastLanguage = language
            lastSpeechMode = speechMode
            val changed = continuousModeActive != enabled
            continuousModeActive = enabled
            _state.value = _state.value.copy(isContinuousMode = enabled)
            if (enabled) {
                rawCaptureOnly = false
                acquireManualWakeLock()
                if (changed) vibrateSubtle(30L)
                if (!_state.value.isListening) {
                    mainHandler.removeCallbacks(restartRunnable)
                    startListeningInternal(language, isLoopRestart = false)
                }
            } else {
                pausedForCall = false
                releaseManualWakeLock()
                if (changed) vibrateSubtle(20L)
                clearPendingPartialExec()
                mainHandler.removeCallbacks(restartRunnable)
                mainHandler.removeCallbacks(watchdogRunnable)
                destroyRecognizerInternal()
                _state.value = _state.value.copy(isListening = false, rmsDb = 0f, partialText = "")
                SpeechBeepMuter.forceRestoreNow(context)
                onSessionFinished?.invoke()
            }
        }
    }

    /**
     * Call after command execution / TTS finishes to smoothly resume listening in continuous mode.
     */
    fun scheduleNextTurnIfContinuous(delayMs: Long = 90L) {
        if (continuousModeActive && !pausedForCall) {
            scheduleContinuousRestart(delayMs)
        }
    }

    @Volatile
    private var pausedForCall: Boolean = false

    /**
     * Temporarily pauses SpeechRecognizer during an active phone/VoIP call WITHOUT turning off
     * `continuousModeActive` or `isMicManuallyEnabled`.
     */
    fun pauseForCall() {
        runOnMain {
            if (pausedForCall) return@runOnMain
            pausedForCall = true
            clearPendingPartialExec()
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            destroyRecognizerInternal()
            _state.value = _state.value.copy(isListening = false, rmsDb = 0f, partialText = "")
        }
    }

    /**
     * Resumes continuous listening smoothly after a phone/VoIP call ends, only if the user's
     * manual mic toggle is still ON.
     */
    fun resumeAfterCall() {
        runOnMain {
            if (!pausedForCall) return@runOnMain
            pausedForCall = false
            if (continuousModeActive && !TtsEchoGuard.isHardLocked()) {
                scheduleContinuousRestart(150L)
            }
        }
    }

    fun startListening(
        language: VoiceLanguage,
        speechMode: SpeechRecognitionMode = lastSpeechMode,
        rawCapture: Boolean = false
    ) {
        runOnMain {
            lastLanguage = language
            lastSpeechMode = speechMode
            rawCaptureOnly = rawCapture
            mainHandler.removeCallbacks(restartRunnable)
            startListeningInternal(language, isLoopRestart = false)
        }
    }

    private fun clearPendingPartialExec() {
        mainHandler.removeCallbacks(partialExecRunnable)
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
    }

    private fun startListeningInternal(language: VoiceLanguage, isLoopRestart: Boolean) {
        if (TtsEchoGuard.isHardLocked()) {
            Log.d(TAG, "Ignoring startListening while speaking or running a task")
            if (continuousModeActive) {
                scheduleContinuousRestart(450L)
            } else {
                onSessionFinished?.invoke()
            }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            continuousModeActive = false
            _state.value = _state.value.copy(isAvailable = false, isListening = false, isContinuousMode = false)
            onError("Speech recognition service is not available on this device. You can type commands below.")
            onSessionFinished?.invoke()
            return
        }

        // Always tear down stale recognizer cleanly on Main before restarting in continuous loop
        if (isLoopRestart) {
            destroyRecognizerInternal()
        }
        ensureRecognizer()
        val isOnline = com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(context)
        if (!isLoopRestart && isOnline) {
            preferOfflineSpeech = false
            forceEnglishOfflineFallback = false
            didRetryOfflineOnError = false
            if (_state.value.offlineVoiceWarning != null) {
                _state.value = _state.value.copy(offlineVoiceWarning = null)
            }
        } else if (!isLoopRestart) {
            didRetryOfflineOnError = false
        }
        didDispatchPartial = false
        didPulseOnSpeechStart = false
        clearPendingPartialExec()
        val useOfflineSpeech = !isOnline || preferOfflineSpeech
        val localeTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            lastSpeechMode == SpeechRecognitionMode.TANGLISH -> "en-IN"
            lastSpeechMode == SpeechRecognitionMode.TELUGU -> "te-IN"
            else -> lastSpeechMode.bcp47 // AUTO uses te-IN primary with en-IN preference
        }
        val preferenceTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            lastSpeechMode == SpeechRecognitionMode.AUTO -> lastSpeechMode.preferenceTag
            else -> localeTag
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, preferenceTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, useOfflineSpeech)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
        }

        try {
            listeningFocus.requestListeningFocus()
            // Suppress repeated start/stop chime sounds during silent infinite-wait restarts
            SpeechBeepMuter.muteTemporarily(context, restoreDelayMs = if (isLoopRestart) 1_100L else 700L)
            _state.value = SpeechRecognitionState(
                isListening = true,
                partialText = "",
                rmsDb = 0f,
                isAvailable = true,
                isContinuousMode = continuousModeActive,
                offlineVoiceWarning = _state.value.offlineVoiceWarning
            )
            mainHandler.removeCallbacks(watchdogRunnable)
            mainHandler.postDelayed(watchdogRunnable, LISTENER_WATCHDOG_MS)
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            mainHandler.removeCallbacks(watchdogRunnable)
            listeningFocus.abandonFocus()
            SpeechBeepMuter.forceRestoreNow(context)
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            destroyRecognizerInternal()
            _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
            if (continuousModeActive) {
                scheduleContinuousRestart(600L)
            } else {
                onError("Could not start microphone: ${e.localizedMessage ?: "unknown error"}")
                onSessionFinished?.invoke()
            }
        }
    }

    fun stopListening() {
        runOnMain {
            val wasContinuous = continuousModeActive
            continuousModeActive = false
            releaseManualWakeLock()
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            SpeechBeepMuter.muteTemporarily(context, restoreDelayMs = 450L)
            try {
                recognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
            }
            if (wasContinuous) vibrateSubtle(25L)
            _state.value = _state.value.copy(isListening = false, rmsDb = 0f, isContinuousMode = false)
            onSessionFinished?.invoke()
        }
    }

    fun destroy() {
        runOnMain {
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            clearPendingPartialExec()
            SpeechBeepMuter.muteTemporarily(context, restoreDelayMs = 450L)
            destroyRecognizerInternal()
            _state.value = _state.value.copy(
                isListening = false,
                rmsDb = 0f,
                partialText = ""
            )
            if (!continuousModeActive) {
                onSessionFinished?.invoke()
            }
        }
    }

    private fun scheduleContinuousRestart(delayMs: Long) {
        if (!continuousModeActive) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs.coerceIn(70L, 1_800L))
    }

    private fun destroyRecognizerInternal() {
        listeningFocus.abandonFocus()
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying SpeechRecognizer", e)
        }
        recognizer = null
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    SpeechBeepMuter.scheduleRestoreSoon(260L)
                    _state.value = _state.value.copy(isListening = true, partialText = "")
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    val safeRms = rmsdB.coerceAtLeast(0f)
                    if (safeRms > 2.5f && !didPulseOnSpeechStart) {
                        didPulseOnSpeechStart = true
                        vibrateSubtle(10L)
                    }
                    _state.value = _state.value.copy(rmsDb = safeRms)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    listeningFocus.abandonFocus()
                    _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
                }

                override fun onError(error: Int) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    clearPendingPartialExec()
                    listeningFocus.abandonFocus()
                    _state.value = _state.value.copy(isListening = false, rmsDb = 0f, partialText = "")
                    if (didDispatchPartial) {
                        if (continuousModeActive) scheduleContinuousRestart(90L)
                        return
                    }
                    var retryingNow = false
                    try {
                        val isServerDisconnected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            error == SpeechRecognizer.ERROR_CLIENT ||
                            isServerDisconnected
                        ) {
                            destroyRecognizerInternal()
                        }

                        val isNetworkErr = error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                        val isLangPackErr = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                        if (isNetworkErr) {
                            preferOfflineSpeech = true
                            destroyRecognizerInternal()
                        }

                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            continuousModeActive = false
                            _state.value = _state.value.copy(isContinuousMode = false)
                            onError(mapSpeechError(error))
                            return
                        }
                        if (TtsEchoGuard.isHardLocked()) {
                            if (continuousModeActive) scheduleContinuousRestart(450L)
                            return
                        }

                        // Missing offline Telugu voice pack: fall back automatically to en-IN offline!
                        if (isLangPackErr) {
                            preferOfflineSpeech = true
                            destroyRecognizerInternal()
                            if (lastLanguage == VoiceLanguage.TELUGU && !forceEnglishOfflineFallback) {
                                forceEnglishOfflineFallback = true
                                val warning = "Offline Telugu voice pack not downloaded — using English (en-IN) offline. Open Offline Voice Ready in Settings to install."
                                _state.value = _state.value.copy(offlineVoiceWarning = warning)
                                retryingNow = true
                                mainHandler.postDelayed({
                                    if (!TtsEchoGuard.isHardLocked()) {
                                        startListeningInternal(lastLanguage, isLoopRestart = true)
                                    }
                                }, 200L)
                                return
                            } else {
                                val warning = "Offline voice pack unavailable on this device. Open Settings → Offline Voice Ready to download English/Telugu packs."
                                _state.value = _state.value.copy(offlineVoiceWarning = warning)
                                if (continuousModeActive) {
                                    scheduleContinuousRestart(1_500L)
                                } else {
                                    onError(warning)
                                }
                                return
                            }
                        }

                        // In single-shot mode, automatically retry once offline on network timeout/errors.
                        if (isNetworkErr && !continuousModeActive && !didRetryOfflineOnError) {
                            didRetryOfflineOnError = true
                            retryingNow = true
                            Log.i(TAG, "Speech network error=$error; switching to offline recognizer immediately")
                            mainHandler.postDelayed({
                                if (!TtsEchoGuard.isHardLocked()) {
                                    startListeningInternal(lastLanguage, isLoopRestart = true)
                                }
                            }, 180L)
                            return
                        }

                        // In Strict Manual Infinite-Wait Mode, NEVER auto-off on ANY silence or non-fatal error!
                        // Destroy/recreate recognizer cleanly on Main after 250ms and keep waiting indefinitely.
                        val recoverableLoopError = error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_AUDIO ||
                            error == SpeechRecognizer.ERROR_SERVER ||
                            isNetworkErr ||
                            isServerDisconnected
                        if (continuousModeActive && recoverableLoopError) {
                            destroyRecognizerInternal()
                            SpeechBeepMuter.muteTemporarily(context, restoreDelayMs = 900L)
                            scheduleContinuousRestart(RESTART_AFTER_SILENCE_MS)
                            return
                        }

                        val message = mapSpeechError(error)
                        Log.w(TAG, "SpeechRecognizer error=$error ($message)")
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            onError(message)
                        }
                    } finally {
                        if (!continuousModeActive && !retryingNow) {
                            onSessionFinished?.invoke()
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    clearPendingPartialExec()
                    listeningFocus.abandonFocus()
                    _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
                    if (didDispatchPartial) {
                        if (continuousModeActive) scheduleContinuousRestart(90L)
                        return
                    }
                    var shouldRestart = false
                    try {
                        if (TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()) {
                            Log.d(TAG, "Dropped speech result during TTS/cooldown echo guard")
                            shouldRestart = continuousModeActive
                            return
                        }
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        if (rawCaptureOnly) {
                            val rawBest = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                            rawCaptureOnly = false
                            if (rawBest.length < 2) {
                                onError("Didn't catch that. Tap Speak & Try Again.")
                            } else {
                                onFinalResult(rawBest)
                            }
                            return
                        }
                        val spoken = selectBestSpeechCandidate(
                            context = context,
                            matches = matches,
                            confidenceScores = scores,
                            language = lastLanguage,
                            allowStopPhrases = false
                        )
                        if (spoken.length < 2) {
                            if (continuousModeActive) {
                                shouldRestart = true
                            } else {
                                onError("Didn't catch that. Please try speaking again.")
                            }
                            return
                        }

                        // Strict Manual Mic Mode: spoken words NEVER turn the mic off!
                        shouldRestart = continuousModeActive
                        onFinalResult(spoken)
                    } finally {
                        if (shouldRestart && continuousModeActive) {
                            scheduleContinuousRestart(RESUME_AFTER_TTS_MS)
                        } else if (!continuousModeActive) {
                            onSessionFinished?.invoke()
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (didDispatchPartial || TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()) return
                    val partialList = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val partial = partialList.firstOrNull()?.trim().orEmpty()
                    if (partial.isBlank() || TtsEchoGuard.isLikelyEcho(partial)) return
                    _state.value = _state.value.copy(partialText = partial)

                    if (rawCaptureOnly) return

                    // Check for unambiguous local action or VoiceAliasStore hit; stabilize for 200ms then fire immediately!
                    val matchedActionKey = resolveUnambiguousPartialKey(context, partialList, lastLanguage)
                    if (matchedActionKey != null) {
                        val (candidateText, canonicalKey) = matchedActionKey
                        if (pendingPartialCanonicalKey != canonicalKey) {
                            pendingPartialCommand = candidateText
                            pendingPartialCanonicalKey = canonicalKey
                            mainHandler.removeCallbacks(partialExecRunnable)
                            mainHandler.postDelayed(partialExecRunnable, PARTIAL_STABILIZE_MS)
                        } else {
                            // Update text with latest phrasing while preserving the 200ms countdown
                            pendingPartialCommand = candidateText
                        }
                    } else if (pendingPartialCanonicalKey != null) {
                        clearPendingPartialExec()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun vibrateSubtle(durationMs: Long) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(durationMs)
                }
            }
        }
    }

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check your microphone."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during voice recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Please speak clearly and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer was busy — reset complete, please try again."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the orb and speak."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Offline voice pack is not downloaded for this language. Open Settings → Offline Voice Ready to install."
        else -> "Voice input failed (code $error)."
    }

    companion object {
        private const val TAG = "SpeechInputManager"
        private const val LISTENER_WATCHDOG_MS = 6_500L
        private const val RESTART_AFTER_SILENCE_MS = 250L
        private const val RESUME_AFTER_TTS_MS = 90L
        const val PARTIAL_STABILIZE_MS = 200L

        private const val MIN_FALLBACK_CONFIDENCE = 0.30f

        /**
         * Returns `(rawCandidate, canonicalKey)` when a partial speech hypothesis unambiguously
         * matches a personal [VoiceAliasStore] entry, stop phrase, or deterministic direct local
         * command (settings, app launch, torch, volume, etc.).
         */
        fun resolveUnambiguousPartialKey(
            context: Context,
            partials: List<String>,
            language: VoiceLanguage
        ): Pair<String, String>? {
            for (raw in partials) {
                val clean = raw.trim()
                if (clean.length < 3 || TtsEchoGuard.isLikelyEcho(clean)) continue
                val stripped = QuickCommandParser.stripLeadingWakeWord(clean, context)
                val aliasTarget = VoiceAliasStore.matchExactWithOptionalWake(clean, stripped)
                if (aliasTarget != null) {
                    return clean to "alias:${VoiceAliasStore.normalize(aliasTarget)}"
                }
                val plan = runCatching {
                    QuickCommandParser.tryParse(clean, language, context)
                }.getOrNull()
                if (plan != null && QuickCommandParser.isDirectLocalActionPlan(plan)) {
                    // Require unambiguous intent with at least 4 chars or an explicit verb/alias
                    val firstAction = plan.actions.firstOrNull() ?: continue
                    val canonical = "${firstAction.type.jsonName}:${firstAction.target.orEmpty().lowercase(Locale.ROOT)}"
                    return clean to canonical
                }
            }
            return null
        }

        /**
         * Evaluates all top-N (up to 5) speech candidates and picks the highest-confidence
         * non-echo match that parses cleanly via [com.example.ai.QuickCommandParser] (or
         * matches a continuous-mic stop phrase). Rejects very low-confidence noise rather
         * than guessing and launching the wrong app.
         */
        fun selectBestSpeechCandidate(
            context: Context,
            matches: List<String>,
            confidenceScores: FloatArray?,
            language: VoiceLanguage,
            allowStopPhrases: Boolean = false
        ): String {
            if (matches.isEmpty()) return ""
            data class Candidate(val text: String, val score: Float, val index: Int)
            val valid = matches.mapIndexedNotNull { idx, raw ->
                val clean = raw.trim()
                if (clean.length < 2 || TtsEchoGuard.isLikelyEcho(clean)) return@mapIndexedNotNull null
                val rawScore = if (confidenceScores != null && idx < confidenceScores.size) {
                    confidenceScores[idx]
                } else {
                    -1f
                }
                Candidate(clean, rawScore, idx)
            }
            if (valid.isEmpty()) return ""

            if (allowStopPhrases) {
                val stopMatch = valid
                    .filter { isStopListeningPhrase(it.text) }
                    .maxWithOrNull(compareBy<Candidate> { it.score }.thenByDescending { -it.index })
                if (stopMatch != null && (stopMatch.score < 0f || stopMatch.score >= 0.25f)) {
                    return stopMatch.text
                }
            }

            // Prefer the highest-confidence candidate that maps cleanly to a known command/app
            val commandMatch = valid
                .filter { cand ->
                    (cand.score < 0f || cand.score >= 0.20f) &&
                        runCatching {
                            com.example.ai.QuickCommandParser.tryParse(cand.text, language, context) != null
                        }.getOrDefault(false)
                }
                .maxWithOrNull(compareBy<Candidate> { it.score }.thenByDescending { -it.index })
            if (commandMatch != null) return commandMatch.text

            // Otherwise pick the highest-confidence transcript, rejecting low-confidence noise
            val best = valid.maxWithOrNull(compareBy<Candidate> { it.score }.thenByDescending { -it.index })
                ?: return ""
            if (best.score >= 0f && best.score < MIN_FALLBACK_CONFIDENCE) {
                Log.d(TAG, "Dropped low-confidence speech candidate (${best.score}): \"${best.text}\"")
                return ""
            }
            return best.text
        }

        fun isStopListeningPhrase(raw: String): Boolean {
            val norm = raw.trim().lowercase(Locale.ROOT)
                .replace(Regex("[,.;:!?]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return norm in setOf(
                "stop listening", "mic off", "mic off chey", "mic off cheyi",
                "stop mic", "turn off mic", "turn off microphone", "stop continuous mic",
                "aapu", "aagu", "band chey", "band cheyi",
                "మైక్ ఆఫ్", "మైక్ ఆఫ్ చేయి", "వినడం ఆపు", "ఆపు"
            )
        }
    }
}
