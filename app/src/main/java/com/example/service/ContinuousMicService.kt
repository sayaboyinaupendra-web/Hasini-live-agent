package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ai.MultiProviderFallbackClient
import com.example.ai.VoiceCommandExecutor
import com.example.data.AppDiagnosticsStore
import com.example.data.ContinuousMicInternalState
import com.example.data.MicStateRepository
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.data.VoiceAliasStore
import com.example.model.SpeechRecognitionMode
import com.example.model.VoiceLanguage
import com.example.voice.SpeechBeepMuter
import com.example.voice.SpeechInputManager
import com.example.voice.TtsEchoGuard
import com.example.voice.VoiceListeningAudioFocusHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Sticky microphone Foreground Service (`FOREGROUND_SERVICE_TYPE_MICROPHONE`) that owns
 * [SpeechRecognizer] completely independently of `MainActivity` / Compose lifecycles.
 *
 * - Keeps listening even when Hasini launches Settings, WhatsApp, or other apps during a task.
 * - Separates `isMicManuallyEnabled` from internal states:
 *   `IDLE_OFF`, `LISTENING`, `PAUSED_FOR_TTS`, `PAUSED_FOR_CALL`, `RESTARTING`.
 * - Runs a lightweight 2-second **Mic Watchdog Coroutine** that cleanly destroys and recreates
 *   `SpeechRecognizer` on `Dispatchers.Main` with short backoff (300ms -> 600ms) whenever ColorOS
 *   silently drops or errors the recognizer.
 * - Runs fallback command execution on a separate [actionScope] so Accessibility actions NEVER
 *   cancel or block the mic service scope.
 */
class ContinuousMicService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val actionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var listeningFocus: VoiceListeningAudioFocusHelper
    private lateinit var fallbackExecutor: VoiceCommandExecutor

    private var currentPrefs: UserPreferences = UserPreferences()
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var watchdogJob: Job? = null

    @Volatile
    private var isStopped: Boolean = false

    @Volatile
    private var isRecognizerActive: Boolean = false

    @Volatile
    private var preferOfflineSpeech: Boolean = false

    @Volatile
    private var forceEnglishOfflineFallback: Boolean = false

    @Volatile
    private var didDispatchPartial: Boolean = false

    @Volatile
    private var pendingPartialCommand: String? = null

    @Volatile
    private var pendingPartialCanonicalKey: String? = null

    @Volatile
    private var consecutiveFailures: Int = 0

    @Volatile
    private var lastActivityAtMs: Long = 0L

    private val partialExecRunnable = Runnable {
        val candidate = pendingPartialCommand ?: return@Runnable
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
        if (didDispatchPartial || isStopped || !MicStateRepository.isManualEnabled()) return@Runnable
        val internal = MicStateRepository.getInternalState()
        if (internal == ContinuousMicInternalState.PAUSED_FOR_TTS ||
            internal == ContinuousMicInternalState.PAUSED_FOR_CALL ||
            TtsEchoGuard.isHardLocked() ||
            TtsEchoGuard.isInPostTtsCooldown()
        ) {
            return@Runnable
        }
        didDispatchPartial = true
        destroyRecognizerOnMain()
        MicStateRepository.updateInternalState(
            internalState = ContinuousMicInternalState.RESTARTING,
            statusDetail = "Acting…",
            isListeningActive = false,
            partialTranscript = candidate
        )
        dispatchCapturedCommand(candidate)
        scheduleRestart(RESTART_SHORT_MS)
    }

    private val restartRunnable = Runnable {
        attemptStartListeningIfAllowed()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MicStateRepository.init(applicationContext)
        VoiceAliasStore.warmUp(applicationContext)
        prefsRepo = UserPreferencesRepository(applicationContext)
        listeningFocus = VoiceListeningAudioFocusHelper(applicationContext)
        fallbackExecutor = VoiceCommandExecutor(applicationContext)
        ensureNotificationChannel()

        serviceScope.launch {
            prefsRepo.preferences.collect { prefs ->
                currentPrefs = prefs
            }
        }
        serviceScope.launch {
            MicStateRepository.state.collect { snap ->
                if (isStopped) return@collect
                updateNotification(snap.statusDetail, snap.isMicManuallyEnabled)
                when {
                    !snap.isMicManuallyEnabled -> Unit
                    snap.internalState == ContinuousMicInternalState.PAUSED_FOR_TTS ||
                        snap.internalState == ContinuousMicInternalState.PAUSED_FOR_CALL -> {
                        clearPendingPartial()
                        mainHandler.removeCallbacks(restartRunnable)
                        destroyRecognizerOnMain()
                    }
                    snap.internalState == ContinuousMicInternalState.RESTARTING && !isRecognizerActive -> {
                        scheduleRestart(150L)
                    }
                }
            }
        }
        serviceScope.launch {
            CallStateGuard.isCallActive.collect { inCall ->
                if (isStopped || !MicStateRepository.isManualEnabled()) return@collect
                if (inCall) {
                    MicStateRepository.pauseForCall()
                } else if (MicStateRepository.getInternalState() == ContinuousMicInternalState.PAUSED_FOR_CALL) {
                    MicStateRepository.resumeAfterCall()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MANUAL -> {
                // Explicit manual Stop from notification button or ViewModel OFF action.
                MicStateRepository.setManualEnabled(applicationContext, false)
                shutdownCleanly()
                return START_NOT_STICKY
            }
            ACTION_RESUME_NOW -> {
                if (MicStateRepository.isManualEnabled() && !isStopped) {
                    scheduleRestart(150L)
                }
                return START_STICKY
            }
        }

        if (!hasMicPermission()) {
            Log.w(TAG, "RECORD_AUDIO permission missing; stopping ContinuousMicService")
            MicStateRepository.updateOfflineWarning("Microphone permission is required for Continuous Mic.")
            shutdownCleanly()
            return START_NOT_STICKY
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable on device")
            MicStateRepository.updateOfflineWarning("Speech recognition service unavailable on this device.")
            shutdownCleanly()
            return START_NOT_STICKY
        }

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification("MIC ON — Listening continuously", true),
                fgType
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote ContinuousMicService to foreground", e)
            AppDiagnosticsStore.recordEvent(applicationContext, "ContinuousMic", "Foreground start failed", e)
            shutdownCleanly()
            return START_NOT_STICKY
        }

        isStopped = false
        MicStateRepository.setServiceRunning(true)
        MicStateRepository.setManualEnabled(applicationContext, true)
        ScreenAwakeManager.setMicManuallyEnabled(true)
        acquirePartialWakeLock()
        startWatchdogLoop()
        scheduleRestart(100L)

        return START_STICKY
    }

    override fun onDestroy() {
        isStopped = true
        watchdogJob?.cancel()
        watchdogJob = null
        clearPendingPartial()
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizerOnMain()
        SpeechBeepMuter.forceRestoreNow(this)
        releasePartialWakeLock()
        MicStateRepository.setServiceRunning(false)
        ScreenAwakeManager.setMicManuallyEnabled(MicStateRepository.isManualEnabled())
        actionScope.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * Lightweight 2-second watchdog coroutine:
     * If `isMicManuallyEnabled == true` AND NOT paused for TTS/Call AND `SpeechRecognizer`
     * is not actively listening, destroys the stale recognizer and restarts cleanly on Main.
     */
    private fun startWatchdogLoop() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = serviceScope.launch {
            while (isActive && !isStopped) {
                delay(WATCHDOG_INTERVAL_MS)
                if (!MicStateRepository.isManualEnabled()) continue

                val internal = MicStateRepository.getInternalState()
                if (internal == ContinuousMicInternalState.PAUSED_FOR_CALL) continue
                if (internal == ContinuousMicInternalState.PAUSED_FOR_TTS) {
                    // Self-heal if TTS engine stopped speaking without delivering onDone.
                    if (!TtsEchoGuard.isSpeakingNow.get() && !TtsEchoGuard.isAnyEngineSpeaking()) {
                        MicStateRepository.resumeAfterTts(100L)
                    }
                    continue
                }

                if (CallStateGuard.isCallActive.value) {
                    MicStateRepository.pauseForCall()
                    continue
                }

                if (TtsEchoGuard.isSpeakingNow.get() || TtsEchoGuard.isAnyEngineSpeaking()) {
                    MicStateRepository.pauseForTts()
                    continue
                }

                val staleMs = System.currentTimeMillis() - lastActivityAtMs
                val looksStuck = isRecognizerActive && staleMs > STUCK_RECOGNIZER_MS
                if (!isRecognizerActive || looksStuck) {
                    val backoffMs = if (consecutiveFailures >= 2) RESTART_BACKOFF_MS else RESTART_SHORT_MS
                    Log.i(TAG, "Mic watchdog recovering recognizer (active=$isRecognizerActive, stuck=$looksStuck, backoff=${backoffMs}ms)")
                    destroyRecognizerOnMain()
                    MicStateRepository.updateInternalState(
                        internalState = ContinuousMicInternalState.RESTARTING,
                        statusDetail = "MIC ON — Ready",
                        isListeningActive = false
                    )
                    scheduleRestart(backoffMs)
                }
            }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isStopped || !MicStateRepository.isManualEnabled()) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs.coerceIn(80L, 1_500L))
    }

    private fun attemptStartListeningIfAllowed() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { attemptStartListeningIfAllowed() }
            return
        }
        if (isStopped || !MicStateRepository.isManualEnabled()) return
        if (CallStateGuard.isCallActive.value) {
            MicStateRepository.pauseForCall()
            return
        }
        if (TtsEchoGuard.isSpeakingNow.get() || TtsEchoGuard.isAnyEngineSpeaking()) {
            MicStateRepository.pauseForTts()
            return
        }
        val cooldown = TtsEchoGuard.remainingCooldownMs()
        if (cooldown > 0L) {
            scheduleRestart(cooldown)
            return
        }
        if (!hasMicPermission()) {
            AppDiagnosticsStore.recordEvent(applicationContext, "ContinuousMic", "Permission revoked while running")
            MicStateRepository.updateOfflineWarning("Microphone permission was revoked.")
            shutdownCleanly()
            return
        }

        // Always tear down stale recognizer before starting fresh so ColorOS never gets stuck in BUSY.
        destroyRecognizerOnMain()
        acquirePartialWakeLock()

        val isOnline = MultiProviderFallbackClient.isNetworkAvailable(this)
        if (isOnline && (preferOfflineSpeech || forceEnglishOfflineFallback)) {
            preferOfflineSpeech = false
            forceEnglishOfflineFallback = false
            MicStateRepository.updateOfflineWarning(null)
        }
        val useOfflineSpeech = !isOnline || preferOfflineSpeech
        val speechMode = currentPrefs.speechRecognitionMode
        val localeTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            speechMode == SpeechRecognitionMode.TANGLISH -> "en-IN"
            speechMode == SpeechRecognitionMode.TELUGU -> "te-IN"
            else -> speechMode.bcp47
        }
        val preferenceTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            speechMode == SpeechRecognitionMode.AUTO -> speechMode.preferenceTag
            else -> localeTag
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, preferenceTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, useOfflineSpeech)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
        }

        try {
            didDispatchPartial = false
            clearPendingPartial()
            ensureRecognizer()
            listeningFocus.requestListeningFocus()
            SpeechBeepMuter.muteTemporarily(this, restoreDelayMs = 1_100L)
            isRecognizerActive = true
            lastActivityAtMs = System.currentTimeMillis()
            MicStateRepository.updateInternalState(
                internalState = ContinuousMicInternalState.LISTENING,
                statusDetail = if (isOnline) "MIC ON — Listening" else "MIC ON — Offline",
                isListeningActive = true,
                partialTranscript = ""
            )
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            isRecognizerActive = false
            consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
            listeningFocus.abandonFocus()
            SpeechBeepMuter.forceRestoreNow(this)
            destroyRecognizerOnMain()
            Log.w(TAG, "ContinuousMic startListening failed (will retry): ${e.localizedMessage}")
            MicStateRepository.updateInternalState(
                internalState = ContinuousMicInternalState.RESTARTING,
                statusDetail = "MIC ON — Restarting…",
                isListeningActive = false
            )
            scheduleRestart(if (consecutiveFailures >= 2) RESTART_BACKOFF_MS else RESTART_SHORT_MS)
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveFailures = 0
                    lastActivityAtMs = System.currentTimeMillis()
                    SpeechBeepMuter.scheduleRestoreSoon(260L)
                    if (MicStateRepository.isManualEnabled()) {
                        MicStateRepository.updateInternalState(
                            internalState = ContinuousMicInternalState.LISTENING,
                            statusDetail = if (MultiProviderFallbackClient.isNetworkAvailable(this@ContinuousMicService)) {
                                "MIC ON — Listening"
                            } else {
                                "MIC ON — Offline"
                            },
                            isListeningActive = true
                        )
                    }
                }

                override fun onBeginningOfSpeech() {
                    lastActivityAtMs = System.currentTimeMillis()
                }

                override fun onRmsChanged(rmsdB: Float) {
                    MicStateRepository.updateRms(rmsdB)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    // NEVER turn isMicManuallyEnabled off here!
                    listeningFocus.abandonFocus()
                    isRecognizerActive = false
                    lastActivityAtMs = System.currentTimeMillis()
                }

                override fun onError(error: Int) {
                    // NEVER set isMicManuallyEnabled = false inside onError()!
                    clearPendingPartial()
                    listeningFocus.abandonFocus()
                    isRecognizerActive = false
                    lastActivityAtMs = System.currentTimeMillis()

                    if (didDispatchPartial || isStopped || !MicStateRepository.isManualEnabled()) {
                        return
                    }

                    val internal = MicStateRepository.getInternalState()
                    if (internal == ContinuousMicInternalState.PAUSED_FOR_TTS ||
                        internal == ContinuousMicInternalState.PAUSED_FOR_CALL
                    ) {
                        return
                    }

                    val isNetworkErr = error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                    val isLangPackErr = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                    if (isNetworkErr) {
                        preferOfflineSpeech = true
                    }
                    if (isLangPackErr) {
                        preferOfflineSpeech = true
                        if (currentPrefs.language == VoiceLanguage.TELUGU && !forceEnglishOfflineFallback) {
                            forceEnglishOfflineFallback = true
                            MicStateRepository.updateOfflineWarning(
                                "Offline Telugu voice pack missing — switched to English (en-IN) offline."
                            )
                        } else {
                            MicStateRepository.updateOfflineWarning(
                                "Offline voice pack unavailable. Open Settings → Offline Voice Ready to install."
                            )
                        }
                    }

                    val needsRecreate = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_AUDIO ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        isNetworkErr ||
                        isLangPackErr ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED)

                    if (needsRecreate) {
                        consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
                        destroyRecognizerOnMain()
                    } else {
                        consecutiveFailures = 0
                    }

                    val delayMs = if (consecutiveFailures >= 2) RESTART_BACKOFF_MS else RESTART_SHORT_MS
                    SpeechBeepMuter.muteTemporarily(this@ContinuousMicService, restoreDelayMs = 900L)
                    MicStateRepository.updateInternalState(
                        internalState = ContinuousMicInternalState.RESTARTING,
                        statusDetail = "MIC ON — Listening",
                        isListeningActive = false
                    )
                    scheduleRestart(delayMs)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    lastActivityAtMs = System.currentTimeMillis()
                    if (didDispatchPartial || !MicStateRepository.isManualEnabled()) return
                    val internal = MicStateRepository.getInternalState()
                    if (internal == ContinuousMicInternalState.PAUSED_FOR_TTS ||
                        internal == ContinuousMicInternalState.PAUSED_FOR_CALL ||
                        TtsEchoGuard.isHardLocked() ||
                        TtsEchoGuard.isInPostTtsCooldown()
                    ) {
                        return
                    }
                    val partialList = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val best = partialList.firstOrNull()?.trim().orEmpty()
                    if (best.isBlank() || TtsEchoGuard.isLikelyEcho(best)) return
                    MicStateRepository.updatePartial(best)

                    val matched = SpeechInputManager.resolveUnambiguousPartialKey(
                        context = applicationContext,
                        partials = partialList,
                        language = currentPrefs.language
                    )
                    if (matched != null) {
                        val (candidateText, canonicalKey) = matched
                        if (pendingPartialCanonicalKey != canonicalKey) {
                            pendingPartialCommand = candidateText
                            pendingPartialCanonicalKey = canonicalKey
                            mainHandler.removeCallbacks(partialExecRunnable)
                            mainHandler.postDelayed(partialExecRunnable, SpeechInputManager.PARTIAL_STABILIZE_MS)
                        } else {
                            pendingPartialCommand = candidateText
                        }
                    } else if (pendingPartialCanonicalKey != null) {
                        clearPendingPartial()
                    }
                }

                override fun onResults(results: Bundle?) {
                    clearPendingPartial()
                    listeningFocus.abandonFocus()
                    isRecognizerActive = false
                    lastActivityAtMs = System.currentTimeMillis()

                    if (didDispatchPartial || isStopped || !MicStateRepository.isManualEnabled()) {
                        return
                    }
                    val internal = MicStateRepository.getInternalState()
                    if (internal == ContinuousMicInternalState.PAUSED_FOR_TTS ||
                        internal == ContinuousMicInternalState.PAUSED_FOR_CALL ||
                        TtsEchoGuard.isHardLocked() ||
                        TtsEchoGuard.isInPostTtsCooldown()
                    ) {
                        scheduleRestart(RESTART_SHORT_MS)
                        return
                    }

                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val spoken = SpeechInputManager.selectBestSpeechCandidate(
                        context = applicationContext,
                        matches = matches,
                        confidenceScores = scores,
                        language = currentPrefs.language,
                        allowStopPhrases = false
                    )
                    if (spoken.length >= 2) {
                        dispatchCapturedCommand(spoken)
                    }
                    // NEVER turn off manual mic after a command; transition to RESTARTING and resume.
                    MicStateRepository.updateInternalState(
                        internalState = ContinuousMicInternalState.RESTARTING,
                        statusDetail = "MIC ON — Ready",
                        isListeningActive = false
                    )
                    scheduleRestart(RESTART_SHORT_MS)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun dispatchCapturedCommand(transcript: String) {
        if (MicStateRepository.hasActiveUiCollector) {
            MicStateRepository.emitCapturedCommand(transcript)
        } else {
            // Execute on separate IO scope so Accessibility steps NEVER block or cancel the mic service scope.
            actionScope.launch {
                runCatching {
                    val plan = com.example.ai.QuickCommandParser.tryParse(
                        rawInput = transcript,
                        preferredLanguage = currentPrefs.language,
                        context = applicationContext
                    ) ?: return@launch
                    fallbackExecutor.executePlan(transcript = transcript, plan = plan)
                }.onFailure { e ->
                    AppDiagnosticsStore.recordEvent(applicationContext, "ContinuousMicExec", "Fallback exec failed", e)
                }
            }
        }
    }

    private fun clearPendingPartial() {
        mainHandler.removeCallbacks(partialExecRunnable)
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
    }

    private fun destroyRecognizerOnMain() {
        isRecognizerActive = false
        listeningFocus.abandonFocus()
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun shutdownCleanly() {
        isStopped = true
        watchdogJob?.cancel()
        watchdogJob = null
        clearPendingPartial()
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizerOnMain()
        SpeechBeepMuter.forceRestoreNow(this)
        releasePartialWakeLock()
        MicStateRepository.setServiceRunning(false)
        ScreenAwakeManager.setMicManuallyEnabled(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("WakelockTimeout")
    private fun acquirePartialWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "VoiceAgent:ContinuousMicFgLock"
                ).apply { setReferenceCounted(false) }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        }
    }

    private fun releasePartialWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Continuous Hands-Free Mic",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Keeps continuous voice listening alive across apps and tasks."
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    private fun updateNotification(detail: String, active: Boolean) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(detail, active)) }
    }

    private fun buildNotification(detail: String, active: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPi = PendingIntent.getActivity(
            this,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, ContinuousMicService::class.java).apply {
            action = ACTION_STOP_MANUAL
        }
        val stopPi = PendingIntent.getService(
            this,
            202,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (active) "Hasini Continuous Mic ON" else "Hasini Continuous Mic OFF")
            .setContentText(detail.ifBlank { "Stays ON continuously across tasks" })
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .addAction(0, "Stop Mic", stopPi)
            .build()
    }

    companion object {
        private const val TAG = "ContinuousMicSvc"
        private const val CHANNEL_ID = "hasini_continuous_mic_channel"
        private const val NOTIFICATION_ID = 4208
        private const val WATCHDOG_INTERVAL_MS = 2_000L
        private const val STUCK_RECOGNIZER_MS = 9_000L
        private const val RESTART_SHORT_MS = 300L
        private const val RESTART_BACKOFF_MS = 600L

        const val ACTION_START = "com.example.action.CONTINUOUS_MIC_START"
        const val ACTION_STOP_MANUAL = "com.example.action.CONTINUOUS_MIC_STOP_MANUAL"
        const val ACTION_RESUME_NOW = "com.example.action.CONTINUOUS_MIC_RESUME_NOW"

        fun start(context: Context): Boolean {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            val intent = Intent(context, ContinuousMicService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.onFailure { e ->
                Log.e(TAG, "Unable to start ContinuousMicService: ${e.localizedMessage}", e)
                AppDiagnosticsStore.recordEvent(context, "ContinuousMic", "startForegroundService failed", e)
            }.getOrDefault(false)
        }

        fun stopManual(context: Context) {
            MicStateRepository.setManualEnabled(context, false)
            val intent = Intent(context, ContinuousMicService::class.java).apply {
                action = ACTION_STOP_MANUAL
            }
            runCatching { context.startService(intent) }
                .onFailure {
                    runCatching { context.stopService(Intent(context, ContinuousMicService::class.java)) }
                }
        }
    }
}
