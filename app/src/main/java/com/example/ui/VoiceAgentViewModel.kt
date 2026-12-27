package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AutonomousAgentRunner
import com.example.ai.ConversationMemory
import com.example.ai.ConversationTurn
import com.example.ai.GeminiApiException
import com.example.ai.GeminiCommandParser
import com.example.ai.GroqApiClient
import com.example.ai.HttpClientProvider
import com.example.ai.PowerCommandRouter
import com.example.ai.QuickCommandParser
import com.example.ai.VoiceCommandExecutor
import com.example.ai.toSummaryPlan
import com.example.data.AgentNameStore
import com.example.data.AiFallbackKeyStore
import com.example.data.AiFallbackKeysSnapshot
import com.example.data.BackupRestoreManager
import com.example.data.BusyModeStore
import com.example.data.CommandHistoryRepository
import com.example.data.CommandLogEntity
import com.example.data.GeminiDiagnosticEntry
import com.example.data.GeminiDiagnosticsLog
import com.example.data.GeminiKeyStore
import com.example.data.GroqKeyStore
import com.example.data.SearchProviderKind
import com.example.data.MemoryFact
import com.example.data.NoteExpenseItem
import com.example.data.OwnerVoiceProfile
import com.example.data.OwnerVoiceProfileStore
import com.example.data.PersonalMemoryStore
import com.example.data.QuickShortcut
import com.example.data.QuickShortcutsStore
import com.example.data.RoutineStep
import com.example.data.RoutinesStore
import com.example.data.ShortcutActionKind
import com.example.data.SmartNotesExpensesStore
import com.example.data.SpeakerProfileStore
import com.example.data.SpeakerSensitivity
import com.example.data.SpeakerVoiceProfile
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.data.VoiceAgentDatabase
import com.example.data.VoiceRoutine
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.AgentPhase
import com.example.model.AiEnginePreference
import com.example.model.CommandSource
import com.example.model.HistoryFilter
import com.example.model.ParsedCommandPlan
import com.example.model.SpeechRecognitionMode
import com.example.model.StepResult
import com.example.model.VoiceLanguage
import com.example.service.AccessibilityBridge
import com.example.service.AgentOverlayBridge
import com.example.service.AgentOverlayState
import com.example.service.AppLauncher
import com.example.service.AppPermissionsHelper
import com.example.service.ClipboardSnippet
import com.example.service.InstalledAppsRepository
import com.example.service.MessageInboxStore
import com.example.service.NearbyLocationHelper
import com.example.service.NearbyMapsBridge
import com.example.service.PermissionStatusSnapshot
import com.example.service.NearbyMapsSuggestion
import com.example.service.ShareToSummarizeProcessor
import com.example.service.SkyDiveToolsManager
import com.example.service.SmartClipboardStore
import com.example.service.WakeWordBridge
import com.example.service.WakeWordPhase
import com.example.service.WakeWordService
import com.example.service.WakeWordServiceState
import com.example.voice.SpeechInputManager
import com.example.voice.TtsEchoGuard
import com.example.voice.VoiceCaptureOutcome
import com.example.voice.VoiceFingerprintExtractor
import com.example.voice.VoiceReplyManager
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LastExecutionSummary(
    val transcript: String,
    val plan: ParsedCommandPlan,
    val stepResults: List<StepResult>,
    val agentLoopSteps: List<com.example.ai.AgentLoopStep> = emptyList(),
    val requiresApproval: Boolean = false,
    val approvalPrompt: String? = null,
    val officialPortalLabel: String? = null,
    val officialPortalUrl: String? = null
)

data class GeminiKeyState(
    val hasKey: Boolean = false,
    val maskedPreview: String = "",
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val lastDiagnosticError: String? = null,
    val lastDiagnosticSource: String? = null,
    val lastDiagnosticTime: String? = null,
    val lastEngineUsed: String? = null,
    val lastEngineTime: String? = null,
    val lastLocationStatus: String? = null,
    val lastLocationTime: String? = null,
    val lastSearchStatus: String? = null,
    val lastSearchTime: String? = null,
    val lastGestureStatus: String? = null,
    val lastGestureTime: String? = null,
    val lastCommand: String? = null,
    val lastCommandTime: String? = null,
    val lastAction: String? = null,
    val lastActionTime: String? = null
)

data class PendingVerificationState(
    val transcript: String,
    val plan: ParsedCommandPlan,
    val actionDescription: String,
    val requiresPassphrase: Boolean = true,
    val errorMessage: String? = null,
    val isListeningPassphrase: Boolean = false
)

data class OwnerVoiceUiState(
    val profile: OwnerVoiceProfile = OwnerVoiceProfile(),
    val feedbackMessage: String? = null,
    val isError: Boolean = false,
    val isRecordingPassphrase: Boolean = false,
    val capturedPassphrase: String? = null
)

private enum class SpeechCapturePurpose {
    COMMAND,
    VERIFY_PASSPHRASE,
    ENROLL_PASSPHRASE,
    ENROLL_VOICE_ALIAS
}

data class GroqKeyState(
    val hasKey: Boolean = false,
    val maskedPreview: String = "",
    val selectedModel: String = "",
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class OfflineBrainUiState(
    val cachedAnswersCount: Int = 0,
    val builtInTopicsCount: Int = com.example.ai.OfflineKnowledgeBrain.builtInTopicsCount,
    val customFacts: List<com.example.data.CustomOfflineFact> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class LocalGemmaUiState(
    val enabled: Boolean = false,
    val status: com.example.ai.LocalGemmaStatus = com.example.ai.LocalGemmaStatus.NOT_CONFIGURED,
    val fileName: String = "",
    val sizeMb: Long = 0L,
    val isBusy: Boolean = false,
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class LocalDevicesUiState(
    val savedDevices: List<com.example.service.LocalDevice> = emptyList(),
    val discoveredDevices: List<com.example.service.DiscoveredLanDevice> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val wifiInfoLabel: String = "",
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class SpeakerVoiceUiState(
    val profile: SpeakerVoiceProfile = SpeakerVoiceProfile(),
    val pendingSamplesCount: Int = 0,
    val isRecordingSample: Boolean = false,
    val feedbackMessage: String? = null,
    val isError: Boolean = false
)

data class MainUiState(
    val phase: AgentPhase = AgentPhase.Idle,
    val preferences: UserPreferences = UserPreferences(),
    val geminiKey: GeminiKeyState = GeminiKeyState(),
    val groqKey: GroqKeyState = GroqKeyState(),
    val offlineBrain: OfflineBrainUiState = OfflineBrainUiState(),
    val localGemma: LocalGemmaUiState = LocalGemmaUiState(),
    val localDevices: LocalDevicesUiState = LocalDevicesUiState(),
    val speakerVoice: SpeakerVoiceUiState = SpeakerVoiceUiState(),
    val quickShortcuts: List<QuickShortcut> = emptyList(),
    val ownerVoice: OwnerVoiceUiState = OwnerVoiceUiState(),
    val pendingVerification: PendingVerificationState? = null,
    val overlayState: AgentOverlayState = AgentOverlayState(),
    val conversationTurns: List<ConversationTurn> = emptyList(),
    val installedAppsCount: Int = 0,
    val isAccessibilityConnected: Boolean = false,
    val isAccessibilityEnabledInSettings: Boolean = false,
    val accessibilityWasEverEnabled: Boolean = false,
    val activePackage: String? = null,
    val lastControlStatus: String = "",
    val isSpeaking: Boolean = false,
    val ttsWarning: String? = null,
    val isSpeechAvailable: Boolean = true,
    val lastExecution: LastExecutionSummary? = null,
    val showDisclosureDialog: Boolean = false,
    val commandDraft: String = "",
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historyLogs: List<CommandLogEntity> = emptyList(),
    val wakeWord: WakeWordServiceState = WakeWordServiceState(),
    val notesExpenses: List<NoteExpenseItem> = emptyList(),
    val todayExpensesTotal: Double = 0.0,
    val monthExpensesTotal: Double = 0.0,
    val routines: List<VoiceRoutine> = emptyList(),
    val unreadMessagesCount: Int = 0,
    val isNotificationAccessEnabled: Boolean = false,
    val backupStatusMessage: String? = null,
    val backupStatusIsError: Boolean = false,
    val memoryFacts: List<MemoryFact> = emptyList(),
    val clipboardSnippets: List<ClipboardSnippet> = emptyList(),
    val clipboardHelperEnabled: Boolean = false,
    val agentName: String = AgentNameStore.DEFAULT_NAME,
    val agentGreeting: String = AgentNameStore.DEFAULT_GREETING,
    val liveRecognizedText: String = "",
    val isLiveRecognizedFinal: Boolean = false,
    val nearbyMapsSuggestion: NearbyMapsSuggestion? = null,
    val permissionStatus: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val fallbackKeys: AiFallbackKeysSnapshot = AiFallbackKeysSnapshot(),
    val isContinuousMicOn: Boolean = false,
    val isMicManuallyEnabled: Boolean = false,
    val isFloatingBubbleRunning: Boolean = false,
    val castState: com.example.service.CastStatusSnapshot = com.example.service.CastStatusSnapshot(),
    val offlineVoiceWarning: String? = null,
    val isOnline: Boolean = true,
    val voiceAliases: List<com.example.data.VoiceAlias> = emptyList(),
    val isCapturingVoiceAlias: Boolean = false,
    val capturedVoiceAliasText: String = "",
    val voiceAliasStatusMessage: String? = null
)

class VoiceAgentViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val prefsRepo = UserPreferencesRepository(context)
    private val keyStore = GeminiKeyStore(context)
    private val groqKeyStore = GroqKeyStore(context)
    private val offlineCache = com.example.data.OfflineAnswerCache.getInstance(context)
    private val offlineModelStore = com.example.data.OfflineModelStore(context)
    private val localDeviceController = com.example.service.LocalDeviceController.getInstance(context)
    private val fallbackKeyStore = AiFallbackKeyStore(context)
    private val shortcutsStore = QuickShortcutsStore(context)
    private val notesExpensesStore = SmartNotesExpensesStore.getInstance(context)
    private val routinesStore = RoutinesStore.getInstance(context)
    private val personalMemoryStore = PersonalMemoryStore.getInstance(context)
    private val speakerProfileStore = SpeakerProfileStore(context)
    private val ownerProfileStore = OwnerVoiceProfileStore(context)
    private val historyRepo = CommandHistoryRepository(
        VoiceAgentDatabase.getInstance(context).commandLogDao()
    )
    private val geminiParser = GeminiCommandParser()
    private val groqClient = GroqApiClient()
    private val commandExecutor = VoiceCommandExecutor(
        context = context,
        geminiParser = geminiParser,
        groqClient = groqClient,
        keyStore = keyStore,
        groqKeyStore = groqKeyStore,
        fallbackKeyStore = fallbackKeyStore,
        offlineCache = offlineCache,
        ownerProfileStore = ownerProfileStore,
        historyRepo = historyRepo
    )
    private val autonomousRunner = AutonomousAgentRunner(
        context = context,
        geminiParser = geminiParser,
        groqClient = groqClient,
        keyStore = keyStore,
        groqKeyStore = groqKeyStore,
        ownerProfileStore = ownerProfileStore,
        historyRepo = historyRepo
    )
    private val voiceReply: VoiceReplyManager = VoiceReplyManager(
        context = context,
        onBeforeSpeak = { speechInput.destroy() }
    )

    @Volatile
    private var capturePurpose: SpeechCapturePurpose = SpeechCapturePurpose.COMMAND

    @Volatile
    private var manualMicPausedWake: Boolean = false

    private var reactConfirmDeferred: CompletableDeferred<Boolean>? = null
    private var activeCommandJob: Job? = null
    @Volatile
    private var activeCommandNorm: String? = null
    private val _pendingLocationQuery = MutableStateFlow<String?>(null)
    val pendingLocationQuery: StateFlow<String?> = _pendingLocationQuery.asStateFlow()
    private val _liveRecognized = MutableStateFlow("" to false)

    private fun pauseWakeForManualMic() {
        if (WakeWordBridge.state.value.isRunning) {
            manualMicPausedWake = true
            WakeWordService.pauseForManualMic(context)
        }
    }

    private fun resumeWakeAfterManualMic() {
        if (manualMicPausedWake) {
            manualMicPausedWake = false
            WakeWordService.resumeAfterManualMic(context)
        }
    }

    private val speechInput = SpeechInputManager(
        context = context,
        onFinalResult = { spoken ->
            resumeWakeAfterManualMic()
            if (TtsEchoGuard.isHardLocked()) {
                Log.d(TAG, "Dropped voice input while speaking or executing a task")
                return@SpeechInputManager
            }
            when (capturePurpose) {
                SpeechCapturePurpose.COMMAND -> {
                    if (TtsEchoGuard.isLikelyEcho(spoken)) {
                        Log.i(TAG, "Ignored suspected TTS echo: \"$spoken\"")
                        return@SpeechInputManager
                    }
                    _commandDraft.value = spoken
                    _liveRecognized.value = spoken to true
                    submitCommand(spoken, fromVoice = true)
                }

                SpeechCapturePurpose.VERIFY_PASSPHRASE -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _pendingVerification.value = _pendingVerification.value?.copy(
                        isListeningPassphrase = false
                    )
                    submitOwnerPassphrase(spoken)
                }

                SpeechCapturePurpose.ENROLL_PASSPHRASE -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _ownerVoiceState.value = _ownerVoiceState.value.copy(
                        isRecordingPassphrase = false,
                        capturedPassphrase = spoken,
                        feedbackMessage = "Captured passphrase by voice. Tap Save Profile to confirm.",
                        isError = false
                    )
                }

                SpeechCapturePurpose.ENROLL_VOICE_ALIAS -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _uiState.value = _uiState.value.copy(
                        isCapturingVoiceAlias = false,
                        capturedVoiceAliasText = spoken,
                        voiceAliasStatusMessage = "Heard \"$spoken\". Tap Save Shortcut to lock it in."
                    )
                }
            }
        },
        onError = { err ->
            resumeWakeAfterManualMic()
            when (capturePurpose) {
                SpeechCapturePurpose.COMMAND -> {
                    _phase.value = AgentPhase.Error(err)
                }

                SpeechCapturePurpose.VERIFY_PASSPHRASE -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _pendingVerification.value = _pendingVerification.value?.copy(
                        isListeningPassphrase = false,
                        errorMessage = err
                    )
                }

                SpeechCapturePurpose.ENROLL_PASSPHRASE -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _ownerVoiceState.value = _ownerVoiceState.value.copy(
                        isRecordingPassphrase = false,
                        feedbackMessage = err,
                        isError = true
                    )
                }

                SpeechCapturePurpose.ENROLL_VOICE_ALIAS -> {
                    capturePurpose = SpeechCapturePurpose.COMMAND
                    _uiState.value = _uiState.value.copy(
                        isCapturingVoiceAlias = false,
                        voiceAliasStatusMessage = err
                    )
                }
            }
        },
        onSessionFinished = {
            resumeWakeAfterManualMic()
        }
    )

    private val _phase = MutableStateFlow<AgentPhase>(AgentPhase.Idle)
    private val _lastExecution = MutableStateFlow<LastExecutionSummary?>(null)
    private val _showDisclosureDialog = MutableStateFlow(false)
    private val _commandDraft = MutableStateFlow("")
    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    private val _installedAppsCount = MutableStateFlow(0)
    private val _pendingVerification = MutableStateFlow<PendingVerificationState?>(null)
    private val _ownerVoiceState = MutableStateFlow(
        OwnerVoiceUiState(profile = ownerProfileStore.getProfile())
    )
    private val _settingsEnabled = MutableStateFlow(
        AccessibilityBridge.isServiceEnabledInSettings(context)
    )
    private val _wasEverEnabled = MutableStateFlow(
        AccessibilityBridge.syncPersistedStatus(context)
    )
    private val _notificationAccessEnabled = MutableStateFlow(
        MessageInboxStore.isAccessEnabled(context)
    )
    private val _permissionStatus = MutableStateFlow(
        AppPermissionsHelper.snapshot(context)
    )
    private val _backupStatus = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val pendingSpeakerSamples = mutableListOf<FloatArray>()
    private val _geminiKeyState = MutableStateFlow(
        GeminiKeyState(
            hasKey = keyStore.hasApiKey(),
            maskedPreview = keyStore.maskedPreview()
        )
    )
    private val _groqKeyState = MutableStateFlow(
        GroqKeyState(
            hasKey = groqKeyStore.hasApiKey(),
            maskedPreview = groqKeyStore.maskedPreview(),
            selectedModel = groqKeyStore.getSelectedModel()
        )
    )
    private val _speakerVoiceState = MutableStateFlow(
        SpeakerVoiceUiState(profile = speakerProfileStore.getProfile())
    )

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    private val allLogs: StateFlow<List<CommandLogEntity>> = historyRepo.logs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(
        MainUiState(
            geminiKey = _geminiKeyState.value,
            groqKey = _groqKeyState.value,
            speakerVoice = _speakerVoiceState.value,
            ownerVoice = _ownerVoiceState.value
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        // Defer ALL heavy initialization off Dispatchers.Main so the first Compose frame renders immediately (<200ms)
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(120L)
            AgentNameStore.init(context)
            GeminiDiagnosticsLog.init(context)
            BusyModeStore.init(context)
            fallbackKeyStore.publish()
            offlineModelStore.publish()
            com.example.data.VoiceAliasStore.init(context)
            com.example.service.SmartTvControlEngine.ensureLoaded(context)
            com.example.ai.LocalGemmaEngine.refreshStatus(context)
            QuickCommandParser.warmUp(context)
            com.example.service.OppoReno16SettingsCatalog.warmUp()
            refreshInstalledApps(forceRefresh = false)
            preWarmNetworkConnections()
            if (offlineModelStore.isEnabled() && com.example.ai.LocalGemmaEngine.isModelAvailable(context)) {
                com.example.ai.LocalGemmaEngine.loadModel(context)
            }
        }
        viewModelScope.launch(Dispatchers.Main) {
            kotlinx.coroutines.delay(250L)
            InstalledAppsRepository.registerPackageReceiver(context)
            voiceReply.preWarm()
        }

        viewModelScope.launch {
            GeminiDiagnosticsLog.state.collect { diag ->
                _geminiKeyState.value = _geminiKeyState.value.copy(
                    lastDiagnosticError = diag.detail.ifBlank { null },
                    lastDiagnosticSource = diag.source.ifBlank { null },
                    lastDiagnosticTime = diag.timestampLabel.ifBlank { null },
                    lastEngineUsed = diag.lastEngineUsed.ifBlank { null },
                    lastEngineTime = diag.lastEngineTime.ifBlank { null },
                    lastLocationStatus = diag.lastLocationStatus.ifBlank { null },
                    lastLocationTime = diag.lastLocationTime.ifBlank { null },
                    lastSearchStatus = diag.lastSearchStatus.ifBlank { null },
                    lastSearchTime = diag.lastSearchTime.ifBlank { null },
                    lastGestureStatus = diag.lastGestureStatus.ifBlank { null },
                    lastGestureTime = diag.lastGestureTime.ifBlank { null },
                    lastCommand = diag.lastCommand.ifBlank { null },
                    lastCommandTime = diag.lastCommandTime.ifBlank { null },
                    lastAction = diag.lastAction.ifBlank { null },
                    lastActionTime = diag.lastActionTime.ifBlank { null }
                )
            }
        }
        viewModelScope.launch {
            AiFallbackKeyStore.sharedState.collect { snapshot ->
                _uiState.value = _uiState.value.copy(fallbackKeys = snapshot)
            }
        }
        viewModelScope.launch {
            offlineCache.state.collect { snap ->
                val cur = _uiState.value.offlineBrain
                _uiState.value = _uiState.value.copy(
                    offlineBrain = cur.copy(
                        cachedAnswersCount = snap.cachedAnswersCount,
                        builtInTopicsCount = com.example.ai.OfflineKnowledgeBrain.builtInTopicsCount,
                        customFacts = snap.customFacts
                    )
                )
            }
        }
        viewModelScope.launch {
            com.example.ai.LocalGemmaEngine.runtimeState.collect { rt ->
                val cur = _uiState.value.localGemma
                _uiState.value = _uiState.value.copy(
                    localGemma = cur.copy(
                        enabled = offlineModelStore.isEnabled(),
                        status = rt.status,
                        fileName = rt.fileName,
                        sizeMb = rt.sizeMb,
                        isBusy = cur.isTesting || rt.status == com.example.ai.LocalGemmaStatus.LOADING,
                        statusMessage = if (cur.isTesting) cur.statusMessage else rt.detail.ifBlank { cur.statusMessage },
                        isError = if (cur.isTesting) cur.isError else (rt.status == com.example.ai.LocalGemmaStatus.ERROR || rt.status == com.example.ai.LocalGemmaStatus.MODEL_MISSING)
                    )
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.savedDevices.collect { saved ->
                _uiState.value = _uiState.value.copy(
                    localDevices = _uiState.value.localDevices.copy(savedDevices = saved)
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.discoveredDevices.collect { discovered ->
                _uiState.value = _uiState.value.copy(
                    localDevices = _uiState.value.localDevices.copy(discoveredDevices = discovered)
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.isScanning.collect { scanning ->
                _uiState.value = _uiState.value.copy(
                    localDevices = _uiState.value.localDevices.copy(isScanning = scanning)
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.scanProgress.collect { progress ->
                _uiState.value = _uiState.value.copy(
                    localDevices = _uiState.value.localDevices.copy(scanProgress = progress)
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.wifiInfoLabel.collect { info ->
                _uiState.value = _uiState.value.copy(
                    localDevices = _uiState.value.localDevices.copy(wifiInfoLabel = info)
                )
            }
        }
        viewModelScope.launch {
            localDeviceController.lastStatus.collect { msg ->
                if (!msg.isNullOrBlank()) {
                    val isErr = msg.startsWith("Could not", ignoreCase = true) ||
                        msg.startsWith("LAN scan error", ignoreCase = true) ||
                        msg.startsWith("LAN scan failed", ignoreCase = true) ||
                        msg.startsWith("Invalid", ignoreCase = true) ||
                        msg.startsWith("No ", ignoreCase = true) ||
                        msg.startsWith("Enter a valid", ignoreCase = true)
                    _uiState.value = _uiState.value.copy(
                        localDevices = _uiState.value.localDevices.copy(
                            statusMessage = msg,
                            isError = isErr
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                voiceReply.updateSpeechRate(prefs.speechRate)
                speechInput.setSpeechRecognitionMode(prefs.speechRecognitionMode)
                com.example.service.ScreenAwakeManager.setPreferences(
                    whileWorking = prefs.keepScreenOnWhileWorking,
                    whileMicActive = prefs.keepScreenOnWhileMicActive
                )
            }
        }
        viewModelScope.launch {
            com.example.data.VoiceAliasStore.aliases.collect { list ->
                _uiState.value = _uiState.value.copy(voiceAliases = list)
            }
        }

        com.example.data.AppDiagnosticsStore.installGlobalHandler(context)
        com.example.data.MicStateRepository.init(context)
        com.example.data.MicStateRepository.hasActiveUiCollector = true
        com.example.service.ScreenAwakeManager.init(context)
        com.example.service.CallStateGuard.start(
            context = context,
            onCallStarted = {
                speechInput.pauseForCall()
                com.example.data.MicStateRepository.pauseForCall()
                com.example.service.FloatingBubbleBridge.update(
                    statusText = "Call Paused",
                    stepStatus = "Phone call active — mic resumes after call"
                )
            },
            onCallEnded = {
                speechInput.resumeAfterCall()
                com.example.data.MicStateRepository.resumeAfterCall()
                com.example.service.FloatingBubbleBridge.update(
                    statusText = if (com.example.data.MicStateRepository.isManualEnabled()) "MIC ON" else "MIC OFF",
                    stepStatus = ""
                )
            }
        )

        viewModelScope.launch {
            com.example.data.MicStateRepository.state.collect { mic ->
                _uiState.value = _uiState.value.copy(
                    isContinuousMicOn = mic.isMicManuallyEnabled,
                    isMicManuallyEnabled = mic.isMicManuallyEnabled,
                    offlineVoiceWarning = mic.offlineVoiceWarning
                        ?: WakeWordBridge.state.value.offlineVoicePackWarning
                )
                com.example.service.ScreenAwakeManager.setMicManuallyEnabled(mic.isMicManuallyEnabled)
                if (mic.isMicManuallyEnabled &&
                    mic.internalState == com.example.data.ContinuousMicInternalState.LISTENING &&
                    capturePurpose == SpeechCapturePurpose.COMMAND &&
                    _phase.value !is AgentPhase.Thinking &&
                    _phase.value !is AgentPhase.Executing &&
                    _phase.value !is AgentPhase.Speaking
                ) {
                    _phase.value = AgentPhase.Listening(
                        partialText = mic.partialTranscript,
                        rmsDb = mic.rmsDb
                    )
                } else if (!mic.isMicManuallyEnabled &&
                    _phase.value is AgentPhase.Listening &&
                    !speechInput.state.value.isListening
                ) {
                    _phase.value = AgentPhase.Idle
                }
            }
        }
        viewModelScope.launch {
            com.example.data.MicStateRepository.capturedCommands.collect { spoken ->
                if (capturePurpose != SpeechCapturePurpose.COMMAND) return@collect
                if (TtsEchoGuard.isHardLocked() || TtsEchoGuard.isLikelyEcho(spoken)) {
                    Log.d(TAG, "Dropped duplicate/echo foreground mic command: \"$spoken\"")
                    return@collect
                }
                _commandDraft.value = spoken
                _liveRecognized.value = spoken to true
                submitCommand(spoken, fromVoice = true)
            }
        }

        viewModelScope.launch {
            com.example.service.FloatingBubbleBridge.registerToggleMicHandler {
                toggleContinuousMicMode()
            }
            com.example.service.FloatingBubbleBridge.registerCancelTaskHandler {
                cancelActiveTask()
            }
            com.example.service.FloatingBubbleBridge.state.collect { snap ->
                _uiState.value = _uiState.value.copy(
                    isFloatingBubbleRunning = snap.isServiceRunning
                )
            }
        }
        viewModelScope.launch {
            _phase.collect { ph ->
                val running = ph is AgentPhase.Thinking || ph is AgentPhase.Executing
                com.example.service.ScreenAwakeManager.setTaskRunning(running)
                val stepMsg = when (ph) {
                    is AgentPhase.Thinking -> "Thinking: ${ph.transcript.take(28)}"
                    is AgentPhase.Executing -> ph.stepLabel.ifBlank { "Executing step..." }
                    else -> ""
                }
                com.example.service.FloatingBubbleBridge.update(
                    isTaskRunning = running,
                    stepStatus = stepMsg
                )
            }
        }
        com.example.service.NetworkStatusMonitor.start(context)
        viewModelScope.launch {
            com.example.service.NetworkStatusMonitor.isOnline.collect { online ->
                _uiState.value = _uiState.value.copy(isOnline = online)
                com.example.service.FloatingBubbleBridge.update(isOnline = online)
            }
        }
        viewModelScope.launch {
            com.example.service.CastAndMirrorManager.state.collect { castSnap ->
                _uiState.value = _uiState.value.copy(castState = castSnap)
            }
        }

        viewModelScope.launch {
            speechInput.state.collect { speechState ->
                if (speechState.isListening && capturePurpose == SpeechCapturePurpose.COMMAND) {
                    _phase.value = AgentPhase.Listening(
                        partialText = speechState.partialText,
                        rmsDb = speechState.rmsDb
                    )
                }
                _uiState.value = _uiState.value.copy(
                    isSpeechAvailable = speechState.isAvailable,
                    isContinuousMicOn = com.example.data.MicStateRepository.isManualEnabled(),
                    isMicManuallyEnabled = com.example.data.MicStateRepository.isManualEnabled(),
                    offlineVoiceWarning = com.example.data.MicStateRepository.state.value.offlineVoiceWarning
                        ?: speechState.offlineVoiceWarning
                        ?: WakeWordBridge.state.value.offlineVoicePackWarning
                )
                val manualOn = com.example.data.MicStateRepository.isManualEnabled()
                com.example.service.ScreenAwakeManager.setMicManuallyEnabled(manualOn)
                val isRunningNow = _phase.value is AgentPhase.Thinking || _phase.value is AgentPhase.Executing
                com.example.service.FloatingBubbleBridge.update(
                    orbState = when {
                        speechState.isListening || com.example.data.MicStateRepository.state.value.isListeningActive -> com.example.service.FloatingBubbleState.LISTENING
                        isRunningNow -> com.example.service.FloatingBubbleState.THINKING
                        _uiState.value.isSpeaking -> com.example.service.FloatingBubbleState.SPEAKING
                        !_uiState.value.isOnline -> com.example.service.FloatingBubbleState.OFFLINE
                        else -> com.example.service.FloatingBubbleState.IDLE
                    },
                    statusText = when {
                        manualOn -> "MIC ON"
                        speechState.isListening -> "Listening…"
                        _phase.value is AgentPhase.Thinking -> "Thinking…"
                        _phase.value is AgentPhase.Executing -> "Acting…"
                        _uiState.value.isSpeaking -> "Speaking…"
                        else -> "MIC OFF"
                    },
                    transcriptText = speechState.partialText.ifBlank {
                        com.example.data.MicStateRepository.state.value.partialTranscript.ifBlank {
                            if (manualOn) {
                                _uiState.value.liveRecognizedText.ifBlank { "MIC ON — Waiting for command (Tap to OFF)" }
                            } else {
                                _uiState.value.liveRecognizedText.ifBlank { "MIC OFF — Tap to Start" }
                            }
                        }
                    },
                    isContinuousMicOn = manualOn,
                    isOnline = _uiState.value.isOnline,
                    isTaskRunning = isRunningNow
                )
            }
        }

        viewModelScope.launch {
            voiceReply.status.collect { tts ->
                if (tts.isSpeaking && _phase.value !is AgentPhase.Executing) {
                    val reply = _lastExecution.value?.plan?.reply.orEmpty()
                    if (reply.isNotBlank()) {
                        _phase.value = AgentPhase.Speaking(reply)
                    }
                } else if (!tts.isSpeaking && _phase.value is AgentPhase.Speaking) {
                    _phase.value = AgentPhase.Idle
                    // Resume listening in <100ms once TTS finishes if Continuous Mic Mode is active
                    speechInput.scheduleNextTurnIfContinuous(90L)
                }
                _uiState.value = _uiState.value.copy(
                    isSpeaking = tts.isSpeaking,
                    ttsWarning = tts.voiceWarning
                )
                com.example.service.FloatingBubbleBridge.update(
                    orbState = when {
                        tts.isSpeaking -> com.example.service.FloatingBubbleState.SPEAKING
                        speechInput.state.value.isListening -> com.example.service.FloatingBubbleState.LISTENING
                        else -> com.example.service.FloatingBubbleState.IDLE
                    },
                    statusText = if (tts.isSpeaking) "Speaking…" else if (com.example.data.MicStateRepository.isManualEnabled()) "MIC ON" else "MIC OFF",
                    isContinuousMicOn = com.example.data.MicStateRepository.isManualEnabled()
                )
            }
        }

        viewModelScope.launch {
            combine(
                combine(_phase, preferences, _lastExecution, _showDisclosureDialog, _geminiKeyState) { p, pr, le, sd, gk ->
                    arrayOf<Any?>(p, pr, le, sd, gk)
                },
                combine(_commandDraft, _historyFilter, allLogs, _settingsEnabled, _installedAppsCount) { d, f, logs, se, count ->
                    arrayOf<Any?>(d, f, logs, se, count)
                },
                combine(
                    AccessibilityBridge.isConnected,
                    AccessibilityBridge.activePackage,
                    AccessibilityBridge.lastStatus,
                    WakeWordBridge.state
                ) { conn, pkg, status, wake ->
                    arrayOf<Any?>(conn, pkg, status, wake)
                },
                combine(
                    _ownerVoiceState,
                    _pendingVerification,
                    AgentOverlayBridge.state,
                    ConversationMemory.turns
                ) { ov, pv, overlay, turns ->
                    arrayOf<Any?>(ov, pv, overlay, turns)
                },
                combine(
                    _groqKeyState,
                    _speakerVoiceState,
                    shortcutsStore.shortcuts,
                    notesExpensesStore.items,
                    routinesStore.routines
                ) { groq, speaker, shortcuts, notesItems, routineList ->
                    arrayOf<Any?>(groq, speaker, shortcuts, notesItems, routineList)
                }
            ) { left, right, a11y, sec, extra ->
                val phase = left[0] as AgentPhase
                val prefs = left[1] as UserPreferences
                val lastExec = left[2] as LastExecutionSummary?
                val showDisc = left[3] as Boolean
                val gk = left[4] as GeminiKeyState
                val draft = right[0] as String
                val filter = right[1] as HistoryFilter
                @Suppress("UNCHECKED_CAST")
                val logs = right[2] as List<CommandLogEntity>
                val settingsEnabled = right[3] as Boolean
                val appsCount = right[4] as Int
                val wakeState = a11y[3] as WakeWordServiceState
                val ownerUi = sec[0] as OwnerVoiceUiState
                val pendingVer = sec[1] as PendingVerificationState?
                val overlayState = sec[2] as AgentOverlayState
                @Suppress("UNCHECKED_CAST")
                val turns = sec[3] as List<ConversationTurn>
                val groqState = extra[0] as GroqKeyState
                val speakerState = extra[1] as SpeakerVoiceUiState
                @Suppress("UNCHECKED_CAST")
                val shortcuts = extra[2] as List<QuickShortcut>
                @Suppress("UNCHECKED_CAST")
                val notesItems = extra[3] as List<NoteExpenseItem>
                @Suppress("UNCHECKED_CAST")
                val routineList = extra[4] as List<VoiceRoutine>

                val filtered = when (filter) {
                    HistoryFilter.ALL -> logs
                    HistoryFilter.VOICE -> logs.filter {
                        it.transcript.isNotBlank() && !it.source.contains("Quick", ignoreCase = true)
                    }
                    HistoryFilter.TV_DEVICES -> logs.filter { log ->
                        val text = "${log.transcript} ${log.intent} ${log.reply} ${log.source}".lowercase()
                        text.contains("tv") || text.contains("cast") || text.contains("chromecast") ||
                            text.contains("wi-fi device") || text.contains("switch") || text.contains("plug") ||
                            text.contains("volume") || text.contains("mute") || text.contains("q65")
                    }
                    HistoryFilter.OFFLINE -> logs.filter { log ->
                        val src = log.source.lowercase()
                        src.contains("offline") || src.contains("gemma") || src.contains("cache") ||
                            src.contains("local") || src.contains("quick") || src.contains("alias")
                    }
                    HistoryFilter.ONLINE_AI -> logs.filter {
                        it.source == CommandSource.GEMINI.label ||
                            it.source == CommandSource.GROQ.label ||
                            it.source == CommandSource.OPENROUTER.label ||
                            it.source == CommandSource.CLOUDFLARE.label ||
                            it.source == CommandSource.MISTRAL.label
                    }
                    HistoryFilter.SETTINGS -> logs.filter { log ->
                        val text = "${log.transcript} ${log.intent} ${log.reply} ${log.source}".lowercase()
                        text.contains("setting") || text.contains("wifi") || text.contains("wi-fi") ||
                            text.contains("bluetooth") || text.contains("brightness") || text.contains("display") ||
                            text.contains("hotspot") || text.contains("airplane") || text.contains("dnd") ||
                            text.contains("battery") || text.contains("sound") || text.contains("torch") ||
                            text.contains("flashlight")
                    }
                    HistoryFilter.ERRORS -> logs.filter { !it.succeeded }
                }

                _uiState.value.copy(
                    phase = phase,
                    preferences = prefs,
                    geminiKey = gk,
                    groqKey = groqState,
                    speakerVoice = speakerState,
                    quickShortcuts = shortcuts,
                    ownerVoice = ownerUi,
                    pendingVerification = pendingVer,
                    overlayState = overlayState,
                    conversationTurns = turns,
                    installedAppsCount = appsCount,
                    lastExecution = lastExec,
                    showDisclosureDialog = showDisc,
                    commandDraft = draft,
                    historyFilter = filter,
                    historyLogs = filtered,
                    isAccessibilityConnected = a11y[0] as Boolean,
                    isAccessibilityEnabledInSettings = settingsEnabled,
                    accessibilityWasEverEnabled = _wasEverEnabled.value || AccessibilityBridge.wasEverConnected.value,
                    activePackage = a11y[1] as String?,
                    lastControlStatus = a11y[2] as String,
                    wakeWord = wakeState,
                    notesExpenses = notesItems,
                    todayExpensesTotal = notesExpensesStore.todayExpensesTotal(),
                    monthExpensesTotal = notesExpensesStore.monthExpensesTotal(),
                    routines = routineList,
                    unreadMessagesCount = MessageInboxStore.messages.value.size,
                    isNotificationAccessEnabled = _notificationAccessEnabled.value,
                    isOnline = com.example.service.NetworkStatusMonitor.isOnline.value
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }

        viewModelScope.launch {
            MessageInboxStore.messages.collect { msgs ->
                _uiState.value = _uiState.value.copy(unreadMessagesCount = msgs.size)
            }
        }
        viewModelScope.launch {
            _notificationAccessEnabled.collect { enabled ->
                _uiState.value = _uiState.value.copy(isNotificationAccessEnabled = enabled)
            }
        }
        viewModelScope.launch {
            _permissionStatus.collect { status ->
                _uiState.value = _uiState.value.copy(permissionStatus = status)
            }
        }
        viewModelScope.launch {
            _backupStatus.collect { (msg, isErr) ->
                _uiState.value = _uiState.value.copy(
                    backupStatusMessage = msg,
                    backupStatusIsError = isErr
                )
            }
        }
        viewModelScope.launch {
            personalMemoryStore.facts.collect { facts ->
                _uiState.value = _uiState.value.copy(memoryFacts = facts)
            }
        }
        viewModelScope.launch {
            SmartClipboardStore.snippets.collect { snippets ->
                _uiState.value = _uiState.value.copy(clipboardSnippets = snippets)
            }
        }
        viewModelScope.launch {
            SmartClipboardStore.helperEnabled.collect { enabled ->
                _uiState.value = _uiState.value.copy(clipboardHelperEnabled = enabled)
            }
        }
        viewModelScope.launch {
            AgentNameStore.agentName.collect { name ->
                _uiState.value = _uiState.value.copy(agentName = name)
            }
        }
        viewModelScope.launch {
            AgentNameStore.agentGreeting.collect { greeting ->
                _uiState.value = _uiState.value.copy(agentGreeting = greeting)
            }
        }
        viewModelScope.launch {
            var lastMirroredLiveCommand = ""
            WakeWordBridge.state.collect { wakeState ->
                val live = wakeState.liveCommandText
                if (live.isNotBlank()) {
                    if (live != lastMirroredLiveCommand) {
                        lastMirroredLiveCommand = live
                        _commandDraft.value = live
                        val isFinal = wakeState.phase == WakeWordPhase.EXECUTING ||
                            wakeState.phase == WakeWordPhase.SPEAKING
                        _liveRecognized.value = live to isFinal
                    }
                } else if (lastMirroredLiveCommand.isNotEmpty()) {
                    if (_commandDraft.value == lastMirroredLiveCommand) {
                        _commandDraft.value = ""
                    }
                    lastMirroredLiveCommand = ""
                }
            }
        }
        viewModelScope.launch {
            var lastManualPartial = ""
            speechInput.state.collect { st ->
                val partial = st.partialText.trim()
                if (partial.isNotBlank()) {
                    if (partial != lastManualPartial) {
                        lastManualPartial = partial
                        _commandDraft.value = partial
                        _liveRecognized.value = partial to false
                    }
                } else if (lastManualPartial.isNotEmpty()) {
                    lastManualPartial = ""
                }
            }
        }
        viewModelScope.launch {
            _liveRecognized.collect { (text, isFinal) ->
                _uiState.value = _uiState.value.copy(
                    liveRecognizedText = text,
                    isLiveRecognizedFinal = isFinal
                )
            }
        }
        viewModelScope.launch {
            NearbyMapsBridge.lastSuggestion.collect { suggestion ->
                _uiState.value = _uiState.value.copy(nearbyMapsSuggestion = suggestion)
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val pending = _pendingLocationQuery.value ?: return
        _pendingLocationQuery.value = null
        Log.i(TAG, "Lazy location permission result: granted=$granted for \"$pending\"")
        submitCommand(pending, fromVoice = false, bypassLocationPrompt = true)
    }

    fun openLastNearbyInMaps() {
        val suggestion = NearbyMapsBridge.lastSuggestion.value ?: return
        NearbyLocationHelper.openInGoogleMaps(context, suggestion)
    }

    fun saveAgentName(rawName: String): String =
        AgentNameStore.saveName(context, rawName)

    fun resetAgentName(): String =
        AgentNameStore.resetToDefault(context)

    fun saveAgentGreeting(rawGreeting: String): String =
        AgentNameStore.saveGreeting(context, rawGreeting)

    fun resetAgentGreeting(): String =
        AgentNameStore.resetGreeting(context)

    fun addMemoryFact(text: String): Boolean =
        personalMemoryStore.addFact(text) != null

    fun deleteMemoryFact(id: String) {
        personalMemoryStore.remove(id)
    }

    fun clearAllMemoryFacts() {
        personalMemoryStore.clearAll()
    }

    fun setClipboardHelperEnabled(enabled: Boolean) {
        SmartClipboardStore.setHelperEnabled(enabled)
    }

    fun captureCurrentClipboard(): Boolean =
        SmartClipboardStore.captureCurrentClipboard(context) != null

    fun deleteClipboardSnippet(id: String) {
        SmartClipboardStore.remove(id)
    }

    fun clearClipboardHistory() {
        SmartClipboardStore.clear()
    }

    fun refreshAccessibilityStatus() {
        _wasEverEnabled.value = AccessibilityBridge.syncPersistedStatus(context)
        _settingsEnabled.value = AccessibilityBridge.isServiceEnabledInSettings(context)
        _notificationAccessEnabled.value = MessageInboxStore.isAccessEnabled(context)
        refreshPermissionStatuses()
    }

    fun refreshPermissionStatuses() {
        _permissionStatus.value = AppPermissionsHelper.snapshot(context)
    }

    fun openNotificationListenerSettings() {
        AppPermissionsHelper.openNotificationAccessSettings(context)
    }

    fun openOverlaySettings() {
        AppPermissionsHelper.openOverlaySettings(context)
    }

    fun openModifySystemSettings() {
        AppPermissionsHelper.openModifySystemSettings(context)
    }

    fun openBatteryOptimizationSettings() {
        AppPermissionsHelper.openBatteryOptimizationSettings(context)
    }

    fun openOfflineSpeechSettings() {
        AppPermissionsHelper.openOfflineSpeechSettings(context)
    }

    fun openAppDetailsSettings() {
        AppPermissionsHelper.openAppDetailsSettings(context)
    }

    fun clearInboxMessages() {
        MessageInboxStore.clear()
    }

    fun addManualExpense(amount: Double, description: String): Boolean {
        val cat = SmartNotesExpensesStore.inferCategory(description)
        return notesExpensesStore.addExpense(amount, cat, description) != null
    }

    fun addManualNote(description: String): Boolean =
        notesExpensesStore.addNote(description) != null

    fun deleteNoteExpense(id: String) {
        notesExpensesStore.remove(id)
    }

    fun clearAllNotesExpenses() {
        notesExpensesStore.clearAll()
    }

    fun buildNotesExpensesCsvIntent(): android.content.Intent =
        notesExpensesStore.buildExportCsvIntent(context)

    fun addCustomRoutine(name: String, steps: List<RoutineStep>): Boolean =
        routinesStore.addOrUpdate(name, steps)

    fun removeCustomRoutine(id: String) {
        routinesStore.remove(id)
    }

    fun runRoutineNow(routine: VoiceRoutine) {
        val plan = PowerCommandRouter.buildRoutinePlan(routine, preferences.value.language)
        activeCommandJob?.cancel()
        activeCommandNorm = routine.name.lowercase()
        val newJob = viewModelScope.launch {
            val myJob = coroutineContext[Job]
            TtsEchoGuard.setTaskRunning(true)
            try {
                executeVerifiedPlanSuspending(routine.name, plan)
            } finally {
                if (activeCommandJob === myJob) {
                    activeCommandJob = null
                    activeCommandNorm = null
                    TtsEchoGuard.setTaskRunning(false)
                }
            }
        }
        activeCommandJob = newJob
    }

    fun setBatteryAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBatteryAlertsEnabled(enabled) }
    }

    fun setBatteryAlertTargetPercent(targetPercent: Int) {
        viewModelScope.launch { prefsRepo.setBatteryAlertTargetPercent(targetPercent) }
    }

    fun setChargerAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setChargerAlertsEnabled(enabled) }
    }

    fun runMorningBriefing() {
        val plan = PowerCommandRouter.buildMorningBriefingPlan(context, preferences.value.language)
        activeCommandJob?.cancel()
        activeCommandNorm = "morning briefing"
        val newJob = viewModelScope.launch {
            val myJob = coroutineContext[Job]
            TtsEchoGuard.setTaskRunning(true)
            try {
                executeVerifiedPlanSuspending("Morning Briefing", plan)
            } finally {
                if (activeCommandJob === myJob) {
                    activeCommandJob = null
                    activeCommandNorm = null
                    TtsEchoGuard.setTaskRunning(false)
                }
            }
        }
        activeCommandJob = newJob
    }

    fun exportBackupJson(uri: android.net.Uri) {
        viewModelScope.launch {
            _backupStatus.value = "Exporting backup…" to false
            val res = BackupRestoreManager.exportToUri(context, uri, shortcutsStore)
            _backupStatus.value = res.message to !res.succeeded
        }
    }

    fun importBackupJson(uri: android.net.Uri) {
        viewModelScope.launch {
            _backupStatus.value = "Importing backup…" to false
            val res = BackupRestoreManager.importFromUri(context, uri, shortcutsStore)
            _backupStatus.value = res.message to !res.succeeded
        }
    }

    fun processCameraVisionPhoto(photoFile: File, userPrompt: String) {
        val lang = preferences.value.language
        val apiKey = keyStore.getApiKey()
        if (apiKey.isBlank()) {
            val msg = GeminiCommandParser.missingKeyMessage(lang)
            _phase.value = AgentPhase.Error(msg)
            runCatching { photoFile.delete() }
            return
        }

        viewModelScope.launch {
            TtsEchoGuard.setTaskRunning(true)
            _phase.value = AgentPhase.Thinking("Analyzing photo…")
            try {
                val base64 = withContext(Dispatchers.IO) {
                    SkyDiveToolsManager.compressFileToBase64MaxSide(photoFile, maxSide = 1024, jpegQuality = 72)
                }
                if (base64.isNullOrBlank()) {
                    val msg = when (lang) {
                        VoiceLanguage.TELUGU -> "ఫోటో చదవలేకపోయాను. మళ్ళీ ప్రయత్నించండి."
                        VoiceLanguage.ENGLISH -> "Couldn't read that photo. Please try again."
                    }
                    _phase.value = AgentPhase.Error(msg)
                    return@launch
                }

                val answer = geminiParser.describeImageWithVision(
                    apiKey = apiKey,
                    imageBase64 = base64,
                    userPrompt = userPrompt,
                    preferredLanguage = lang
                )
                val finalReply = answer.ifBlank {
                    when (lang) {
                        VoiceLanguage.TELUGU -> "ఫోటోలో స్పష్టమైన వివరాలు కనిపించలేదు."
                        VoiceLanguage.ENGLISH -> "I couldn't clearly identify what's in the photo."
                    }
                }
                val visionPlan = ParsedCommandPlan(
                    intent = "Camera Vision Assistant",
                    language = lang,
                    reply = finalReply,
                    actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Camera vision reply")),
                    rawJson = org.json.JSONObject().put("reply", finalReply).toString(2),
                    source = CommandSource.GEMINI,
                    modelUsed = GeminiCommandParser.MODEL_NAME
                )
                executeVerifiedPlanSuspending(userPrompt.ifBlank { "Camera Vision" }, visionPlan)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                val msg = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(lang, e.httpCode)
                commandExecutor.recordError("Camera Vision", lang, e.technicalDetail)
                _phase.value = AgentPhase.Error(msg)
            } catch (e: Exception) {
                val detail = e.localizedMessage ?: "Camera vision failed"
                GeminiDiagnosticsLog.recordFailure("Camera Vision", null, detail)
                val msg = GeminiCommandParser.friendlyUnavailableMessage(lang, null)
                commandExecutor.recordError("Camera Vision", lang, detail)
                _phase.value = AgentPhase.Error(msg)
            } finally {
                TtsEchoGuard.setTaskRunning(false)
                withContext(Dispatchers.IO) { runCatching { photoFile.delete() } }
            }
        }
    }

    fun processSharedContent(
        mimeType: String,
        sharedText: String?,
        streamUri: android.net.Uri?
    ) {
        val prefs = preferences.value
        val lang = prefs.language
        viewModelScope.launch {
            TtsEchoGuard.setTaskRunning(true)
            _phase.value = AgentPhase.Thinking("Summarizing shared item…")
            try {
                val outcome = when {
                    mimeType.startsWith("application/pdf") && streamUri != null ->
                        ShareToSummarizeProcessor.summarizeSharedPdf(
                            context = context,
                            uri = streamUri,
                            geminiApiKey = keyStore.getApiKey(),
                            geminiParser = geminiParser,
                            preferredLanguage = lang
                        )
                    mimeType.startsWith("image/") && streamUri != null ->
                        ShareToSummarizeProcessor.summarizeSharedImage(
                            context = context,
                            uri = streamUri,
                            geminiApiKey = keyStore.getApiKey(),
                            geminiParser = geminiParser,
                            preferredLanguage = lang
                        )
                    !sharedText.isNullOrBlank() ->
                        ShareToSummarizeProcessor.summarizeSharedText(
                            rawText = sharedText,
                            commandExecutor = commandExecutor,
                            preferredLanguage = lang,
                            preferredEngine = prefs.preferredAiEngine
                        )
                    else -> null
                }

                if (outcome == null) {
                    _phase.value = AgentPhase.Idle
                    return@launch
                }

                val summaryPlan = ParsedCommandPlan(
                    intent = outcome.title,
                    language = lang,
                    reply = outcome.summary,
                    actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = outcome.title)),
                    rawJson = org.json.JSONObject().put("summary", outcome.summary).toString(2),
                    source = if (mimeType.startsWith("text/")) CommandSource.GROQ else CommandSource.GEMINI,
                    modelUsed = if (mimeType.startsWith("text/")) groqKeyStore.getSelectedModel().ifBlank { null } else GeminiCommandParser.MODEL_NAME
                )
                executeVerifiedPlanSuspending(outcome.title, summaryPlan)
            } catch (e: CancellationException) {
                throw e
            } finally {
                TtsEchoGuard.setTaskRunning(false)
            }
        }
    }

    fun openAccessibilitySettingsDirectly() {
        AccessibilityBridge.openAccessibilitySettings(context)
    }

    fun refreshInstalledApps(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                InstalledAppsRepository.scanInstalledApps(context, forceRefresh = forceRefresh).size
            }
            _installedAppsCount.value = count
        }
    }

    fun clearConversationMemory() {
        ConversationMemory.clear()
    }

    fun processCapturedNotePhoto(photoFile: File) {
        val lang = preferences.value.language
        val apiKey = keyStore.getApiKey()
        if (apiKey.isBlank()) {
            val msg = when (lang) {
                VoiceLanguage.TELUGU -> "ఫోటో నుండి టెక్స్ట్ చదవడానికి సెట్టింగ్స్‌లో Gemini API కీని జోడించండి."
                VoiceLanguage.ENGLISH -> "Add your Gemini API key in Settings to extract text from notebook photos."
            }
            _phase.value = AgentPhase.Error(msg)
            runCatching { photoFile.delete() }
            return
        }

        viewModelScope.launch {
            TtsEchoGuard.setTaskRunning(true)
            _phase.value = AgentPhase.Thinking("Extracting text from photo…")
            try {
                val base64 = withContext(Dispatchers.IO) {
                    SkyDiveToolsManager.compressFileToBase64(photoFile)
                }
                if (base64.isNullOrBlank()) {
                    throw IllegalStateException("Could not read captured photo.")
                }

                val extracted = geminiParser.extractNoteTextFromPhoto(
                    apiKey = apiKey,
                    imageBase64 = base64,
                    preferredLanguage = lang
                )
                if (extracted.isBlank()) {
                    val emptyMsg = when (lang) {
                        VoiceLanguage.TELUGU -> "ఫోటోలో స్పష్టమైన టెక్స్ట్ కనిపించలేదు. దయచేసి మళ్ళీ ప్రయత్నించండి."
                        VoiceLanguage.ENGLISH -> "No readable text found in the photo. Try a clearer shot."
                    }
                    _phase.value = AgentPhase.Error(emptyMsg)
                    return@launch
                }

                val noteResult = SkyDiveToolsManager.saveTextToNotes(
                    context = context,
                    rawText = extracted,
                    title = "Notebook Scan"
                )
                val reply = when (lang) {
                    VoiceLanguage.TELUGU -> "నోట్‌బుక్ టెక్స్ట్ చదివి నోట్స్‌లో సేవ్ చేశాను."
                    VoiceLanguage.ENGLISH -> "Extracted notebook text and opened Notes to save it."
                }
                ConversationMemory.addAssistantTurn(reply)
                commandExecutor.recordOcrNoteSuccess(
                    language = lang,
                    reply = reply,
                    extractedText = extracted,
                    statusDetail = noteResult.message
                )
                _phase.value = AgentPhase.Speaking(reply)
                if (preferences.value.autoSpeak) {
                    voiceReply.speak(reply, lang)
                } else {
                    _phase.value = AgentPhase.Idle
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to scan notebook photo."
                commandExecutor.recordError("Scan notebook photo", lang, msg)
                _phase.value = AgentPhase.Error(msg)
            } finally {
                TtsEchoGuard.setTaskRunning(false)
                runCatching { photoFile.delete() }
            }
        }
    }

    // --- Owner Voice Profile & Passphrase Security ---

    fun enrollOwnerVoice(ownerName: String, passphrase: String) {
        val cleanedName = ownerName.trim().ifBlank { "Owner" }
        val ok = ownerProfileStore.enroll(cleanedName, passphrase)
        if (ok) {
            _ownerVoiceState.value = OwnerVoiceUiState(
                profile = ownerProfileStore.getProfile(),
                feedbackMessage = "Owner profile saved for $cleanedName. Sensitive actions now require verification.",
                isError = false,
                isRecordingPassphrase = false,
                capturedPassphrase = null
            )
        } else {
            _ownerVoiceState.value = _ownerVoiceState.value.copy(
                feedbackMessage = "Please enter or speak a passphrase with at least 2 characters.",
                isError = true
            )
        }
    }

    fun consumeCapturedPassphrase() {
        if (_ownerVoiceState.value.capturedPassphrase != null) {
            _ownerVoiceState.value = _ownerVoiceState.value.copy(capturedPassphrase = null)
        }
    }

    fun setOwnerVerificationEnabled(enabled: Boolean) {
        ownerProfileStore.setEnabled(enabled)
        _ownerVoiceState.value = _ownerVoiceState.value.copy(
            profile = ownerProfileStore.getProfile(),
            feedbackMessage = if (enabled) {
                "Owner verification guard enabled."
            } else {
                "Owner verification guard paused."
            },
            isError = false
        )
    }

    fun clearOwnerVoiceProfile() {
        ownerProfileStore.clear()
        _ownerVoiceState.value = OwnerVoiceUiState(
            profile = ownerProfileStore.getProfile(),
            feedbackMessage = "Owner voice profile cleared.",
            isError = false
        )
    }

    fun startEnrollPassphraseCapture() {
        voiceReply.stop()
        pauseWakeForManualMic()
        capturePurpose = SpeechCapturePurpose.ENROLL_PASSPHRASE
        _ownerVoiceState.value = _ownerVoiceState.value.copy(
            isRecordingPassphrase = true,
            feedbackMessage = "Listening for your secret passphrase…",
            isError = false
        )
        speechInput.startListening(preferences.value.language)
    }

    fun startVoicePassphraseCapture() {
        val pending = _pendingVerification.value ?: return
        voiceReply.stop()
        pauseWakeForManualMic()
        capturePurpose = SpeechCapturePurpose.VERIFY_PASSPHRASE
        _pendingVerification.value = pending.copy(
            isListeningPassphrase = true,
            errorMessage = null
        )
        speechInput.startListening(pending.plan.language)
    }

    fun submitOwnerPassphrase(passphrase: String) {
        val pending = _pendingVerification.value ?: return

        // If waiting for a quick voice/tap confirmation (no passphrase enrolled)
        if (!pending.requiresPassphrase) {
            val lower = passphrase.trim().lowercase()
            val approved = listOf("yes", "ok", "okay", "confirm", "అవును", "సరే", "हाँ", "हां")
                .any { lower.contains(it) } || passphrase.isBlank()
            val deferred = reactConfirmDeferred
            reactConfirmDeferred = null
            _pendingVerification.value = null
            deferred?.complete(approved)
            return
        }

        if (!commandExecutor.verifyOwnerPassphrase(passphrase)) {
            val lang = pending.plan.language
            val deniedMsg = when (lang) {
                VoiceLanguage.TELUGU -> "పాస్‌ఫ్రేజ్ సరిపోలలేదు. దయచేసి మళ్ళీ ప్రయత్నించండి."
                VoiceLanguage.ENGLISH -> "Passphrase did not match. Please try again."
            }
            _pendingVerification.value = pending.copy(
                errorMessage = deniedMsg,
                isListeningPassphrase = false
            )
            if (preferences.value.autoSpeak) {
                voiceReply.speak(deniedMsg, lang)
            }
            return
        }

        val deferred = reactConfirmDeferred
        _pendingVerification.value = null
        if (deferred != null) {
            reactConfirmDeferred = null
            deferred.complete(true)
        } else {
            executeVerifiedPlan(pending.transcript, pending.plan)
        }
    }

    fun approveQuickConfirmation() {
        val deferred = reactConfirmDeferred
        reactConfirmDeferred = null
        _pendingVerification.value = null
        deferred?.complete(true)
    }

    fun cancelOwnerVerification() {
        val pending = _pendingVerification.value
        if (capturePurpose == SpeechCapturePurpose.VERIFY_PASSPHRASE) {
            speechInput.stopListening()
            capturePurpose = SpeechCapturePurpose.COMMAND
            WakeWordService.resumeAfterManualMic(context)
        }
        _pendingVerification.value = null

        val deferred = reactConfirmDeferred
        if (deferred != null) {
            reactConfirmDeferred = null
            deferred.complete(false)
            return
        }

        if (pending != null) {
            viewModelScope.launch {
                commandExecutor.recordError(
                    transcript = pending.transcript,
                    lang = pending.plan.language,
                    message = "Blocked: owner verification cancelled."
                )
            }
        }
        _phase.value = AgentPhase.Idle
    }

    // --- Gemini API Key Management ---

    fun saveGeminiApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isBlank()) {
            _geminiKeyState.value = _geminiKeyState.value.copy(
                statusMessage = "Please paste a valid Gemini API key.",
                isError = true
            )
            return
        }
        keyStore.saveApiKey(cleaned)
        _geminiKeyState.value = GeminiKeyState(
            hasKey = keyStore.hasApiKey(),
            maskedPreview = keyStore.maskedPreview(),
            isTesting = false,
            statusMessage = "API key saved locally on this device.",
            isError = false
        )
    }

    fun clearGeminiApiKey() {
        keyStore.clearApiKey()
        _geminiKeyState.value = GeminiKeyState(
            hasKey = false,
            maskedPreview = "",
            isTesting = false,
            statusMessage = "API key cleared. Local offline commands remain active.",
            isError = false
        )
    }

    fun testGeminiApiKey(candidateKey: String?) {
        val keyToTest = candidateKey?.trim().takeIf { !it.isNullOrBlank() } ?: keyStore.getApiKey()
        if (keyToTest.isBlank()) {
            _geminiKeyState.value = _geminiKeyState.value.copy(
                statusMessage = "Enter and save a Gemini API key first.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _geminiKeyState.value = _geminiKeyState.value.copy(
                isTesting = true,
                statusMessage = "Testing connection to ${GeminiCommandParser.MODEL_NAME}…",
                isError = false
            )
            try {
                val msg = geminiParser.verifyApiKey(keyToTest)
                keyStore.saveApiKey(keyToTest)
                _geminiKeyState.value = _geminiKeyState.value.copy(
                    hasKey = true,
                    maskedPreview = keyStore.maskedPreview(),
                    isTesting = false,
                    statusMessage = msg,
                    isError = false,
                    lastDiagnosticError = null,
                    lastDiagnosticSource = null,
                    lastDiagnosticTime = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                val diag = GeminiDiagnosticsLog.state.value
                _geminiKeyState.value = _geminiKeyState.value.copy(
                    hasKey = keyStore.hasApiKey(),
                    maskedPreview = keyStore.maskedPreview(),
                    isTesting = false,
                    statusMessage = e.technicalDetail,
                    isError = true,
                    lastDiagnosticError = diag.detail.ifBlank { e.technicalDetail },
                    lastDiagnosticSource = diag.source.ifBlank { "Test Key" },
                    lastDiagnosticTime = diag.timestampLabel.ifBlank { null }
                )
            } catch (e: Exception) {
                val detail = e.localizedMessage ?: "Failed to verify API key."
                GeminiDiagnosticsLog.recordFailure("Test Key", null, detail)
                _geminiKeyState.value = _geminiKeyState.value.copy(
                    hasKey = keyStore.hasApiKey(),
                    maskedPreview = keyStore.maskedPreview(),
                    isTesting = false,
                    statusMessage = detail,
                    isError = true
                )
            }
        }
    }

    fun clearGeminiDiagnostics() {
        GeminiDiagnosticsLog.clear()
        _geminiKeyState.value = _geminiKeyState.value.copy(
            lastDiagnosticError = null,
            lastDiagnosticSource = null,
            lastDiagnosticTime = null
        )
    }

    // --- Groq API Key & Engine Selector ---

    fun setPreferredAiEngine(engine: AiEnginePreference) {
        viewModelScope.launch { prefsRepo.setPreferredAiEngine(engine) }
    }

    fun saveOpenRouterConfig(apiKey: String, model: String) {
        fallbackKeyStore.saveOpenRouter(apiKey, model)
    }

    fun clearOpenRouterConfig() {
        fallbackKeyStore.clearOpenRouter()
    }

    fun saveCloudflareConfig(accountId: String, apiToken: String) {
        fallbackKeyStore.saveCloudflare(accountId, apiToken)
    }

    fun clearCloudflareConfig() {
        fallbackKeyStore.clearCloudflare()
    }

    fun saveMistralConfig(apiKey: String) {
        fallbackKeyStore.saveMistral(apiKey)
    }

    fun clearMistralConfig() {
        fallbackKeyStore.clearMistral()
    }

    fun saveSearchFallbackConfig(apiKey: String, kind: SearchProviderKind) {
        fallbackKeyStore.saveSearchFallback(apiKey, kind)
    }

    fun clearSearchFallbackConfig() {
        fallbackKeyStore.clearSearchFallback()
    }

    fun saveGroqApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isBlank()) {
            _groqKeyState.value = _groqKeyState.value.copy(
                statusMessage = "Please paste a valid Groq API key.",
                isError = true
            )
            return
        }
        groqKeyStore.saveApiKey(cleaned)
        _groqKeyState.value = GroqKeyState(
            hasKey = groqKeyStore.hasApiKey(),
            maskedPreview = groqKeyStore.maskedPreview(),
            selectedModel = groqKeyStore.getSelectedModel(),
            isTesting = false,
            statusMessage = "Groq key saved. Tap Test Key to detect an active model.",
            isError = false
        )
    }

    fun clearGroqApiKey() {
        groqKeyStore.clearApiKey()
        _groqKeyState.value = GroqKeyState(
            hasKey = false,
            maskedPreview = "",
            selectedModel = "",
            isTesting = false,
            statusMessage = "Groq key cleared.",
            isError = false
        )
    }

    fun testGroqApiKey(candidateKey: String?) {
        val keyToTest = candidateKey?.trim().takeIf { !it.isNullOrBlank() } ?: groqKeyStore.getApiKey()
        if (keyToTest.isBlank()) {
            _groqKeyState.value = _groqKeyState.value.copy(
                statusMessage = "Enter and save a Groq API key first.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _groqKeyState.value = _groqKeyState.value.copy(
                isTesting = true,
                statusMessage = "Checking available Groq models…",
                isError = false
            )
            try {
                val result = groqClient.verifyApiKey(keyToTest)
                groqKeyStore.saveApiKey(keyToTest)
                groqKeyStore.saveSelectedModel(result.modelId)
                _groqKeyState.value = GroqKeyState(
                    hasKey = true,
                    maskedPreview = groqKeyStore.maskedPreview(),
                    selectedModel = result.modelId,
                    isTesting = false,
                    statusMessage = result.statusMessage,
                    isError = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                _groqKeyState.value = _groqKeyState.value.copy(
                    hasKey = groqKeyStore.hasApiKey(),
                    maskedPreview = groqKeyStore.maskedPreview(),
                    selectedModel = groqKeyStore.getSelectedModel(),
                    isTesting = false,
                    statusMessage = e.message ?: "Could not connect to Groq right now.",
                    isError = true
                )
            } catch (e: Exception) {
                GeminiDiagnosticsLog.recordFailure("Groq Test Key", null, e.localizedMessage ?: "Verification failed")
                _groqKeyState.value = _groqKeyState.value.copy(
                    hasKey = groqKeyStore.hasApiKey(),
                    maskedPreview = groqKeyStore.maskedPreview(),
                    selectedModel = groqKeyStore.getSelectedModel(),
                    isTesting = false,
                    statusMessage = "Could not connect to Groq right now. Please try again.",
                    isError = true
                )
            }
        }
    }

    private fun syncGroqSelectedModel() {
        val latest = groqKeyStore.getSelectedModel()
        if (latest != _groqKeyState.value.selectedModel) {
            _groqKeyState.value = _groqKeyState.value.copy(selectedModel = latest)
        }
    }

    // --- Offline Brain & Cache Management ---

    fun saveOfflineFact(question: String, answer: String, category: String, editingId: String?) {
        val saved = offlineCache.saveCustomFact(question, answer, category, editingId)
        val snap = offlineCache.getSnapshot()
        _uiState.value = _uiState.value.copy(
            offlineBrain = OfflineBrainUiState(
                cachedAnswersCount = snap.cachedAnswersCount,
                builtInTopicsCount = com.example.ai.OfflineKnowledgeBrain.builtInTopicsCount,
                customFacts = snap.customFacts,
                statusMessage = if (saved != null) {
                    if (editingId != null) "Custom offline Q&A updated." else "Saved custom offline Q&A."
                } else {
                    "Please enter both a question and an answer."
                },
                isError = saved == null
            )
        )
    }

    fun deleteOfflineFact(id: String) {
        offlineCache.deleteCustomFact(id)
        val snap = offlineCache.getSnapshot()
        _uiState.value = _uiState.value.copy(
            offlineBrain = OfflineBrainUiState(
                cachedAnswersCount = snap.cachedAnswersCount,
                builtInTopicsCount = com.example.ai.OfflineKnowledgeBrain.builtInTopicsCount,
                customFacts = snap.customFacts,
                statusMessage = "Custom offline Q&A removed.",
                isError = false
            )
        )
    }

    fun clearOfflineCache() {
        offlineCache.clearCachedAnswers()
        val snap = offlineCache.getSnapshot()
        _uiState.value = _uiState.value.copy(
            offlineBrain = OfflineBrainUiState(
                cachedAnswersCount = snap.cachedAnswersCount,
                builtInTopicsCount = com.example.ai.OfflineKnowledgeBrain.builtInTopicsCount,
                customFacts = snap.customFacts,
                statusMessage = "Offline answer cache cleared. Your custom Q&A facts are safe.",
                isError = false
            )
        )
    }

    // --- Optional On-Device Gemma (MediaPipe LLM Inference) ---

    fun toggleLocalGemmaEnabled(enabled: Boolean) {
        offlineModelStore.setEnabled(enabled)
        _uiState.value = _uiState.value.copy(
            localGemma = _uiState.value.localGemma.copy(
                enabled = enabled,
                statusMessage = if (enabled) {
                    if (com.example.ai.LocalGemmaEngine.isModelAvailable(context)) {
                        "Local Gemma fallback enabled."
                    } else {
                        "Enabled. Select a downloaded .task or .bin model file below."
                    }
                } else {
                    "Local Gemma fallback disabled."
                },
                isError = false
            )
        )
    }

    fun importLocalGemmaModel(uri: android.net.Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                localGemma = _uiState.value.localGemma.copy(
                    isBusy = true,
                    statusMessage = "Importing Gemma model into app storage…",
                    isError = false
                )
            )
            val result = com.example.ai.LocalGemmaEngine.importModelFromUri(context, uri)
            result.fold(
                onSuccess = { file ->
                    offlineModelStore.setEnabled(true)
                    val rt = com.example.ai.LocalGemmaEngine.runtimeState.value
                    _uiState.value = _uiState.value.copy(
                        localGemma = LocalGemmaUiState(
                            enabled = true,
                            status = rt.status,
                            fileName = file.name,
                            sizeMb = rt.sizeMb,
                            isBusy = false,
                            isTesting = false,
                            statusMessage = "Imported ${file.name} (${rt.sizeMb} MB). Tap Test Offline Reply to load & verify.",
                            isError = false
                        )
                    )
                },
                onFailure = { err ->
                    val rt = com.example.ai.LocalGemmaEngine.runtimeState.value
                    _uiState.value = _uiState.value.copy(
                        localGemma = _uiState.value.localGemma.copy(
                            status = rt.status,
                            isBusy = false,
                            isTesting = false,
                            statusMessage = err.message ?: "Failed to import model file.",
                            isError = true
                        )
                    )
                }
            )
        }
    }

    fun testLocalGemmaReply() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                localGemma = _uiState.value.localGemma.copy(
                    isBusy = true,
                    isTesting = true,
                    statusMessage = "Loading model and generating offline test reply…",
                    isError = false
                )
            )
            val lang = _uiState.value.preferences.language
            val testPrompt = if (lang == VoiceLanguage.TELUGU) {
                "హాయ్ హాసిని, ఒక్క వాక్యంలో తెలుగులో శుభోదయం చెప్పు."
            } else {
                "Say hello in one friendly sentence as an offline assistant."
            }
            val result = com.example.ai.LocalGemmaEngine.generateResponse(
                prompt = testPrompt,
                context = context,
                preferredLanguage = lang,
                structuredMode = false,
                agentName = AgentNameStore.getName(context)
            )
            val rt = com.example.ai.LocalGemmaEngine.runtimeState.value
            result.fold(
                onSuccess = { reply ->
                    _uiState.value = _uiState.value.copy(
                        localGemma = LocalGemmaUiState(
                            enabled = offlineModelStore.isEnabled(),
                            status = rt.status,
                            fileName = rt.fileName,
                            sizeMb = rt.sizeMb,
                            isBusy = false,
                            isTesting = false,
                            statusMessage = "Offline Gemma OK: \"${reply.take(120)}\"",
                            isError = false
                        )
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        localGemma = _uiState.value.localGemma.copy(
                            status = rt.status,
                            isBusy = false,
                            isTesting = false,
                            statusMessage = err.message ?: "Could not generate offline Gemma reply.",
                            isError = true
                        )
                    )
                }
            )
        }
    }

    fun clearOrUnloadLocalGemma() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                localGemma = _uiState.value.localGemma.copy(
                    isBusy = true,
                    statusMessage = "Unloading model…",
                    isError = false
                )
            )
            com.example.ai.LocalGemmaEngine.unloadModel(context = context, clearSavedConfig = true)
            _uiState.value = _uiState.value.copy(
                localGemma = LocalGemmaUiState(
                    enabled = false,
                    status = com.example.ai.LocalGemmaStatus.NOT_CONFIGURED,
                    fileName = "",
                    sizeMb = 0L,
                    isBusy = false,
                    isTesting = false,
                    statusMessage = "Local Gemma model unloaded and cleared.",
                    isError = false
                )
            )
        }
    }

    // --- Local Wi-Fi (LAN) Smart Devices ---

    fun scanLocalDevices() {
        viewModelScope.launch {
            localDeviceController.refreshWifiInfo()
            _uiState.value = _uiState.value.copy(
                localDevices = _uiState.value.localDevices.copy(
                    isScanning = true,
                    scanProgress = 0.03f,
                    statusMessage = "Scanning local Wi-Fi network…",
                    isError = false
                )
            )
            localDeviceController.scanLocalNetwork()
        }
    }

    fun probeLocalIp(host: String) {
        viewModelScope.launch {
            localDeviceController.probeSingleHost(host)
        }
    }

    fun saveLocalDevice(device: com.example.service.LocalDevice) {
        viewModelScope.launch {
            localDeviceController.saveDevice(device)
        }
    }

    fun removeLocalDevice(deviceId: String) {
        viewModelScope.launch {
            localDeviceController.removeDevice(deviceId)
        }
    }

    fun triggerLocalDeviceAction(device: com.example.service.LocalDevice, actionKey: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                localDevices = _uiState.value.localDevices.copy(
                    statusMessage = "Sending ${actionKey.uppercase()} to ${device.name}…",
                    isError = false
                )
            )
            val result = localDeviceController.executeDeviceAction(device, actionKey)
            _uiState.value = _uiState.value.copy(
                localDevices = _uiState.value.localDevices.copy(
                    statusMessage = result.message,
                    isError = !result.succeeded
                )
            )
        }
    }

    // --- Floating AI Bubble, Continuous Mic Mode & Cast/Mirror ---

    fun toggleFloatingBubble(enable: Boolean) {
        if (enable) {
            if (!android.provider.Settings.canDrawOverlays(context)) {
                openOverlaySettings()
                return
            }
            com.example.service.FloatingAssistantService.start(context)
        } else {
            com.example.service.FloatingAssistantService.stop(context)
        }
    }

    fun toggleContinuousMicMode(enable: Boolean = !com.example.data.MicStateRepository.isManualEnabled()) {
        if (enable) {
            voiceReply.stop()
            speechInput.setContinuousMode(false, preferences.value.language)
            capturePurpose = SpeechCapturePurpose.COMMAND
            pauseWakeForManualMic()
            com.example.data.MicStateRepository.setManualEnabled(context, true)
            com.example.service.ContinuousMicService.start(context)
        } else {
            speechInput.setContinuousMode(false, preferences.value.language)
            com.example.service.ContinuousMicService.stopManual(context)
            if (_phase.value is AgentPhase.Listening) {
                _phase.value = AgentPhase.Idle
            }
            resumeWakeAfterManualMic()
        }
    }

    fun openScreenMirroring() {
        com.example.service.CastAndMirrorManager.openScreenMirroringSettings(context)
    }

    fun castLocalVideo(uri: Uri, target: com.example.service.DiscoveredLanDevice?) {
        viewModelScope.launch {
            val serverRes = com.example.service.CastAndMirrorManager.startLocalVideoServer(context, uri)
            val streamUrl = serverRes.getOrNull() ?: return@launch
            if (target != null && target.supportsDlnaCast) {
                val title = com.example.service.CastAndMirrorManager.state.value.mediaTitle.ifBlank { "Local Video" }
                com.example.service.CastAndMirrorManager.castToDlnaTv(context, target, streamUrl, title)
            }
        }
    }

    fun castVideoUrl(url: String, target: com.example.service.DiscoveredLanDevice?) {
        viewModelScope.launch {
            if (target != null && target.supportsDlnaCast) {
                com.example.service.CastAndMirrorManager.castToDlnaTv(context, target, url, "Direct Cast Video")
            } else {
                AppLauncher.openUrl(context, url)
            }
        }
    }

    fun pauseCasting() {
        viewModelScope.launch {
            com.example.service.CastAndMirrorManager.pauseCasting(context)
        }
    }

    fun resumeCasting() {
        viewModelScope.launch {
            com.example.service.CastAndMirrorManager.resumeCasting(context)
        }
    }

    fun copyCastStreamUrl() {
        com.example.service.CastAndMirrorManager.copyStreamUrl(context)
    }

    fun stopCasting() {
        viewModelScope.launch {
            com.example.service.CastAndMirrorManager.stopCasting(context)
        }
    }

    // --- Owner Voice Registration (3-Sample On-Device MFCC Lock) ---

    fun recordSpeakerSample() {
        if (_speakerVoiceState.value.isRecordingSample) return
        val nextNum = pendingSpeakerSamples.size + 1
        viewModelScope.launch {
            voiceReply.stop()
            speechInput.destroy()
            pauseWakeForManualMic()
            _speakerVoiceState.value = _speakerVoiceState.value.copy(
                isRecordingSample = true,
                feedbackMessage = "Recording sample $nextNum of ${SpeakerVoiceProfile.REQUIRED_SAMPLES}… Say \"${AgentNameStore.getName(context)}\" clearly.",
                isError = false
            )
            try {
                when (val outcome = VoiceFingerprintExtractor.recordAndExtract(durationMs = 2_200L)) {
                    is VoiceCaptureOutcome.Success -> {
                        pendingSpeakerSamples.add(outcome.vector)
                        if (pendingSpeakerSamples.size >= SpeakerVoiceProfile.REQUIRED_SAMPLES) {
                            val saved = speakerProfileStore.saveEnrolledSamples(pendingSpeakerSamples)
                            pendingSpeakerSamples.clear()
                            _speakerVoiceState.value = SpeakerVoiceUiState(
                                profile = saved,
                                pendingSamplesCount = 0,
                                isRecordingSample = false,
                                feedbackMessage = "Voice registered! Lock enabled (${saved.sensitivity.label} · ${"%.2f".format(java.util.Locale.US, saved.threshold)}).",
                                isError = false
                            )
                        } else {
                            val recorded = pendingSpeakerSamples.size
                            _speakerVoiceState.value = _speakerVoiceState.value.copy(
                                pendingSamplesCount = recorded,
                                isRecordingSample = false,
                                feedbackMessage = "Sample $recorded of ${SpeakerVoiceProfile.REQUIRED_SAMPLES} saved. Record the next sample.",
                                isError = false
                            )
                        }
                    }

                    is VoiceCaptureOutcome.Failure -> {
                        _speakerVoiceState.value = _speakerVoiceState.value.copy(
                            pendingSamplesCount = pendingSpeakerSamples.size,
                            isRecordingSample = false,
                            feedbackMessage = outcome.userMessage,
                            isError = true
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _speakerVoiceState.value = _speakerVoiceState.value.copy(
                    pendingSamplesCount = pendingSpeakerSamples.size,
                    isRecordingSample = false,
                    feedbackMessage = "Could not record voice sample. Please try again.",
                    isError = true
                )
            } finally {
                resumeWakeAfterManualMic()
            }
        }
    }

    fun setSpeakerSensitivity(sensitivity: SpeakerSensitivity) {
        speakerProfileStore.setSensitivity(sensitivity)
        _speakerVoiceState.value = _speakerVoiceState.value.copy(
            profile = speakerProfileStore.getProfile(),
            feedbackMessage = "Sensitivity set to ${sensitivity.label} (threshold ${"%.2f".format(java.util.Locale.US, sensitivity.threshold)}).",
            isError = false
        )
    }

    fun setOnlyRespondToMyVoice(enabled: Boolean) {
        val current = speakerProfileStore.getProfile()
        if (enabled && !current.isRegistered) {
            _speakerVoiceState.value = _speakerVoiceState.value.copy(
                profile = current,
                feedbackMessage = "Please record 3 voice samples first.",
                isError = true
            )
            return
        }
        speakerProfileStore.setOnlyRespondToMyVoice(enabled)
        _speakerVoiceState.value = _speakerVoiceState.value.copy(
            profile = speakerProfileStore.getProfile(),
            feedbackMessage = if (enabled) {
                "Only responding to your registered voice (${current.sensitivity.label})."
            } else {
                "Speaker voice lock turned off. Responding to all voices."
            },
            isError = false
        )
    }

    fun clearSpeakerProfile() {
        pendingSpeakerSamples.clear()
        speakerProfileStore.clear()
        _speakerVoiceState.value = SpeakerVoiceUiState(
            profile = speakerProfileStore.getProfile(),
            pendingSamplesCount = 0,
            isRecordingSample = false,
            feedbackMessage = "Voice profile cleared.",
            isError = false
        )
    }

    // --- Voice & Preferences ---

    fun onCommandDraftChanged(text: String) {
        _commandDraft.value = text
    }

    fun setLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            val warning = voiceReply.checkLanguagePack(language)
            _uiState.value = _uiState.value.copy(ttsWarning = warning)
        }
    }

    fun setSpeechRecognitionMode(mode: SpeechRecognitionMode) {
        speechInput.setSpeechRecognitionMode(mode)
        viewModelScope.launch {
            prefsRepo.setSpeechRecognitionMode(mode)
            prefsRepo.setLanguage(mode.fallbackVoiceLanguage)
            val warning = voiceReply.checkLanguagePack(mode.fallbackVoiceLanguage)
            _uiState.value = _uiState.value.copy(ttsWarning = warning)
        }
    }

    fun setKeepScreenOnWhileWorking(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setKeepScreenOnWhileWorking(enabled)
        }
    }

    fun setKeepScreenOnWhileMicActive(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setKeepScreenOnWhileMicActive(enabled)
        }
    }

    fun cancelActiveTask() {
        voiceReply.stop()
        activeCommandJob?.cancel()
        activeCommandJob = null
        activeCommandNorm = null
        reactConfirmDeferred?.complete(false)
        reactConfirmDeferred = null
        _pendingVerification.value = null
        AgentOverlayBridge.hide()
        TtsEchoGuard.setTaskRunning(false)
        com.example.service.ScreenAwakeManager.setTaskRunning(false)
        com.example.service.FloatingBubbleBridge.update(
            isTaskRunning = false,
            stepStatus = "Cancelled"
        )
        _phase.value = AgentPhase.Idle
        // Keep manual continuous mic state untouched; resume waiting silently if ON.
        speechInput.scheduleNextTurnIfContinuous(120L)
    }

    fun startVoiceAliasCapture() {
        voiceReply.stop()
        speechInput.stopListening()
        pauseWakeForManualMic()
        capturePurpose = SpeechCapturePurpose.ENROLL_VOICE_ALIAS
        _uiState.value = _uiState.value.copy(
            isCapturingVoiceAlias = true,
            capturedVoiceAliasText = "",
            voiceAliasStatusMessage = "Speak your shortcut phrase now…"
        )
        speechInput.startListening(
            language = preferences.value.language,
            speechMode = preferences.value.speechRecognitionMode,
            rawCapture = true
        )
    }

    fun saveVoiceAlias(heardPhrase: String, targetCommand: String, targetLabel: String): Boolean {
        val ok = com.example.data.VoiceAliasStore.addOrUpdate(
            context = context,
            heardPhrase = heardPhrase,
            targetCommand = targetCommand,
            targetLabel = targetLabel
        )
        _uiState.value = _uiState.value.copy(
            capturedVoiceAliasText = if (ok) "" else heardPhrase,
            voiceAliasStatusMessage = if (ok) {
                "Saved! Saying \"$heardPhrase\" now triggers $targetLabel in <1ms."
            } else {
                "Could not save shortcut. Try a longer phrase."
            }
        )
        return ok
    }

    fun deleteVoiceAlias(id: String) {
        com.example.data.VoiceAliasStore.remove(context, id)
        _uiState.value = _uiState.value.copy(
            voiceAliasStatusMessage = "Shortcut deleted."
        )
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSpeak(enabled) }
    }

    fun setAlwaysUseGemini(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAlwaysUseGemini(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            prefsRepo.setSpeechRate(rate)
            voiceReply.updateSpeechRate(rate)
        }
    }

    fun testVoice() {
        val lang = preferences.value.language
        voiceReply.speak(lang.testPhrase, lang)
    }

    fun stopSpeaking() {
        voiceReply.stop()
        if (_phase.value is AgentPhase.Speaking) {
            _phase.value = AgentPhase.Idle
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWakeWordEnabled(enabled)
            if (enabled) {
                WakeWordService.start(context)
            } else {
                WakeWordService.stop(context)
            }
        }
    }

    private fun preWarmNetworkConnections() {
        viewModelScope.launch(Dispatchers.IO) {
            val groqKey = groqKeyStore.getApiKey()
            if (groqKey.isNotBlank()) {
                groqClient.preWarmAndCacheModel(
                    apiKey = groqKey,
                    cachedModel = groqKeyStore.getSelectedModel(),
                    onModelSelected = { modelId ->
                        groqKeyStore.saveSelectedModel(modelId)
                        syncGroqSelectedModel()
                    }
                )
            }
            if (keyStore.hasApiKey()) {
                HttpClientProvider.warmTlsConnection(GeminiCommandParser.GEMINI_WARMUP_URL)
            }
        }
    }

    fun addQuickShortcut(trigger: String, kind: ShortcutActionKind, target: String): Boolean =
        shortcutsStore.addOrUpdate(trigger, kind, target)

    fun removeQuickShortcut(id: String) {
        shortcutsStore.remove(id)
    }

    fun interruptAndListen() {
        voiceReply.stop()
        activeCommandJob?.cancel()
        activeCommandJob = null
        activeCommandNorm = null
        reactConfirmDeferred?.complete(false)
        reactConfirmDeferred = null
        _pendingVerification.value = null
        AgentOverlayBridge.hide()
        TtsEchoGuard.setTaskRunning(false)
        speechInput.destroy()
        capturePurpose = SpeechCapturePurpose.COMMAND
        _phase.value = AgentPhase.Idle

        // When "Jarvis On" foreground listener is active, reuse its single SpeechRecognizer
        // so the main UI orb never blocks or kills the background wake-word loop.
        if (WakeWordBridge.state.value.isRunning) {
            manualMicPausedWake = false
            WakeWordService.listenNowOrInterrupt(context)
            return
        }

        pauseWakeForManualMic()
        speechInput.setContinuousMode(false, preferences.value.language)
        com.example.data.MicStateRepository.setManualEnabled(context, true)
        com.example.service.ContinuousMicService.start(context)
    }

    fun toggleListening() {
        val wakeState = WakeWordBridge.state.value
        val isBusy = _phase.value is AgentPhase.Speaking ||
            _phase.value is AgentPhase.Executing ||
            _phase.value is AgentPhase.Thinking ||
            TtsEchoGuard.isHardLocked() ||
            wakeState.phase == WakeWordPhase.SPEAKING ||
            wakeState.phase == WakeWordPhase.EXECUTING

        if (isBusy) {
            // Instant barge-in: stop TTS/active task and switch cleanly to listening.
            interruptAndListen()
        } else if (wakeState.isRunning) {
            // Share the single foreground recognizer with zero mic conflict.
            manualMicPausedWake = false
            if (wakeState.phase == WakeWordPhase.LISTENING_COMMAND ||
                wakeState.phase == WakeWordPhase.ACKNOWLEDGING
            ) {
                WakeWordService.returnToWakeWord(context)
            } else {
                voiceReply.stop()
                WakeWordService.listenNowOrInterrupt(context)
            }
        } else if (com.example.data.MicStateRepository.isManualEnabled()) {
            // Explicit manual tap OFF
            toggleContinuousMicMode(false)
        } else {
            // Explicit manual tap ON (starts sticky foreground service immediately while foregrounded)
            toggleContinuousMicMode(true)
        }
    }

    fun startListeningAfterPermission() {
        voiceReply.stop()
        capturePurpose = SpeechCapturePurpose.COMMAND
        if (WakeWordBridge.state.value.isRunning) {
            manualMicPausedWake = false
            WakeWordService.listenNowOrInterrupt(context)
            return
        }
        toggleContinuousMicMode(true)
    }

    fun showAccessibilityDisclosure() {
        _showDisclosureDialog.value = true
    }

    fun dismissAccessibilityDisclosure() {
        _showDisclosureDialog.value = false
    }

    fun acceptAccessibilityDisclosure() {
        _showDisclosureDialog.value = false
        viewModelScope.launch { prefsRepo.setDisclosureAccepted(true) }
        AccessibilityBridge.openAccessibilitySettings(context)
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepo.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepo.clearAll() }
    }

    fun runQuickAction(type: AgentActionType, target: String? = null, label: String) {
        val action = AgentAction(type = type, target = target, delayMs = 0, description = label)
        val lang = preferences.value.language
        val quickPlan = ParsedCommandPlan(
            intent = label,
            language = lang,
            reply = label,
            actions = listOf(action),
            rawJson = """{"intent":"$label","actions":[{"type":"${type.jsonName}","target":"${target.orEmpty()}"}]}""",
            source = CommandSource.QUICK,
            modelUsed = "offline"
        )
        val needsPassphrase = commandExecutor.requiresOwnerVerification(quickPlan)
        if (needsPassphrase || commandExecutor.requiresSafetyConfirmation(quickPlan)) {
            promptOwnerVerification(label, quickPlan, requiresPassphrase = needsPassphrase)
            return
        }
        viewModelScope.launch {
            TtsEchoGuard.setTaskRunning(true)
            try {
                _phase.value = AgentPhase.Executing(label, label)
                val result = AccessibilityBridge.executeAction(context, action)
                if (result.needsAccessibility) {
                    val guidance = AppPermissionsHelper.accessibilityMissingSpeech(lang)
                    _showDisclosureDialog.value = false
                    AppPermissionsHelper.openAccessibilitySettings(context)
                    _phase.value = AgentPhase.Error(guidance)
                    if (preferences.value.autoSpeak) {
                        voiceReply.speak(guidance, lang)
                    }
                } else if (!result.succeeded) {
                    _phase.value = AgentPhase.Error(result.message)
                } else {
                    _phase.value = AgentPhase.Idle
                    if (preferences.value.autoSpeak) {
                        voiceReply.speak(result.message, lang)
                    }
                }
            } finally {
                TtsEchoGuard.setTaskRunning(false)
            }
        }
    }

    fun submitCommand(
        rawInput: String,
        fromVoice: Boolean = false,
        bypassLocationPrompt: Boolean = false
    ) {
        val transcript = rawInput.trim()
        if (transcript.length < 2) {
            Log.d(TAG, "Ignored empty or too-short command: \"$transcript\"")
            return
        }
        val normalized = transcript.lowercase().replace(Regex("\\s+"), " ")
        val isBargeIn = isBargeInWord(normalized)
        if (isBargeIn && (TtsEchoGuard.isHardLocked() || _phase.value is AgentPhase.Speaking || _phase.value is AgentPhase.Executing)) {
            interruptAndListen()
            return
        }
        if (fromVoice && (TtsEchoGuard.isHardLocked() || TtsEchoGuard.isLikelyEcho(transcript))) {
            Log.i(TAG, "Blocked suspected TTS echo or voice input during lock: \"$transcript\"")
            return
        }

        if (TtsEchoGuard.isTaskRunning.get() && normalized == activeCommandNorm) {
            Log.i(TAG, "Ignored duplicate command while executing: \"$transcript\"")
            return
        }

        // Immediately display the exact recognized/submitted command visibly on screen.
        _liveRecognized.value = transcript to true

        // Lazily request runtime location permission ONLY when the user asks a nearby-places query.
        if (!bypassLocationPrompt &&
            QuickCommandParser.isNearbyPlacesQuery(transcript) &&
            !NearbyLocationHelper.hasLocationPermission(context)
        ) {
            _commandDraft.value = transcript
            _pendingLocationQuery.value = transcript
            return
        }

        // Cancel any previous pending task/coroutine before starting this explicit new command.
        activeCommandJob?.cancel()
        reactConfirmDeferred?.complete(false)
        reactConfirmDeferred = null
        _pendingVerification.value = null
        AgentOverlayBridge.hide()

        _commandDraft.value = ""
        speechInput.destroy()
        voiceReply.stop()

        activeCommandNorm = normalized
        val newJob = viewModelScope.launch {
            val myJob = coroutineContext[Job]
            TtsEchoGuard.setTaskRunning(true)
            try {
                val prefs = preferences.value
                ConversationMemory.addUserTurn(transcript)

                val quickPlan = QuickCommandParser.tryParse(transcript, prefs.language, context)
                val isDirectLocal = QuickCommandParser.isDirectLocalActionPlan(quickPlan)

                // Always execute QuickCommandParser local actions (settings, apps, torch, volume, time/date/battery, LAN devices) FIRST both online & offline.
                if (isDirectLocal && quickPlan != null) {
                    val reqPass = commandExecutor.requiresOwnerVerification(quickPlan)
                    if (reqPass || commandExecutor.requiresSafetyConfirmation(quickPlan)) {
                        promptOwnerVerification(transcript, quickPlan, requiresPassphrase = reqPass)
                        return@launch
                    }
                    executeVerifiedPlanSuspending(transcript, quickPlan)
                    return@launch
                }

                // Local conversational replies are exact matches only and never execute device actions.
                com.example.ai.HasiniConversation.reply(
                    transcript, prefs.language == com.example.model.VoiceLanguage.TELUGU
                )?.let { reply ->
                    val conversationPlan = ParsedCommandPlan(
                        intent = "Conversation", language = prefs.language, reply = reply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Conversation")),
                        rawJson = org.json.JSONObject().put("reply", reply).toString(),
                        source = CommandSource.OFFLINE_BRAIN, modelUsed = "Hasini Conversation v2"
                    )
                    executeVerifiedPlanSuspending(transcript, conversationPlan)
                    return@launch
                }

                // Structured daily tasks automation (Swiggy / Zomato food ordering & Rapido ride booking).
                // Strictly pauses BEFORE final payment or "Book" tap for explicit user confirmation.
                val dailyTask = com.example.service.DailyTasksAutomation.parseRequest(transcript)
                if (dailyTask != null) {
                    _phase.value = AgentPhase.Executing(transcript, "Starting task…")
                    val result = com.example.service.DailyTasksAutomation.execute(
                        context = context,
                        request = dailyTask,
                        language = prefs.language,
                        onStepStart = { step ->
                            _phase.value = AgentPhase.Executing(transcript, step)
                        }
                    )
                    val plan = ParsedCommandPlan(
                        intent = result.intentLabel,
                        language = prefs.language,
                        reply = result.spokenReply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = result.intentLabel)),
                        rawJson = org.json.JSONObject()
                            .put("intent", result.intentLabel)
                            .put("awaits_confirmation", result.awaitsConfirmation)
                            .put("summary", result.rawSummary)
                            .put("reply", result.spokenReply)
                            .toString(2),
                        source = CommandSource.QUICK,
                        modelUsed = "daily-tasks-automation"
                    )
                    executeVerifiedPlanSuspending(transcript, plan)
                    return@launch
                }

                // Universal cross-app automation (Gmail, Amazon, Flipkart, YouTube, Facebook, Gemini/ChatGPT/Meta AI).
                // Always announces app actions and pauses for voice confirmation before Send/Buy/Post/Order.
                val crossAppReq = com.example.service.CrossAppAutomation.parseRequest(transcript)
                if (crossAppReq != null) {
                    _phase.value = AgentPhase.Executing(transcript, "Opening app…")
                    val result = com.example.service.CrossAppAutomation.execute(
                        context = context,
                        request = crossAppReq,
                        language = prefs.language,
                        onStepStart = { step ->
                            _phase.value = AgentPhase.Executing(transcript, step)
                        }
                    )
                    val plan = ParsedCommandPlan(
                        intent = result.intentLabel,
                        language = prefs.language,
                        reply = result.spokenReply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = result.intentLabel)),
                        rawJson = org.json.JSONObject()
                            .put("intent", result.intentLabel)
                            .put("awaits_confirmation", result.awaitsConfirmation)
                            .put("summary", result.rawSummary)
                            .put("reply", result.spokenReply)
                            .toString(2),
                        source = CommandSource.QUICK,
                        modelUsed = "cross-app-automation"
                    )
                    executeVerifiedPlanSuspending(transcript, plan)
                    return@launch
                }

                // Screen Summarizer (reads visible Accessibility text -> concise Groq/Gemini summary).
                if (PowerCommandRouter.isScreenSummarizeRequest(transcript)) {
                    _phase.value = AgentPhase.Thinking(transcript)
                    val summary = PowerCommandRouter.summarizeCurrentScreen(
                        context = context,
                        rawTranscript = transcript,
                        commandExecutor = commandExecutor,
                        preferredLanguage = prefs.language,
                        preferredEngine = prefs.preferredAiEngine
                    )
                    val summaryPlan = ParsedCommandPlan(
                        intent = "Summarize current screen",
                        language = prefs.language,
                        reply = summary.reply,
                        actions = listOf(AgentAction(AgentActionType.SUMMARIZE_SCREEN, description = "Screen summary")),
                        rawJson = org.json.JSONObject().put("reply", summary.reply).toString(2),
                        source = summary.source,
                        modelUsed = summary.modelUsed
                    )
                    executeVerifiedPlanSuspending(transcript, summaryPlan)
                    return@launch
                }

                // Smart Clipboard Summarizer ("summarize what I copied").
                if (PowerCommandRouter.isClipboardSummarizeRequest(transcript)) {
                    _phase.value = AgentPhase.Thinking(transcript)
                    val summary = PowerCommandRouter.summarizeClipboard(
                        context = context,
                        commandExecutor = commandExecutor,
                        preferredLanguage = prefs.language,
                        preferredEngine = prefs.preferredAiEngine
                    )
                    val summaryPlan = ParsedCommandPlan(
                        intent = "Summarize clipboard",
                        language = prefs.language,
                        reply = summary.reply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Clipboard summary")),
                        rawJson = org.json.JSONObject().put("reply", summary.reply).toString(2),
                        source = summary.source,
                        modelUsed = summary.modelUsed
                    )
                    executeVerifiedPlanSuspending(transcript, summaryPlan)
                    return@launch
                }

                // 0ms power features: WhatsApp/SMS read & reply, routines, notes & expenses, ringer/DND controls.
                val powerPlan = PowerCommandRouter.tryMatchLocalPlan(context, transcript, prefs.language)
                if (powerPlan != null) {
                    val reqPass = commandExecutor.requiresOwnerVerification(powerPlan)
                    if (reqPass || commandExecutor.requiresSafetyConfirmation(powerPlan)) {
                        promptOwnerVerification(transcript, powerPlan, requiresPassphrase = reqPass)
                        return@launch
                    }
                    executeVerifiedPlanSuspending(transcript, powerPlan)
                    return@launch
                }

                // 0ms custom local shortcuts (e.g., "Amma" -> phone number, "Office" -> map link).
                val shortcutPlan = shortcutsStore.matchAsPlan(transcript, prefs.language)
                if (shortcutPlan != null) {
                    val reqPass = commandExecutor.requiresOwnerVerification(shortcutPlan)
                    if (reqPass || commandExecutor.requiresSafetyConfirmation(shortcutPlan)) {
                        promptOwnerVerification(transcript, shortcutPlan, requiresPassphrase = reqPass)
                        return@launch
                    }
                    executeVerifiedPlanSuspending(transcript, shortcutPlan)
                    return@launch
                }

                // Payment Mode: safely disable AccessibilityService via disableSelf() for UPI apps.
                if (QuickCommandParser.isPaymentModeCommand(transcript)) {
                    val ok = AccessibilityBridge.triggerPaymentMode(context)
                    val reply = when {
                        ok && prefs.language == VoiceLanguage.TELUGU ->
                            "పేమెంట్ మోడ్ ఆన్ చేశాను. యూపీఐ యాప్స్ సురక్షితంగా వాడుకోవచ్చు."
                        ok -> "Payment mode is on. Accessibility service paused for UPI apps."
                        prefs.language == VoiceLanguage.TELUGU ->
                            "పేమెంట్ మోడ్ కోసం యాక్సెసిబిలిటీ సెట్టింగ్స్ తెరిచాను."
                        else -> "Opened Accessibility Settings so you can pause it for Payment Mode."
                    }
                    val payPlan = ParsedCommandPlan(
                        intent = "Payment Mode",
                        language = prefs.language,
                        reply = reply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Payment Mode (disableSelf)")),
                        rawJson = org.json.JSONObject().put("action", "PAYMENT_MODE").put("reply", reply).toString(2),
                        source = CommandSource.QUICK,
                        modelUsed = "local-system"
                    )
                    executeVerifiedPlanSuspending(transcript, payPlan)
                    return@launch
                }

                // Voice fallback: open the latest nearby-places results in Google Maps.
                if (QuickCommandParser.isOpenLastMapsQuery(transcript)) {
                    val lastSuggestion = NearbyMapsBridge.lastSuggestion.value
                    if (lastSuggestion != null) {
                        val opened = NearbyLocationHelper.openInGoogleMaps(context, lastSuggestion)
                        val reply = if (opened) {
                            when (prefs.language) {
                                VoiceLanguage.TELUGU -> "గూగుల్ మ్యాప్స్‌లో ${lastSuggestion.query} చూపిస్తున్నాను."
                                VoiceLanguage.ENGLISH -> "Opening ${lastSuggestion.query} in Google Maps."
                            }
                        } else {
                            when (prefs.language) {
                                VoiceLanguage.TELUGU -> "ఇప్పుడు గూగుల్ మ్యాప్స్ తెరవలేకపోయాను."
                                VoiceLanguage.ENGLISH -> "Couldn't open Google Maps right now."
                            }
                        }
                        val mapsPlan = ParsedCommandPlan(
                            intent = "Open in Google Maps",
                            language = prefs.language,
                            reply = reply,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Opened Google Maps")),
                            rawJson = org.json.JSONObject()
                                .put("maps_uri", lastSuggestion.buildGeoUri().toString())
                                .put("reply", reply)
                                .toString(2),
                            source = CommandSource.QUICK,
                            modelUsed = "local-maps"
                        )
                        executeVerifiedPlanSuspending(transcript, mapsPlan)
                        return@launch
                    }
                }

                // Location-aware nearby places (theaters, malls, food courts, hotels).
                if (quickPlan == null && QuickCommandParser.isNearbyPlacesQuery(transcript)) {
                    val nearbyKeys = fallbackKeyStore.snapshot()
                    val hasAnyKey = keyStore.hasApiKey() ||
                        groqKeyStore.hasApiKey() ||
                        nearbyKeys.hasOpenRouter ||
                        nearbyKeys.hasCloudflare ||
                        nearbyKeys.hasMistral
                    val category = QuickCommandParser.extractNearbyPlaceCategory(transcript)
                    _phase.value = AgentPhase.Thinking("Finding nearby $category…")

                    val hasLocPerm = NearbyLocationHelper.hasLocationPermission(context)
                    val place = if (hasLocPerm) NearbyLocationHelper.fetchCurrentPlace(context) else null
                    val areaLabel = place?.fullLabel?.ifBlank { place.cityName }.orEmpty()
                    val suggestion = NearbyMapsSuggestion(
                        query = category,
                        areaLabel = areaLabel,
                        latitude = place?.latitude,
                        longitude = place?.longitude
                    )
                    NearbyMapsBridge.publish(suggestion)

                    val isOnlineNearby = com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(getApplication())
                    if (!isOnlineNearby || !hasAnyKey) {
                        NearbyLocationHelper.openInGoogleMaps(context, suggestion)
                        val reply = when (prefs.language) {
                            VoiceLanguage.TELUGU -> "గూగుల్ మ్యాప్స్‌లో దగ్గరలోని $category చూపిస్తున్నాను."
                            VoiceLanguage.ENGLISH -> "Opening nearby $category in Google Maps."
                        }
                        val mapsPlan = ParsedCommandPlan(
                            intent = "Nearby $category (Maps)",
                            language = prefs.language,
                            reply = reply,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Opened Google Maps")),
                            rawJson = org.json.JSONObject()
                                .put("location", areaLabel)
                                .put("maps_uri", suggestion.buildGeoUri().toString())
                                .put("reply", reply)
                                .toString(2),
                            source = CommandSource.QUICK,
                            modelUsed = "local-maps"
                        )
                        executeVerifiedPlanSuspending(transcript, mapsPlan)
                        return@launch
                    }

                    try {
                        val (reply, modelUsed, source) = commandExecutor.answerQuestionWithRouting(
                            question = transcript,
                            preferredLanguage = prefs.language,
                            preferredEngine = prefs.preferredAiEngine,
                            recentTurns = ConversationMemory.recentTurns(),
                            allowWebSearch = true,
                            locationContext = place?.toPromptContext()
                        )
                        val finalReply = if (!hasLocPerm && areaLabel.isBlank()) {
                            val hint = when (prefs.language) {
                                VoiceLanguage.TELUGU -> " ఖచ్చితమైన ఏరియా ఫలితాల కోసం లొకేషన్ అనుమతి ఇవ్వండి."
                                VoiceLanguage.ENGLISH -> " Allow location access for exact area results."
                            }
                            "$reply$hint"
                        } else {
                            reply
                        }
                        val nearbyPlan = ParsedCommandPlan(
                            intent = if (areaLabel.isNotBlank()) "Nearby $category · $areaLabel" else "Nearby $category",
                            language = prefs.language,
                            reply = finalReply,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Nearby places search")),
                            rawJson = org.json.JSONObject()
                                .put("area", areaLabel)
                                .put("query", category)
                                .put("maps_uri", suggestion.buildGeoUri().toString())
                                .put("reply", finalReply)
                                .toString(2),
                            source = source,
                            modelUsed = modelUsed
                        )
                        executeVerifiedPlanSuspending(transcript, nearbyPlan)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val detail = e.localizedMessage ?: e.javaClass.simpleName
                        Log.w(TAG, "Nearby places search fallback to Maps: $detail")
                        com.example.data.GeminiDiagnosticsLog.recordFailure("Nearby Places", null, detail)
                        NearbyLocationHelper.openInGoogleMaps(context, suggestion)
                        val fallbackReply = when (prefs.language) {
                            VoiceLanguage.TELUGU -> "ప్రస్తుతం వివరాలు తీసుకురాలేకపోయాను. గూగుల్ మ్యాప్స్‌లో దగ్గరలోని $category తెరుస్తున్నాను."
                            VoiceLanguage.ENGLISH -> "Opening nearby $category in Google Maps so you can view directions right away."
                        }
                        val mapsPlan = ParsedCommandPlan(
                            intent = "Nearby $category (Maps fallback)",
                            language = prefs.language,
                            reply = fallbackReply,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Maps fallback")),
                            rawJson = org.json.JSONObject()
                                .put("maps_uri", suggestion.buildGeoUri().toString())
                                .put("reply", fallbackReply)
                                .toString(2),
                            source = CommandSource.QUICK,
                            modelUsed = "local-maps"
                        )
                        executeVerifiedPlanSuspending(transcript, mapsPlan)
                    }
                    return@launch
                }

                // Route live web-search queries directly to Gemini Search Grounding,
                // and general conversational/Q&A questions with preferred AI engine + Groq fallback.
                val fallbackSnap = fallbackKeyStore.snapshot()
                val hasAnyAiKey = keyStore.hasApiKey() ||
                    groqKeyStore.hasApiKey() ||
                    fallbackSnap.hasOpenRouter ||
                    fallbackSnap.hasCloudflare ||
                    fallbackSnap.hasMistral
                val exportCmd = quickPlan == null && QuickCommandParser.extractExportCommand(transcript) != null
                if (exportCmd) {
                    val kind = QuickCommandParser.extractExportCommand(transcript)!!
                    _phase.value = AgentPhase.Thinking("Exporting ${kind.name.lowercase().replace('_', ' ')}…")
                    val reply = commandExecutor.handleExportVoiceCommand(kind, prefs.language)
                    val exportPlan = ParsedCommandPlan(
                        intent = "Export: ${kind.name.replace('_', ' ')}",
                        language = prefs.language,
                        reply = reply,
                        actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = reply)),
                        rawJson = org.json.JSONObject().put("export", kind.name).put("reply", reply).toString(2),
                        source = CommandSource.QUICK,
                        modelUsed = "Local Export Engine"
                    )
                    executeVerifiedPlanSuspending(transcript, exportPlan)
                    return@launch
                }
                val isOnline = com.example.ai.MultiProviderFallbackClient.isNetworkAvailable(getApplication())
                val isWorkflow = quickPlan == null && QuickCommandParser.isStructuredWorkflowQuery(transcript)
                val isLiveSearch = quickPlan == null && QuickCommandParser.isRealTimeSearchQuery(transcript)
                val isGeneralQa = quickPlan == null && (isWorkflow || isLiveSearch || QuickCommandParser.isGeneralQuestion(transcript))
                if (isGeneralQa) {
                    if (isWorkflow) {
                        val workflowKind = com.example.ai.WorkflowPromptTemplates.detectWorkflow(transcript)
                        val taskLabel = workflowKind?.label ?: "Multi-Step Task"
                        _phase.value = AgentPhase.Thinking("1. Planning: $taskLabel…")
                        try {
                            val result = commandExecutor.runAutonomousWorkflow(
                                goal = transcript,
                                preferredLanguage = prefs.language,
                                preferredEngine = prefs.preferredAiEngine,
                                recentTurns = ConversationMemory.recentTurns(),
                                allowWebSearch = true,
                                locationContext = null,
                                onPlanReady = { planLine, _ ->
                                    _phase.value = AgentPhase.Thinking(planLine)
                                }
                            )
                            val qaPlan = ParsedCommandPlan(
                                intent = result.workflowKind?.label ?: "5-Step Autonomous Task",
                                language = prefs.language,
                                reply = result.finalOutput,
                                actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "5-step autonomous output")),
                                rawJson = org.json.JSONObject()
                                    .put("workflow", result.workflowKind?.label ?: "MULTI_STEP")
                                    .put("requires_approval", result.requiresApproval)
                                    .put("official_portal", result.officialPortalUrl ?: "")
                                    .put("reply", result.finalOutput)
                                    .toString(2),
                                source = result.source,
                                modelUsed = result.modelUsed
                            )
                            executeVerifiedPlanSuspending(
                                transcript = transcript,
                                plan = qaPlan,
                                ttsOverride = result.spokenFinalSummary,
                                agentLoopSteps = result.steps,
                                requiresApproval = result.requiresApproval,
                                approvalPrompt = result.approvalPrompt.takeIf { it.isNotBlank() },
                                officialPortalLabel = result.officialPortalLabel,
                                officialPortalUrl = result.officialPortalUrl
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val detail = e.localizedMessage ?: "Workflow failed"
                            Log.w(TAG, "Autonomous workflow error: $detail", e)
                            GeminiDiagnosticsLog.recordFailure("Autonomous Workflow", null, detail)
                            val msg = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, null)
                            commandExecutor.recordError(transcript, prefs.language, detail)
                            ConversationMemory.addAssistantTurn(msg)
                            _phase.value = AgentPhase.Error(msg)
                            if (prefs.autoSpeak) {
                                speechInput.destroy()
                                voiceReply.speak(msg, prefs.language)
                            }
                        }
                        return@launch
                    }
                    if (!isOnline || !hasAnyAiKey) {
                        val (offlineText, offlineModel, offlineSource) =
                            com.example.ai.MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                                context = context,
                                question = transcript,
                                preferredLanguage = prefs.language,
                                agentName = AgentNameStore.getName(context),
                                structuredMode = false
                            )
                        val offlinePlan = ParsedCommandPlan(
                            intent = if (offlineSource == CommandSource.OFFLINE_GEMMA) "Offline Gemma" else "Offline Brain",
                            language = prefs.language,
                            reply = offlineText,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Offline reply")),
                            rawJson = org.json.JSONObject()
                                .put("engine", offlineSource.label)
                                .put("model", offlineModel)
                                .put("reply", offlineText)
                                .toString(2),
                            source = offlineSource,
                            modelUsed = offlineModel
                        )
                        executeVerifiedPlanSuspending(transcript, offlinePlan)
                        return@launch
                    }
                    _phase.value = AgentPhase.Thinking(if (isLiveSearch) "Searching web: $transcript" else transcript)
                    try {
                        val livePlace = if (isLiveSearch && NearbyLocationHelper.hasLocationPermission(context)) {
                            NearbyLocationHelper.fetchCurrentPlace(context)
                        } else {
                            null
                        }
                        val (reply, modelUsed, source) = commandExecutor.answerQuestionWithRouting(
                            question = transcript,
                            preferredLanguage = prefs.language,
                            preferredEngine = prefs.preferredAiEngine,
                            recentTurns = ConversationMemory.recentTurns(),
                            allowWebSearch = true,
                            locationContext = livePlace?.toPromptContext()
                        )
                        val qaPlan = ParsedCommandPlan(
                            intent = if (isLiveSearch) "Live web search" else "Conversational answer",
                            language = prefs.language,
                            reply = reply,
                            actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = "Spoken reply")),
                            rawJson = org.json.JSONObject().put("reply", reply).toString(2),
                            source = source,
                            modelUsed = modelUsed
                        )
                        executeVerifiedPlanSuspending(transcript, qaPlan)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: GeminiApiException) {
                        Log.w(TAG, "AI Q&A error: ${e.technicalDetail}")
                        val msg = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(prefs.language, e.httpCode)
                        commandExecutor.recordError(transcript, prefs.language, e.technicalDetail)
                        ConversationMemory.addAssistantTurn(msg)
                        _phase.value = AgentPhase.Error(msg)
                        if (prefs.autoSpeak) {
                            speechInput.destroy()
                            voiceReply.speak(msg, prefs.language)
                        }
                    } catch (e: Exception) {
                        val detail = e.localizedMessage ?: "Conversational Q&A failed"
                        Log.w(TAG, "AI Q&A unexpected error: $detail", e)
                        GeminiDiagnosticsLog.recordFailure("Conversational Q&A", null, detail)
                        val msg = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, null)
                        commandExecutor.recordError(transcript, prefs.language, detail)
                        ConversationMemory.addAssistantTurn(msg)
                        _phase.value = AgentPhase.Error(msg)
                        if (prefs.autoSpeak) {
                            speechInput.destroy()
                            voiceReply.speak(msg, prefs.language)
                        }
                    }
                    return@launch
                }

                val useReAct = isOnline && hasAnyAiKey && (quickPlan == null || prefs.alwaysUseGemini)

                if (useReAct) {
                    runReActGoal(transcript, prefs, fallbackQuickPlan = quickPlan)
                    return@launch
                }

                val plan = try {
                    commandExecutor.planCommand(
                        rawTranscript = transcript,
                        preferredLanguage = prefs.language,
                        alwaysUseGemini = prefs.alwaysUseGemini,
                        preferredEngine = prefs.preferredAiEngine,
                        onThinking = { text -> _phase.value = AgentPhase.Thinking(text) }
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiApiException) {
                    Log.w(TAG, "AI API unavailable: ${e.technicalDetail}")
                    if (quickPlan != null) {
                        val notice = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, e.httpCode)
                        executeVerifiedPlanSuspending(transcript, quickPlan.copy(reply = "${quickPlan.reply} $notice"))
                        return@launch
                    }
                    val msg = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(prefs.language, e.httpCode)
                    commandExecutor.recordError(transcript, prefs.language, e.technicalDetail)
                    ConversationMemory.addAssistantTurn(msg)
                    _phase.value = AgentPhase.Error(msg)
                    if (prefs.autoSpeak) {
                        speechInput.destroy()
                        voiceReply.speak(msg, prefs.language)
                    }
                    return@launch
                } catch (e: Exception) {
                    val detail = e.localizedMessage ?: "Failed to understand command."
                    Log.e(TAG, "Command parsing failed: $detail", e)
                    GeminiDiagnosticsLog.recordFailure("Command Planner", null, detail)
                    val msg = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, null)
                    commandExecutor.recordError(transcript, prefs.language, detail)
                    ConversationMemory.addAssistantTurn(msg)
                    _phase.value = AgentPhase.Error(msg)
                    if (prefs.autoSpeak) {
                        speechInput.destroy()
                        voiceReply.speak(msg, prefs.language)
                    }
                    return@launch
                }

                val needsPassphrase = commandExecutor.requiresOwnerVerification(plan)
                if (needsPassphrase || commandExecutor.requiresSafetyConfirmation(plan)) {
                    promptOwnerVerification(transcript, plan, requiresPassphrase = needsPassphrase)
                    return@launch
                }

                executeVerifiedPlanSuspending(transcript, plan)
            } finally {
                syncGroqSelectedModel()
                if (activeCommandJob === myJob) {
                    activeCommandJob = null
                    activeCommandNorm = null
                    TtsEchoGuard.setTaskRunning(false)
                }
            }
        }
        activeCommandJob = newJob
    }

    private suspend fun runReActGoal(
        goal: String,
        prefs: UserPreferences,
        fallbackQuickPlan: ParsedCommandPlan? = null
    ) {
        try {
            val result = autonomousRunner.runGoal(
                goal = goal,
                preferredLanguage = prefs.language,
                preferredEngine = prefs.preferredAiEngine,
                onProgress = { step, max, status, _ ->
                    _phase.value = AgentPhase.Executing(goal, "Step $step/$max · $status")
                },
                onSpeakStep = { line, lang ->
                    if (prefs.autoSpeak) {
                        speechInput.destroy()
                        voiceReply.speakAndWait(line, lang, timeoutMs = 10_000L)
                    }
                },
                onConfirmSensitive = { action, desc, requiresPassphrase ->
                    val deferred = CompletableDeferred<Boolean>()
                    reactConfirmDeferred = deferred
                    val stubPlan = ParsedCommandPlan(
                        intent = desc,
                        language = prefs.language,
                        reply = desc,
                        actions = listOf(action),
                        rawJson = "{}",
                        source = CommandSource.GEMINI,
                        modelUsed = GeminiCommandParser.MODEL_NAME
                    )
                    promptOwnerVerification(
                        transcript = goal,
                        plan = stubPlan,
                        requiresPassphrase = requiresPassphrase
                    )
                    deferred.await()
                }
            )

            ConversationMemory.addAssistantTurn(result.finalReply)
            _lastExecution.value = LastExecutionSummary(
                transcript = goal,
                plan = result.toSummaryPlan(),
                stepResults = result.stepResults
            )
            val replyToSpeak = if (result.needsAccessibility) {
                AppPermissionsHelper.openAccessibilitySettings(context)
                AppPermissionsHelper.accessibilityMissingSpeech(result.language)
            } else {
                result.finalReply
            }

            if (prefs.autoSpeak && replyToSpeak.isNotBlank() && (!result.alreadySpoken || result.needsAccessibility)) {
                _phase.value = AgentPhase.Speaking(replyToSpeak)
                speechInput.destroy()
                voiceReply.speak(replyToSpeak, result.language)
            } else if (!result.allSucceeded) {
                _phase.value = AgentPhase.Error(replyToSpeak)
            } else {
                _phase.value = AgentPhase.Idle
            }
        } catch (e: CancellationException) {
            AgentOverlayBridge.hide()
            throw e
        } catch (e: GeminiApiException) {
            AgentOverlayBridge.hide()
            Log.w(TAG, "ReAct Gemini error (code=${e.httpCode}): ${e.technicalDetail}")
            if (fallbackQuickPlan != null) {
                if (commandExecutor.requiresOwnerVerification(fallbackQuickPlan)) {
                    promptOwnerVerification(goal, fallbackQuickPlan, requiresPassphrase = true)
                } else {
                    val notice = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, e.httpCode)
                    executeVerifiedPlanSuspending(
                        goal,
                        fallbackQuickPlan.copy(reply = "${fallbackQuickPlan.reply} $notice")
                    )
                }
                return
            }
            val msg = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(prefs.language, e.httpCode)
            commandExecutor.recordError(goal, prefs.language, e.technicalDetail)
            ConversationMemory.addAssistantTurn(msg)
            _phase.value = AgentPhase.Error(msg)
            if (prefs.autoSpeak) {
                speechInput.destroy()
                voiceReply.speak(msg, prefs.language)
            }
        } catch (e: Exception) {
            AgentOverlayBridge.hide()
            val detail = e.localizedMessage ?: "Autonomous agent step failed."
            Log.e(TAG, "ReAct unexpected error: $detail", e)
            GeminiDiagnosticsLog.recordFailure("ReAct Planner", null, detail)
            val msg = GeminiCommandParser.friendlyUnavailableMessage(prefs.language, null)
            commandExecutor.recordError(goal, prefs.language, detail)
            ConversationMemory.addAssistantTurn(msg)
            _phase.value = AgentPhase.Error(msg)
            if (prefs.autoSpeak) {
                speechInput.destroy()
                voiceReply.speak(msg, prefs.language)
            }
        }
    }

    private fun promptOwnerVerification(
        transcript: String,
        plan: ParsedCommandPlan,
        requiresPassphrase: Boolean
    ) {
        val desc = commandExecutor.sensitiveDescription(plan)
        val prompt = if (requiresPassphrase) {
            when (plan.language) {
                VoiceLanguage.TELUGU -> "భద్రత కోసం మీ రహస్య పాస్‌ఫ్రేజ్ చెప్పండి"
                VoiceLanguage.ENGLISH -> "Please speak or enter your secret passphrase to continue."
            }
        } else {
            when (plan.language) {
                VoiceLanguage.TELUGU -> "$desc చేయాలా? నిర్ధారించండి."
                VoiceLanguage.ENGLISH -> "Confirm $desc before continuing?"
            }
        }
        _pendingVerification.value = PendingVerificationState(
            transcript = transcript,
            plan = plan,
            actionDescription = desc,
            requiresPassphrase = requiresPassphrase
        )
        _phase.value = AgentPhase.Speaking(prompt)
        if (preferences.value.autoSpeak) {
            voiceReply.speak(prompt, plan.language)
        }
    }

    private fun executeVerifiedPlan(transcript: String, plan: ParsedCommandPlan) {
        activeCommandJob?.cancel()
        val norm = transcript.trim().lowercase().replace(Regex("\\s+"), " ")
        activeCommandNorm = norm
        val newJob = viewModelScope.launch {
            val myJob = coroutineContext[Job]
            TtsEchoGuard.setTaskRunning(true)
            try {
                executeVerifiedPlanSuspending(transcript, plan)
            } finally {
                if (activeCommandJob === myJob) {
                    activeCommandJob = null
                    activeCommandNorm = null
                    TtsEchoGuard.setTaskRunning(false)
                }
            }
        }
        activeCommandJob = newJob
    }

    private suspend fun executeVerifiedPlanSuspending(
        transcript: String,
        plan: ParsedCommandPlan,
        ttsOverride: String? = null,
        agentLoopSteps: List<com.example.ai.AgentLoopStep> = emptyList(),
        requiresApproval: Boolean = false,
        approvalPrompt: String? = null,
        officialPortalLabel: String? = null,
        officialPortalUrl: String? = null
    ) {
        // Action-first zero-lag execution: speak confirmation in parallel for direct local actions
        val isInstantLocal = QuickCommandParser.isDirectLocalActionPlan(plan)
        if (isInstantLocal && preferences.value.autoSpeak && plan.reply.isNotBlank() && ttsOverride == null) {
            voiceReply.speak(plan.reply, plan.language)
        }

        val outcome = commandExecutor.executePlan(
            transcript = transcript,
            plan = plan,
            onStepStart = { step -> _phase.value = AgentPhase.Executing(transcript, step) }
        )

        ConversationMemory.addAssistantTurn(outcome.spokenReply)
        if (!outcome.plan.intent.startsWith("Export:") &&
            com.example.service.ReportExportHelper.looksExportable(outcome.plan.reply)
        ) {
            com.example.service.ReportExportHelper.recordLatestReport(
                title = outcome.plan.intent,
                content = outcome.plan.reply
            )
        }
        _lastExecution.value = LastExecutionSummary(
            transcript = outcome.transcript,
            plan = outcome.plan,
            stepResults = outcome.stepResults,
            agentLoopSteps = agentLoopSteps,
            requiresApproval = requiresApproval,
            approvalPrompt = approvalPrompt,
            officialPortalLabel = officialPortalLabel,
            officialPortalUrl = officialPortalUrl
        )

        val replyToSpeak = if (outcome.needsAccessibility) {
            AppPermissionsHelper.openAccessibilitySettings(context)
            AppPermissionsHelper.accessibilityMissingSpeech(outcome.plan.language)
        } else {
            (ttsOverride ?: outcome.spokenReply).trim()
        }

        if (isInstantLocal && !outcome.needsAccessibility && ttsOverride == null) {
            _phase.value = if (!outcome.allSucceeded) {
                AgentPhase.Error(outcome.stepResults.firstOrNull { !it.succeeded }?.message ?: "Action failed.")
            } else {
                AgentPhase.Idle
            }
            speechInput.scheduleNextTurnIfContinuous(90L)
        } else if (preferences.value.autoSpeak && replyToSpeak.isNotBlank()) {
            _phase.value = AgentPhase.Speaking(replyToSpeak)
            voiceReply.speak(replyToSpeak, outcome.plan.language)
        } else if (!outcome.allSucceeded) {
            _phase.value = AgentPhase.Error(
                if (outcome.needsAccessibility) {
                    replyToSpeak
                } else {
                    outcome.stepResults.firstOrNull { !it.succeeded }?.message ?: "Action failed."
                }
            )
            speechInput.scheduleNextTurnIfContinuous(90L)
        } else {
            _phase.value = AgentPhase.Idle
            speechInput.scheduleNextTurnIfContinuous(90L)
        }
    }

    private fun isBargeInWord(normalized: String): Boolean {
        val clean = normalized.replace(Regex("[,.;:!?\"'`]+"), "").trim()
        val triggers = listOf(
            "stop", "aagu", "aapu", "cancel", "wait", "stop it", "stop speaking", "cancel chey",
            "ఆగు", "ఆపు", "వద్దు", "రద్దు", "రుకో", "रुको", "बंद करो", "रद्द"
        )
        return triggers.any { clean == it || clean.startsWith("$it ") }
    }

    override fun onCleared() {
        com.example.data.MicStateRepository.hasActiveUiCollector = false
        com.example.service.FloatingBubbleBridge.registerToggleMicHandler(null)
        com.example.service.FloatingBubbleBridge.registerCancelTaskHandler(null)
        // Do NOT stop ContinuousMicService or reset isMicManuallyEnabled when the Activity clears!
        if (!com.example.data.MicStateRepository.isManualEnabled()) {
            com.example.service.CallStateGuard.stop()
            com.example.service.ScreenAwakeManager.releaseAll()
            resumeWakeAfterManualMic()
        } else {
            com.example.service.ScreenAwakeManager.setTaskRunning(false)
        }
        activeCommandJob?.cancel()
        reactConfirmDeferred?.complete(false)
        speechInput.destroy()
        voiceReply.shutdown()
        super.onCleared()
    }

    companion object {
        private const val TAG = "VoiceAgentVM"
    }
}
