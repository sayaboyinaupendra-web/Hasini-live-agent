package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.net.Uri
import com.example.service.CameraCapturePurpose
import com.example.service.NoteOcrBridge
import com.example.service.SkyDiveToolsManager
import com.example.ui.VoiceAgentViewModel
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.ui.components.AccessibilityDisclosureDialog
import com.example.ui.components.AgentStatusFloatingPill
import com.example.ui.components.OwnerVerificationDialog
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VoiceAgentTheme

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    AGENT(R.string.nav_agent, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_agent"),
    HISTORY(R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.AppDiagnosticsStore.installGlobalHandler(applicationContext)
        com.example.service.ScreenAwakeManager.bindActivity(this)
        applyLockScreenWakeFlags(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (intent?.getBooleanExtra(NoteOcrBridge.EXTRA_START_NOTE_OCR, false) == true) {
            val purposeName = intent.getStringExtra(NoteOcrBridge.EXTRA_CAPTURE_PURPOSE)
            val prompt = intent.getStringExtra(NoteOcrBridge.EXTRA_CAPTURE_PROMPT).orEmpty()
            val purpose = runCatching { CameraCapturePurpose.valueOf(purposeName.orEmpty()) }
                .getOrDefault(CameraCapturePurpose.NOTE_OCR)
            intent.removeExtra(NoteOcrBridge.EXTRA_START_NOTE_OCR)
            NoteOcrBridge.triggerInCurrentActivity(purpose, prompt)
        }
        handleIncomingShareIntent(intent)
        handleOpenMicIntent(intent)

        setContent {
            VoiceAgentTheme {
                VoiceAgentApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockScreenWakeFlags(intent)
        if (intent.getBooleanExtra(NoteOcrBridge.EXTRA_START_NOTE_OCR, false)) {
            val purposeName = intent.getStringExtra(NoteOcrBridge.EXTRA_CAPTURE_PURPOSE)
            val prompt = intent.getStringExtra(NoteOcrBridge.EXTRA_CAPTURE_PROMPT).orEmpty()
            val purpose = runCatching { CameraCapturePurpose.valueOf(purposeName.orEmpty()) }
                .getOrDefault(CameraCapturePurpose.NOTE_OCR)
            intent.removeExtra(NoteOcrBridge.EXTRA_START_NOTE_OCR)
            NoteOcrBridge.triggerInCurrentActivity(purpose, prompt)
        }
        handleIncomingShareIntent(intent)
        handleOpenMicIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        com.example.service.ScreenAwakeManager.bindActivity(this)
    }

    override fun onDestroy() {
        com.example.service.ScreenAwakeManager.unbindActivity(this)
        super.onDestroy()
    }

    private fun handleOpenMicIntent(incoming: Intent?) {
        if (incoming?.getBooleanExtra(EXTRA_OPEN_MIC, false) == true) {
            incoming.removeExtra(EXTRA_OPEN_MIC)
            OpenMicIntentBridge.request()
        }
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        val mime = incoming.type.orEmpty()
        val text = incoming.getStringExtra(Intent.EXTRA_TEXT)
        @Suppress("DEPRECATION")
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        // Clear action so configuration changes / rotation do not re-trigger summarization.
        incoming.action = null
        SharedIntentBridge.post(mimeType = mime, text = text, uri = streamUri)
    }

    @Suppress("DEPRECATION")
    private fun applyLockScreenWakeFlags(incomingIntent: Intent?) {
        if (incomingIntent?.getBooleanExtra(EXTRA_WAKE_SCREEN, false) == true) {
            incomingIntent.removeExtra(EXTRA_WAKE_SCREEN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    companion object {
        const val EXTRA_WAKE_SCREEN = "com.example.extra.WAKE_SCREEN"
        const val EXTRA_OPEN_MIC = "com.example.extra.OPEN_MIC"
    }
}

private data class SharedContentPayload(
    val id: Long = System.currentTimeMillis(),
    val mimeType: String,
    val text: String?,
    val uri: Uri?
)

private object SharedIntentBridge {
    private val _pending = MutableStateFlow<SharedContentPayload?>(null)
    val pending = _pending.asStateFlow()

    fun post(mimeType: String, text: String?, uri: Uri?) {
        _pending.value = SharedContentPayload(mimeType = mimeType, text = text, uri = uri)
    }

    fun consume() {
        _pending.value = null
    }
}

private object OpenMicIntentBridge {
    private val _requested = MutableStateFlow(false)
    val requested = _requested.asStateFlow()

    fun request() {
        _requested.value = true
    }

    fun consume() {
        _requested.value = false
    }
}

@Composable
private fun VoiceAgentApp(viewModel: VoiceAgentViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTab by rememberSaveable { mutableStateOf(AppTab.AGENT) }
    var pendingSettingsQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCallPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val personalToolsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasContactsPermission = results[Manifest.permission.READ_CONTACTS]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED)
        hasCallPermission = results[Manifest.permission.CALL_PHONE]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED)
        hasSmsPermission = results[Manifest.permission.SEND_SMS]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true) ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        viewModel.onLocationPermissionResult(granted)
        viewModel.refreshPermissionStatuses()
    }

    val pendingLocationQuery by viewModel.pendingLocationQuery.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLocationQuery) {
        val pending = pendingLocationQuery ?: return@LaunchedEffect
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) {
            viewModel.onLocationPermissionResult(true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    var pendingMicAction by remember { mutableStateOf<String?>(null) }
    var pendingOcrFile by remember { mutableStateOf<File?>(null) }
    var pendingCapturePurpose by remember { mutableStateOf(CameraCapturePurpose.NOTE_OCR) }
    var pendingCapturePrompt by remember { mutableStateOf("") }
    var askedPersonalToolsOnLaunch by rememberSaveable { mutableStateOf(false) }

    // Explicitly check and request READ_CONTACTS, CALL_PHONE, and SEND_SMS once on startup if missing.
    LaunchedEffect(Unit) {
        if (!askedPersonalToolsOnLaunch) {
            askedPersonalToolsOnLaunch = true
            val missing = buildList {
                if (!hasContactsPermission) add(Manifest.permission.READ_CONTACTS)
                if (!hasCallPermission) add(Manifest.permission.CALL_PHONE)
                if (!hasSmsPermission) add(Manifest.permission.SEND_SMS)
            }
            if (missing.isNotEmpty()) {
                personalToolsPermissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    val pendingShare by SharedIntentBridge.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingShare) {
        val share = pendingShare ?: return@LaunchedEffect
        SharedIntentBridge.consume()
        currentTab = AppTab.AGENT
        viewModel.processSharedContent(
            mimeType = share.mimeType,
            sharedText = share.text,
            streamUri = share.uri
        )
    }

    val openMicRequested by OpenMicIntentBridge.requested.collectAsStateWithLifecycle()
    val nearbyWifiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed with LAN scan regardless of grant (SSDP + subnet scan still work without it).
        viewModel.scanLocalDevices()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupJson(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupJson(uri)
        }
    }

    val ocrCaptureRequest by NoteOcrBridge.pendingCaptureRequest.collectAsStateWithLifecycle()
    val takeNotePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val file = pendingOcrFile
        val purpose = pendingCapturePurpose
        val prompt = pendingCapturePrompt
        pendingOcrFile = null
        pendingCapturePurpose = CameraCapturePurpose.NOTE_OCR
        pendingCapturePrompt = ""
        if (saved && file != null) {
            if (purpose == CameraCapturePurpose.CAMERA_VISION) {
                viewModel.processCameraVisionPhoto(file, prompt)
            } else {
                viewModel.processCapturedNotePhoto(file)
            }
        } else {
            runCatching { file?.delete() }
        }
    }

    LaunchedEffect(ocrCaptureRequest) {
        val req = ocrCaptureRequest ?: return@LaunchedEffect
        NoteOcrBridge.consumeRequest()
        runCatching {
            val (file, uri) = SkyDiveToolsManager.createTempCaptureUri(context)
            pendingOcrFile = file
            pendingCapturePurpose = req.purpose
            pendingCapturePrompt = req.prompt
            takeNotePhotoLauncher.launch(uri)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                "enroll" -> viewModel.startEnrollPassphraseCapture()
                "verify" -> viewModel.startVoicePassphraseCapture()
                "speaker_sample" -> viewModel.recordSpeakerSample()
                "continuous_mic" -> {
                    currentTab = AppTab.AGENT
                    viewModel.toggleContinuousMicMode(true)
                }
                else -> if (currentTab == AppTab.AGENT) {
                    viewModel.startListeningAfterPermission()
                }
            }
        }
    }

    LaunchedEffect(openMicRequested) {
        if (!openMicRequested) return@LaunchedEffect
        OpenMicIntentBridge.consume()
        currentTab = AppTab.AGENT
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.toggleContinuousMicMode(true)
        } else {
            pendingMicAction = "continuous_mic"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val wakeWordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED)
        hasMicPermission = micOk
        if (micOk) {
            viewModel.setWakeWordEnabled(true)
        }
    }

    val handleToggleWakeWord: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            viewModel.setWakeWordEnabled(false)
        } else {
            val needed = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (needed.isEmpty()) {
                viewModel.setWakeWordEnabled(true)
            } else {
                wakeWordPermissionLauncher.launch(needed.toTypedArray())
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessibilityStatus()
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasContactsPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CONTACTS
                ) == PackageManager.PERMISSION_GRANTED
                hasCallPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CALL_PHONE
                ) == PackageManager.PERMISSION_GRANTED
                hasSmsPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.SEND_SMS
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val handleOrbClick = {
        if (hasMicPermission) {
            viewModel.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleRecordEnrollPassphrase = {
        if (hasMicPermission) {
            viewModel.startEnrollPassphraseCapture()
        } else {
            pendingMicAction = "enroll"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleVerifySpeakPassphrase = {
        if (hasMicPermission) {
            viewModel.startVoicePassphraseCapture()
        } else {
            pendingMicAction = "verify"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleRecordSpeakerSample = {
        if (hasMicPermission) {
            viewModel.recordSpeakerSample()
        } else {
            pendingMicAction = "speaker_sample"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (uiState.showDisclosureDialog) {
        AccessibilityDisclosureDialog(
            onAccept = viewModel::acceptAccessibilityDisclosure,
            onDismiss = viewModel::dismissAccessibilityDisclosure
        )
    }

    uiState.pendingVerification?.let { pending ->
        OwnerVerificationDialog(
            actionDescription = pending.actionDescription,
            requiresPassphrase = pending.requiresPassphrase,
            errorMessage = pending.errorMessage,
            isListening = pending.isListeningPassphrase,
            onSpeakPassphrase = handleVerifySpeakPassphrase,
            onConfirmPassphrase = viewModel::submitOwnerPassphrase,
            onQuickConfirm = viewModel::approveQuickConfirmation,
            onCancel = viewModel::cancelOwnerVerification
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = ObsidianSurface.copy(alpha = 0.96f),
                            border = BorderStroke(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(
                                        CyanPrimary.copy(alpha = 0.36f),
                                        IndigoAccent.copy(alpha = 0.36f),
                                        MagentaAccent.copy(alpha = 0.28f)
                                    )
                                )
                            ),
                            shadowElevation = 14.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val tabAccent = when (tab) {
                                        AppTab.AGENT -> CyanPrimary
                                        AppTab.HISTORY -> IndigoAccent
                                        AppTab.SETTINGS -> ElectricBlue
                                    }
                                    val iconTint by animateColorAsState(
                                        targetValue = if (selected) tabAccent else TextMuted,
                                        animationSpec = tween(220),
                                        label = "navIconTint"
                                    )
                                    val pillScale by animateFloatAsState(
                                        targetValue = if (selected) 1.0f else 0.96f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "navPillScale"
                                    )
                                    Surface(
                                        onClick = { currentTab = tab },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) tabAccent.copy(alpha = 0.18f) else ObsidianBg.copy(alpha = 0f),
                                        border = if (selected) {
                                            BorderStroke(
                                                1.dp,
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        tabAccent.copy(alpha = 0.72f),
                                                        IndigoAccent.copy(alpha = 0.45f)
                                                    )
                                                )
                                            )
                                        } else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .graphicsLayer {
                                                scaleX = pillScale
                                                scaleY = pillScale
                                            }
                                            .minimumInteractiveComponentSize()
                                            .testTag(tab.testTag)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = iconTint,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Visible
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(containerColor = ObsidianSurface) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanPrimary,
                                        selectedTextColor = CyanPrimary,
                                        indicatorColor = CyanContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    when (currentTab) {
                        AppTab.AGENT -> AgentScreen(
                            uiState = uiState,
                            onOrbClick = handleOrbClick,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onSelectLanguage = viewModel::setLanguage,
                            onSelectSpeechMode = viewModel::setSpeechRecognitionMode,
                            onStatusPillClick = {
                                if (!uiState.isAccessibilityConnected && !uiState.isAccessibilityEnabledInSettings &&
                                    uiState.accessibilityWasEverEnabled
                                ) {
                                    viewModel.openAccessibilitySettingsDirectly()
                                } else {
                                    viewModel.showAccessibilityDisclosure()
                                }
                            },
                            onOpenAccessibilitySettingsDirect = viewModel::openAccessibilitySettingsDirectly,
                            onDraftChange = viewModel::onCommandDraftChanged,
                            onSubmitCommand = viewModel::submitCommand,
                            onQuickAction = viewModel::runQuickAction,
                            onClearConversation = viewModel::clearConversationMemory,
                            onOpenNearbyInMaps = viewModel::openLastNearbyInMaps,
                            onToggleContinuousMic = { enable ->
                                if (enable && ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.toggleContinuousMicMode(enable)
                                }
                            },
                            onOpenScreenMirroring = viewModel::openScreenMirroring,
                            onOpenWifiAndCastSettings = {
                                pendingSettingsQuery = "wifi"
                                currentTab = AppTab.SETTINGS
                            },
                            onToggleFloatingBubble = viewModel::toggleFloatingBubble,
                            onOpenOfflineSpeechSettings = viewModel::openOfflineSpeechSettings,
                            modifier = Modifier.weight(1f)
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            uiState = uiState,
                            onBackToAgent = { currentTab = AppTab.AGENT },
                            onFilterSelected = viewModel::setHistoryFilter,
                            onReplayCommand = viewModel::submitCommand,
                            onDeleteItem = viewModel::deleteHistoryItem,
                            onClearAll = viewModel::clearHistory,
                            modifier = Modifier.weight(1f)
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            uiState = uiState,
                            hasMicPermission = hasMicPermission,
                            initialSearchQuery = pendingSettingsQuery,
                            onConsumeInitialSearch = { pendingSettingsQuery = null },
                            onBackToAgent = { currentTab = AppTab.AGENT },
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onOpenAccessibilitySetup = {
                                if (!uiState.isAccessibilityConnected && !uiState.isAccessibilityEnabledInSettings &&
                                    uiState.accessibilityWasEverEnabled
                                ) {
                                    viewModel.openAccessibilitySettingsDirectly()
                                } else {
                                    viewModel.showAccessibilityDisclosure()
                                }
                            },
                            onSelectLanguage = viewModel::setLanguage,
                            onToggleAutoSpeak = viewModel::setAutoSpeak,
                            onToggleAlwaysGemini = viewModel::setAlwaysUseGemini,
                            onSpeechRateChanged = viewModel::setSpeechRate,
                            onTestVoice = viewModel::testVoice,
                            onSaveApiKey = viewModel::saveGeminiApiKey,
                            onClearApiKey = viewModel::clearGeminiApiKey,
                            onTestApiKey = viewModel::testGeminiApiKey,
                            onClearDiagnostics = viewModel::clearGeminiDiagnostics,
                            onSelectAiEngine = viewModel::setPreferredAiEngine,
                            onSaveGroqApiKey = viewModel::saveGroqApiKey,
                            onClearGroqApiKey = viewModel::clearGroqApiKey,
                            onTestGroqApiKey = viewModel::testGroqApiKey,
                            onToggleWakeWord = handleToggleWakeWord,
                            onRecordSpeakerSample = handleRecordSpeakerSample,
                            onSelectSpeakerSensitivity = viewModel::setSpeakerSensitivity,
                            onToggleOnlyMyVoice = viewModel::setOnlyRespondToMyVoice,
                            onClearSpeakerProfile = viewModel::clearSpeakerProfile,
                            onEnrollOwnerVoice = viewModel::enrollOwnerVoice,
                            onRecordOwnerPassphrase = handleRecordEnrollPassphrase,
                            onConsumeCapturedPassphrase = viewModel::consumeCapturedPassphrase,
                            onToggleOwnerGuard = viewModel::setOwnerVerificationEnabled,
                            onClearOwnerProfile = viewModel::clearOwnerVoiceProfile,
                            onRescanInstalledApps = { viewModel.refreshInstalledApps(forceRefresh = true) },
                            hasContactsPermission = hasContactsPermission,
                            hasCallPermission = hasCallPermission,
                            hasSmsPermission = hasSmsPermission,
                            onRequestPersonalToolsPermissions = {
                                personalToolsPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_CONTACTS,
                                        Manifest.permission.CALL_PHONE,
                                        Manifest.permission.SEND_SMS,
                                        Manifest.permission.READ_PHONE_STATE,
                                        Manifest.permission.ANSWER_PHONE_CALLS
                                    )
                                )
                            },
                            onAddQuickShortcut = viewModel::addQuickShortcut,
                            onRemoveQuickShortcut = viewModel::removeQuickShortcut,
                            onOpenNotificationListenerSettings = viewModel::openNotificationListenerSettings,
                            onClearInboxMessages = viewModel::clearInboxMessages,
                            onRunRoutine = viewModel::runRoutineNow,
                            onAddCustomRoutine = viewModel::addCustomRoutine,
                            onRemoveCustomRoutine = viewModel::removeCustomRoutine,
                            onAddManualExpense = viewModel::addManualExpense,
                            onAddManualNote = viewModel::addManualNote,
                            onDeleteNoteExpense = viewModel::deleteNoteExpense,
                            onShareNotesExpensesCsv = {
                                val shareIntent = viewModel.buildNotesExpensesCsvIntent()
                                val chooser = Intent.createChooser(shareIntent, "Export Notes & Expenses")
                                runCatching { context.startActivity(chooser) }
                            },
                            onToggleBatteryAlerts = viewModel::setBatteryAlertsEnabled,
                            onSelectBatteryTarget = viewModel::setBatteryAlertTargetPercent,
                            onToggleChargerAlerts = viewModel::setChargerAlertsEnabled,
                            onExportBackupJson = {
                                exportBackupLauncher.launch("voiceagent_backup.json")
                            },
                            onImportBackupJson = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            onRunMorningBriefing = {
                                currentTab = AppTab.AGENT
                                viewModel.runMorningBriefing()
                            },
                            onAddMemoryFact = viewModel::addMemoryFact,
                            onDeleteMemoryFact = viewModel::deleteMemoryFact,
                            onClearAllMemoryFacts = viewModel::clearAllMemoryFacts,
                            onToggleClipboardHelper = viewModel::setClipboardHelperEnabled,
                            onCaptureClipboard = viewModel::captureCurrentClipboard,
                            onDeleteClipboardSnippet = viewModel::deleteClipboardSnippet,
                            onClearClipboardHistory = viewModel::clearClipboardHistory,
                            onSaveAgentName = viewModel::saveAgentName,
                            onResetAgentName = viewModel::resetAgentName,
                            onSaveAgentGreeting = viewModel::saveAgentGreeting,
                            onResetAgentGreeting = viewModel::resetAgentGreeting,
                            onOpenOverlaySettings = viewModel::openOverlaySettings,
                            onOpenModifySystemSettings = viewModel::openModifySystemSettings,
                            onRequestLocationPermission = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED ||
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.openAppDetailsSettings()
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            onOpenBatteryOptimizationSettings = viewModel::openBatteryOptimizationSettings,
                            onOpenOfflineSpeechSettings = viewModel::openOfflineSpeechSettings,
                            onSaveOpenRouter = viewModel::saveOpenRouterConfig,
                            onClearOpenRouter = viewModel::clearOpenRouterConfig,
                            onSaveCloudflare = viewModel::saveCloudflareConfig,
                            onClearCloudflare = viewModel::clearCloudflareConfig,
                            onSaveMistral = viewModel::saveMistralConfig,
                            onClearMistral = viewModel::clearMistralConfig,
                            onSaveSearchFallback = viewModel::saveSearchFallbackConfig,
                            onClearSearchFallback = viewModel::clearSearchFallbackConfig,
                            onSaveOfflineFact = viewModel::saveOfflineFact,
                            onDeleteOfflineFact = viewModel::deleteOfflineFact,
                            onClearOfflineCache = viewModel::clearOfflineCache,
                            onToggleLocalGemmaEnabled = viewModel::toggleLocalGemmaEnabled,
                            onImportLocalGemmaModel = viewModel::importLocalGemmaModel,
                            onTestLocalGemmaReply = viewModel::testLocalGemmaReply,
                            onClearLocalGemma = viewModel::clearOrUnloadLocalGemma,
                            onScanLocalDevices = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.NEARBY_WIFI_DEVICES
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    nearbyWifiPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                                } else {
                                    viewModel.scanLocalDevices()
                                }
                            },
                            onSaveLocalDevice = viewModel::saveLocalDevice,
                            onRemoveLocalDevice = viewModel::removeLocalDevice,
                            onTriggerLocalDeviceAction = viewModel::triggerLocalDeviceAction,
                            onToggleFloatingBubble = viewModel::toggleFloatingBubble,
                            onToggleContinuousMic = { enable ->
                                if (enable && ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.toggleContinuousMicMode(enable)
                                }
                            },
                            onToggleKeepScreenOnWhileWorking = viewModel::setKeepScreenOnWhileWorking,
                            onToggleKeepScreenOnWhileMicActive = viewModel::setKeepScreenOnWhileMicActive,
                            onOpenScreenMirroring = viewModel::openScreenMirroring,
                            onCastLocalVideo = viewModel::castLocalVideo,
                            onCastVideoUrl = viewModel::castVideoUrl,
                            onStopCasting = viewModel::stopCasting,
                            onProbeLocalIp = viewModel::probeLocalIp,
                            onPauseCasting = viewModel::pauseCasting,
                            onResumeCasting = viewModel::resumeCasting,
                            onCopyCastUrl = viewModel::copyCastStreamUrl,
                            onStartVoiceAliasCapture = {
                                if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.startVoiceAliasCapture()
                                }
                            },
                            onSaveVoiceAlias = viewModel::saveVoiceAlias,
                            onDeleteVoiceAlias = viewModel::deleteVoiceAlias,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Compact in-app floating pill showing live ReAct step or conversational Voice Mode
                AnimatedVisibility(
                    visible = uiState.overlayState.isActive,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    AgentStatusFloatingPill(state = uiState.overlayState)
                }
            }
        }
    }
}
