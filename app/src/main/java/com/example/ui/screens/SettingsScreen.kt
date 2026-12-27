package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ShortcutActionKind
import com.example.data.SpeakerVoiceProfile
import com.example.model.AiEnginePreference
import com.example.model.VoiceLanguage
import com.example.ui.MainUiState
import com.example.ui.theme.AmberAi
import com.example.ui.theme.AuroraBgDeep
import com.example.ui.theme.IndigoAccent
import com.example.data.NoteExpenseItem
import com.example.data.RoutineStep
import com.example.data.VoiceRoutine
import com.example.data.SearchProviderKind
import com.example.ui.components.BackupRestoreCard
import com.example.ui.components.BatteryAlertsCard
import com.example.ui.components.BusyModeCard
import com.example.ui.components.CastAndMirrorCard
import com.example.ui.components.FloatingBubbleCard
import com.example.ui.components.LocalDevicesCard
import com.example.ui.components.LocalGemmaCard
import com.example.ui.components.OfflineBrainCard
import com.example.ui.components.FallbackProvidersCard
import com.example.ui.components.NotesExpensesCard
import com.example.ui.components.NotificationReaderCard
import com.example.ui.components.PermissionsCheckCard
import com.example.ui.components.PersonalMemoryCard
import com.example.ui.components.RoutinesCard
import com.example.ui.components.ScreenAwakeGuardCard
import com.example.ui.components.SmartClipboardCard
import com.example.ui.components.SystemHealthCard
import com.example.ui.components.TrainMyVoiceCard
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    hasMicPermission: Boolean,
    onBackToAgent: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAccessibilitySetup: () -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleAlwaysGemini: (Boolean) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestApiKey: (String) -> Unit,
    onClearDiagnostics: () -> Unit,
    onSelectAiEngine: (AiEnginePreference) -> Unit,
    onSaveGroqApiKey: (String) -> Unit,
    onClearGroqApiKey: () -> Unit,
    onTestGroqApiKey: (String) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRecordSpeakerSample: () -> Unit,
    onSelectSpeakerSensitivity: (com.example.data.SpeakerSensitivity) -> Unit,
    onToggleOnlyMyVoice: (Boolean) -> Unit,
    onClearSpeakerProfile: () -> Unit,
    onEnrollOwnerVoice: (String, String) -> Unit,
    onRecordOwnerPassphrase: () -> Unit,
    onConsumeCapturedPassphrase: () -> Unit,
    onToggleOwnerGuard: (Boolean) -> Unit,
    onClearOwnerProfile: () -> Unit,
    onRescanInstalledApps: () -> Unit,
    hasContactsPermission: Boolean,
    hasCallPermission: Boolean,
    hasSmsPermission: Boolean,
    onRequestPersonalToolsPermissions: () -> Unit,
    onAddQuickShortcut: (String, ShortcutActionKind, String) -> Boolean,
    onRemoveQuickShortcut: (String) -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onClearInboxMessages: () -> Unit,
    onRunRoutine: (VoiceRoutine) -> Unit,
    onAddCustomRoutine: (String, List<RoutineStep>) -> Boolean,
    onRemoveCustomRoutine: (String) -> Unit,
    onAddManualExpense: (Double, String) -> Boolean,
    onAddManualNote: (String) -> Boolean,
    onDeleteNoteExpense: (String) -> Unit,
    onShareNotesExpensesCsv: () -> Unit,
    onToggleBatteryAlerts: (Boolean) -> Unit,
    onSelectBatteryTarget: (Int) -> Unit,
    onToggleChargerAlerts: (Boolean) -> Unit,
    onExportBackupJson: () -> Unit,
    onImportBackupJson: () -> Unit,
    onRunMorningBriefing: () -> Unit,
    onAddMemoryFact: (String) -> Boolean,
    onDeleteMemoryFact: (String) -> Unit,
    onClearAllMemoryFacts: () -> Unit,
    onToggleClipboardHelper: (Boolean) -> Unit,
    onCaptureClipboard: () -> Boolean,
    onDeleteClipboardSnippet: (String) -> Unit,
    onClearClipboardHistory: () -> Unit,
    onSaveAgentName: (String) -> String,
    onResetAgentName: () -> String,
    onSaveAgentGreeting: (String) -> String,
    onResetAgentGreeting: () -> String,
    onOpenOverlaySettings: () -> Unit,
    onOpenModifySystemSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenOfflineSpeechSettings: () -> Unit = {},
    onSaveOpenRouter: (String, String) -> Unit,
    onClearOpenRouter: () -> Unit,
    onSaveCloudflare: (String, String) -> Unit,
    onClearCloudflare: () -> Unit,
    onSaveMistral: (String) -> Unit,
    onClearMistral: () -> Unit,
    onSaveSearchFallback: (String, SearchProviderKind) -> Unit,
    onClearSearchFallback: () -> Unit,
    onSaveOfflineFact: (String, String, String, String?) -> Unit = { _, _, _, _ -> },
    onDeleteOfflineFact: (String) -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    onToggleLocalGemmaEnabled: (Boolean) -> Unit = {},
    onImportLocalGemmaModel: (android.net.Uri) -> Unit = {},
    onTestLocalGemmaReply: () -> Unit = {},
    onClearLocalGemma: () -> Unit = {},
    onScanLocalDevices: () -> Unit = {},
    onSaveLocalDevice: (com.example.service.LocalDevice) -> Unit = {},
    onRemoveLocalDevice: (String) -> Unit = {},
    onTriggerLocalDeviceAction: (com.example.service.LocalDevice, String) -> Unit = { _, _ -> },
    onToggleFloatingBubble: (Boolean) -> Unit = {},
    onToggleContinuousMic: (Boolean) -> Unit = {},
    onToggleKeepScreenOnWhileWorking: (Boolean) -> Unit = {},
    onToggleKeepScreenOnWhileMicActive: (Boolean) -> Unit = {},
    onOpenScreenMirroring: () -> Unit = {},
    onCastLocalVideo: (android.net.Uri, com.example.service.DiscoveredLanDevice?) -> Unit = { _, _ -> },
    onCastVideoUrl: (String, com.example.service.DiscoveredLanDevice?) -> Unit = { _, _ -> },
    onStopCasting: () -> Unit = {},
    onProbeLocalIp: (String) -> Unit = {},
    onPauseCasting: () -> Unit = {},
    onResumeCasting: () -> Unit = {},
    onCopyCastUrl: () -> Unit = {},
    onStartVoiceAliasCapture: () -> Unit = {},
    onSaveVoiceAlias: (String, String, String) -> Boolean = { _, _, _ -> false },
    onDeleteVoiceAlias: (String) -> Unit = {},
    initialSearchQuery: String? = null,
    onConsumeInitialSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToAgent)

    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var showApiKey by rememberSaveable { mutableStateOf(false) }

    var groqKeyInput by rememberSaveable { mutableStateOf("") }
    var showGroqKey by rememberSaveable { mutableStateOf(false) }

    var shortcutTriggerInput by rememberSaveable { mutableStateOf("") }
    var shortcutTargetInput by rememberSaveable { mutableStateOf("") }
    var shortcutKind by rememberSaveable { mutableStateOf(ShortcutActionKind.CALL) }
    var shortcutFeedback by rememberSaveable { mutableStateOf<String?>(null) }

    var ownerNameInput by rememberSaveable { mutableStateOf(uiState.ownerVoice.profile.ownerName) }
    var ownerPhraseInput by rememberSaveable { mutableStateOf("") }
    var showOwnerPhrase by rememberSaveable { mutableStateOf(false) }

    var agentNameInput by rememberSaveable(uiState.agentName) { mutableStateOf(uiState.agentName) }
    var agentNameSavedNotice by rememberSaveable { mutableStateOf<String?>(null) }

    var agentGreetingInput by rememberSaveable(uiState.agentGreeting) { mutableStateOf(uiState.agentGreeting) }
    var agentGreetingSavedNotice by rememberSaveable { mutableStateOf<String?>(null) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    LaunchedEffect(initialSearchQuery) {
        if (!initialSearchQuery.isNullOrBlank()) {
            searchQuery = initialSearchQuery
            selectedCategory = "ALL"
            onConsumeInitialSearch()
        }
    }
    val normalizedQuery by remember(searchQuery) {
        androidx.compose.runtime.derivedStateOf { searchQuery.trim().lowercase() }
    }
    val queryTerms by remember(normalizedQuery) {
        androidx.compose.runtime.derivedStateOf {
            if (normalizedQuery.isBlank()) emptyList()
            else normalizedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
        }
    }
    fun matchesSetting(category: String, vararg keywords: String): Boolean {
        val catOk = selectedCategory == "ALL" || selectedCategory == category
        if (!catOk) return false
        if (queryTerms.isEmpty()) return true
        return queryTerms.all { term -> keywords.any { kw -> kw.lowercase().contains(term) } }
    }

    val capturedPhrase = uiState.ownerVoice.capturedPassphrase
    LaunchedEffect(capturedPhrase) {
        if (!capturedPhrase.isNullOrBlank()) {
            ownerPhraseInput = capturedPhrase
            onConsumeCapturedPassphrase()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(ObsidianBg, AuroraBgDeep)))
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CyanPrimary.copy(alpha = 0.14f),
                            IndigoAccent.copy(alpha = 0.07f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.2f, size.height * 0.08f),
                        radius = size.maxDimension * 0.55f
                    ),
                    center = Offset(size.width * 0.2f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f
                )
            },
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "AI Providers, Offline Gemma, Wi-Fi & Cast",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            // Sleek dark-glassmorphic Search Settings Bar (English & Telugu live filter)
            item(key = "settings_search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search settings… (mic, gemma, wifi, tv, cast, overlay, api)",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search settings",
                            tint = CyanPrimary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("settings_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = CyanPrimary.copy(alpha = 0.28f),
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedPlaceholderColor = TextMuted,
                        unfocusedPlaceholderColor = TextMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }

            // Smart Glass Category Filter Bar
            item(key = "settings_category_filters") {
                val categories = remember {
                    listOf(
                        "ALL" to "All",
                        "VOICE" to "Voice & Mic",
                        "OFFLINE" to "Offline AI",
                        "WIFI" to "Wi-Fi & Cast",
                        "PHONE" to "Phone Settings",
                        "UI" to "UI & Overlay"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { (id, label) ->
                        com.example.ui.components.GlassChip(
                            label = label,
                            selected = selectedCategory == id,
                            onClick = { selectedCategory = id },
                            accentColor = when (id) {
                                "OFFLINE" -> AmberAi
                                "WIFI" -> CyanPrimary
                                "UI" -> IndigoAccent
                                "VOICE" -> EmeraldAccent
                                else -> CyanPrimary
                            },
                            modifier = Modifier.testTag("settings_filter_${id.lowercase()}")
                        )
                    }
                }
            }

            val showReadiness = matchesSetting("PHONE", "readiness", "permission", "permissions", "mic", "overlay", "accessibility", "battery", "location", "notification", "theme", "పర్మిషన్", "ఓవర్‌లే", "బ్యాటరీ", "మైక్")
            val showAccessibility = matchesSetting("PHONE", "accessibility", "control", "apps", "click", "gesture", "permission", "యాక్సెసిబిలిటీ", "కంట్రోల్")
            val showFloatingAndMic = matchesSetting("UI", "floating", "bubble", "overlay", "orb", "continuous", "mic", "loop", "hands free", "hands-free", "theme", "ఓవర్‌లే", "బబుల్", "మైక్", "ఫ్లోటింగ్")
            val showWakeWord = matchesSetting("VOICE", "wake", "jarvis", "hasini", "hands free", "background", "mic", "listening", "voice", "వేక్", "మైక్")
            val showSpeaker = matchesSetting("VOICE", "speaker", "voice", "register", "lock", "mfcc", "owner", "my voice", "వాయిస్")
            val showOwner = matchesSetting("VOICE", "owner", "verify", "passphrase", "guard", "security", "payment", "వాయిస్", "భద్రత")
            val showApps = matchesSetting("PHONE", "apps", "installed", "scan", "rescan", "launch", "యాప్స్")
            val showPersonalTools = matchesSetting("PHONE", "personal", "contacts", "call", "sms", "phone", "కాల్", "కాంటాక్ట్స్")
            val showShortcuts = matchesSetting("VOICE", "shortcut", "shortcuts", "alias", "quick", "షార్ట్‌కట్")
            val showNotif = matchesSetting("PHONE", "notification", "whatsapp", "messages", "inbox", "reader", "నోటిఫికేషన్")
            val showRoutines = matchesSetting("PHONE", "routine", "routines", "automation", "workflow", "రొటీన్")
            val showNotes = matchesSetting("PHONE", "notes", "expense", "expenses", "ledger", "csv", "excel", "నోట్స్", "ఖర్చులు")
            val showBusy = matchesSetting("PHONE", "busy", "call", "auto reply", "dnd", "కాల్", "బిజీ")
            val showBattery = matchesSetting("PHONE", "battery", "charge", "charger", "alert", "బ్యాటరీ", "ఛార్జింగ్")
            val showBackup = matchesSetting("PHONE", "backup", "restore", "json", "morning", "briefing", "బ్యాకప్")
            val showMemory = matchesSetting("OFFLINE", "memory", "facts", "remember", "మెమొరీ")
            val showClipboard = matchesSetting("PHONE", "clipboard", "snippet", "copy", "క్లిప్‌బోర్డ్")
            val showGemini = matchesSetting("OFFLINE", "api", "gemini", "key", "google", "search", "cloud", "ఏపీఐ", "జెమిని")
            val showGroq = matchesSetting("OFFLINE", "api", "groq", "key", "engine", "provider", "ai", "గ్రోక్", "ఏపీఐ")
            val showOfflineBrain = matchesSetting("OFFLINE", "offline", "brain", "cache", "knowledge", "facts", "travel", "food", "tech", "ఆఫ్‌లైన్", "బ్రెయిన్")
            val showOppoCatalog = matchesSetting(
                "PHONE",
                "oppo", "reno", "reno16", "cph2865", "coloros", "catalog", "sections", "specs",
                "checklist", "setup", "safety", "tutor", "hotspot", "app lock", "private safe",
                "clone apps", "ram expansion", "refresh rate", "split screen", "smart sidebar",
                "always on display", "sim", "5g", "camera", "battery", "permissions", "సెట్టింగ్స్"
            )
            val showGemma = matchesSetting("OFFLINE", "gemma", "offline", "local", "llm", "mediapipe", "model", "ai", "జెమ్మా", "ఆఫ్‌లైన్")
            val showLan = matchesSetting("WIFI", "wifi", "wi-fi", "lan", "smart", "tv", "plug", "switch", "pc", "device", "scan", "webhook", "వైఫై", "టీవీ", "స్విచ్")
            val showCast = matchesSetting("WIFI", "cast", "mirror", "mirroring", "tv", "screen", "dlna", "video", "wireless display", "wifi", "కాస్ట్", "మిర్రర్", "టీవీ")
            val showFallback = matchesSetting("OFFLINE", "fallback", "openrouter", "cloudflare", "mistral", "search", "api", "provider", "ఏపీఐ")
            val showMicPerm = matchesSetting("VOICE", "mic", "microphone", "permission", "speech", "మైక్", "పర్మిషన్")
            val showLanguage = matchesSetting("UI", "language", "telugu", "english", "translate", "theme", "భాష", "తెలుగు", "ఇంగ్లీష్")
            val showVoicePrefs = matchesSetting("VOICE", "speech", "rate", "speed", "tts", "voice", "auto speak", "test", "theme", "gemini", "స్పీచ్", "వాయిస్")
            val showTrainVoice = matchesSetting("VOICE", "train", "voice", "alias", "shortcut", "telugu", "tanglish", "calibration", "pronunciation", "my voice", "షార్ట్‌కట్", "తెలుగు", "వాయిస్")
            val showScreenAwake = matchesSetting("VOICE", "screen", "awake", "sleep", "timeout", "mic", "stability", "stay on", "keep screen", "స్క్రీన్")
            val showSystemHealth = matchesSetting("PHONE", "health", "crash", "log", "diagnostics", "gemma", "overlay", "accessibility", "offline", "integrity", "stability", "సిస్టమ్")

            val anyMatch = showReadiness || showAccessibility || showFloatingAndMic || showWakeWord ||
                showSpeaker || showOwner || showApps || showPersonalTools || showShortcuts ||
                showNotif || showRoutines || showNotes || showBusy || showBattery || showBackup ||
                showMemory || showClipboard || showGemini || showGroq || showOfflineBrain || showOppoCatalog ||
                showGemma || showLan || showCast || showFallback || showMicPerm || showLanguage || showVoicePrefs ||
                showTrainVoice || showScreenAwake || showSystemHealth

            if (!anyMatch) {
                item(key = "settings_search_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No settings match \"$searchQuery\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Try: mic, gemma, offline, wifi, tv, cast, floating, overlay, api, groq, gemini",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                            TextButton(onClick = { searchQuery = "" }) {
                                Text("Clear Search", color = CyanPrimary)
                            }
                        }
                    }
                }
            }

            if (showReadiness) {
            item {
                SettingsGroupHeader(
                    title = "Agent Readiness Checklist",
                    subtitle = "Mic, Overlay, Accessibility & Battery",
                    accent = CyanPrimary
                )
            }

            // Permissions Check Card (live ON/OFF status + one-tap launchers)
            item {
                PermissionsCheckCard(
                    status = uiState.permissionStatus,
                    onOpenAccessibility = onOpenAccessibilitySetup,
                    onOpenNotificationAccess = onOpenNotificationListenerSettings,
                    onOpenOverlay = onOpenOverlaySettings,
                    onOpenModifySettings = onOpenModifySystemSettings,
                    onRequestLocation = onRequestLocationPermission,
                    onOpenBatteryOptimization = onOpenBatteryOptimizationSettings,
                    onOpenOfflineSpeechSettings = onOpenOfflineSpeechSettings
                )
            }
            }

            if (showFloatingAndMic) {
            item {
                FloatingBubbleCard(
                    hasOverlayPermission = uiState.permissionStatus.overlayEnabled,
                    isBubbleRunning = uiState.isFloatingBubbleRunning,
                    isContinuousMicOn = uiState.isContinuousMicOn,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                    onToggleBubble = onToggleFloatingBubble,
                    onToggleContinuousMic = onToggleContinuousMic
                )
            }
            }

            if (showScreenAwake) {
            item {
                ScreenAwakeGuardCard(
                    keepScreenOnWhileWorking = uiState.preferences.keepScreenOnWhileWorking,
                    keepScreenOnWhileMicActive = uiState.preferences.keepScreenOnWhileMicActive,
                    onToggleWhileWorking = onToggleKeepScreenOnWhileWorking,
                    onToggleWhileMicActive = onToggleKeepScreenOnWhileMicActive
                )
            }
            }

            if (showSystemHealth) {
            item {
                SystemHealthCard()
            }
            }

            // Accessibility Service Setup Card
            if (showAccessibility) {
            item {
                val active = uiState.isAccessibilityConnected || uiState.isAccessibilityEnabledInSettings
                val wasDisconnected = !active && uiState.accessibilityWasEverEnabled
                val accent = when {
                    active -> EmeraldAccent
                    wasDisconnected -> RoseError
                    else -> AmberAi
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_accessibility),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        active -> stringResource(R.string.settings_accessibility_enabled)
                                        wasDisconnected -> stringResource(R.string.accessibility_banner_disconnected_title)
                                        else -> stringResource(R.string.settings_accessibility_disabled)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accent
                                )
                            }
                            Icon(
                                imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = accent
                            )
                        }
                        Button(
                            onClick = onOpenAccessibilitySetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_accessibility_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) ObsidianBorder else CyanPrimary,
                                contentColor = if (active) TextPrimary else ObsidianBg
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = when {
                                    active -> "Manage Accessibility Service"
                                    wasDisconnected -> "Re-enable in Settings"
                                    else -> "Enable Control Service"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            }

            if (showWakeWord || showSpeaker || showOwner) {
            item {
                SettingsGroupHeader(
                    title = "Wake Word & Voice",
                    subtitle = "Hands-free trigger, voice lock & speaker profile",
                    accent = EmeraldAccent
                )
            }
            }

            // Hands-Free "Listening for <AgentName>" Foreground Service Card
            if (showWakeWord) {
            item {
                val wakeState = uiState.wakeWord
                val wakeOn = wakeState.isRunning || uiState.preferences.wakeWordEnabled
                val wakeAccent = if (wakeState.isRunning) EmeraldAccent else AmberAi
                val currentName = uiState.agentName.ifBlank { "Hasini" }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, if (wakeState.isRunning) EmeraldAccent.copy(alpha = 0.5f) else ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hearing,
                                contentDescription = null,
                                tint = if (wakeOn) wakeAccent else CyanPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Listening for '$currentName'",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        wakeState.isConversationActive -> "Active conversation — speak anytime"
                                        wakeState.isRunning -> "Listening for '$currentName'..."
                                        else -> wakeState.statusDetail
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (wakeState.isRunning) EmeraldAccent else TextSecondary
                                )
                            }
                            Switch(
                                checked = wakeOn,
                                onCheckedChange = onToggleWakeWord,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = EmeraldAccent,
                                    uncheckedTrackColor = ObsidianBorder
                                ),
                                modifier = Modifier.testTag("wake_word_switch")
                            )
                        }
                        Text(
                            text = "Strict Manual Mic Mode: Mic turns ON only when you tap it, and stays continuously active waiting for your commands until you manually tap Mic OFF.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        Text(
                            text = stringResource(R.string.settings_agent_name_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = agentNameInput,
                                onValueChange = {
                                    agentNameInput = it
                                    agentNameSavedNotice = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agent_name_input"),
                                placeholder = {
                                    Text(stringResource(R.string.settings_agent_name_hint), color = TextMuted)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = ObsidianBorder,
                                    focusedContainerColor = ObsidianBg,
                                    unfocusedContainerColor = ObsidianBg,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = CyanPrimary
                                )
                            )
                            Button(
                                onClick = {
                                    val saved = onSaveAgentName(agentNameInput)
                                    agentNameInput = saved
                                    agentNameSavedNotice = "Wake word set to '$saved'"
                                },
                                enabled = agentNameInput.trim().length >= 2,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_agent_name_button")
                            ) {
                                Text(stringResource(R.string.settings_agent_name_save), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!agentNameSavedNotice.isNullOrBlank()) {
                            Text(
                                text = agentNameSavedNotice.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent
                            )
                        }
                        if (!uiState.agentName.equals("Hasini", ignoreCase = true)) {
                            TextButton(
                                onClick = {
                                    val reset = onResetAgentName()
                                    agentNameInput = reset
                                    agentNameSavedNotice = "Reset wake word to '$reset'"
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_agent_name_button")
                            ) {
                                Text(stringResource(R.string.settings_agent_name_reset), color = TextSecondary)
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_agent_greeting_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = agentGreetingInput,
                                onValueChange = {
                                    agentGreetingInput = it
                                    agentGreetingSavedNotice = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agent_greeting_input"),
                                placeholder = {
                                    Text(stringResource(R.string.settings_agent_greeting_hint), color = TextMuted)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = ObsidianBorder,
                                    focusedContainerColor = ObsidianBg,
                                    unfocusedContainerColor = ObsidianBg,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = CyanPrimary
                                )
                            )
                            Button(
                                onClick = {
                                    val saved = onSaveAgentGreeting(agentGreetingInput)
                                    agentGreetingInput = saved
                                    agentGreetingSavedNotice = "Greeting set to '$saved'"
                                },
                                enabled = agentGreetingInput.trim().isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_agent_greeting_button")
                            ) {
                                Text(stringResource(R.string.settings_agent_name_save), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!agentGreetingSavedNotice.isNullOrBlank()) {
                            Text(
                                text = agentGreetingSavedNotice.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent
                            )
                        }
                        if (!uiState.agentGreeting.equals(com.example.data.AgentNameStore.DEFAULT_GREETING, ignoreCase = false)) {
                            TextButton(
                                onClick = {
                                    val reset = onResetAgentGreeting()
                                    agentGreetingInput = reset
                                    agentGreetingSavedNotice = "Reset greeting to '$reset'"
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_agent_greeting_button")
                            ) {
                                Text(stringResource(R.string.settings_agent_greeting_reset), color = TextSecondary)
                            }
                        }
                    }
                }
            }
            }

            // Register My Voice (3-Sample On-Device Speaker Lock) Card
            if (showSpeaker) {
            item {
                val speakerState = uiState.speakerVoice
                val profile = speakerState.profile
                val completedSamples = if (profile.isRegistered && speakerState.pendingSamplesCount == 0) {
                    SpeakerVoiceProfile.REQUIRED_SAMPLES
                } else {
                    speakerState.pendingSamplesCount
                }
                val accent = when {
                    profile.isRegistered && profile.onlyRespondToMyVoice -> EmeraldAccent
                    profile.isRegistered -> AmberAi
                    else -> CyanPrimary
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.dp,
                        if (profile.isRegistered && profile.onlyRespondToMyVoice) {
                            EmeraldAccent.copy(alpha = 0.5f)
                        } else {
                            ObsidianBorder
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_speaker_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        speakerState.isRecordingSample -> "Listening for sample…"
                                        profile.isRegistered && profile.onlyRespondToMyVoice -> "Active · Locked to your voice"
                                        profile.isRegistered -> "Registered (3/3 samples)"
                                        completedSamples > 0 -> "$completedSamples of ${SpeakerVoiceProfile.REQUIRED_SAMPLES} samples saved"
                                        else -> "Not registered yet"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                            if (profile.isRegistered) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = "Record 3 short samples (say \"${uiState.agentName.ifBlank { "Hasini" }}\") to save a lightweight local voice fingerprint on this device. No audio is uploaded or saved.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        // 3-sample progress pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            repeat(SpeakerVoiceProfile.REQUIRED_SAMPLES) { index ->
                                val filled = index < completedSamples
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp),
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (filled) EmeraldAccent else ObsidianBorder
                                ) {}
                            }
                        }

                        if (!speakerState.feedbackMessage.isNullOrBlank()) {
                            Text(
                                text = speakerState.feedbackMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (speakerState.isError) RoseError else EmeraldAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val nextSample = (speakerState.pendingSamplesCount + 1)
                                .coerceAtMost(SpeakerVoiceProfile.REQUIRED_SAMPLES)
                            Button(
                                onClick = onRecordSpeakerSample,
                                enabled = !speakerState.isRecordingSample,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (profile.isRegistered && speakerState.pendingSamplesCount == 0) {
                                        ObsidianBorder
                                    } else {
                                        CyanPrimary
                                    },
                                    contentColor = if (profile.isRegistered && speakerState.pendingSamplesCount == 0) {
                                        TextPrimary
                                    } else {
                                        ObsidianBg
                                    }
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("record_speaker_sample_button")
                            ) {
                                if (speakerState.isRecordingSample) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ObsidianBg
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Recording…", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = if (profile.isRegistered && speakerState.pendingSamplesCount == 0) {
                                            stringResource(R.string.settings_speaker_rerecord)
                                        } else {
                                            "Record Sample $nextSample/3"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (profile.isRegistered || speakerState.pendingSamplesCount > 0) {
                                TextButton(
                                    onClick = onClearSpeakerProfile,
                                    enabled = !speakerState.isRecordingSample,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_speaker_profile_button")
                                ) {
                                    Text(stringResource(R.string.settings_speaker_clear), color = RoseError)
                                }
                            }
                        }

                        // Sensitivity selector: Low (Forgiving, default) / Medium / High
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_speaker_sensitivity_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Threshold: ${"%.2f".format(java.util.Locale.US, profile.threshold)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanPrimary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.example.data.SpeakerSensitivity.entries.forEach { level ->
                                    val selected = profile.sensitivity == level
                                    Surface(
                                        onClick = { onSelectSpeakerSensitivity(level) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) CyanPrimary.copy(alpha = 0.2f) else ObsidianBg,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) CyanPrimary else ObsidianBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("speaker_sensitivity_${level.key}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = level.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) CyanPrimary else TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = profile.sensitivity.shortHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_speaker_lock_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (profile.isRegistered || profile.onlyRespondToMyVoice) TextPrimary else TextMuted
                                )
                                if (!profile.isRegistered) {
                                    Text(
                                        text = stringResource(R.string.settings_speaker_lock_hint_unregistered),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                            Switch(
                                checked = profile.isRegistered && profile.onlyRespondToMyVoice,
                                onCheckedChange = onToggleOnlyMyVoice,
                                enabled = profile.isRegistered || profile.onlyRespondToMyVoice,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = EmeraldAccent,
                                    uncheckedTrackColor = ObsidianBorder,
                                    disabledUncheckedTrackColor = ObsidianBg,
                                    disabledUncheckedThumbColor = TextMuted
                                ),
                                modifier = Modifier.testTag("only_my_voice_switch")
                            )
                        }
                    }
                }
            }
            }

            // Owner Voice Profile & Verification Card
            if (showOwner) {
            item {
                val ownerState = uiState.ownerVoice
                val profile = ownerState.profile
                val guardAccent = when {
                    profile.isEnrolled && profile.isEnabled -> EmeraldAccent
                    profile.isEnrolled -> AmberAi
                    else -> CyanPrimary
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.dp,
                        if (profile.isEnrolled && profile.isEnabled) EmeraldAccent.copy(alpha = 0.5f) else ObsidianBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = guardAccent,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_owner_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        profile.isEnrolled && profile.isEnabled -> "Active for ${profile.ownerName}"
                                        profile.isEnrolled -> "Enrolled for ${profile.ownerName} (paused)"
                                        else -> "Not enrolled yet"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = guardAccent
                                )
                            }
                            if (profile.isEnrolled) {
                                Switch(
                                    checked = profile.isEnabled,
                                    onCheckedChange = onToggleOwnerGuard,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianBg,
                                        checkedTrackColor = EmeraldAccent,
                                        uncheckedTrackColor = ObsidianBorder
                                    ),
                                    modifier = Modifier.testTag("owner_guard_switch")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_owner_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        OutlinedTextField(
                            value = ownerNameInput,
                            onValueChange = { ownerNameInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_name_input"),
                            placeholder = {
                                Text(stringResource(R.string.settings_owner_name_hint), color = TextMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        OutlinedTextField(
                            value = ownerPhraseInput,
                            onValueChange = { ownerPhraseInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_passphrase_input"),
                            placeholder = {
                                Text(stringResource(R.string.settings_owner_phrase_hint), color = TextMuted)
                            },
                            singleLine = true,
                            visualTransformation = if (showOwnerPhrase) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showOwnerPhrase = !showOwnerPhrase },
                                    modifier = Modifier.testTag("toggle_owner_phrase_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (showOwnerPhrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_passphrase_visibility),
                                        tint = TextSecondary
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        if (!ownerState.feedbackMessage.isNullOrBlank()) {
                            Text(
                                text = ownerState.feedbackMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ownerState.isError) RoseError else EmeraldAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onRecordOwnerPassphrase,
                                border = BorderStroke(
                                    1.dp,
                                    if (ownerState.isRecordingPassphrase) EmeraldAccent else CyanPrimary.copy(alpha = 0.6f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("record_owner_passphrase_button")
                            ) {
                                Icon(
                                    imageVector = if (ownerState.isRecordingPassphrase) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.cd_record_passphrase),
                                    tint = if (ownerState.isRecordingPassphrase) EmeraldAccent else CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (ownerState.isRecordingPassphrase) "Listening…" else stringResource(R.string.settings_owner_record),
                                    color = if (ownerState.isRecordingPassphrase) EmeraldAccent else CyanPrimary
                                )
                            }

                            Button(
                                onClick = {
                                    onEnrollOwnerVoice(ownerNameInput, ownerPhraseInput)
                                    if (ownerPhraseInput.trim().length >= 2) ownerPhraseInput = ""
                                },
                                enabled = ownerPhraseInput.trim().length >= 2 && !ownerState.isRecordingPassphrase,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_owner_profile_button")
                            ) {
                                Text(stringResource(R.string.settings_owner_save), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (profile.isEnrolled) {
                            TextButton(
                                onClick = {
                                    ownerPhraseInput = ""
                                    onClearOwnerProfile()
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("clear_owner_profile_button")
                            ) {
                                Text(stringResource(R.string.settings_owner_clear), color = RoseError)
                            }
                        }
                    }
                }
            }
            }

            // Dynamic Installed Apps Scanner Card
            if (showApps) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_apps_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${uiState.installedAppsCount} launchable apps indexed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldAccent
                                )
                            }
                            OutlinedButton(
                                onClick = onRescanInstalledApps,
                                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("rescan_apps_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_apps_rescan),
                                    color = CyanPrimary
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_apps_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
            }

            // Personal Tools (Contacts / Call / SMS) Card
            if (showPersonalTools) {
            item {
                val allToolsGranted = hasContactsPermission && hasCallPermission && hasSmsPermission
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_tools_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_tools_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Contacts: ${if (hasContactsPermission) "On" else "Off"} · Call: ${if (hasCallPermission) "On" else "Off"} · SMS: ${if (hasSmsPermission) "On" else "Off"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (allToolsGranted) EmeraldAccent else AmberAi,
                                modifier = Modifier.weight(1f)
                            )
                            if (!allToolsGranted) {
                                OutlinedButton(
                                    onClick = onRequestPersonalToolsPermissions,
                                    border = BorderStroke(1.dp, CyanPrimary),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("grant_personal_tools_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_tools_grant),
                                        color = CyanPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Quick Local Shortcuts Memory Card (0ms offline matching)
            if (showShortcuts) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_shortcuts_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_shortcuts_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        // Kind selector pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ShortcutActionKind.entries.forEach { kind ->
                                val selected = shortcutKind == kind
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("shortcut_kind_${kind.code}")
                                        .clickable { shortcutKind = kind },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) CyanPrimary.copy(alpha = 0.2f) else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) CyanPrimary else ObsidianBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = kind.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) CyanPrimary else TextSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = shortcutTriggerInput,
                            onValueChange = {
                                shortcutTriggerInput = it
                                shortcutFeedback = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shortcut_trigger_input"),
                            placeholder = {
                                Text(stringResource(R.string.settings_shortcuts_trigger_hint), color = TextMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        OutlinedTextField(
                            value = shortcutTargetInput,
                            onValueChange = {
                                shortcutTargetInput = it
                                shortcutFeedback = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shortcut_target_input"),
                            placeholder = {
                                Text(stringResource(R.string.settings_shortcuts_target_hint), color = TextMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        if (!shortcutFeedback.isNullOrBlank()) {
                            Text(
                                text = shortcutFeedback.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent
                            )
                        }

                        Button(
                            onClick = {
                                val saved = onAddQuickShortcut(
                                    shortcutTriggerInput,
                                    shortcutKind,
                                    shortcutTargetInput
                                )
                                if (saved) {
                                    shortcutFeedback = "Saved \"${shortcutTriggerInput.trim()}\""
                                    shortcutTriggerInput = ""
                                    shortcutTargetInput = ""
                                }
                            },
                            enabled = shortcutTriggerInput.trim().length >= 2 && shortcutTargetInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("add_shortcut_button")
                        ) {
                            Text(stringResource(R.string.settings_shortcuts_add), fontWeight = FontWeight.Bold)
                        }

                        if (uiState.quickShortcuts.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_shortcuts_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.quickShortcuts.forEach { entry ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = ObsidianBg,
                                        border = BorderStroke(1.dp, ObsidianBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "\"${entry.triggerPhrase}\" · ${entry.actionKind.label}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = entry.targetValue,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveQuickShortcut(entry.id) },
                                                modifier = Modifier.testTag("delete_shortcut_${entry.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete shortcut ${entry.triggerPhrase}",
                                                    tint = RoseError
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            if (showNotif) {
            item {
                NotificationReaderCard(
                    isAccessEnabled = uiState.isNotificationAccessEnabled,
                    unreadCount = uiState.unreadMessagesCount,
                    onOpenSettings = onOpenNotificationListenerSettings,
                    onClearInbox = onClearInboxMessages
                )
            }
            }

            if (showRoutines) {
            item {
                RoutinesCard(
                    routines = uiState.routines,
                    onRunRoutine = onRunRoutine,
                    onAddRoutine = onAddCustomRoutine,
                    onRemoveRoutine = onRemoveCustomRoutine
                )
            }
            }

            if (showNotes) {
            item {
                NotesExpensesCard(
                    items = uiState.notesExpenses,
                    todayTotal = uiState.todayExpensesTotal,
                    monthTotal = uiState.monthExpensesTotal,
                    onAddExpense = onAddManualExpense,
                    onAddNote = onAddManualNote,
                    onDeleteItem = onDeleteNoteExpense,
                    onShareCsv = onShareNotesExpensesCsv
                )
            }
            }

            if (showBusy) {
            item {
                BusyModeCard()
            }
            }

            if (showBattery) {
            item {
                BatteryAlertsCard(
                    enabled = uiState.preferences.batteryAlertsEnabled,
                    targetPercent = uiState.preferences.batteryAlertTargetPercent,
                    chargerAlertsEnabled = uiState.preferences.chargerAlertsEnabled,
                    onToggleEnabled = onToggleBatteryAlerts,
                    onSelectTarget = onSelectBatteryTarget,
                    onToggleChargerAlerts = onToggleChargerAlerts
                )
            }
            }

            if (showBackup) {
            item {
                BackupRestoreCard(
                    statusMessage = uiState.backupStatusMessage,
                    isError = uiState.backupStatusIsError,
                    onExportJson = onExportBackupJson,
                    onImportJson = onImportBackupJson,
                    onRunMorningBriefing = onRunMorningBriefing
                )
            }
            }

            if (showMemory) {
            item {
                PersonalMemoryCard(
                    facts = uiState.memoryFacts,
                    onAddFact = onAddMemoryFact,
                    onDeleteFact = onDeleteMemoryFact,
                    onClearAll = onClearAllMemoryFacts
                )
            }
            }

            if (showClipboard) {
            item {
                SmartClipboardCard(
                    enabled = uiState.clipboardHelperEnabled,
                    snippets = uiState.clipboardSnippets,
                    onToggleEnabled = onToggleClipboardHelper,
                    onCaptureNow = onCaptureClipboard,
                    onDeleteSnippet = onDeleteClipboardSnippet,
                    onClearAll = onClearClipboardHistory
                )
            }
            }

            if (showGemini || showGroq) {
            item {
                SettingsGroupHeader(
                    title = "AI Providers",
                    subtitle = "Gemini & Groq cloud engines",
                    accent = CyanPrimary
                )
            }
            }

            // Gemini API Key Card (Saved locally in SharedPreferences)
            if (showGemini) {
            item {
                val keyState = uiState.geminiKey
                val keyAccent = if (keyState.hasKey) EmeraldAccent else AmberAi
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = keyAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_gemini_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (keyState.hasKey) {
                                        "Saved: ${keyState.maskedPreview}"
                                    } else {
                                        "Not set — offline local commands active"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = keyAccent
                                )
                            }
                            if (keyState.hasKey) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_gemini_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.settings_gemini_hint),
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showApiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.testTag("toggle_api_key_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_api_key_visibility),
                                        tint = TextSecondary
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        if (!keyState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = keyState.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (keyState.isError) RoseError else EmeraldAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    onSaveApiKey(apiKeyInput)
                                    if (apiKeyInput.isNotBlank()) apiKeyInput = ""
                                },
                                enabled = apiKeyInput.isNotBlank() && !keyState.isTesting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_api_key_button")
                            ) {
                                Text(stringResource(R.string.settings_gemini_save), fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onTestApiKey(apiKeyInput) },
                                enabled = (apiKeyInput.isNotBlank() || keyState.hasKey) && !keyState.isTesting,
                                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("test_api_key_button")
                            ) {
                                if (keyState.isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = CyanPrimary
                                    )
                                } else {
                                    Text(stringResource(R.string.settings_gemini_test), color = CyanPrimary)
                                }
                            }
                        }

                        if (keyState.hasKey) {
                            TextButton(
                                onClick = {
                                    apiKeyInput = ""
                                    onClearApiKey()
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("clear_api_key_button")
                            ) {
                                Text(stringResource(R.string.settings_gemini_clear), color = RoseError)
                            }
                        }

                        // Diagnostics / Last API Error log (real technical details live here, never spoken to user)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_diagnostics_panel"),
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (!keyState.lastDiagnosticError.isNullOrBlank()) RoseError.copy(alpha = 0.45f) else ObsidianBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_diagnostics_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (!keyState.lastDiagnosticError.isNullOrBlank()) RoseError else TextSecondary
                                    )
                                    if (!keyState.lastDiagnosticError.isNullOrBlank()) {
                                        TextButton(
                                            onClick = onClearDiagnostics,
                                            modifier = Modifier.testTag("clear_diagnostics_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_diagnostics_clear),
                                                color = CyanPrimary
                                            )
                                        }
                                    }
                                }
                                if (!keyState.lastEngineUsed.isNullOrBlank()) {
                                    val engineMeta = listOfNotNull(
                                        "Last Engine: ${keyState.lastEngineUsed}",
                                        keyState.lastEngineTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = engineMeta,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldAccent,
                                        modifier = Modifier.testTag("last_engine_used_text")
                                    )
                                }
                                if (!keyState.lastLocationStatus.isNullOrBlank()) {
                                    val locMeta = listOfNotNull(
                                        "Location: ${keyState.lastLocationStatus}",
                                        keyState.lastLocationTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = locMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyanPrimary,
                                        modifier = Modifier.testTag("last_location_status_text")
                                    )
                                }
                                if (!keyState.lastSearchStatus.isNullOrBlank()) {
                                    val searchMeta = listOfNotNull(
                                        "Search: ${keyState.lastSearchStatus}",
                                        keyState.lastSearchTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = searchMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberAi,
                                        modifier = Modifier.testTag("last_search_status_text")
                                    )
                                }
                                if (!keyState.lastCommand.isNullOrBlank()) {
                                    val cmdMeta = listOfNotNull(
                                        "Last Command: ${keyState.lastCommand}",
                                        keyState.lastCommandTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = cmdMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        modifier = Modifier.testTag("last_command_text")
                                    )
                                }
                                if (!keyState.lastAction.isNullOrBlank()) {
                                    val actMeta = listOfNotNull(
                                        "Last Action: ${keyState.lastAction}",
                                        keyState.lastActionTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = actMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldAccent,
                                        modifier = Modifier.testTag("last_action_text")
                                    )
                                }
                                if (!keyState.lastGestureStatus.isNullOrBlank()) {
                                    val gestureMeta = listOfNotNull(
                                        "Gesture: ${keyState.lastGestureStatus}",
                                        keyState.lastGestureTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = gestureMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldAccent,
                                        modifier = Modifier.testTag("last_gesture_status_text")
                                    )
                                }
                                if (!keyState.lastDiagnosticError.isNullOrBlank()) {
                                    val meta = listOfNotNull(
                                        keyState.lastDiagnosticSource?.takeIf { it.isNotBlank() },
                                        keyState.lastDiagnosticTime?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = keyState.lastDiagnosticError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.settings_diagnostics_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Preferred AI Engine & Groq API Key Card
            if (showGroq) {
            item {
                val groqState = uiState.groqKey
                val selectedEngine = uiState.preferences.preferredAiEngine
                val groqAccent = if (groqState.hasKey) EmeraldAccent else AmberAi
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_ai_engine_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AiEnginePreference.entries.forEach { engine ->
                                val isSelected = selectedEngine == engine
                                val labelRes = when (engine) {
                                    AiEnginePreference.AUTO -> R.string.settings_engine_auto
                                    AiEnginePreference.GEMINI -> R.string.settings_engine_gemini
                                    AiEnginePreference.GROQ -> R.string.settings_engine_groq
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("ai_engine_${engine.code}")
                                        .clickable { onSelectAiEngine(engine) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) CyanPrimary.copy(alpha = 0.18f) else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) CyanPrimary else ObsidianBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isSelected) CyanPrimary else TextSecondary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_ai_engine_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = groqAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_groq_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        groqState.hasKey && groqState.selectedModel.isNotBlank() ->
                                            "Connected: ${groqState.selectedModel} · ${groqState.maskedPreview}"
                                        groqState.hasKey ->
                                            "Saved: ${groqState.maskedPreview} · Tap Test Key"
                                        else ->
                                            "Optional — enables fast fallback"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = groqAccent
                                )
                            }
                            if (groqState.hasKey) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_groq_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        OutlinedTextField(
                            value = groqKeyInput,
                            onValueChange = { groqKeyInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("groq_api_key_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.settings_groq_hint),
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showGroqKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showGroqKey = !showGroqKey },
                                    modifier = Modifier.testTag("toggle_groq_key_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (showGroqKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_api_key_visibility),
                                        tint = TextSecondary
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CyanPrimary
                            )
                        )

                        if (!groqState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = groqState.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (groqState.isError) RoseError else EmeraldAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    onSaveGroqApiKey(groqKeyInput)
                                    if (groqKeyInput.isNotBlank()) groqKeyInput = ""
                                },
                                enabled = groqKeyInput.isNotBlank() && !groqState.isTesting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_groq_key_button")
                            ) {
                                Text(stringResource(R.string.settings_groq_save), fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onTestGroqApiKey(groqKeyInput) },
                                enabled = (groqKeyInput.isNotBlank() || groqState.hasKey) && !groqState.isTesting,
                                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("test_groq_key_button")
                            ) {
                                if (groqState.isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = CyanPrimary
                                    )
                                } else {
                                    Text(stringResource(R.string.settings_groq_test), color = CyanPrimary)
                                }
                            }
                        }

                        if (groqState.hasKey) {
                            TextButton(
                                onClick = {
                                    groqKeyInput = ""
                                    onClearGroqApiKey()
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("clear_groq_key_button")
                            ) {
                                Text(stringResource(R.string.settings_groq_clear), color = RoseError)
                            }
                        }
                    }
                }
            }
            }

            if (showOfflineBrain || showOppoCatalog || showGemma) {
            item {
                SettingsGroupHeader(
                    title = "Offline Brain & Local Gemma",
                    subtitle = "Always-on local knowledge, OPPO Reno16 catalog & on-device LLM",
                    accent = AmberAi
                )
            }
            }

            // Always-available Offline Brain & Cache
            if (showOfflineBrain) {
            item {
                OfflineBrainCard(
                    state = uiState.offlineBrain,
                    onSaveFact = onSaveOfflineFact,
                    onDeleteFact = onDeleteOfflineFact,
                    onClearCache = onClearOfflineCache
                )
            }
            }

            // Complete OPPO Reno16 5G (CPH2865 / ColorOS 17) Offline Control Catalog (15/15 Sections, 99 Items)
            if (showOppoCatalog) {
            item(key = "oppo_reno16_catalog") {
                com.example.ui.components.OppoReno16CatalogCard(
                    searchQuery = searchQuery
                )
            }
            }

            // Personal Voice Calibration: Train My Voice (Telugu Shortcuts)
            if (showTrainVoice) {
            item(key = "train_my_voice_card") {
                TrainMyVoiceCard(
                    aliases = uiState.voiceAliases,
                    isCapturing = uiState.isCapturingVoiceAlias,
                    capturedRawText = uiState.capturedVoiceAliasText,
                    statusMessage = uiState.voiceAliasStatusMessage,
                    onStartCapture = onStartVoiceAliasCapture,
                    onSaveAlias = onSaveVoiceAlias,
                    onDeleteAlias = onDeleteVoiceAlias
                )
            }
            }

            // Optional On-Device Gemma Offline LLM (MediaPipe GenAI)
            if (showGemma) {
            item {
                LocalGemmaCard(
                    state = uiState.localGemma,
                    onToggleEnabled = onToggleLocalGemmaEnabled,
                    onModelUriPicked = onImportLocalGemmaModel,
                    onTestOfflineReply = onTestLocalGemmaReply,
                    onClearOrUnload = onClearLocalGemma
                )
            }
            }

            if (showLan || showCast) {
            item {
                SettingsGroupHeader(
                    title = "Local Wi-Fi Smart Home & TV Cast",
                    subtitle = "mDNS/SSDP discovery, webhook control & lossless casting",
                    accent = CyanPrimary
                )
            }
            }

            // Local Wi-Fi (LAN) Device Discovery & Webhook Control Card
            if (showLan) {
            item {
                LocalDevicesCard(
                    state = uiState.localDevices,
                    onScanNetwork = onScanLocalDevices,
                    onSaveDevice = onSaveLocalDevice,
                    onRemoveDevice = onRemoveLocalDevice,
                    onTriggerAction = onTriggerLocalDeviceAction,
                    onProbeIp = onProbeLocalIp
                )
            }
            }

            // Screen Mirroring & High-Quality Direct Video Casting Card
            if (showCast) {
            item {
                CastAndMirrorCard(
                    castState = uiState.castState,
                    discoveredDevices = uiState.localDevices.discoveredDevices,
                    onOpenScreenMirroring = onOpenScreenMirroring,
                    onCastLocalVideo = onCastLocalVideo,
                    onCastVideoUrl = onCastVideoUrl,
                    onStopCasting = onStopCasting,
                    onScanForTvs = onScanLocalDevices,
                    onPauseCasting = onPauseCasting,
                    onResumeCasting = onResumeCasting,
                    onCopyStreamUrl = onCopyCastUrl
                )
            }
            }

            // Optional Free AI & Search Fallback Providers Card
            if (showFallback) {
            item {
                FallbackProvidersCard(
                    keys = uiState.fallbackKeys,
                    onSaveOpenRouter = onSaveOpenRouter,
                    onClearOpenRouter = onClearOpenRouter,
                    onSaveCloudflare = onSaveCloudflare,
                    onClearCloudflare = onClearCloudflare,
                    onSaveMistral = onSaveMistral,
                    onClearMistral = onClearMistral,
                    onSaveSearchFallback = onSaveSearchFallback,
                    onClearSearchFallback = onClearSearchFallback
                )
            }
            }

            // Microphone Permission Card
            if (showMicPerm) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (hasMicPermission) EmeraldAccent else AmberAi,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_mic_permission),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (hasMicPermission) {
                                    stringResource(R.string.settings_mic_granted)
                                } else {
                                    "Needed for SpeechRecognizer voice commands"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (hasMicPermission) EmeraldAccent else TextSecondary
                            )
                        }
                        if (!hasMicPermission) {
                            OutlinedButton(
                                onClick = onRequestMicPermission,
                                border = BorderStroke(1.dp, CyanPrimary),
                                modifier = Modifier.testTag("grant_mic_button")
                            ) {
                                Text(stringResource(R.string.settings_mic_grant), color = CyanPrimary)
                            }
                        }
                    }
                }
            }
            }

            // Language Picker
            if (showLanguage) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_language),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        VoiceLanguage.entries.forEach { lang ->
                            val selected = lang == uiState.preferences.language
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_lang_${lang.code}")
                                    .clickable { onSelectLanguage(lang) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectLanguage(lang) },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = CyanPrimary,
                                        unselectedColor = TextMuted
                                    )
                                )
                                Column {
                                    Text(
                                        text = lang.nativeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = "${lang.englishName} · ${lang.bcp47}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                        if (!uiState.ttsWarning.isNullOrBlank()) {
                            Text(
                                text = uiState.ttsWarning,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberAi
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onTestVoice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_voice_button"),
                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "${stringResource(R.string.settings_test_voice)} (${uiState.preferences.language.nativeName})",
                                color = CyanPrimary
                            )
                        }
                    }
                }
            }
            }

            // Speech Rate + Toggles
            if (showVoicePrefs) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_speech_rate),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = String.format("%.2fx", uiState.preferences.speechRate),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanPrimary
                                )
                            }
                            Slider(
                                value = uiState.preferences.speechRate,
                                onValueChange = onSpeechRateChanged,
                                valueRange = 0.75f..1.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CyanPrimary,
                                    activeTrackColor = CyanPrimary,
                                    inactiveTrackColor = ObsidianBorder
                                ),
                                modifier = Modifier.testTag("speech_rate_slider")
                            )
                        }

                        ToggleSettingRow(
                            title = stringResource(R.string.settings_auto_speak),
                            subtitle = stringResource(R.string.settings_auto_speak_desc),
                            checked = uiState.preferences.autoSpeak,
                            onCheckedChange = onToggleAutoSpeak,
                            testTag = "auto_speak_switch"
                        )

                        ToggleSettingRow(
                            title = stringResource(R.string.settings_always_ai),
                            subtitle = stringResource(R.string.settings_always_ai_desc),
                            checked = uiState.preferences.alwaysUseGemini,
                            onCheckedChange = onToggleAlwaysGemini,
                            testTag = "always_gemini_switch",
                            leadingIcon = Icons.Rounded.AutoAwesome
                        )
                    }
                }
            }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SettingsGroupHeader(
    title: String,
    subtitle: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 28.dp)
                .background(accent, shape = RoundedCornerShape(50))
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = AmberAi,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = CyanPrimary,
                uncheckedTrackColor = ObsidianBorder
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
