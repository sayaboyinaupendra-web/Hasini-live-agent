package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AgentPhase
import com.example.model.VoiceLanguage
import com.example.service.AgentOverlayState
import com.example.service.WakeWordPhase
import com.example.service.WakeWordServiceState
import com.example.ui.theme.AmberAi
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LanguagePillSwitcher(
    selected: VoiceLanguage,
    onSelect: (VoiceLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VoiceLanguage.entries.forEach { lang ->
                val isSelected = lang == selected
                val bgColor = when {
                    !isSelected -> Color.Transparent
                    lang == VoiceLanguage.TELUGU -> IndigoAccent.copy(alpha = 0.24f)
                    else -> CyanPrimary.copy(alpha = 0.22f)
                }
                val textColor = when {
                    !isSelected -> TextSecondary
                    lang == VoiceLanguage.TELUGU -> IndigoAccent
                    else -> CyanPrimary
                }

                Box(
                    modifier = Modifier
                        .testTag("lang_pill_${lang.code}")
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(bgColor)
                        .clickable(role = Role.RadioButton) { onSelect(lang) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lang.shortLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun AccessibilityStatusPill(
    isConnected: Boolean,
    isEnabledInSettings: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = isConnected || isEnabledInSettings
    val accent = if (active) EmeraldAccent else AmberAi
    val container = if (active) EmeraldContainer else AmberContainer
    val label = if (isConnected) {
        stringResource(R.string.status_service_on)
    } else if (isEnabledInSettings) {
        "Connecting…"
    } else {
        stringResource(R.string.status_service_off)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .testTag("accessibility_status_pill")
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(50),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VoiceHeroOrbStage(
    phase: AgentPhase,
    selectedLanguage: VoiceLanguage,
    isSpeaking: Boolean,
    onOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    modifier: Modifier = Modifier,
    wakeWord: WakeWordServiceState = WakeWordServiceState(),
    agentName: String = wakeWord.agentName
) {
    val haptics = LocalHapticFeedback.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_hero_1798136131169)
    } else {
        null
    }

    val infinite = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinner_arc"
    )

    val rmsBoost by animateFloatAsState(
        targetValue = if (phase is AgentPhase.Listening) (phase.rmsDb / 10f).coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.7f),
        label = "rms_boost"
    )

    val accentColor = when {
        phase is AgentPhase.Listening -> CyanPrimary
        phase is AgentPhase.Thinking -> AmberAi
        phase is AgentPhase.Executing -> IndigoAccent
        phase is AgentPhase.Speaking -> EmeraldAccent
        phase is AgentPhase.Error -> RoseError
        wakeWord.isRunning && wakeWord.phase == WakeWordPhase.LISTENING_COMMAND -> CyanPrimary
        wakeWord.isRunning && wakeWord.phase == WakeWordPhase.ACKNOWLEDGING -> EmeraldAccent
        wakeWord.isRunning && wakeWord.phase == WakeWordPhase.EXECUTING -> IndigoAccent
        wakeWord.isRunning && wakeWord.phase == WakeWordPhase.SPEAKING -> EmeraldAccent
        wakeWord.isRunning -> EmeraldAccent
        else -> CyanPrimary
    }

    val statusText = when (phase) {
        is AgentPhase.Listening -> phase.partialText.ifBlank { stringResource(R.string.status_mic_listening) }
        is AgentPhase.Thinking -> stringResource(R.string.status_ai_thinking)
        is AgentPhase.Executing -> phase.stepLabel
        is AgentPhase.Speaking -> stringResource(R.string.status_speaking)
        is AgentPhase.Error -> phase.message
        AgentPhase.Idle -> if (wakeWord.isRunning) {
            when (wakeWord.phase) {
                WakeWordPhase.LISTENING_COMMAND -> when {
                    wakeWord.liveCommandText.isNotBlank() -> wakeWord.liveCommandText
                    wakeWord.isConversationActive -> "In conversation — speak anytime"
                    else -> stringResource(R.string.status_mic_listening)
                }
                WakeWordPhase.ACKNOWLEDGING -> wakeWord.statusDetail.ifBlank { stringResource(R.string.status_mic_listening) }
                WakeWordPhase.EXECUTING -> wakeWord.statusDetail.ifBlank { stringResource(R.string.status_executing) }
                WakeWordPhase.SPEAKING -> stringResource(R.string.status_speaking)
                else -> "Listening for '${agentName.ifBlank { "Hasini" }}'..."
            }
        } else {
            stringResource(R.string.status_ready)
        }
    }

    val orbCd = stringResource(R.string.cd_voice_orb)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_voice_hero_1798136131169,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.62f),
                                ObsidianBg.copy(alpha = 0.35f),
                                ObsidianBg.copy(alpha = 0.90f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top language tag
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianBg.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = "${selectedLanguage.nativeName} · ${selectedLanguage.bcp47}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }

                // Interactive Acoustic Voice Orb
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .semantics { contentDescription = orbCd }
                        .testTag("voice_orb_button")
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOrbClick()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseRadius = size.minDimension * 0.34f

                        // Outer pulsing acoustic rings when active or continuously listening for Jarvis
                        val isActive = phase is AgentPhase.Listening ||
                            phase is AgentPhase.Speaking ||
                            wakeWord.isRunning
                        if (isActive) {
                            val r1 = baseRadius + (pulse * 24.dp.toPx()) + (rmsBoost * 10.dp.toPx())
                            drawCircle(
                                color = accentColor.copy(alpha = (1f - pulse) * 0.5f),
                                radius = r1,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }

                        // Subtle ambient halo
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.36f + rmsBoost * 0.2f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.minDimension * 0.5f
                            ),
                            radius = size.minDimension * 0.5f,
                            center = center
                        )

                        // Spinning thinking arc
                        if (phase is AgentPhase.Thinking || phase is AgentPhase.Executing) {
                            val arcDiameter = baseRadius * 2.38f
                            drawArc(
                                color = accentColor,
                                startAngle = spinAngle,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = Offset(
                                    center.x - arcDiameter / 2f,
                                    center.y - arcDiameter / 2f
                                ),
                                size = Size(arcDiameter, arcDiameter),
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Inner glass orb body
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(accentColor, accentColor.copy(alpha = 0.62f))
                            ),
                            radius = baseRadius + (rmsBoost * 4.dp.toPx()),
                            center = center
                        )
                    }

                    Icon(
                        imageVector = when (phase) {
                            is AgentPhase.Listening -> Icons.Rounded.GraphicEq
                            is AgentPhase.Thinking -> Icons.Rounded.AutoAwesome
                            is AgentPhase.Speaking -> Icons.Rounded.GraphicEq
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = null,
                        tint = ObsidianBg,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Bottom phase status + stop button if speaking + live wake-word debug line
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (phase is AgentPhase.Error) RoseError else TextPrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSpeaking) {
                            Surface(
                                onClick = onStopSpeaking,
                                modifier = Modifier
                                    .testTag("stop_speaking_button")
                                    .minimumInteractiveComponentSize(),
                                shape = CircleShape,
                                color = RoseError.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.6f))
                            ) {
                                Box(
                                    modifier = Modifier.padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = stringResource(R.string.cd_stop_speaking),
                                        tint = RoseError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    val debugHeard = wakeWord.lastPartialHeard.trim().ifBlank { wakeWord.lastHeard.trim() }
                    if (wakeWord.isRunning && debugHeard.isNotBlank()) {
                        Text(
                            text = "Heard: \"$debugHeard\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("wake_debug_heard_text")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JsonActionExpandable(
    rawJson: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("toggle_json_button")
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onToggle() }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = AmberAi,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "JSON Action Plan",
                    style = MaterialTheme.typography.labelLarge,
                    color = AmberAi
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = stringResource(R.string.cd_toggle_json),
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Text(
                    text = rawJson,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = CyanPrimary.copy(alpha = 0.92f),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceHighest,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AccessibilityNew,
                contentDescription = null,
                tint = CyanPrimary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.disclosure_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.disclosure_body),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPrimary,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier.testTag("disclosure_accept_button")
            ) {
                Text(text = stringResource(R.string.disclosure_accept), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("disclosure_cancel_button")
            ) {
                Text(text = stringResource(R.string.disclosure_cancel), color = TextMuted)
            }
        }
    )
}

@Composable
fun LanguageBadge(code: String, modifier: Modifier = Modifier) {
    val lang = VoiceLanguage.fromCode(code)
    val accent = when (lang) {
        VoiceLanguage.TELUGU -> IndigoAccent
        VoiceLanguage.ENGLISH -> CyanPrimary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Text(
            text = lang.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun OwnerVerificationDialog(
    actionDescription: String,
    requiresPassphrase: Boolean,
    errorMessage: String?,
    isListening: Boolean,
    onSpeakPassphrase: () -> Unit,
    onConfirmPassphrase: (String) -> Unit,
    onQuickConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var showText by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = ObsidianSurfaceHighest,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = AmberAi,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = stringResource(
                    if (requiresPassphrase) R.string.verify_dialog_title else R.string.confirm_dialog_title
                ),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (requiresPassphrase) {
                        "Confirm owner identity before $actionDescription."
                    } else {
                        "VoiceAgent is about to proceed with $actionDescription. Allow this step?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (requiresPassphrase) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_passphrase_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.verify_dialog_hint),
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showText = !showText },
                                modifier = Modifier.testTag("verify_toggle_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = stringResource(R.string.cd_toggle_passphrase_visibility),
                                    tint = TextSecondary
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AmberAi,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = AmberAi
                        )
                    )

                    OutlinedButton(
                        onClick = onSpeakPassphrase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("verify_speak_button"),
                        border = BorderStroke(1.dp, if (isListening) EmeraldAccent else CyanPrimary)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.cd_record_passphrase),
                            tint = if (isListening) EmeraldAccent else CyanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isListening) stringResource(R.string.status_mic_listening) else "Speak Passphrase",
                            color = if (isListening) EmeraldAccent else CyanPrimary
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = RoseError
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (requiresPassphrase) onConfirmPassphrase(passphrase) else onQuickConfirm()
                },
                enabled = if (requiresPassphrase) passphrase.isNotBlank() && !isListening else true,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberAi,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier.testTag("verify_confirm_button")
            ) {
                Text(
                    text = stringResource(
                        if (requiresPassphrase) R.string.verify_dialog_confirm else R.string.confirm_dialog_button
                    ),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("verify_cancel_button")
            ) {
                Text(text = stringResource(R.string.verify_dialog_cancel), color = TextMuted)
            }
        }
    )
}

@Composable
fun AgentStatusFloatingPill(
    state: AgentOverlayState,
    modifier: Modifier = Modifier
) {
    val accent = when {
        state.awaitingConfirmation -> AmberAi
        state.isConversationalListening -> EmeraldAccent
        else -> CyanPrimary
    }
    val heading = when {
        state.stepIndex > 0 -> "Step ${state.stepIndex}/${state.maxSteps} · ${state.statusText}"
        else -> state.statusText.ifBlank { "VoiceAgent" }
    }

    Surface(
        modifier = modifier.testTag("agent_floating_status_pill"),
        shape = RoundedCornerShape(50),
        color = ObsidianSurfaceHighest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.detailText.isNotBlank()) {
                    Text(
                        text = state.detailText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
