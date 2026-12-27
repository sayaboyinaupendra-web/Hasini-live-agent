package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.AutonomousAgentRunner
import com.example.ai.ConversationMemory
import com.example.ai.HasiniConversation
import com.example.ai.WakeRetryPolicy
import com.example.ai.GeminiApiException
import com.example.ai.GeminiCommandParser
import com.example.ai.PowerCommandRouter
import com.example.ai.QuickCommandParser
import com.example.ai.VoiceCommandExecutor
import com.example.data.AgentNameStore
import com.example.data.AiFallbackKeyStore
import com.example.data.BusyModeStore
import com.example.data.GeminiDiagnosticsLog
import com.example.data.GeminiKeyStore
import com.example.data.GroqKeyStore
import com.example.data.QuickShortcutsStore
import com.example.data.SpeakerProfileStore
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.model.ParsedCommandPlan
import com.example.model.SpeechRecognitionMode
import com.example.model.VoiceLanguage
import com.example.voice.DuckingAudioFocusHelper
import com.example.voice.SpeechBeepMuter
import com.example.voice.SpeechInputManager
import com.example.voice.TtsEchoGuard
import com.example.voice.VoiceCaptureOutcome
import com.example.voice.VoiceFingerprintExtractor
import com.example.voice.VoiceListeningAudioFocusHelper
import com.example.voice.VoiceReplyManager
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Conversational hands-free Foreground Service inspired by ChatGPT Voice Mode.
 * - Continuously listens for "Jarvis" ("Javis" / "Hey Jarvis").
 * - Speaks friendly Telugu (te-IN) replies via TextToSpeech and automatically stays in
 *   FOLLOW_UP listening mode for natural back-and-forth conversation (last 10 turns).
 * - Executes multi-step tasks through the ReAct AutonomousAgentRunner loop.
 * - Runs a single continuous foreground SpeechRecognizer with PARTIAL_WAKE_LOCK.
 */
class WakeWordService : Service() {

    private enum class ListenMode { WAKE_WORD, COMMAND, FOLLOW_UP, CONFIRMATION, PASSPHRASE }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var keyStore: GeminiKeyStore
    private lateinit var groqKeyStore: GroqKeyStore
    private lateinit var fallbackKeyStore: AiFallbackKeyStore
    private lateinit var shortcutsStore: QuickShortcutsStore
    private lateinit var speakerProfileStore: SpeakerProfileStore
    private lateinit var commandExecutor: VoiceCommandExecutor
    private lateinit var autonomousRunner: AutonomousAgentRunner
    private lateinit var voiceReply: VoiceReplyManager
    private lateinit var batteryAlertMonitor: BatteryAlertMonitor
    private lateinit var busyCallMonitor: BusyCallMonitor
    private lateinit var listeningFocus: VoiceListeningAudioFocusHelper
    private val wakePcmBuffer = ByteArrayOutputStream()
    private val wakePcmLock = Any()

    private var currentPrefs: UserPreferences = UserPreferences()
    @Volatile
    private var currentAgentName: String = AgentNameStore.DEFAULT_NAME
    private var recognizer: SpeechRecognizer? = null
    @Volatile
    private var preferOfflineSpeech: Boolean = false
    @Volatile
    private var forceEnglishOfflineFallback: Boolean = false
    @Volatile
    private var announcedOfflinePackWarning: Boolean = false
    private var toneGenerator: ToneGenerator? = null
    private var partialWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var screenReceiverRegistered: Boolean = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (isStopped) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Log.d(TAG, "Screen turned off — ensuring PARTIAL_WAKE_LOCK and restarting SpeechRecognizer")
                    acquirePartialWakeLock()
                    if (!isPausedForManualMic && !isHandlingTrigger &&
                        !isSpeaking && !isTaskRunning && !TtsEchoGuard.isHardLocked()
                    ) {
                        destroyRecognizer()
                        scheduleRestart(600L)
                    }
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    Log.d(TAG, "Screen turned on — ensuring SpeechRecognizer is active")
                    if (!isPausedForManualMic && !isHandlingTrigger &&
                        !isSpeaking && !isTaskRunning && !TtsEchoGuard.isHardLocked()
                    ) {
                        destroyRecognizer()
                        scheduleRestart(450L)
                    }
                }
            }
        }
    }

    private var mode: ListenMode = ListenMode.WAKE_WORD
    private var lastRecognizerMode: ListenMode? = null
    @Volatile
    private var wakePromptActive: Boolean = false
    private var pendingTranscript: String? = null
    private var pendingPlan: ParsedCommandPlan? = null
    private var pendingReActDecision: CompletableDeferred<Boolean>? = null
    private var pendingRequiresPassphrase: Boolean = false
    private var isStopped: Boolean = false
    private var isPausedForManualMic: Boolean = false
    private var isHandlingTrigger: Boolean = false
    @Volatile
    private var isSpeaking: Boolean = false
    @Volatile
    private var isTaskRunning: Boolean = false
    private var activeTaskJob: Job? = null
    @Volatile
    private var activeCommandNorm: String? = null
    private var pendingPartialWakeHeard: String? = null
    @Volatile
    private var pendingPartialCommand: String? = null
    @Volatile
    private var pendingPartialCanonicalKey: String? = null
    @Volatile
    private var didDispatchPartialCommand: Boolean = false
    @Volatile
    private var didPulseOnSpeechStart: Boolean = false
    private var consecutiveErrors: Int = 0
    @Volatile
    private var isConversationActive: Boolean = false
    @Volatile
    private var conversationActiveUntilMs: Long = 0L

    /**
     * 3-second safety timer for the "Yes cheppandi" wake prompt.
     * On some Android/ColorOS builds TTS UtteranceProgressListener.onDone() can fail to fire;
     * force-stop TTS, reset speaking/trigger guards, and launch the follow-up SpeechRecognizer on Main.
     */
    private val wakePromptSafetyRunnable: Runnable = Runnable {
        if (isStopped || isPausedForManualMic || !wakePromptActive) return@Runnable
        wakePromptActive = false
        Log.w(TAG, "Wake prompt ${WAKE_PROMPT_SAFETY_MS}ms safety timer fired — force-stopping TTS and starting follow-up listener on Main")
        activeTaskJob?.cancel()
        activeTaskJob = null
        runCatching { voiceReply.stop() }
        isSpeaking = false
        TtsEchoGuard.isSpeakingNow.set(false)
        isTaskRunning = false
        TtsEchoGuard.setTaskRunning(false)
        isHandlingTrigger = false
        isConversationActive = true
        mode = ListenMode.COMMAND
        WakeWordBridge.updateLiveCommandText("")
        armConversationTimeout()
        destroyRecognizer()
        mainHandler.postDelayed({ startRecognitionSession() }, TTS_HANDOVER_DELAY_MS)
    }

    /**
     * Safety watchdog: if SpeechRecognizer stays stuck in "Listening..." without firing
     * onResults() or onError() for >6s, destroy it, recreate a fresh instance on Main, and restart.
     */
    private val listenerWatchdogRunnable: Runnable = Runnable {
        if (isStopped || isPausedForManualMic ||
            isHandlingTrigger || isSpeaking || voiceReply.isEngineSpeaking() ||
            isTaskRunning || TtsEchoGuard.isHardLocked()
        ) {
            return@Runnable
        }
        Log.w(TAG, "SpeechRecognizer watchdog (${LISTENER_WATCHDOG_TIMEOUT_MS}ms) fired — destroying and recreating fresh recognizer on Main")
        clearPendingPartialWake()
        destroyRecognizer()
        startRecognitionSession()
    }

    private val conversationTimeoutRunnable: Runnable = object : Runnable {
        override fun run() {
            // Strict Manual Infinite Wait: never auto-timeout or auto-turn off the microphone.
        }
    }

    private val partialWakeRunnable = Runnable {
        val heard = pendingPartialWakeHeard ?: return@Runnable
        pendingPartialWakeHeard = null
        if (!isStopped && !isPausedForManualMic && !isHandlingTrigger &&
            !isSpeaking && !isTaskRunning && !TtsEchoGuard.isHardLocked() &&
            mode == ListenMode.WAKE_WORD
        ) {
            Log.i(TAG, "Wake word confirmed from partial result: \"$heard\"")
            handleWakeWordDetected(trailingCommand = "", heardRaw = heard)
        }
    }

    private val partialCommandExecRunnable = Runnable {
        val candidate = pendingPartialCommand ?: return@Runnable
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
        if (didDispatchPartialCommand || isStopped || isPausedForManualMic || isHandlingTrigger ||
            isSpeaking || isTaskRunning || TtsEchoGuard.isHardLocked()
        ) {
            return@Runnable
        }
        if (mode != ListenMode.COMMAND && mode != ListenMode.FOLLOW_UP) return@Runnable
        didDispatchPartialCommand = true
        mainHandler.removeCallbacks(listenerWatchdogRunnable)
        listeningFocus.abandonFocus()
        destroyRecognizer()
        Log.i(TAG, "Instant partial command execution (200ms stabilized): \"$candidate\"")
        // Strict Manual Mic Mode: accidental spoken words NEVER turn the mic off!
        WakeWordBridge.updateLiveCommandText(candidate)
        val stripped = WakeWordMatcher.detect(candidate, currentAgentName)
        val commandToRun = if (stripped.matched && stripped.trailingCommand.length >= 2) {
            stripped.trailingCommand
        } else {
            candidate
        }
        handleCommandCaptured(commandToRun)
    }

    private fun clearPendingPartialCommand() {
        mainHandler.removeCallbacks(partialCommandExecRunnable)
        pendingPartialCommand = null
        pendingPartialCanonicalKey = null
    }

    private fun vibratePulse10ms() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(10L)
                }
            }
        }
    }

    private val manualMicWatchdogRunnable = Runnable {
        if (!isStopped && isPausedForManualMic) {
            Log.w(TAG, "Manual mic pause timed out — auto-resuming $currentAgentName wake-word listener")
            isPausedForManualMic = false
            mode = ListenMode.WAKE_WORD
            scheduleRestart(AUTO_RESTART_DELAY_MS)
        }
    }

    private val restartRunnable = Runnable {
        if (!isStopped && !isPausedForManualMic && !isHandlingTrigger &&
            !isSpeaking && !isTaskRunning && !TtsEchoGuard.isHardLocked()
        ) {
            startRecognitionSession()
        }
    }

    override fun onCreate() {
        super.onCreate()
        AgentNameStore.init(applicationContext)
        currentAgentName = AgentNameStore.getName(applicationContext)
        GeminiDiagnosticsLog.init(applicationContext)
        BusyModeStore.init(applicationContext)
        InstalledAppsRepository.registerPackageReceiver(applicationContext)
        prefsRepo = UserPreferencesRepository(applicationContext)
        keyStore = GeminiKeyStore(applicationContext)
        groqKeyStore = GroqKeyStore(applicationContext)
        fallbackKeyStore = AiFallbackKeyStore(applicationContext)
        shortcutsStore = QuickShortcutsStore(applicationContext)
        speakerProfileStore = SpeakerProfileStore(applicationContext)
        commandExecutor = VoiceCommandExecutor(applicationContext)
        autonomousRunner = AutonomousAgentRunner(applicationContext)
        voiceReply = VoiceReplyManager(applicationContext, onBeforeSpeak = {
            mainHandler.removeCallbacks(restartRunnable)
            destroyRecognizer()
        })
        listeningFocus = VoiceListeningAudioFocusHelper(applicationContext)
        NetworkStatusMonitor.start(applicationContext)
        com.example.data.VoiceAliasStore.warmUp(applicationContext)
        voiceReply.preWarm()
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
        }.getOrNull()

        createNotificationChannel()
        registerScreenStateReceiver()

        busyCallMonitor = BusyCallMonitor(
            context = applicationContext,
            getLanguage = { currentPrefs.language },
            onAnnounce = { announcement, announceLang ->
                if (!isStopped && !isSpeaking && !TtsEchoGuard.isHardLocked()) {
                    serviceScope.launch {
                        updateNotificationAndBridge(WakeWordPhase.SPEAKING, announcement)
                        speakSafely(announcement, announceLang, timeoutMs = 8_000L)
                    }
                }
            }
        )
        runCatching { busyCallMonitor.start() }

        batteryAlertMonitor = BatteryAlertMonitor(
            context = applicationContext,
            getPrefs = { currentPrefs },
            onSpeakAlert = { alertText, alertLang ->
                if (!isStopped && !isSpeaking && !isTaskRunning &&
                    !isHandlingTrigger && !isPausedForManualMic && !TtsEchoGuard.isHardLocked()
                ) {
                    serviceScope.launch {
                        updateNotificationAndBridge(WakeWordPhase.SPEAKING, alertText)
                        speakSafely(alertText, alertLang, timeoutMs = 8_000L)
                        if (!isStopped && !isPausedForManualMic && !isTaskRunning) {
                            updateNotificationAndBridge(
                                WakeWordPhase.LISTENING_WAKE,
                                wakeListeningLabel()
                            )
                            scheduleRestart(TtsEchoGuard.remainingCooldownMs().coerceAtLeast(AUTO_RESTART_DELAY_MS))
                        }
                    }
                }
            }
        )
        batteryAlertMonitor.start()

        serviceScope.launch {
            prefsRepo.preferences.collect { prefs ->
                currentPrefs = prefs
                voiceReply.updateSpeechRate(prefs.speechRate)
            }
        }
        serviceScope.launch {
            AgentNameStore.agentName.collect { name ->
                currentAgentName = name
                if (!isStopped) {
                    val phase = WakeWordBridge.state.value.phase
                    val detail = if (mode == ListenMode.WAKE_WORD && !isConversationActive) {
                        wakeListeningLabel()
                    } else {
                        WakeWordBridge.state.value.statusDetail
                    }
                    updateNotificationAndBridge(phase, detail)
                }
            }
        }
        serviceScope.launch {
            NetworkStatusMonitor.isOnline.collect { _ ->
                if (!isStopped) {
                    val phase = WakeWordBridge.state.value.phase
                    val detail = if (mode == ListenMode.WAKE_WORD && !isConversationActive) {
                        wakeListeningLabel()
                    } else {
                        WakeWordBridge.state.value.statusDetail
                    }
                    updateNotificationAndBridge(phase, detail)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { prefsRepo.setWakeWordEnabled(false) }
                shutdownService()
                return START_NOT_STICKY
            }

            ACTION_PAUSE_FOR_MANUAL -> {
                isPausedForManualMic = true
                clearPendingPartialWake()
                mainHandler.removeCallbacks(restartRunnable)
                mainHandler.removeCallbacks(manualMicWatchdogRunnable)
                // Safety watchdog: never let an orphaned manual mic pause kill wake listening permanently.
                mainHandler.postDelayed(manualMicWatchdogRunnable, MANUAL_MIC_WATCHDOG_MS)
                destroyRecognizer()
                updateNotificationAndBridge(WakeWordPhase.PAUSED, "Paused while using in-app mic")
                return START_STICKY
            }

            ACTION_RESUME_AFTER_MANUAL -> {
                mainHandler.removeCallbacks(manualMicWatchdogRunnable)
                if (isPausedForManualMic) {
                    isPausedForManualMic = false
                    mode = ListenMode.WAKE_WORD
                    scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                }
                return START_STICKY
            }

            ACTION_BARGE_IN, ACTION_LISTEN_NOW -> {
                mainHandler.removeCallbacks(manualMicWatchdogRunnable)
                isPausedForManualMic = false
                if (!isStopped && hasMicPermission() && SpeechRecognizer.isRecognitionAvailable(this)) {
                    interruptAndStartListening()
                }
                return START_STICKY
            }

            ACTION_RETURN_TO_WAKE -> {
                mainHandler.removeCallbacks(manualMicWatchdogRunnable)
                isPausedForManualMic = false
                if (!isStopped && hasMicPermission()) {
                    returnToWakeWordListening()
                }
                return START_STICKY
            }

            ACTION_PAYMENT_MODE -> {
                val ok = AccessibilityBridge.triggerPaymentMode(applicationContext)
                val msg = if (ok) {
                    "Payment Mode ON — Accessibility paused for UPI apps"
                } else {
                    "Opened Accessibility Settings to turn off for Payment Mode"
                }
                updateNotificationAndBridge(WakeWordPhase.LISTENING_WAKE, msg)
                if (currentPrefs.autoSpeak) {
                    serviceScope.launch {
                        speakSafely(
                            when (currentPrefs.language) {
                                VoiceLanguage.TELUGU -> "పేమెంట్ మోడ్ ఆన్ చేశాను. యూపీఐ యాప్స్ సురక్షితంగా వాడుకోవచ్చు."
                                VoiceLanguage.ENGLISH -> "Payment mode on. Accessibility paused for UPI apps."
                            },
                            currentPrefs.language,
                            timeoutMs = VoiceReplyManager.TTS_GREETING_WATCHDOG_MS
                        )
                        scheduleRestart(AUTO_RESTART_DELAY_MS)
                    }
                }
                return START_STICKY
            }
        }

        currentAgentName = AgentNameStore.getName(applicationContext)
        if (!hasMicPermission()) {
            Log.w(TAG, "RECORD_AUDIO not granted; cannot start microphone foreground service")
            WakeWordBridge.update(
                isRunning = false,
                phase = WakeWordPhase.ERROR,
                detail = "Grant Microphone permission to enable $currentAgentName"
            )
            serviceScope.launch { prefsRepo.setWakeWordEnabled(false) }
            stopSelf()
            return START_NOT_STICKY
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable on this device")
            WakeWordBridge.update(
                isRunning = false,
                phase = WakeWordPhase.ERROR,
                detail = "Speech recognition unavailable on this device"
            )
            serviceScope.launch { prefsRepo.setWakeWordEnabled(false) }
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(
            title = currentNotificationTitle(),
            text = wakeListeningLabel()
        )

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground microphone mode", e)
            WakeWordBridge.update(
                isRunning = false,
                phase = WakeWordPhase.ERROR,
                detail = e.localizedMessage ?: "Cannot start foreground mic service"
            )
            serviceScope.launch { prefsRepo.setWakeWordEnabled(false) }
            stopSelf()
            return START_NOT_STICKY
        }

        isStopped = false
        isPausedForManualMic = false
        isHandlingTrigger = false
        mode = ListenMode.WAKE_WORD
        acquirePartialWakeLock()
        updateNotificationAndBridge(WakeWordPhase.LISTENING_WAKE, wakeListeningLabel())
        scheduleRestart(250L)

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isStopped = true
        clearPendingPartialWake()
        clearPendingPartialCommand()
        cancelWakePromptSafety()
        mainHandler.removeCallbacks(manualMicWatchdogRunnable)
        mainHandler.removeCallbacks(listenerWatchdogRunnable)
        mainHandler.removeCallbacks(restartRunnable)
        unregisterScreenStateReceiver()
        InstalledAppsRepository.unregisterPackageReceiver(applicationContext)
        runCatching { busyCallMonitor.stop() }
        runCatching { batteryAlertMonitor.stop() }
        activeTaskJob?.cancel()
        activeTaskJob = null
        activeCommandNorm = null
        pendingReActDecision?.complete(false)
        pendingReActDecision = null
        AgentOverlayBridge.hide()
        destroyRecognizer()
        SpeechBeepMuter.forceRestoreNow(this)
        voiceReply.shutdown()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        releaseWakeLocks()
        serviceScope.cancel()
        WakeWordBridge.reset()
        super.onDestroy()
    }

    private fun startRecognitionSession() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { startRecognitionSession() }
            return
        }
        if (isStopped || isPausedForManualMic || isHandlingTrigger ||
            isSpeaking || voiceReply.isEngineSpeaking() || isTaskRunning || TtsEchoGuard.isHardLocked()
        ) {
            return
        }
        val remainingCooldown = TtsEchoGuard.remainingCooldownMs()
        if (remainingCooldown > 0L) {
            scheduleRestart(remainingCooldown)
            return
        }
        if (!hasMicPermission()) {
            shutdownService()
            return
        }
        // Keep CPU partial WakeLock held across offline listening sessions so ColorOS never kills it.
        acquirePartialWakeLock()

        // Clean single-instance handover: always destroy any previous wake-word recognizer
        // before starting COMMAND/FOLLOW_UP (or when switching modes) to prevent ERROR_RECOGNIZER_BUSY.
        if (mode == ListenMode.COMMAND || mode == ListenMode.FOLLOW_UP || lastRecognizerMode != mode) {
            destroyRecognizer()
        }
        if (recognizer == null) {
            recognizer = createRecognizer()
        }
        lastRecognizerMode = mode
        synchronized(wakePcmLock) {
            wakePcmBuffer.reset()
        }

        val isOnline = com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(this)
        if (isOnline && (preferOfflineSpeech || forceEnglishOfflineFallback || announcedOfflinePackWarning)) {
            preferOfflineSpeech = false
            forceEnglishOfflineFallback = false
            announcedOfflinePackWarning = false
            WakeWordBridge.updateOfflineVoiceWarning(null)
        }
        val useOfflineSpeech = !isOnline || preferOfflineSpeech

        didDispatchPartialCommand = false
        didPulseOnSpeechStart = false
        clearPendingPartialCommand()
        val speechMode = currentPrefs.speechRecognitionMode
        val localeTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            mode == ListenMode.WAKE_WORD -> WAKE_WORD_LOCALE
            else -> speechMode.bcp47
        }
        val preferenceTag = when {
            forceEnglishOfflineFallback -> "en-IN"
            mode == ListenMode.WAKE_WORD -> WAKE_WORD_LOCALE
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

        val (phase, detail) = when (mode) {
            ListenMode.WAKE_WORD -> WakeWordPhase.LISTENING_WAKE to wakeListeningLabel()
            ListenMode.COMMAND -> {
                val modeTag = if (!isOnline) "Offline · " else ""
                WakeWordPhase.LISTENING_COMMAND to "${modeTag}Listening (${if (forceEnglishOfflineFallback) "English" else currentPrefs.language.nativeName})…"
            }
            ListenMode.FOLLOW_UP -> {
                val modeTag = if (!isOnline) "Offline · " else ""
                WakeWordPhase.LISTENING_COMMAND to "${modeTag}In conversation — speak anytime"
            }
            ListenMode.CONFIRMATION -> WakeWordPhase.ACKNOWLEDGING to "Say Yes or Cancel…"
            ListenMode.PASSPHRASE -> WakeWordPhase.ACKNOWLEDGING to "Say secret passphrase…"
        }
        updateNotificationAndBridge(phase, detail)

        if (mode == ListenMode.FOLLOW_UP || isConversationActive) {
            AgentOverlayBridge.update(
                isActive = true,
                statusText = currentAgentName,
                detailText = "Listening in ${currentPrefs.language.nativeName}…",
                isConversationalListening = true
            )
        }

        try {
            listeningFocus.requestListeningFocus()
            // Mute notification/system beep streams across silent restart so waiting feels completely quiet.
            SpeechBeepMuter.muteTemporarily(this, restoreDelayMs = 1_100L)
            mainHandler.removeCallbacks(listenerWatchdogRunnable)
            mainHandler.postDelayed(listenerWatchdogRunnable, LISTENER_WATCHDOG_TIMEOUT_MS)
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            mainHandler.removeCallbacks(listenerWatchdogRunnable)
            listeningFocus.abandonFocus()
            SpeechBeepMuter.forceRestoreNow(this)
            Log.w(TAG, "startListening failed; recreating recognizer", e)
            destroyRecognizer()
            scheduleRestart(AUTO_RESTART_DELAY_MS)
        }
    }

    private fun createRecognizer(): SpeechRecognizer {
        return SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveErrors = 0
                    SpeechBeepMuter.scheduleRestoreSoon(260L)
                }

                override fun onBeginningOfSpeech() {
                    // Reset listening watchdog so active speech is never cut off mid-sentence.
                    mainHandler.removeCallbacks(listenerWatchdogRunnable)
                    mainHandler.postDelayed(listenerWatchdogRunnable, LISTENER_WATCHDOG_TIMEOUT_MS)
                    if (isConversationActive) armConversationTimeout()
                }
                override fun onRmsChanged(rmsdB: Float) {
                    if (rmsdB > 2.5f && !didPulseOnSpeechStart && mode != ListenMode.WAKE_WORD) {
                        didPulseOnSpeechStart = true
                        vibratePulse10ms()
                    }
                }
                override fun onBufferReceived(buffer: ByteArray?) {
                    if (buffer == null || buffer.isEmpty() || mode != ListenMode.WAKE_WORD) return
                    val profile = speakerProfileStore.getProfile()
                    if (!profile.isRegistered || !profile.onlyRespondToMyVoice) return
                    synchronized(wakePcmLock) {
                        val remaining = MAX_WAKE_PCM_BYTES - wakePcmBuffer.size()
                        if (remaining > 0) {
                            wakePcmBuffer.write(buffer, 0, minOf(buffer.size, remaining))
                        }
                    }
                }
                override fun onEndOfSpeech() {
                    listeningFocus.abandonFocus()
                }

                override fun onError(error: Int) {
                    mainHandler.removeCallbacks(listenerWatchdogRunnable)
                    clearPendingPartialCommand()
                    listeningFocus.abandonFocus()
                    if (didDispatchPartialCommand || isStopped || isPausedForManualMic || isHandlingTrigger ||
                        isSpeaking || voiceReply.isEngineSpeaking() || isTaskRunning || TtsEchoGuard.isHardLocked()
                    ) {
                        clearPendingPartialWake()
                        return
                    }

                    // If a partial result already caught the wake word before NO_MATCH / SPEECH_TIMEOUT, honor it!
                    if (mode == ListenMode.WAKE_WORD) {
                        val caughtPartial = pendingPartialWakeHeard
                        if (caughtPartial != null) {
                            clearPendingPartialWake()
                            Log.i(TAG, "Honoring partial wake word on error=$error: \"$caughtPartial\"")
                            handleWakeWordDetected(trailingCommand = "", heardRaw = caughtPartial)
                            return
                        }
                    }
                    clearPendingPartialWake()

                    val isNetworkErr = error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                    val isServerDisconnected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    val isLangPackErr = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                    if (isNetworkErr) {
                        preferOfflineSpeech = true
                        destroyRecognizer()
                    }
                    if (isServerDisconnected) {
                        destroyRecognizer()
                    }
                    if (isLangPackErr) {
                        preferOfflineSpeech = true
                        destroyRecognizer()
                        if (!forceEnglishOfflineFallback) {
                            forceEnglishOfflineFallback = true
                            val warning = "Offline voice pack for ${currentPrefs.language.nativeName} isn't downloaded — switched to English (en-IN) offline. Download packs in Settings → Offline Voice Ready."
                            WakeWordBridge.updateOfflineVoiceWarning(warning)
                            Log.w(TAG, warning)
                            scheduleRestart(AUTO_RESTART_DELAY_MS)
                            return
                        } else {
                            val warning = "Offline speech pack missing on this device. Open Settings → Offline Voice Ready to download English/Telugu offline packs."
                            WakeWordBridge.updateOfflineVoiceWarning(warning)
                            if (!announcedOfflinePackWarning && mode != ListenMode.WAKE_WORD) {
                                announcedOfflinePackWarning = true
                                val spokenWarn = if (currentPrefs.language == VoiceLanguage.TELUGU) {
                                    "ఆఫ్‌లైన్ వాయిస్ ప్యాక్ ఫోన్‌లో లేదు. సెట్టింగ్స్‌లో Offline Voice Ready ఓపెన్ చేసి డౌన్‌లోడ్ చేయండి."
                                } else {
                                    "Offline voice pack is not downloaded yet. Open Offline Voice Ready in Settings to install it."
                                }
                                serviceScope.launch {
                                    speakSafely(spokenWarn, currentPrefs.language, timeoutMs = 6_000L)
                                }
                            }
                            updateNotificationAndBridge(WakeWordPhase.LISTENING_WAKE, "Offline voice pack missing — tap Settings")
                            scheduleRestart(1_800L)
                            return
                        }
                    }

                    when (mode) {
                        ListenMode.CONFIRMATION, ListenMode.PASSPHRASE -> {
                            val deferred = pendingReActDecision
                            if (deferred != null) {
                                pendingReActDecision = null
                                deferred.complete(false)
                            } else {
                                clearPendingSecurity()
                                mode = ListenMode.WAKE_WORD
                                scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                            }
                            return
                        }

                        ListenMode.COMMAND, ListenMode.FOLLOW_UP -> {
                            // Strict Manual Infinite Wait: NEVER exit listening on silence, busy, audio, or network errors!
                            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                                error == SpeechRecognizer.ERROR_CLIENT ||
                                error == SpeechRecognizer.ERROR_AUDIO ||
                                isNetworkErr
                            ) {
                                destroyRecognizer()
                            }
                            SpeechBeepMuter.muteTemporarily(this@WakeWordService, restoreDelayMs = 950L)
                            mode = ListenMode.FOLLOW_UP
                            scheduleRestart(maxOf(SILENT_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                            return
                        }

                        ListenMode.WAKE_WORD -> Unit
                    }

                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_AUDIO -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(3)
                            destroyRecognizer()
                            WakeRetryPolicy.delayMs(consecutiveErrors)
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            consecutiveErrors = 0
                            SILENT_RESTART_DELAY_MS
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            consecutiveErrors = 0
                            destroyRecognizer()
                            SILENT_RESTART_DELAY_MS
                        }
                        else -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(4)
                            destroyRecognizer()
                            WakeRetryPolicy.delayMs(consecutiveErrors)
                        }
                    }
                    SpeechBeepMuter.muteTemporarily(this@WakeWordService, restoreDelayMs = 950L)
                    scheduleRestart(delayMs)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (isStopped || isPausedForManualMic || isHandlingTrigger ||
                        isSpeaking || voiceReply.isEngineSpeaking() || isTaskRunning ||
                        TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()
                    ) {
                        return
                    }
                    val partialCandidates = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                        .filterNot { TtsEchoGuard.isLikelyEcho(it) }
                    if (partialCandidates.isEmpty()) return

                    // Keep watchdogs alive whenever active partial speech arrives.
                    mainHandler.removeCallbacks(listenerWatchdogRunnable)
                    mainHandler.postDelayed(listenerWatchdogRunnable, LISTENER_WATCHDOG_TIMEOUT_MS)
                    if (isConversationActive) armConversationTimeout()
                    val best = partialCandidates.first().trim()
                    if (mode == ListenMode.COMMAND || mode == ListenMode.FOLLOW_UP) {
                        // Stream live partial speech to UI immediately & trigger unambiguous local actions after 200ms stabilization.
                        if (best.isNotBlank()) {
                            WakeWordBridge.updateLiveCommandText(best)
                        }
                        if (didDispatchPartialCommand) return
                        val matched = SpeechInputManager.resolveUnambiguousPartialKey(
                            context = applicationContext,
                            partials = partialCandidates,
                            language = currentPrefs.language
                        )
                        if (matched != null) {
                            val (candidateText, canonicalKey) = matched
                            if (pendingPartialCanonicalKey != canonicalKey) {
                                pendingPartialCommand = candidateText
                                pendingPartialCanonicalKey = canonicalKey
                                mainHandler.removeCallbacks(partialCommandExecRunnable)
                                mainHandler.postDelayed(partialCommandExecRunnable, SpeechInputManager.PARTIAL_STABILIZE_MS)
                            } else {
                                pendingPartialCommand = candidateText
                            }
                        } else if (pendingPartialCanonicalKey != null) {
                            clearPendingPartialCommand()
                        }
                        return
                    }
                    if (mode != ListenMode.WAKE_WORD) return

                    if (best.isNotBlank()) {
                        WakeWordBridge.updatePartialHeard(best)
                    }
                    val match = partialCandidates
                        .map { WakeWordMatcher.detect(it, currentAgentName) }
                        .firstOrNull { it.matched }
                        ?: return

                    // Instant zero-lag wake trigger when only the wake word ("Hasini" / variants) is detected
                    // in onPartialResults(). Only wait briefly if a trailing command is still being spoken.
                    mainHandler.removeCallbacks(partialWakeRunnable)
                    if (match.trailingCommand.isBlank()) {
                        pendingPartialWakeHeard = null
                        Log.i(TAG, "Instant wake word triggered from partial result: \"$best\"")
                        handleWakeWordDetected(trailingCommand = "", heardRaw = best)
                    } else {
                        pendingPartialWakeHeard = best
                        mainHandler.postDelayed(partialWakeRunnable, PARTIAL_WAKE_WITH_CMD_GRACE_MS)
                    }
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.removeCallbacks(listenerWatchdogRunnable)
                    clearPendingPartialCommand()
                    listeningFocus.abandonFocus()
                    clearPendingPartialWake()
                    if (didDispatchPartialCommand) {
                        return
                    }
                    val rawCandidates = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val confidenceScores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)

                    // Always allow explicit spoken barge-in ("stop", "aagu", "cancel") to interrupt active TTS/tasks,
                    // except inside the brief post-TTS tail window where speaker echo may still be trailing off.
                    if (!TtsEchoGuard.isInPostTtsCooldown() &&
                        rawCandidates.any { isBargeInPhrase(it) } &&
                        (isSpeaking || voiceReply.isEngineSpeaking() || isTaskRunning || TtsEchoGuard.isHardLocked() || isHandlingTrigger)
                    ) {
                        Log.i(TAG, "Instant barge-in triggered by voice")
                        interruptAndStartListening()
                        return
                    }

                    if (isStopped || isPausedForManualMic || isHandlingTrigger ||
                        isSpeaking || voiceReply.isEngineSpeaking() || isTaskRunning ||
                        TtsEchoGuard.isHardLocked() || TtsEchoGuard.isInPostTtsCooldown()
                    ) {
                        Log.d(TAG, "Ignored SpeechRecognizer result during TTS playback or echo cooldown")
                        return
                    }
                    val candidates = rawCandidates
                        .filterNot { TtsEchoGuard.isLikelyEcho(it) }

                    when (mode) {
                        ListenMode.WAKE_WORD -> {
                            val best = candidates.firstOrNull()?.trim().orEmpty()
                            if (best.isNotBlank()) {
                                WakeWordBridge.updatePartialHeard(best)
                            }
                            val match = candidates
                                .map { WakeWordMatcher.detect(it, currentAgentName) }
                                .firstOrNull { it.matched }
                            if (match != null) {
                                handleWakeWordDetected(trailingCommand = match.trailingCommand, heardRaw = best)
                            } else {
                                scheduleRestart(AUTO_RESTART_DELAY_MS)
                            }
                        }

                        ListenMode.COMMAND, ListenMode.FOLLOW_UP -> {
                            val best = SpeechInputManager.selectBestSpeechCandidate(
                                context = applicationContext,
                                matches = rawCandidates,
                                confidenceScores = confidenceScores,
                                language = currentPrefs.language,
                                allowStopPhrases = false
                            )
                            if (best.isNotBlank()) {
                                WakeWordBridge.updatePartialHeard(best)
                            }
                            if (best.length < 2) {
                                // Strict Manual Infinite Wait: keep listening continuously!
                                mode = ListenMode.FOLLOW_UP
                                scheduleRestart(maxOf(SILENT_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                            } else {
                                // Show final spoken command text immediately in UI/chat input.
                                WakeWordBridge.updateLiveCommandText(best)
                                // Strip accidental leading wake word if the user repeated it during active conversation.
                                val stripped = WakeWordMatcher.detect(best, currentAgentName)
                                val commandToRun = if (stripped.matched && stripped.trailingCommand.length >= 2) {
                                    stripped.trailingCommand
                                } else {
                                    best
                                }
                                handleCommandCaptured(commandToRun)
                            }
                        }

                        ListenMode.CONFIRMATION -> {
                            if (candidates.isNotEmpty()) {
                                handleConfirmationAttempt(candidates)
                            } else {
                                scheduleRestart(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
                            }
                        }

                        ListenMode.PASSPHRASE -> {
                            if (candidates.isNotEmpty()) {
                                handlePassphraseAttempt(candidates)
                            } else {
                                scheduleRestart(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
                            }
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private suspend fun speakSafely(
        text: String,
        language: VoiceLanguage,
        timeoutMs: Long = 10_000L
    ) {
        if (text.isBlank()) return
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizer()
        isSpeaking = true
        try {
            voiceReply.speakAndWait(text = text, language = language, timeoutMs = timeoutMs)
        } finally {
            isSpeaking = false
        }
    }

    private fun handleWakeWordDetected(trailingCommand: String, heardRaw: String) {
        if (isHandlingTrigger || isSpeaking || isTaskRunning || TtsEchoGuard.isHardLocked()) return
        isHandlingTrigger = true
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizer()
        isConversationActive = true
        cancelConversationTimeout()

        activeTaskJob?.cancel()
        pendingReActDecision?.complete(false)
        pendingReActDecision = null
        activeTaskJob = serviceScope.launch {
            var handedOffToCommand = false
            try {
                val speakerProfile = speakerProfileStore.getProfile()
                if (speakerProfile.isRegistered && speakerProfile.onlyRespondToMyVoice) {
                    val bufferedBytes = synchronized(wakePcmLock) {
                        val copy = wakePcmBuffer.toByteArray()
                        wakePcmBuffer.reset()
                        copy
                    }
                    val verified = verifyOwnerSpeakerVoice(bufferedBytes)
                    if (!verified) {
                        Log.i(TAG, "Speaker verification did not match owner profile; ignoring wake trigger")
                        updateNotificationAndBridge(
                            WakeWordPhase.LISTENING_WAKE,
                            "Unmatched voice ignored (see Diagnostics)"
                        )
                        mode = ListenMode.WAKE_WORD
                        isHandlingTrigger = false
                        scheduleRestart(AUTO_RESTART_DELAY_MS)
                        return@launch
                    }
                }

                val customGreeting = AgentNameStore.getGreeting(applicationContext)
                val greetingLang = if (customGreeting.any { it in '\u0C00'..'\u0C7F' }) {
                    VoiceLanguage.TELUGU
                } else {
                    currentPrefs.language
                }
                wakeScreenIfOff()
                playConfirmationBeep()
                updateNotificationAndBridge(
                    WakeWordPhase.ACKNOWLEDGING,
                    customGreeting,
                    lastHeard = heardRaw
                )

                if (trailingCommand.length >= 2 && !TtsEchoGuard.isLikelyEcho(trailingCommand)) {
                    handedOffToCommand = true
                    executeConversationalTurn(trailingCommand)
                } else {
                    wakePromptActive = true
                    mainHandler.removeCallbacks(wakePromptSafetyRunnable)
                    mainHandler.postDelayed(wakePromptSafetyRunnable, WAKE_PROMPT_SAFETY_MS)
                    speakSafely(
                        text = customGreeting,
                        language = greetingLang,
                        timeoutMs = WAKE_PROMPT_SAFETY_MS
                    )
                    if (!wakePromptActive) {
                        // Safety timer already took over and launched the follow-up listener.
                        return@launch
                    }
                    cancelWakePromptSafety()
                    isConversationActive = true
                    mode = ListenMode.COMMAND
                    WakeWordBridge.updateLiveCommandText("")
                    armConversationTimeout()
                    // Reset flags BEFORE scheduling/starting the follow-up listener so scheduleRestart never skips it.
                    isSpeaking = false
                    isTaskRunning = false
                    TtsEchoGuard.setTaskRunning(false)
                    isHandlingTrigger = false
                    destroyRecognizer()
                    val waitMs = TtsEchoGuard.remainingCooldownMs(TTS_HANDOVER_DELAY_MS)
                    if (waitMs > 0L) {
                        mainHandler.postDelayed({ startRecognitionSession() }, waitMs)
                    } else {
                        mainHandler.post { startRecognitionSession() }
                    }
                }
            } catch (e: CancellationException) {
                cancelWakePromptSafety()
                throw e
            } catch (e: Exception) {
                cancelWakePromptSafety()
                Log.w(TAG, "Error during wake acknowledgement", e)
                AgentOverlayBridge.hide()
                mode = ListenMode.WAKE_WORD
                isSpeaking = false
                isTaskRunning = false
                TtsEchoGuard.setTaskRunning(false)
                isHandlingTrigger = false
                scheduleRestart(AUTO_RESTART_DELAY_MS)
            } finally {
                if (!handedOffToCommand) {
                    isSpeaking = false
                    isTaskRunning = false
                    TtsEchoGuard.setTaskRunning(false)
                    isHandlingTrigger = false
                }
            }
        }
    }

    private suspend fun verifyOwnerSpeakerVoice(bufferedPcm: ByteArray): Boolean {
        val bufferedVec = VoiceFingerprintExtractor.extractFromPcmBytes(bufferedPcm)
        if (bufferedVec != null) {
            val result = speakerProfileStore.verifyDetailed(bufferedVec, sourceLabel = "wake-buffer-16k")
            val scoreStr = "%.2f".format(java.util.Locale.US, result.similarity)
            val thrStr = "%.2f".format(java.util.Locale.US, result.threshold)
            Log.i(TAG, "Speaker check (${result.sourceLabel}): score=$scoreStr vs threshold=$thrStr (${result.sensitivity.label}) matched=${result.matched}")
            if (!result.matched) {
                GeminiDiagnosticsLog.recordFailure(
                    source = "Speaker Check",
                    httpCode = null,
                    detail = "Unmatched voice: score=$scoreStr < threshold=$thrStr (${result.sensitivity.label}, ${result.sourceLabel}). Lower sensitivity or re-record samples if this was you."
                )
            }
            return result.matched
        }
        // Fallback when SpeechRecognizer does not populate onBufferReceived on this device.
        updateNotificationAndBridge(WakeWordPhase.ACKNOWLEDGING, "Checking voice…")
        return when (val outcome = VoiceFingerprintExtractor.recordAndExtract(durationMs = 1_500L)) {
            is VoiceCaptureOutcome.Success -> {
                val result = speakerProfileStore.verifyDetailed(outcome.vector, sourceLabel = "mic-16k")
                val scoreStr = "%.2f".format(java.util.Locale.US, result.similarity)
                val thrStr = "%.2f".format(java.util.Locale.US, result.threshold)
                Log.i(TAG, "Speaker check (${result.sourceLabel}): score=$scoreStr vs threshold=$thrStr (${result.sensitivity.label}) matched=${result.matched}")
                if (!result.matched) {
                    GeminiDiagnosticsLog.recordFailure(
                        source = "Speaker Check",
                        httpCode = null,
                        detail = "Unmatched voice: score=$scoreStr < threshold=$thrStr (${result.sensitivity.label}, ${result.sourceLabel}). Lower sensitivity or re-record samples if this was you."
                    )
                }
                result.matched
            }
            is VoiceCaptureOutcome.Failure -> {
                Log.d(TAG, "Speaker check skipped (no voice captured after wake word): ${outcome.userMessage}")
                GeminiDiagnosticsLog.recordFailure(
                    source = "Speaker Check",
                    httpCode = null,
                    detail = "Verification failed: no usable voice sample (${outcome.userMessage})"
                )
                false
            }
        }
    }

    private fun handleExitConversation() {
        if (isHandlingTrigger || isSpeaking || isTaskRunning || TtsEchoGuard.isHardLocked()) return
        isHandlingTrigger = true
        mainHandler.removeCallbacks(restartRunnable)
        cancelConversationTimeout()
        destroyRecognizer()
        isConversationActive = false
        AgentOverlayBridge.hide()

        activeTaskJob?.cancel()
        val name = currentAgentName
        activeTaskJob = serviceScope.launch {
            try {
                val bye = when (currentPrefs.language) {
                    VoiceLanguage.TELUGU -> "సరే, ఏదైనా అవసరమైతే $name అని పిలవండి."
                    VoiceLanguage.ENGLISH -> "Okay, just say $name whenever you need me."
                }
                speakSafely(bye, currentPrefs.language, timeoutMs = 4_500L)
            } finally {
                isSpeaking = false
                isTaskRunning = false
                TtsEchoGuard.setTaskRunning(false)
                mode = ListenMode.WAKE_WORD
                isHandlingTrigger = false
                if (!isStopped && !isPausedForManualMic) {
                    scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                }
            }
        }
    }

    private fun exitConversationModeQuietly() {
        cancelWakePromptSafety()
        cancelConversationTimeout()
        isConversationActive = false
        AgentOverlayBridge.hide()
        mode = ListenMode.WAKE_WORD
        WakeWordBridge.updateLiveCommandText("")
        updateNotificationAndBridge(WakeWordPhase.LISTENING_WAKE, wakeListeningLabel())
        if (!isStopped && !isPausedForManualMic && !isHandlingTrigger) {
            scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
        }
    }

    private fun armConversationTimeout() {
        // Strict Manual Infinite Wait: no inactivity/silence auto-stop timer.
        conversationActiveUntilMs = 0L
        mainHandler.removeCallbacks(conversationTimeoutRunnable)
    }

    private fun cancelConversationTimeout() {
        conversationActiveUntilMs = 0L
        mainHandler.removeCallbacks(conversationTimeoutRunnable)
    }

    private fun handleCommandCaptured(commandText: String) {
        val cleaned = commandText.trim()
        if (cleaned.length < 2) {
            scheduleRestart(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
            return
        }
        val norm = cleaned.lowercase().replace(Regex("\\s+"), " ")
        if (isSpeaking || voiceReply.isEngineSpeaking() || TtsEchoGuard.isSpeakingNow.get() || TtsEchoGuard.isInPostTtsCooldown()) {
            Log.d(TAG, "Dropped command during active TTS or echo cooldown: \"$cleaned\"")
            return
        }
        if (isTaskRunning && norm == activeCommandNorm) {
            Log.i(TAG, "Ignored duplicate command while executing: \"$cleaned\"")
            return
        }
        if (isHandlingTrigger || isTaskRunning || TtsEchoGuard.isHardLocked()) return
        if (TtsEchoGuard.isLikelyEcho(cleaned)) {
            Log.i(TAG, "Ignored suspected TTS echo command: \"$cleaned\"")
            scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
            return
        }
        isHandlingTrigger = true
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizer()
        activeTaskJob?.cancel()
        pendingReActDecision?.complete(false)
        pendingReActDecision = null

        activeTaskJob = serviceScope.launch {
            wakeScreenIfOff()
            executeConversationalTurn(cleaned)
        }
    }

    private suspend fun executeConversationalTurn(commandText: String) {
        val cleaned = commandText.trim()
        if (cleaned.length < 2) {
            isHandlingTrigger = false
            scheduleRestart(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
            return
        }
        if (TtsEchoGuard.isLikelyEcho(cleaned)) {
            Log.i(TAG, "Blocked TTS echo from entering command processor: \"$cleaned\"")
            isHandlingTrigger = false
            scheduleRestart(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
            return
        }

        val myJob = coroutineContext[Job]
        var awaitingSinglePassphrase = false
        var keepListeningFollowUp = false
        isConversationActive = true
        cancelConversationTimeout()
        activeCommandNorm = cleaned.lowercase().replace(Regex("\\s+"), " ")
        isTaskRunning = true
        TtsEchoGuard.setTaskRunning(true)
        destroyRecognizer()

        try {
            WakeWordBridge.updateLiveCommandText(commandText)
            GeminiDiagnosticsLog.recordCommand(commandText)
            ConversationMemory.addUserTurn(commandText)
            updateNotificationAndBridge(
                WakeWordPhase.EXECUTING,
                "Working on: $commandText",
                lastHeard = commandText
            )

            val isOnline = com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(applicationContext)
            val quickPlan = QuickCommandParser.tryParse(commandText, currentPrefs.language, applicationContext)
            val isDirectLocal = QuickCommandParser.isDirectLocalActionPlan(quickPlan)
            val wakeFallbackKeys = fallbackKeyStore.snapshot()
            val hasAnyKey = keyStore.hasApiKey() ||
                groqKeyStore.hasApiKey() ||
                wakeFallbackKeys.hasOpenRouter ||
                wakeFallbackKeys.hasCloudflare ||
                wakeFallbackKeys.hasMistral

            // Always execute QuickCommandParser local actions (settings, apps, torch, volume, time/date/battery, LAN devices) FIRST both online & offline.
            if (isDirectLocal && quickPlan != null) {
                val reqPass = commandExecutor.requiresOwnerVerification(quickPlan)
                val needsConfirm = reqPass || commandExecutor.requiresSafetyConfirmation(quickPlan)
                if (needsConfirm) {
                    val desc = commandExecutor.sensitiveDescription(quickPlan)
                    val approved = awaitSensitiveVoiceDecision(desc, reqPass)
                    if (!approved) {
                        val cancelledMsg = when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "సరే, రద్దు చేశాను."
                            VoiceLanguage.ENGLISH -> "Okay, cancelled."
                        }
                        ConversationMemory.addAssistantTurn(cancelledMsg)
                        speakSafely(cancelledMsg, currentPrefs.language, timeoutMs = 4_000L)
                        return
                    }
                }
                val outcome = commandExecutor.executePlan(
                    transcript = commandText,
                    plan = quickPlan,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                val replyText = if (outcome.needsAccessibility) {
                    AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                    AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                } else {
                    ensureOfflinePrefix(outcome.spokenReply, isOnline, outcome.plan.language)
                }
                ConversationMemory.addAssistantTurn(replyText)
                if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                    speakSafely(replyText, outcome.plan.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Screen Summarizer (reads visible Accessibility text -> concise Groq/Gemini summary).
            if (PowerCommandRouter.isScreenSummarizeRequest(commandText)) {
                val summary = PowerCommandRouter.summarizeCurrentScreen(
                    context = applicationContext,
                    rawTranscript = commandText,
                    commandExecutor = commandExecutor,
                    preferredLanguage = currentPrefs.language,
                    preferredEngine = currentPrefs.preferredAiEngine
                )
                ConversationMemory.addAssistantTurn(summary.reply)
                if (currentPrefs.autoSpeak && summary.reply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, summary.reply)
                    speakSafely(summary.reply, currentPrefs.language, timeoutMs = 14_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Smart Clipboard Summarizer ("summarize what I copied").
            if (PowerCommandRouter.isClipboardSummarizeRequest(commandText)) {
                val summary = PowerCommandRouter.summarizeClipboard(
                    context = applicationContext,
                    commandExecutor = commandExecutor,
                    preferredLanguage = currentPrefs.language,
                    preferredEngine = currentPrefs.preferredAiEngine
                )
                ConversationMemory.addAssistantTurn(summary.reply)
                if (currentPrefs.autoSpeak && summary.reply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, summary.reply)
                    speakSafely(summary.reply, currentPrefs.language, timeoutMs = 14_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Structured daily tasks automation (Swiggy / Zomato food ordering & Rapido ride booking).
            // Always pauses BEFORE final payment or "Book" tap for explicit user confirmation.
            val dailyTask = DailyTasksAutomation.parseRequest(commandText)
            if (dailyTask != null) {
                if (currentPrefs.autoSpeak) {
                    val quickAck = if (currentPrefs.language == VoiceLanguage.TELUGU) "సరే" else "Okay"
                    speakSafely(quickAck, currentPrefs.language, timeoutMs = 1_800L)
                }
                val result = DailyTasksAutomation.execute(
                    context = applicationContext,
                    request = dailyTask,
                    language = currentPrefs.language,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                ConversationMemory.addAssistantTurn(result.spokenReply)
                if (currentPrefs.autoSpeak && result.spokenReply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, result.spokenReply)
                    speakSafely(result.spokenReply, currentPrefs.language, timeoutMs = 14_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Universal cross-app automation (Gmail, Amazon, Flipkart, YouTube, Facebook, Gemini/ChatGPT/Meta AI).
            // Always announces app actions and pauses for voice confirmation before Send/Buy/Post/Order.
            val crossAppReq = CrossAppAutomation.parseRequest(commandText)
            if (crossAppReq != null) {
                if (currentPrefs.autoSpeak) {
                    val quickAck = if (currentPrefs.language == VoiceLanguage.TELUGU) "సరే" else "Okay"
                    speakSafely(quickAck, currentPrefs.language, timeoutMs = 1_800L)
                }
                val result = CrossAppAutomation.execute(
                    context = applicationContext,
                    request = crossAppReq,
                    language = currentPrefs.language,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                ConversationMemory.addAssistantTurn(result.spokenReply)
                if (currentPrefs.autoSpeak && result.spokenReply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, result.spokenReply)
                    speakSafely(result.spokenReply, currentPrefs.language, timeoutMs = 15_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // 0ms power features: WhatsApp/SMS read & reply, routines, notes & expenses, ringer/DND controls.
            val powerPlan = PowerCommandRouter.tryMatchLocalPlan(
                context = applicationContext,
                rawTranscript = commandText,
                language = currentPrefs.language
            )
            if (powerPlan != null) {
                if (commandExecutor.requiresOwnerVerification(powerPlan) ||
                    commandExecutor.requiresSafetyConfirmation(powerPlan)
                ) {
                    val reqPass = commandExecutor.requiresOwnerVerification(powerPlan)
                    val desc = commandExecutor.sensitiveDescription(powerPlan)
                    val approved = awaitSensitiveVoiceDecision(desc, reqPass)
                    if (!approved) {
                        val cancelledMsg = when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "సరే, రద్దు చేశాను."
                            VoiceLanguage.ENGLISH -> "Okay, cancelled."
                        }
                        ConversationMemory.addAssistantTurn(cancelledMsg)
                        speakSafely(cancelledMsg, currentPrefs.language, timeoutMs = 4_000L)
                        return
                    }
                }
                val outcome = commandExecutor.executePlan(
                    transcript = commandText,
                    plan = powerPlan,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                val replyText = if (outcome.needsAccessibility) {
                    AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                    AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                } else {
                    ensureOfflinePrefix(outcome.spokenReply, isOnline, outcome.plan.language)
                }
                ConversationMemory.addAssistantTurn(replyText)
                if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                    speakSafely(replyText, outcome.plan.language, timeoutMs = 12_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // 0ms custom local shortcuts (e.g., "Amma" -> phone number, "Office" -> map link).
            val shortcutPlan = shortcutsStore.matchAsPlan(commandText, currentPrefs.language)
            if (shortcutPlan != null) {
                if (commandExecutor.requiresOwnerVerification(shortcutPlan) ||
                    commandExecutor.requiresSafetyConfirmation(shortcutPlan)
                ) {
                    val reqPass = commandExecutor.requiresOwnerVerification(shortcutPlan)
                    val desc = commandExecutor.sensitiveDescription(shortcutPlan)
                    val approved = awaitSensitiveVoiceDecision(desc, reqPass)
                    if (!approved) {
                        return
                    }
                }
                val outcome = commandExecutor.executePlan(
                    transcript = commandText,
                    plan = shortcutPlan,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                val replyText = if (outcome.needsAccessibility) {
                    AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                    AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                } else {
                    ensureOfflinePrefix(outcome.spokenReply, isOnline, outcome.plan.language)
                }
                ConversationMemory.addAssistantTurn(replyText)
                if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                    speakSafely(replyText, outcome.plan.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Payment Mode: safely disable AccessibilityService via disableSelf() for UPI apps.
            if (QuickCommandParser.isPaymentModeCommand(commandText)) {
                val ok = AccessibilityBridge.triggerPaymentMode(applicationContext)
                val reply = when {
                    ok && currentPrefs.language == VoiceLanguage.TELUGU ->
                        "పేమెంట్ మోడ్ ఆన్ చేశాను. యూపీఐ యాప్స్ సురక్షితంగా వాడుకోవచ్చు."
                    ok -> "Payment mode is on. Accessibility paused for UPI apps."
                    currentPrefs.language == VoiceLanguage.TELUGU ->
                        "పేమెంట్ మోడ్ కోసం యాక్సెసిబిలిటీ సెట్టింగ్స్ తెరిచాను."
                    else -> "Opened Accessibility Settings so you can pause it for Payment Mode."
                }
                GeminiDiagnosticsLog.recordAction("Payment Mode (${if (ok) "disabled" else "opened settings"})")
                ConversationMemory.addAssistantTurn(reply)
                if (currentPrefs.autoSpeak) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                    speakSafely(reply, currentPrefs.language, timeoutMs = VoiceReplyManager.TTS_GREETING_WATCHDOG_MS)
                }
                keepListeningFollowUp = true
                return
            }

            // Match the in-app conversation behavior without intercepting device commands.
            HasiniConversation.reply(
                commandText, currentPrefs.language == VoiceLanguage.TELUGU
            )?.let { reply ->
                ConversationMemory.addAssistantTurn(reply)
                if (currentPrefs.autoSpeak) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                    speakSafely(reply, currentPrefs.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Voice fallback to open the latest nearby-places results directly in Google Maps.
            if (QuickCommandParser.isOpenLastMapsQuery(commandText)) {
                val lastSuggestion = NearbyMapsBridge.lastSuggestion.value
                if (lastSuggestion != null) {
                    val opened = NearbyLocationHelper.openInGoogleMaps(applicationContext, lastSuggestion)
                    val reply = if (opened) {
                        when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "గూగుల్ మ్యాప్స్‌లో ${lastSuggestion.query} చూపిస్తున్నాను."
                            VoiceLanguage.ENGLISH -> "Opening ${lastSuggestion.query} in Google Maps."
                        }
                    } else {
                        when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "ఇప్పుడు గూగుల్ మ్యాప్స్ తెరవలేకపోయాను."
                            VoiceLanguage.ENGLISH -> "Couldn't open Google Maps right now."
                        }
                    }
                    ConversationMemory.addAssistantTurn(reply)
                    if (currentPrefs.autoSpeak) {
                        updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                        speakSafely(reply, currentPrefs.language, timeoutMs = 8_000L)
                    }
                    keepListeningFollowUp = true
                    return
                }
            }

            // Location-aware nearby places (theaters, movies, malls, food courts, hotels) via GPS + Geocoder + Gemini Search.
            if (quickPlan == null && QuickCommandParser.isNearbyPlacesQuery(commandText)) {
                val category = QuickCommandParser.extractNearbyPlaceCategory(commandText)
                updateNotificationAndBridge(WakeWordPhase.EXECUTING, "Finding nearby $category…")
                val hasLocPerm = NearbyLocationHelper.hasLocationPermission(applicationContext)
                // Fetch live GPS immediately in parallel instead of blocking on TTS ack first.
                val place = if (hasLocPerm) NearbyLocationHelper.fetchCurrentPlace(applicationContext) else null
                val areaLabel = place?.fullLabel?.ifBlank { place.cityName }.orEmpty()
                val suggestion = NearbyMapsSuggestion(
                    query = category,
                    areaLabel = areaLabel,
                    latitude = place?.latitude,
                    longitude = place?.longitude
                )
                NearbyMapsBridge.publish(suggestion)

                val reply = if (!isOnline || !hasAnyKey) {
                    NearbyLocationHelper.openInGoogleMaps(applicationContext, suggestion)
                    val baseReply = when (currentPrefs.language) {
                        VoiceLanguage.TELUGU -> "గూగుల్ మ్యాప్స్‌లో దగ్గరలోని $category చూపిస్తున్నాను."
                        VoiceLanguage.ENGLISH -> "Opening nearby $category in Google Maps."
                    }
                    ensureOfflinePrefix(baseReply, isOnline, currentPrefs.language)
                } else {
                    try {
                        val (answer, _, _) = commandExecutor.answerQuestionWithRouting(
                            question = commandText,
                            preferredLanguage = currentPrefs.language,
                            preferredEngine = currentPrefs.preferredAiEngine,
                            recentTurns = ConversationMemory.recentTurns(),
                            allowWebSearch = true,
                            locationContext = place?.toPromptContext()
                        )
                        if (!hasLocPerm && areaLabel.isBlank()) {
                            val hint = when (currentPrefs.language) {
                                VoiceLanguage.TELUGU -> " ఖచ్చితమైన దూరం కోసం యాప్‌లో లొకేషన్ అనుమతి ఇవ్వండి."
                                VoiceLanguage.ENGLISH -> " Allow location in the app for exact distance results."
                            }
                            "$answer$hint"
                        } else {
                            answer
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Nearby places search failed; falling back to Maps", e)
                        GeminiDiagnosticsLog.recordFailure(
                            "Nearby Places",
                            (e as? GeminiApiException)?.httpCode,
                            e.localizedMessage ?: "Nearby search failed; opened Maps fallback"
                        )
                        NearbyLocationHelper.openInGoogleMaps(applicationContext, suggestion)
                        when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "ప్రస్తుతం వివరాలు తీసుకురాలేకపోయాను. గూగుల్ మ్యాప్స్‌లో దగ్గరలోని $category తెరుస్తున్నాను."
                            VoiceLanguage.ENGLISH -> "Opening nearby $category in Google Maps so you can view directions right away."
                        }
                    }
                }
                ConversationMemory.addAssistantTurn(reply)
                if (currentPrefs.autoSpeak && reply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                    speakSafely(reply, currentPrefs.language, timeoutMs = 16_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Route real-time web-search queries directly to Gemini Search Grounding,
            // and normal conversational Q&A through the preferred AI engine (Groq-first).
            val exportCmd = QuickCommandParser.extractExportCommand(commandText)
            if (exportCmd != null) {
                updateNotificationAndBridge(WakeWordPhase.EXECUTING, "Exporting report…")
                val reply = commandExecutor.handleExportVoiceCommand(exportCmd, currentPrefs.language)
                ConversationMemory.addAssistantTurn(reply)
                if (currentPrefs.autoSpeak && reply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                    speakSafely(reply, currentPrefs.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
                return
            }
            val isWorkflow = quickPlan == null && QuickCommandParser.isStructuredWorkflowQuery(commandText)
            val isLiveSearch = quickPlan == null && QuickCommandParser.isRealTimeSearchQuery(commandText)
            if (quickPlan == null && (isWorkflow || isLiveSearch || QuickCommandParser.isGeneralQuestion(commandText))) {
                if (isWorkflow) {
                    val result = commandExecutor.runAutonomousWorkflow(
                        goal = commandText,
                        preferredLanguage = currentPrefs.language,
                        preferredEngine = currentPrefs.preferredAiEngine,
                        recentTurns = ConversationMemory.recentTurns(),
                        allowWebSearch = true,
                        locationContext = null,
                        onPlanReady = { planLine, _ ->
                            updateNotificationAndBridge(WakeWordPhase.EXECUTING, planLine)
                            if (currentPrefs.autoSpeak) {
                                speakSafely(planLine, currentPrefs.language, timeoutMs = 4_500L)
                            }
                        }
                    )
                    com.example.service.ReportExportHelper.recordLatestReport(
                        title = result.workflowKind?.label ?: "Hasini Report",
                        content = result.finalOutput
                    )
                    ConversationMemory.addAssistantTurn(result.finalOutput)
                    GeminiDiagnosticsLog.recordCommand(commandText)
                    GeminiDiagnosticsLog.recordAction("5-Step: ${result.workflowKind?.label ?: "Multi-Step Task"}")
                    if (currentPrefs.autoSpeak && result.spokenFinalSummary.isNotBlank()) {
                        updateNotificationAndBridge(WakeWordPhase.SPEAKING, result.spokenFinalSummary)
                        speakSafely(result.spokenFinalSummary, currentPrefs.language, timeoutMs = 16_000L)
                    }
                    keepListeningFollowUp = true
                    return
                }
                if (isLiveSearch && isOnline) {
                    updateNotificationAndBridge(WakeWordPhase.EXECUTING, "Searching web…")
                }
                if (currentPrefs.autoSpeak && isOnline && hasAnyKey) {
                    val quickAck = if (currentPrefs.language == VoiceLanguage.TELUGU) "సరే" else "Okay"
                    speakSafely(quickAck, currentPrefs.language, timeoutMs = 1_800L)
                }
                val reply = if (!isOnline || !hasAnyKey) {
                    updateNotificationAndBridge(WakeWordPhase.EXECUTING, "Offline mode — checking local brain & Gemma…")
                    val offlineAnswer = com.example.ai.MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                        context = applicationContext,
                        question = commandText,
                        preferredLanguage = currentPrefs.language,
                        agentName = com.example.data.AgentNameStore.getName(applicationContext),
                        structuredMode = false
                    ).first
                    ensureOfflinePrefix(offlineAnswer, isOnline, currentPrefs.language)
                } else {
                    val livePlace = if (isLiveSearch && NearbyLocationHelper.hasLocationPermission(applicationContext)) {
                        NearbyLocationHelper.fetchCurrentPlace(applicationContext)
                    } else {
                        null
                    }
                    val (answer, _, _) = commandExecutor.answerQuestionWithRouting(
                        question = commandText,
                        preferredLanguage = currentPrefs.language,
                        preferredEngine = currentPrefs.preferredAiEngine,
                        recentTurns = ConversationMemory.recentTurns(),
                        allowWebSearch = true,
                        locationContext = livePlace?.toPromptContext()
                    )
                    answer
                }
                ConversationMemory.addAssistantTurn(reply)
                if (currentPrefs.autoSpeak && reply.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, reply)
                    speakSafely(reply, currentPrefs.language, timeoutMs = 16_000L)
                }
                keepListeningFollowUp = true
                return
            }

            // Run the full ReAct loop ONLY when online with a cloud API key;
            // when offline, bypass cloud immediately and run local QuickCommandParser / Offline Brain / Gemma.
            val useReActLoop = isOnline && hasAnyKey && (quickPlan == null || currentPrefs.alwaysUseGemini)

            if (useReActLoop) {
                if (currentPrefs.autoSpeak) {
                    val quickAck = if (currentPrefs.language == VoiceLanguage.TELUGU) "సరే" else "Okay"
                    speakSafely(quickAck, currentPrefs.language, timeoutMs = 1_800L)
                }
                val result = autonomousRunner.runGoal(
                    goal = commandText,
                    preferredLanguage = currentPrefs.language,
                    preferredEngine = currentPrefs.preferredAiEngine,
                    onProgress = { step, max, status, _ ->
                        updateNotificationAndBridge(
                            WakeWordPhase.EXECUTING,
                            "Step $step/$max: $status"
                        )
                    },
                    onSpeakStep = { line, lang ->
                        speakSafely(line, lang, timeoutMs = 10_000L)
                    },
                    onConfirmSensitive = { _, desc, requiresPassphrase ->
                        awaitSensitiveVoiceDecision(desc, requiresPassphrase)
                    }
                )
                ConversationMemory.addAssistantTurn(result.finalReply)
                if (currentPrefs.autoSpeak && result.finalReply.isNotBlank() && !result.alreadySpoken) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, result.finalReply)
                    speakSafely(result.finalReply, result.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
            } else {
                val plan = commandExecutor.planCommand(
                    rawTranscript = commandText,
                    preferredLanguage = currentPrefs.language,
                    alwaysUseGemini = false,
                    preferredEngine = currentPrefs.preferredAiEngine
                )

                val needsPassphrase = commandExecutor.requiresOwnerVerification(plan)
                val needsSafetyConfirm = needsPassphrase || commandExecutor.requiresSafetyConfirmation(plan)
                if (needsSafetyConfirm) {
                    if (needsPassphrase) {
                        pendingTranscript = commandText
                        pendingPlan = plan
                        val prompt = when (currentPrefs.language) {
                            VoiceLanguage.TELUGU -> "భద్రత కోసం మీ రహస్య పాస్‌ఫ్రేజ్ చెప్పండి"
                            VoiceLanguage.ENGLISH -> "Please say your secret passphrase to continue"
                        }
                        updateNotificationAndBridge(WakeWordPhase.ACKNOWLEDGING, prompt)
                        speakSafely(prompt, currentPrefs.language, timeoutMs = 5_500L)
                        mode = ListenMode.PASSPHRASE
                        awaitingSinglePassphrase = true
                        return
                    } else {
                        val desc = commandExecutor.sensitiveDescription(plan)
                        val approved = awaitSensitiveVoiceDecision(desc, requiresPassphrase = false)
                        if (!approved) {
                            val cancelledMsg = when (currentPrefs.language) {
                                VoiceLanguage.TELUGU -> "సరే, రద్దు చేశాను."
                                VoiceLanguage.ENGLISH -> "Okay, cancelled."
                            }
                            ConversationMemory.addAssistantTurn(cancelledMsg)
                            speakSafely(cancelledMsg, currentPrefs.language, timeoutMs = 4_000L)
                            return
                        }
                    }
                }

                val outcome = commandExecutor.executePlan(
                    transcript = commandText,
                    plan = plan,
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                val replyText = if (outcome.needsAccessibility) {
                    AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                    AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                } else {
                    ensureOfflinePrefix(outcome.spokenReply, isOnline, outcome.plan.language)
                }
                ConversationMemory.addAssistantTurn(replyText)
                if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                    speakSafely(replyText, outcome.plan.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiApiException) {
            Log.w(TAG, "Conversational Gemini error (code=${e.httpCode}): ${e.technicalDetail}")
            val quickFallback = QuickCommandParser.tryParse(commandText, currentPrefs.language, applicationContext)
            if (quickFallback != null) {
                if (commandExecutor.requiresOwnerVerification(quickFallback)) {
                    pendingTranscript = commandText
                    pendingPlan = quickFallback
                    val prompt = when (currentPrefs.language) {
                        VoiceLanguage.TELUGU -> "భద్రత కోసం మీ రహస్య పాస్‌ఫ్రేజ్ చెప్పండి"
                        VoiceLanguage.ENGLISH -> "Please say your secret passphrase to continue"
                    }
                    updateNotificationAndBridge(WakeWordPhase.ACKNOWLEDGING, prompt)
                    speakSafely(prompt, currentPrefs.language, timeoutMs = 5_500L)
                    mode = ListenMode.PASSPHRASE
                    awaitingSinglePassphrase = true
                    return
                }
                val notice = GeminiCommandParser.friendlyUnavailableMessage(currentPrefs.language, e.httpCode)
                val outcome = commandExecutor.executePlan(
                    transcript = commandText,
                    plan = quickFallback.copy(reply = "${quickFallback.reply} $notice"),
                    onStepStart = { step ->
                        updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                    }
                )
                val replyText = if (outcome.needsAccessibility) {
                    AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                    AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                } else {
                    outcome.spokenReply
                }
                ConversationMemory.addAssistantTurn(replyText)
                if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                    updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                    speakSafely(replyText, outcome.plan.language, timeoutMs = 10_000L)
                }
                keepListeningFollowUp = true
            } else {
                val msg = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(currentPrefs.language, e.httpCode)
                commandExecutor.recordError(commandText, currentPrefs.language, e.technicalDetail)
                ConversationMemory.addAssistantTurn(msg)
                updateNotificationAndBridge(WakeWordPhase.SPEAKING, msg)
                if (currentPrefs.autoSpeak) {
                    speakSafely(msg, currentPrefs.language, timeoutMs = 7_000L)
                }
                keepListeningFollowUp = true
            }
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Command failed."
            Log.w(TAG, "Conversational turn failed: $detail", e)
            GeminiDiagnosticsLog.recordFailure("$currentAgentName Voice", null, detail)
            val msg = GeminiCommandParser.friendlyUnavailableMessage(currentPrefs.language, null)
            commandExecutor.recordError(commandText, currentPrefs.language, detail)
            ConversationMemory.addAssistantTurn(msg)
            updateNotificationAndBridge(WakeWordPhase.SPEAKING, msg)
            if (currentPrefs.autoSpeak) {
                speakSafely(msg, currentPrefs.language, timeoutMs = 6_000L)
            }
            keepListeningFollowUp = true
        } finally {
            if (activeTaskJob === myJob) {
                activeTaskJob = null
                activeCommandNorm = null
                isSpeaking = false
                isTaskRunning = false
                TtsEchoGuard.setTaskRunning(false)
                isHandlingTrigger = false
                when {
                    awaitingSinglePassphrase -> {
                        if (!isStopped && !isPausedForManualMic) {
                            scheduleRestart(TtsEchoGuard.remainingCooldownMs().coerceAtLeast(100L))
                        }
                    }
                    keepListeningFollowUp && isConversationActive && !isStopped && !isPausedForManualMic -> {
                        mode = ListenMode.FOLLOW_UP
                        armConversationTimeout()
                        updateNotificationAndBridge(
                            WakeWordPhase.LISTENING_COMMAND,
                            "MIC ON — Waiting for command (Tap Stop Mic to OFF)"
                        )
                        scheduleRestart(TtsEchoGuard.remainingCooldownMs().coerceAtLeast(AUTO_RESTART_DELAY_MS))
                    }
                    !isStopped && !isPausedForManualMic -> {
                        mode = ListenMode.FOLLOW_UP
                        updateNotificationAndBridge(
                            WakeWordPhase.LISTENING_COMMAND,
                            "MIC ON — Waiting for command (Tap Stop Mic to OFF)"
                        )
                        scheduleRestart(maxOf(SILENT_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
                    }
                }
            }
        }
    }

    private suspend fun awaitSensitiveVoiceDecision(
        actionDesc: String,
        requiresPassphrase: Boolean
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingReActDecision = deferred
        pendingRequiresPassphrase = requiresPassphrase

        val prompt = if (requiresPassphrase) {
            when (currentPrefs.language) {
                VoiceLanguage.TELUGU -> "$actionDesc కోసం మీ రహస్య పాస్‌ఫ్రేజ్ చెప్పండి"
                VoiceLanguage.ENGLISH -> "Say your secret passphrase to allow $actionDesc"
            }
        } else {
            when (currentPrefs.language) {
                VoiceLanguage.TELUGU -> "$actionDesc చేయాలా? అవును లేదా వద్దు అని చెప్పండి"
                VoiceLanguage.ENGLISH -> "Confirm $actionDesc? Say yes or cancel."
            }
        }

        updateNotificationAndBridge(WakeWordPhase.ACKNOWLEDGING, prompt)
        speakSafely(prompt, currentPrefs.language, timeoutMs = 6_000L)

        // Temporarily release task/trigger lock solely to capture confirmation/passphrase after 600ms cooldown.
        mode = if (requiresPassphrase) ListenMode.PASSPHRASE else ListenMode.CONFIRMATION
        isTaskRunning = false
        TtsEchoGuard.setTaskRunning(false)
        isHandlingTrigger = false
        startRecognitionSession()

        val approved = withTimeoutOrNull(12_000L) { deferred.await() } ?: false
        pendingReActDecision = null
        isHandlingTrigger = true
        isTaskRunning = true
        TtsEchoGuard.setTaskRunning(true)
        destroyRecognizer()
        return approved
    }

    private fun handleConfirmationAttempt(candidates: List<String>) {
        val deferred = pendingReActDecision ?: return
        pendingReActDecision = null
        val approved = candidates.any { isAffirmativeReply(it) }
        deferred.complete(approved)
    }

    private fun handlePassphraseAttempt(candidates: List<String>) {
        val reactDeferred = pendingReActDecision
        if (reactDeferred != null) {
            pendingReActDecision = null
            val matched = candidates.any { commandExecutor.verifyOwnerPassphrase(it) }
            reactDeferred.complete(matched)
            return
        }

        if (isHandlingTrigger || isSpeaking || isTaskRunning || TtsEchoGuard.isHardLocked()) return
        isHandlingTrigger = true
        isTaskRunning = true
        TtsEchoGuard.setTaskRunning(true)
        mainHandler.removeCallbacks(restartRunnable)
        destroyRecognizer()

        val tx = pendingTranscript
        val plan = pendingPlan
        clearPendingSecurity()

        serviceScope.launch {
            try {
                val matched = candidates.any { commandExecutor.verifyOwnerPassphrase(it) }
                if (matched && tx != null && plan != null) {
                    val outcome = commandExecutor.executePlan(
                        transcript = tx,
                        plan = plan,
                        onStepStart = { step ->
                            updateNotificationAndBridge(WakeWordPhase.EXECUTING, step)
                        }
                    )
                    val replyText = if (outcome.needsAccessibility) {
                        AppPermissionsHelper.openAccessibilitySettings(applicationContext)
                        AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
                    } else {
                        outcome.spokenReply
                    }
                    ConversationMemory.addAssistantTurn(replyText)
                    if (currentPrefs.autoSpeak && replyText.isNotBlank()) {
                        updateNotificationAndBridge(WakeWordPhase.SPEAKING, replyText)
                        speakSafely(replyText, outcome.plan.language, timeoutMs = 10_000L)
                    }
                } else {
                    val denyMsg = when (currentPrefs.language) {
                        VoiceLanguage.TELUGU -> "ధృవీకరణ విఫలమైంది. చర్య రద్దు చేయబడింది."
                        VoiceLanguage.ENGLISH -> "Voice verification failed. Action cancelled."
                    }
                    commandExecutor.recordError(tx.orEmpty(), currentPrefs.language, denyMsg)
                    speakSafely(denyMsg, currentPrefs.language, timeoutMs = 6_000L)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isTaskRunning = false
                TtsEchoGuard.setTaskRunning(false)
                mode = ListenMode.WAKE_WORD
                isHandlingTrigger = false
                if (!isStopped && !isPausedForManualMic) {
                    scheduleRestart(TtsEchoGuard.remainingCooldownMs().coerceAtLeast(100L))
                }
            }
        }
    }

    private fun isAffirmativeReply(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        val yesWords = listOf(
            "yes", "ok", "okay", "sure", "confirm", "do it", "go ahead", "proceed",
            "అవును", "సరే", "చేయి", "చెయ్యి", "పంపించు", "avunu", "sare", "chey"
        )
        return yesWords.any { lower.contains(it) }
    }

    private fun returnToWakeWordListening() {
        clearPendingPartialWake()
        cancelWakePromptSafety()
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(manualMicWatchdogRunnable)
        cancelConversationTimeout()
        voiceReply.stop()
        activeTaskJob?.cancel()
        activeTaskJob = null
        activeCommandNorm = null
        pendingReActDecision?.complete(false)
        pendingReActDecision = null
        clearPendingSecurity()
        isSpeaking = false
        isTaskRunning = false
        TtsEchoGuard.setTaskRunning(false)
        isHandlingTrigger = false
        isPausedForManualMic = false
        isConversationActive = false
        destroyRecognizer()
        AgentOverlayBridge.hide()
        mode = ListenMode.WAKE_WORD
        WakeWordBridge.updateLiveCommandText("")
        updateNotificationAndBridge(WakeWordPhase.LISTENING_WAKE, wakeListeningLabel())
        scheduleRestart(maxOf(AUTO_RESTART_DELAY_MS, TtsEchoGuard.remainingCooldownMs()))
    }

    private fun interruptAndStartListening() {
        Log.i(TAG, "Interrupting active TTS/task and switching cleanly to listening")
        clearPendingPartialWake()
        cancelWakePromptSafety()
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(manualMicWatchdogRunnable)
        cancelConversationTimeout()
        voiceReply.stop()
        activeTaskJob?.cancel()
        activeTaskJob = null
        activeCommandNorm = null
        pendingReActDecision?.complete(false)
        pendingReActDecision = null
        clearPendingSecurity()
        isSpeaking = false
        isTaskRunning = false
        TtsEchoGuard.setTaskRunning(false)
        isHandlingTrigger = false
        isPausedForManualMic = false
        isConversationActive = true
        destroyRecognizer()
        wakeScreenIfOff()
        mode = ListenMode.COMMAND
        WakeWordBridge.updateLiveCommandText("")
        armConversationTimeout()
        updateNotificationAndBridge(
            WakeWordPhase.LISTENING_COMMAND,
            "Listening (${currentPrefs.language.nativeName})…"
        )
        AgentOverlayBridge.update(
            isActive = true,
            statusText = currentAgentName,
            detailText = "Listening in ${currentPrefs.language.nativeName}…",
            isConversationalListening = true
        )
        mainHandler.postDelayed({ startRecognitionSession() }, TTS_HANDOVER_DELAY_MS)
    }

    private fun cancelWakePromptSafety() {
        wakePromptActive = false
        mainHandler.removeCallbacks(wakePromptSafetyRunnable)
    }

    private fun clearPendingPartialWake() {
        pendingPartialWakeHeard = null
        mainHandler.removeCallbacks(partialWakeRunnable)
    }

    private fun isBargeInPhrase(raw: String): Boolean {
        val norm = raw.trim().lowercase()
            .replace(Regex("[,.;:!?\"'`]+"), "")
            .replace(Regex("\\s+"), " ")
        val exactOrStart = listOf(
            "stop", "aagu", "aapu", "cancel", "wait", "stop it", "stop speaking", "cancel chey",
            "ఆగు", "ఆపు", "వద్దు", "రద్దు"
        )
        return exactOrStart.any { norm == it || norm.startsWith("$it ") }
    }

    private fun isConversationExitPhrase(raw: String): Boolean {
        // Strict Manual Mic Lock: spoken words ("stop", "chalu", "mic off chey", etc.) never turn off the mic.
        return false
    }

    private fun currentNotificationTitle(): String {
        val netLabel = if (com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(this)) "Online" else "Offline"
        return if (isConversationActive) {
            "$currentAgentName · Active ($netLabel)"
        } else {
            "$currentAgentName Listening ($netLabel)"
        }
    }

    private fun wakeListeningLabel(): String =
        "Listening for '$currentAgentName'..."

    private fun ensureOfflinePrefix(text: String, isOnline: Boolean, language: VoiceLanguage): String =
        text.trim()

    private fun clearPendingSecurity() {
        pendingTranscript = null
        pendingPlan = null
    }

    private fun playConfirmationBeep() {
        runCatching {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (!isStopped && !isPausedForManualMic && !isHandlingTrigger) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun cancelRecognizer() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { cancelRecognizer() }
            return
        }
        SpeechBeepMuter.muteTemporarily(this, restoreDelayMs = 400L)
        runCatching { recognizer?.cancel() }
    }

    private fun destroyRecognizer() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { destroyRecognizer() }
            return
        }
        mainHandler.removeCallbacks(listenerWatchdogRunnable)
        listeningFocus.abandonFocus()
        if (recognizer != null) {
            SpeechBeepMuter.muteTemporarily(this, restoreDelayMs = 450L)
        }
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
        lastRecognizerMode = null
    }

    private fun shutdownService() {
        isStopped = true
        clearPendingPartialWake()
        cancelWakePromptSafety()
        cancelConversationTimeout()
        isConversationActive = false
        mainHandler.removeCallbacks(manualMicWatchdogRunnable)
        mainHandler.removeCallbacks(listenerWatchdogRunnable)
        mainHandler.removeCallbacks(restartRunnable)
        activeTaskJob?.cancel()
        activeTaskJob = null
        activeCommandNorm = null
        pendingReActDecision?.complete(false)
        pendingReActDecision = null
        clearPendingSecurity()
        AgentOverlayBridge.hide()
        destroyRecognizer()
        releaseWakeLocks()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        WakeWordBridge.reset()
        stopSelf()
    }

    private fun registerScreenStateReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenStateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiverRegistered = true
        }.onFailure { e ->
            Log.w(TAG, "Failed to register screen state receiver", e)
        }
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    private val wakeLockRenewal = object : Runnable {
        override fun run() {
            if (!isStopped && !isPausedForManualMic) {
                acquirePartialWakeLock()
            }
        }
    }

    private fun acquirePartialWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (partialWakeLock == null) {
                partialWakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "VoiceAgent:JarvisListeningLock"
                ).apply { setReferenceCounted(false) }
            }
            if (partialWakeLock?.isHeld == false) {
                partialWakeLock?.acquire(6 * 60_000L)
                mainHandler.removeCallbacks(wakeLockRenewal)
                mainHandler.postDelayed(wakeLockRenewal, 5 * 60_000L)
            }
        }.onFailure { e ->
            Log.w(TAG, "Could not acquire PARTIAL_WAKE_LOCK", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenIfOff() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (pm.isInteractive) return

            screenWakeLock?.let { if (it.isHeld) it.release() }
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "VoiceAgent:JarvisWakeScreenLock"
            ).apply {
                setReferenceCounted(false)
                acquire(SCREEN_WAKE_TIMEOUT_MS)
            }

            val wakeIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_WAKE_SCREEN, true)
            }
            startActivity(wakeIntent)
        }.onFailure { e ->
            Log.w(TAG, "Could not wake screen for $currentAgentName response", e)
        }
    }

    private fun releaseWakeLocks() {
        mainHandler.removeCallbacks(wakeLockRenewal)
        runCatching {
            screenWakeLock?.let { if (it.isHeld) it.release() }
        }
        screenWakeLock = null
        runCatching {
            partialWakeLock?.let { if (it.isHeld) it.release() }
        }
        partialWakeLock = null
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun updateNotificationAndBridge(
        phase: WakeWordPhase,
        detail: String,
        lastHeard: String? = null
    ) {
        currentAgentName = AgentNameStore.getName(applicationContext)
        WakeWordBridge.update(
            isRunning = !isStopped,
            phase = phase,
            detail = detail,
            lastHeard = lastHeard,
            isConversationActive = isConversationActive,
            agentName = currentAgentName
        )
        val manager = getSystemService(NotificationManager::class.java)
        runCatching {
            manager?.notify(
                NOTIFICATION_ID,
                buildNotification(
                    title = currentNotificationTitle(),
                    text = detail
                )
            )
        }.onFailure { e ->
            Log.w(TAG, "Notification update failed", e)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val listenIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_LISTEN_NOW },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val paymentIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_PAYMENT_MODE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.wake_notif_listen), listenIntent)
            .addAction(0, getString(R.string.wake_notif_payment_mode), paymentIntent)
            .addAction(0, getString(R.string.wake_notif_stop), stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "voiceagent_wakeword_channel"
        private const val NOTIFICATION_ID = 4102
        private const val WAKE_WORD_LOCALE = "en-IN"
        private const val CONVERSATION_TIMEOUT_MS = 20_000L
        private const val SCREEN_WAKE_TIMEOUT_MS = 12_000L
        private const val AUTO_RESTART_DELAY_MS = 90L
        private const val SILENT_RESTART_DELAY_MS = 250L
        private const val TTS_HANDOVER_DELAY_MS = 90L
        private const val WAKE_PROMPT_SAFETY_MS = 4_000L
        private const val LISTENER_WATCHDOG_TIMEOUT_MS = 6_000L
        private const val PARTIAL_WAKE_GRACE_MS = 0L
        private const val PARTIAL_WAKE_WITH_CMD_GRACE_MS = 350L
        private const val MANUAL_MIC_WATCHDOG_MS = 15_000L
        private const val MAX_WAKE_PCM_BYTES = 96_000 // ~3s @ 16 kHz mono 16-bit

        const val ACTION_START = "com.example.action.WAKE_START"
        const val ACTION_STOP = "com.example.action.WAKE_STOP"
        const val ACTION_PAUSE_FOR_MANUAL = "com.example.action.WAKE_PAUSE"
        const val ACTION_RESUME_AFTER_MANUAL = "com.example.action.WAKE_RESUME"
        const val ACTION_BARGE_IN = "com.example.action.WAKE_BARGE_IN"
        const val ACTION_LISTEN_NOW = "com.example.action.WAKE_LISTEN_NOW"
        const val ACTION_RETURN_TO_WAKE = "com.example.action.WAKE_RETURN_TO_WAKE"
        const val ACTION_PAYMENT_MODE = "com.example.action.PAYMENT_MODE"

        fun start(context: Context) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Refusing to start microphone foreground service without RECORD_AUDIO")
                return
            }
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun pauseForManualMic(context: Context) {
            if (!WakeWordBridge.state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_PAUSE_FOR_MANUAL }
            context.startService(intent)
        }

        fun resumeAfterManualMic(context: Context) {
            if (!WakeWordBridge.state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_RESUME_AFTER_MANUAL }
            context.startService(intent)
        }

        fun listenNowOrInterrupt(context: Context) {
            if (!WakeWordBridge.state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_LISTEN_NOW }
            context.startService(intent)
        }

        fun returnToWakeWord(context: Context) {
            if (!WakeWordBridge.state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_RETURN_TO_WAKE }
            context.startService(intent)
        }
    }
}
