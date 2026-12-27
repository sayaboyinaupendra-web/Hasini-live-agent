package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import com.example.R
import com.example.ai.ConversationRole
import com.example.model.AgentActionType
import com.example.model.AgentPhase
import com.example.model.CommandSource
import com.example.model.SpeechRecognitionMode
import com.example.service.ReportExportHelper
import com.example.ui.LastExecutionSummary
import kotlinx.coroutines.launch
import com.example.ui.MainUiState
import com.example.ui.components.JsonActionExpandable
import com.example.ui.components.LanguageBadge
import com.example.ui.components.LanguagePillSwitcher
import com.example.ui.components.VoiceVisualizer
import com.example.ai.MultiProviderFallbackClient
import com.example.ui.theme.AmberAi
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AuroraBgDeep
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AgentScreen(
    uiState: MainUiState,
    onOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectLanguage: (com.example.model.VoiceLanguage) -> Unit,
    onStatusPillClick: () -> Unit,
    onOpenAccessibilitySettingsDirect: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onQuickAction: (AgentActionType, String?, String) -> Unit,
    onClearConversation: () -> Unit,
    onOpenNearbyInMaps: () -> Unit = {},
    onToggleContinuousMic: (Boolean) -> Unit = {},
    onOpenScreenMirroring: () -> Unit = {},
    onOpenWifiAndCastSettings: () -> Unit = {},
    onToggleFloatingBubble: (Boolean) -> Unit = {},
    onOpenOfflineSpeechSettings: () -> Unit = {},
    onSelectSpeechMode: (SpeechRecognitionMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var jsonExpanded by rememberSaveable { mutableStateOf(false) }
    val isOfflineDevice = !uiState.isOnline
    val lastSource = uiState.lastExecution?.plan?.source
    val isOfflineReply = isOfflineDevice
    val isListening = uiState.phase is AgentPhase.Listening
    val isThinking = uiState.phase is AgentPhase.Thinking || uiState.phase is AgentPhase.Executing
    val glowColor = when {
        uiState.phase is AgentPhase.Error -> MagentaAccent
        isListening -> ElectricBlue
        isThinking -> IndigoAccent
        uiState.isSpeaking || uiState.phase is AgentPhase.Speaking -> EmeraldAccent
        isOfflineReply -> AmberAi
        else -> CyanPrimary
    }
    val secondaryGlowColor = when {
        isListening -> CyanPrimary
        isThinking -> MagentaAccent
        uiState.isSpeaking || uiState.phase is AgentPhase.Speaking -> CyanPrimary
        isOfflineReply -> GoldAccent
        else -> IndigoAccent
    }
    val accessibilityReady = uiState.isAccessibilityConnected || uiState.isAccessibilityEnabledInSettings
    val liveDotColor = when {
        uiState.isSpeaking || uiState.phase is AgentPhase.Speaking -> EmeraldAccent
        isListening -> CyanPrimary
        isThinking -> MagentaAccent
        uiState.wakeWord.isRunning -> EmeraldAccent
        isOfflineReply -> AmberAi
        else -> CyanPrimary
    }

    val auroraMotion = rememberInfiniteTransition(label = "agentAurora")
    val auroraDrift by auroraMotion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auroraDrift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(colors = listOf(ObsidianBg, AuroraBgDeep))
            )
            .drawBehind {
                // Primary breathing state halo behind the central orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.24f),
                            secondaryGlowColor.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.46f + auroraDrift * 0.08f), size.height * 0.23f),
                        radius = size.maxDimension * 0.56f
                    ),
                    center = Offset(size.width * (0.46f + auroraDrift * 0.08f), size.height * 0.23f),
                    radius = size.maxDimension * 0.56f
                )
                // Ambient violet/magenta corner drift for rich colorful depth
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MagentaAccent.copy(alpha = 0.11f),
                            IndigoAccent.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.85f - auroraDrift * 0.18f), size.height * (0.58f + auroraDrift * 0.08f)),
                        radius = size.maxDimension * 0.44f
                    ),
                    center = Offset(size.width * (0.85f - auroraDrift * 0.18f), size.height * (0.58f + auroraDrift * 0.08f)),
                    radius = size.maxDimension * 0.44f
                )
                // Lower emerald/cyan glow behind bottom quick deck
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            EmeraldAccent.copy(alpha = 0.08f),
                            CyanPrimary.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.18f + auroraDrift * 0.15f), size.height * 0.82f),
                        radius = size.maxDimension * 0.40f
                    ),
                    center = Offset(size.width * (0.18f + auroraDrift * 0.15f), size.height * 0.82f),
                    radius = size.maxDimension * 0.40f
                )
            },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "hasini_premium_status") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = ObsidianSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanPrimary)
                            Column {
                                Text("హసిని · AI Assistant", color = TextPrimary,
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (isListening) "వింటున్నాను…" else if (isThinking) "ఆలోచిస్తున్నాను…"
                                    else if (uiState.isSpeaking) "మాట్లాడుతున్నాను…" else "నీకు సహాయం చేయడానికి సిద్ధంగా ఉన్నాను",
                                    color = TextSecondary, style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                // Minimal top bar: Brand wordmark + live dot + compact status icons
                item(key = "agent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.agentName.ifBlank { stringResource(R.string.app_name) },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(liveDotColor)
                                )
                            }
                            Text(
                                text = if (uiState.activePackage != null) {
                                    "Active · ${uiState.activePackage.substringAfterLast('.')}"
                                } else {
                                    "Telugu · English"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Live Online / Offline status badge
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = (if (isOfflineDevice) AmberAi else EmeraldAccent).copy(alpha = 0.16f),
                                border = BorderStroke(
                                    1.dp,
                                    (if (isOfflineDevice) AmberAi else EmeraldAccent).copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.testTag("network_status_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isOfflineDevice) AmberAi else EmeraldAccent)
                                    )
                                    Text(
                                        text = if (isOfflineDevice) "OFFLINE" else "ONLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOfflineDevice) AmberAi else EmeraldAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Compact Overlay / Accessibility status button (48dp touch target)
                            Surface(
                                onClick = onStatusPillClick,
                                shape = CircleShape,
                                color = (if (accessibilityReady) CyanPrimary else AmberAi).copy(alpha = 0.14f),
                                border = BorderStroke(
                                    1.dp,
                                    (if (accessibilityReady) CyanPrimary else AmberAi).copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("accessibility_status_icon_button")
                            ) {
                                Box(
                                    modifier = Modifier.size(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (accessibilityReady) Icons.Rounded.Shield else Icons.Rounded.WarningAmber,
                                        contentDescription = if (accessibilityReady) {
                                            "Accessibility active"
                                        } else {
                                            "Enable accessibility control"
                                        },
                                        tint = if (accessibilityReady) CyanPrimary else AmberAi,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

            // Persistent recovery banner whenever Accessibility is disconnected or turned off by the OS
            if (!uiState.isAccessibilityConnected && !uiState.isAccessibilityEnabledInSettings) {
                item(key = "accessibility_banner") {
                    val wasDisconnected = uiState.accessibilityWasEverEnabled
                    val bannerAccent = if (wasDisconnected) RoseError else AmberAi
                    Surface(
                        onClick = onOpenAccessibilitySettingsDirect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accessibility_recovery_banner"),
                        shape = RoundedCornerShape(16.dp),
                        color = bannerAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = bannerAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        if (wasDisconnected) R.string.accessibility_banner_disconnected_title
                                        else R.string.accessibility_banner_disabled_title
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = bannerAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        if (wasDisconnected) R.string.accessibility_banner_disconnected_desc
                                        else R.string.accessibility_banner_disabled_desc
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                            TextButton(
                                onClick = onOpenAccessibilitySettingsDirect,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("accessibility_recovery_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.accessibility_banner_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bannerAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Compact 1-line offline voice pack diagnostic banner when offline or voice pack missing
            val offlineWarning = uiState.offlineVoiceWarning
                ?: uiState.wakeWord.offlineVoicePackWarning
            if ((isOfflineDevice && !uiState.permissionStatus.offlineVoiceReady) || !offlineWarning.isNullOrBlank()) {
                item(key = "offline_voice_banner") {
                    Surface(
                        onClick = onOpenOfflineSpeechSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_voice_diagnostic_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = AmberAi.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Offline voice check",
                                tint = AmberAi,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = offlineWarning
                                    ?: "Offline Voice Ready: download English/Telugu speech packs for zero-internet voice control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2
                            )
                            TextButton(
                                onClick = onOpenOfflineSpeechSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("offline_voice_banner_button")
                            ) {
                                Text(
                                    text = "Packs",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AmberAi,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 1-Tap Bilingual Voice Mode Switcher: Telugu (te-IN) | Tanglish (en-IN) | Auto Switch
            item {
                val hostView = LocalView.current
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpeechRecognitionMode.entries.forEach { mode ->
                                val selected = uiState.preferences.speechRecognitionMode == mode
                                val chipBg = when {
                                    !selected -> Color.Transparent
                                    mode == SpeechRecognitionMode.TELUGU -> IndigoAccent.copy(alpha = 0.28f)
                                    mode == SpeechRecognitionMode.TANGLISH -> CyanPrimary.copy(alpha = 0.24f)
                                    else -> EmeraldAccent.copy(alpha = 0.22f)
                                }
                                val chipColor = when {
                                    !selected -> TextSecondary
                                    mode == SpeechRecognitionMode.TELUGU -> IndigoAccent
                                    mode == SpeechRecognitionMode.TANGLISH -> CyanPrimary
                                    else -> EmeraldAccent
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("speech_mode_pill_${mode.code}")
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .background(chipBg)
                                        .clickable {
                                            hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onSelectSpeechMode(mode)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (mode) {
                                            SpeechRecognitionMode.TELUGU -> "Telugu (te-IN)"
                                            SpeechRecognitionMode.TANGLISH -> "Tanglish (en-IN)"
                                            SpeechRecognitionMode.AUTO -> "Auto Switch"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chipColor,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        val contOn = uiState.isContinuousMicOn
                        com.example.ui.components.GlassButton(
                            onClick = { onToggleContinuousMic(!contOn) },
                            filled = contOn,
                            accentColor = if (contOn) EmeraldAccent else CyanPrimary,
                            secondaryAccent = if (contOn) CyanPrimary else IndigoAccent,
                            contentColor = if (contOn) ObsidianBg else TextPrimary,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("continuous_mic_chip")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = if (contOn) "Mic ON, tap to turn OFF" else "Mic OFF, tap to start",
                                tint = if (contOn) ObsidianBg else CyanPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (contOn) "MIC ON — Waiting for command (Tap to OFF)" else "MIC OFF — Tap to Start",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.wakeWord.isRunning) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Hearing,
                                        contentDescription = null,
                                        tint = EmeraldAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (uiState.wakeWord.isConversationActive) {
                                            "${uiState.agentName} Live"
                                        } else {
                                            "${uiState.agentName} On"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (uiState.ownerVoice.profile.isEnrolled && uiState.ownerVoice.profile.isEnabled) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.owner_guard_active),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (uiState.preferences.alwaysUseGemini) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = AmberContainer,
                            border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = AmberAi,
                                    modifier = Modifier.size(14.dp)
                                )
                                    Text(
                                        text = "Gemini Mode",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberAi
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // Hero Breathing AI Orb + Live Waveform + Active Provider / Offline Ready Pill
            item(key = "hero_orb_stage") {
                VoiceVisualizer(
                    phase = uiState.phase,
                    isSpeaking = uiState.isSpeaking,
                    lastSource = lastSource,
                    agentName = uiState.agentName,
                    wakeWord = uiState.wakeWord,
                    onOrbClick = onOrbClick,
                    onStopSpeaking = onStopSpeaking,
                    isOfflineDevice = isOfflineDevice
                )
            }

            // Colorful 1-Tap Quick Smart Hub (Mirror TV, Wi-Fi Devices, Float Bubble, Loop Mic)
            item(key = "quick_smart_hub") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartHubTile(
                        label = "Mirror TV",
                        icon = Icons.Rounded.Cast,
                        accent = ElectricBlue,
                        secondary = IndigoAccent,
                        active = uiState.castState.isServerRunning || uiState.castState.activeTargetName.isNotBlank(),
                        testTag = "hub_mirror_tv_tile",
                        onClick = onOpenScreenMirroring,
                        modifier = Modifier.weight(1f)
                    )
                    SmartHubTile(
                        label = "Wi-Fi Hub",
                        icon = Icons.Rounded.Tv,
                        accent = CyanPrimary,
                        secondary = EmeraldAccent,
                        active = uiState.localDevices.discoveredDevices.isNotEmpty() || uiState.localDevices.savedDevices.isNotEmpty(),
                        testTag = "hub_wifi_devices_tile",
                        onClick = onOpenWifiAndCastSettings,
                        modifier = Modifier.weight(1f)
                    )
                    SmartHubTile(
                        label = if (uiState.isFloatingBubbleRunning) "Bubble ON" else "Bubble",
                        icon = Icons.Rounded.BubbleChart,
                        accent = MagentaAccent,
                        secondary = IndigoAccent,
                        active = uiState.isFloatingBubbleRunning,
                        testTag = "hub_floating_bubble_tile",
                        onClick = { onToggleFloatingBubble(!uiState.isFloatingBubbleRunning) },
                        modifier = Modifier.weight(1f)
                    )
                    SmartHubTile(
                        label = if (uiState.isContinuousMicOn) "MIC ON" else "MIC OFF",
                        icon = Icons.Rounded.Mic,
                        accent = EmeraldAccent,
                        secondary = CyanPrimary,
                        active = uiState.isContinuousMicOn,
                        testTag = "hub_loop_mic_tile",
                        onClick = { onToggleContinuousMic(!uiState.isContinuousMicOn) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // TTS warning notice if regional voice pack isn't installed
            if (!uiState.ttsWarning.isNullOrBlank()) {
                item(key = "tts_warning") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = AmberContainer,
                        border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberAi,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = uiState.ttsWarning,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberAi
                            )
                        }
                    }
                }
            }

            // Live Recognized Command Banner (updates in real time during onPartialResults & onResults)
            if (uiState.liveRecognizedText.isNotBlank()) {
                item(key = "live_spoken_command_banner") {
                    val accent = if (uiState.isLiveRecognizedFinal) EmeraldAccent else CyanPrimary
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_spoken_command_banner"),
                        shape = RoundedCornerShape(16.dp),
                        color = accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.isLiveRecognizedFinal) Icons.Rounded.CheckCircle else Icons.Rounded.Hearing,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isLiveRecognizedFinal) "Heard command" else "Listening live…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = uiState.liveRecognizedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // One-tap Google Maps action for nearby places results
            uiState.nearbyMapsSuggestion?.let { suggestion ->
                item(key = "nearby_maps_card") {
                    Surface(
                        onClick = onOpenNearbyInMaps,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_nearby_maps_button"),
                        shape = RoundedCornerShape(16.dp),
                        color = IndigoAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = "Open in Google Maps",
                                tint = IndigoAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Open in Google Maps",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IndigoAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = suggestion.buildDisplayLabel(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Command input bar is now docked at the bottom with floating quick-action chips

            // Last Executed Plan + Expandable JSON Action Drawer
            item {
                AnimatedVisibility(visible = uiState.lastExecution != null) {
                    uiState.lastExecution?.let { summary ->
                        LastExecutionCard(
                            summary = summary,
                            jsonExpanded = jsonExpanded,
                            onToggleJson = { jsonExpanded = !jsonExpanded }
                        )
                    }
                }
            }

            // Recent Conversational Memory (Last 10 Turns)
            if (uiState.conversationTurns.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SectionLabel(text = stringResource(R.string.conversation_title))
                                TextButton(
                                    onClick = onClearConversation,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_conversation_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.conversation_clear),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPrimary
                                    )
                                }
                            }
                            uiState.conversationTurns.takeLast(6).forEach { turn ->
                                val isUser = turn.role == ConversationRole.USER
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isUser) CyanPrimary.copy(alpha = 0.16f) else ObsidianSurfaceHigh,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isUser) CyanPrimary.copy(alpha = 0.35f) else ObsidianBorder
                                        )
                                    ) {
                                        Text(
                                            text = turn.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isUser) CyanPrimary else TextPrimary,
                                            modifier = Modifier
                                                .widthIn(max = 280.dp)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick App Launchers (WhatsApp, YouTube, Phone, Settings)
            item {
                SectionLabel(text = stringResource(R.string.quick_apps_title))
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppLaunchPill(
                        label = stringResource(R.string.app_whatsapp),
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        accent = EmeraldAccent,
                        testTag = "quick_app_whatsapp",
                        onClick = { onQuickAction(AgentActionType.OPEN_APP, "WhatsApp", "Open WhatsApp") }
                    )
                    AppLaunchPill(
                        label = stringResource(R.string.app_youtube),
                        icon = Icons.Rounded.PlayCircle,
                        accent = RoseError,
                        testTag = "quick_app_youtube",
                        onClick = { onQuickAction(AgentActionType.OPEN_APP, "YouTube", "Open YouTube") }
                    )
                    AppLaunchPill(
                        label = stringResource(R.string.app_phone),
                        icon = Icons.Rounded.Call,
                        accent = CyanPrimary,
                        testTag = "quick_app_phone",
                        onClick = { onQuickAction(AgentActionType.OPEN_APP, "Phone", "Open Phone") }
                    )
                    AppLaunchPill(
                        label = stringResource(R.string.app_settings),
                        icon = Icons.Rounded.Settings,
                        accent = IndigoAccent,
                        testTag = "quick_app_settings",
                        onClick = { onQuickAction(AgentActionType.OPEN_APP, "Settings", "Open Settings") }
                    )
                }
            }

            // Quick Phone Control Pad (Home, Back, Scroll Down/Up, Recents, Notifications)
            item {
                SectionLabel(text = stringResource(R.string.quick_controls_title))
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ControlTile(
                                label = stringResource(R.string.action_back),
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                testTag = "quick_ctrl_back",
                                onClick = { onQuickAction(AgentActionType.GO_BACK, null, "Go Back") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_home),
                                icon = Icons.Rounded.Home,
                                testTag = "quick_ctrl_home",
                                onClick = { onQuickAction(AgentActionType.GO_HOME, null, "Go Home") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_recents),
                                icon = Icons.Rounded.Layers,
                                testTag = "quick_ctrl_recents",
                                onClick = { onQuickAction(AgentActionType.OPEN_RECENTS, null, "Open Recents") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ControlTile(
                                label = stringResource(R.string.action_scroll_down),
                                icon = Icons.Rounded.ArrowDownward,
                                testTag = "quick_ctrl_scroll_down",
                                onClick = { onQuickAction(AgentActionType.SCROLL_DOWN, null, "Scroll Down") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_scroll_up),
                                icon = Icons.Rounded.ArrowUpward,
                                testTag = "quick_ctrl_scroll_up",
                                onClick = { onQuickAction(AgentActionType.SCROLL_UP, null, "Scroll Up") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_notifications),
                                icon = Icons.Rounded.Notifications,
                                testTag = "quick_ctrl_notifications",
                                onClick = { onQuickAction(AgentActionType.OPEN_NOTIFICATIONS, null, "Notifications") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ControlTile(
                                label = stringResource(R.string.action_flashlight),
                                icon = Icons.Rounded.FlashlightOn,
                                testTag = "quick_ctrl_flashlight",
                                onClick = { onQuickAction(AgentActionType.TOGGLE_FLASHLIGHT, "toggle", "Toggle Flashlight") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_wifi),
                                icon = Icons.Rounded.Wifi,
                                testTag = "quick_ctrl_wifi",
                                onClick = { onQuickAction(AgentActionType.OPEN_SETTING, "wifi", "Wi-Fi Settings") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTile(
                                label = stringResource(R.string.action_lock),
                                icon = Icons.Rounded.Lock,
                                testTag = "quick_ctrl_lock",
                                onClick = { onQuickAction(AgentActionType.LOCK_SCREEN, null, "Lock Phone") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Try Saying Prompts in the active language
            item {
                SectionLabel(text = "Try Saying (${uiState.preferences.language.nativeName})")
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.preferences.language.sampleCommands.forEachIndexed { idx, prompt ->
                        Surface(
                            onClick = { onSubmitCommand(prompt) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sample_prompt_$idx"),
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

                item { Spacer(modifier = Modifier.height(6.dp)) }
            }

            // Bottom area: floating horizontal quick-action chips + glowing Mic/Keyboard input bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickWorkflowChipsRow(onChipClick = onSubmitCommand)
                CommandInputBar(
                    value = uiState.commandDraft,
                    onValueChange = onDraftChange,
                    onSubmit = { onSubmitCommand(uiState.commandDraft) },
                    onMicClick = onOrbClick,
                    isListening = isListening,
                    accentColor = glowColor
                )
            }
        }
    }
}

private data class QuickWorkflowChip(
    val label: String,
    val prompt: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String
)

@Composable
private fun QuickWorkflowChipsRow(
    onChipClick: (String) -> Unit
) {
    val chips = remember {
        listOf(
            QuickWorkflowChip(
                label = "Cybercrime",
                prompt = "Draft a Cybercrime 1930 complaint letter and action checklist in English and Telugu",
                icon = Icons.Rounded.Shield,
                accent = RoseError,
                testTag = "chip_cybercrime"
            ),
            QuickWorkflowChip(
                label = "RTI",
                prompt = "Draft an RTI Act 2005 application with fee details and checklist",
                icon = Icons.Rounded.PictureAsPdf,
                accent = AmberAi,
                testTag = "chip_rti"
            ),
            QuickWorkflowChip(
                label = "Timeline",
                prompt = "Create a chronological evidence timeline table (Date | Event | Details | Source)",
                icon = Icons.Rounded.TableChart,
                accent = CyanPrimary,
                testTag = "chip_timeline"
            ),
            QuickWorkflowChip(
                label = "Gmail",
                prompt = "Show Gmail search queries and draft a formal email reply template",
                icon = Icons.AutoMirrored.Rounded.Chat,
                accent = IndigoAccent,
                testTag = "chip_gmail"
            ),
            QuickWorkflowChip(
                label = "Price Compare",
                prompt = "Compare online prices and tell me the best value option",
                icon = Icons.Rounded.Bolt,
                accent = EmeraldAccent,
                testTag = "chip_price_compare"
            )
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { chip ->
            Surface(
                onClick = { onChipClick(chip.prompt) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(chip.testTag),
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, chip.accent.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = chip.icon,
                        contentDescription = chip.label,
                        tint = chip.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onMicClick: () -> Unit,
    isListening: Boolean,
    accentColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = ObsidianSurface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = if (isListening) 1.5.dp else 1.dp,
            color = if (isListening) ElectricBlue else accentColor.copy(alpha = 0.35f)
        ),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onMicClick,
                modifier = Modifier.testTag("floating_mic_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) ElectricBlue else accentColor.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Speak command",
                        tint = if (isListening) ObsidianBg else accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_text_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.hint_command_input),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = CyanPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank()) onSubmit() })
            )
            IconButton(
                onClick = onSubmit,
                enabled = value.isNotBlank(),
                modifier = Modifier.testTag("send_command_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (value.isNotBlank()) CyanPrimary else ObsidianSurfaceHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_command),
                        tint = if (value.isNotBlank()) ObsidianBg else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LastExecutionCard(
    summary: LastExecutionSummary,
    jsonExpanded: Boolean,
    onToggleJson: () -> Unit
) {
    val isAi = summary.plan.source == CommandSource.GEMINI || summary.plan.source == CommandSource.GROQ
    val isOfflineBrain = summary.plan.source == CommandSource.OFFLINE_BRAIN
    val isOfflineGemma = summary.plan.source == CommandSource.OFFLINE_GEMMA
    val allOk = summary.stepResults.all { it.succeeded }
    var cardExpanded by rememberSaveable(summary.plan.reply.hashCode()) { mutableStateOf(true) }
    val sourceAccent = when {
        isOfflineGemma || isOfflineBrain -> AmberAi
        summary.plan.source == CommandSource.GEMINI -> IndigoAccent
        isAi -> CyanPrimary
        else -> CyanPrimary
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, if (allOk) ObsidianBorder else RoseError.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageBadge(code = summary.plan.language.code)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = sourceAccent.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isOfflineGemma -> Icons.Rounded.Psychology
                                    isOfflineBrain -> Icons.Rounded.WifiOff
                                    isAi -> Icons.Rounded.AutoAwesome
                                    else -> Icons.Rounded.Bolt
                                },
                                contentDescription = when {
                                    isOfflineGemma -> "Offline Gemma"
                                    isOfflineBrain -> "Offline Brain"
                                    else -> null
                                },
                                tint = sourceAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = summary.plan.source.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = sourceAccent
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (allOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (allOk) EmeraldAccent else RoseError,
                        modifier = Modifier.size(20.dp)
                    )
                    IconButton(
                        onClick = { cardExpanded = !cardExpanded },
                        modifier = Modifier.testTag("toggle_report_card_button")
                    ) {
                        Icon(
                            imageVector = if (cardExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (cardExpanded) "Collapse card" else "Expand card",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Text(
                text = "“${summary.transcript}”",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = if (cardExpanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = summary.plan.reply,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = if (cardExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )

            AnimatedVisibility(visible = cardExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

            // Step breakdown pills
            if (summary.stepResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    summary.stepResults.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (step.succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (step.succeeded) EmeraldAccent else RoseError,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = step.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (step.succeeded) TextSecondary else RoseError,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            // 5-Step Autonomous Agent Execution Plan
            if (summary.agentLoopSteps.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurface.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "5-Step Autonomous Plan",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        summary.agentLoopSteps.forEach { step ->
                            val isApproval = step.status == "awaiting_approval"
                            val tint = when {
                                isApproval -> AmberAi
                                step.status == "skipped" -> TextSecondary.copy(alpha = 0.6f)
                                else -> EmeraldAccent
                            }
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isApproval) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                                    contentDescription = step.title,
                                    tint = tint,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(15.dp)
                                )
                                Column {
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isApproval) AmberAi else TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = step.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Human-in-the-Loop Approval Checkpoint Banner
            if (summary.requiresApproval && !summary.approvalPrompt.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberAi.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Approval required",
                                tint = AmberAi,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = summary.approvalPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                        if (!summary.officialPortalUrl.isNullOrBlank()) {
                            val portalUrl = summary.officialPortalUrl
                            val portalLabel = summary.officialPortalLabel ?: "Open Official Portal"
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(portalUrl)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_official_portal_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = portalLabel,
                                    tint = AmberAi,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Approve & Open $portalLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberAi,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (ReportExportHelper.looksExportable(summary.plan.reply)) {
                var exportStatus by remember(summary.plan.reply) { mutableStateOf<String?>(null) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportActionPill(
                        label = "Save PDF",
                        icon = Icons.Rounded.PictureAsPdf,
                        accent = RoseError,
                        testTag = "save_report_pdf_button",
                        onClick = {
                            scope.launch {
                                val file = ReportExportHelper.exportToPdf(
                                    context = context,
                                    title = summary.plan.intent,
                                    body = summary.plan.reply,
                                    fileName = summary.plan.intent
                                )
                                val msg = if (file != null) {
                                    "Saved A4 PDF: ${file.name}"
                                } else {
                                    "Could not save PDF."
                                }
                                exportStatus = msg
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    ExportActionPill(
                        label = "Save CSV",
                        icon = Icons.Rounded.TableChart,
                        accent = EmeraldAccent,
                        testTag = "export_report_csv_button",
                        onClick = {
                            scope.launch {
                                val file = ReportExportHelper.exportToCsv(
                                    context = context,
                                    fileName = summary.plan.intent,
                                    csvContent = summary.plan.reply
                                )
                                val msg = if (file != null) {
                                    "Saved Excel/CSV: ${file.name}"
                                } else {
                                    "Could not save CSV."
                                }
                                exportStatus = msg
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    ExportActionPill(
                        label = "Copy",
                        icon = Icons.Rounded.ContentCopy,
                        accent = IndigoAccent,
                        testTag = "copy_report_text_button",
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText(summary.plan.intent, summary.plan.reply))
                            val msg = "Copied to clipboard"
                            exportStatus = msg
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                    ExportActionPill(
                        label = "Share",
                        icon = Icons.Rounded.Share,
                        accent = CyanPrimary,
                        testTag = "share_report_text_button",
                        onClick = {
                            scope.launch {
                                val shared = ReportExportHelper.exportAndShareFile(
                                    context = context,
                                    title = summary.plan.intent,
                                    content = summary.plan.reply,
                                    extension = "pdf"
                                )
                                if (!shared) {
                                    exportStatus = "Could not open share sheet."
                                }
                            }
                        }
                    )
                }
                if (exportStatus != null) {
                    Text(
                        text = exportStatus.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldAccent
                    )
                }
            }

            JsonActionExpandable(
                rawJson = summary.plan.rawJson,
                expanded = jsonExpanded,
                onToggle = onToggleJson
            )
                }
            }
        }
    }
}

@Composable
private fun ExportActionPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AppLaunchPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ControlTile(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyanPrimary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun SmartHubTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    secondary: Color,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) accent.copy(alpha = 0.20f) else ObsidianSurface.copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (active) 1.4.dp else 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    accent.copy(alpha = if (active) 0.95f else 0.42f),
                    secondary.copy(alpha = if (active) 0.72f else 0.22f)
                )
            )
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = if (active) 0.34f else 0.16f),
                                secondary.copy(alpha = if (active) 0.26f else 0.10f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) accent else accent.copy(alpha = 0.92f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accent else TextPrimary,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
