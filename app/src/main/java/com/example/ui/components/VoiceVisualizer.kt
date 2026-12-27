package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AgentPhase
import com.example.model.CommandSource
import com.example.service.WakeWordServiceState
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lightweight, ultra-smooth 60fps Aurora Neon Dark visualizer for Hasini.
 * Tuned for ColorOS / OPPO devices using `rememberInfiniteTransition`, `graphicsLayer`,
 * and zero heavy allocations inside Canvas draw loops.
 *
 * State gradients:
 * - Idle: Smooth Cyan -> Violet aurora glow
 * - Listening: Electric Blue -> Cyan pulsing waveform synced to mic RMS
 * - Thinking / Planning: Violet -> Magenta rotating shimmer
 * - Speaking: Emerald Mint -> Cyan rhythmic bars
 * - Offline Mode: Warm Amber -> Gold glow with "Offline Ready" pill
 */
@Composable
fun VoiceVisualizer(
    phase: AgentPhase,
    isSpeaking: Boolean,
    lastSource: CommandSource?,
    agentName: String,
    wakeWord: WakeWordServiceState,
    onOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    isOfflineDevice: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isListening = phase is AgentPhase.Listening
    val isThinking = phase is AgentPhase.Thinking
    val isExecuting = phase is AgentPhase.Executing
    val isActiveSpeaking = isSpeaking || phase is AgentPhase.Speaking
    val isError = phase is AgentPhase.Error
    val isOfflineState = isOfflineDevice ||
        lastSource == CommandSource.OFFLINE_BRAIN ||
        lastSource == CommandSource.OFFLINE_GEMMA

    val targetPrimaryAccent = when {
        isError -> MagentaAccent
        isListening -> ElectricBlue
        isThinking || isExecuting -> IndigoAccent
        isActiveSpeaking -> EmeraldAccent
        isOfflineState -> AmberAi
        else -> CyanPrimary
    }
    val targetSecondaryAccent = when {
        isError -> RoseError.copy(alpha = 0.8f)
        isListening -> CyanPrimary
        isThinking || isExecuting -> MagentaAccent
        isActiveSpeaking -> CyanPrimary
        isOfflineState -> GoldAccent
        else -> IndigoAccent
    }

    val primaryColor by animateColorAsState(
        targetValue = targetPrimaryAccent,
        animationSpec = tween(durationMillis = 280),
        label = "orbPrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = targetSecondaryAccent,
        animationSpec = tween(durationMillis = 280),
        label = "orbSecondary"
    )

    val rawRms = when (phase) {
        is AgentPhase.Listening -> ((phase.rmsDb + 2f) / 12f).coerceIn(0f, 1f)
        is AgentPhase.Speaking -> 0.58f
        else -> if (isActiveSpeaking) 0.52f else 0f
    }
    val smoothAmp by animateFloatAsState(
        targetValue = rawRms,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.72f),
        label = "rmsAmp"
    )

    val infinite = rememberInfiniteTransition(label = "orbLoop")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening || isActiveSpeaking) 1100 else 2600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreath"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isThinking || isExecuting) 1600 else 8000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbRotate"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening || isActiveSpeaking) 850 else 2400,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val statusLabel = when (phase) {
        is AgentPhase.Listening -> "Listening…"
        is AgentPhase.Thinking -> if (phase.transcript.contains("plan", ignoreCase = true)) "Planning steps…" else "Thinking…"
        is AgentPhase.Executing -> phase.stepLabel.ifBlank { "Executing…" }
        is AgentPhase.Speaking -> "Speaking…"
        is AgentPhase.Error -> "Offline Ready • Tap to retry"
        is AgentPhase.Idle -> when {
            isActiveSpeaking -> "Speaking…"
            isOfflineDevice -> "Offline Ready • Say $agentName"
            wakeWord.isRunning -> "Ready • Say $agentName"
            else -> "Ready • Tap or say $agentName"
        }
    }

    val liveCaption = when (phase) {
        is AgentPhase.Listening -> phase.partialText.ifBlank { "Speak in Telugu or English…" }
        is AgentPhase.Thinking -> phase.transcript
        is AgentPhase.Executing -> phase.transcript
        is AgentPhase.Speaking -> phase.replyText
        is AgentPhase.Error -> phase.message
        is AgentPhase.Idle -> ""
    }

    val cachedRipple = remember(primaryColor) { ripple(bounded = true, color = primaryColor) }
    val cachedInteraction = remember { MutableInteractionSource() }
    val cachedHaloColors = remember(primaryColor, secondaryColor) {
        listOf(
            primaryColor.copy(alpha = 0.34f),
            secondaryColor.copy(alpha = 0.14f),
            Color.Transparent
        )
    }
    val cachedArcColors = remember(primaryColor, secondaryColor) {
        listOf(
            Color.Transparent,
            secondaryColor.copy(alpha = 0.35f),
            primaryColor,
            Color.Transparent
        )
    }
    val cachedCoreColors = remember(primaryColor, secondaryColor) {
        listOf(
            primaryColor.copy(alpha = 0.96f),
            secondaryColor.copy(alpha = 0.84f),
            ObsidianSurface.copy(alpha = 0.96f)
        )
    }

    val barCount = 17
    val barEnvelopes = remember {
        FloatArray(barCount) { i ->
            val dist = abs(i - barCount / 2f) / (barCount / 2f)
            (1f - dist * 0.65f).coerceIn(0.28f, 1f)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Central Breathing Aurora AI Orb (hardware-accelerated scale via graphicsLayer)
        Box(
            modifier = Modifier
                .size(216.dp)
                .graphicsLayer {
                    val pulseScale = 1f + (smoothAmp * 0.06f) + (breath * 0.03f)
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = cachedInteraction,
                    indication = cachedRipple,
                    onClick = if (isActiveSpeaking) onStopSpeaking else onOrbClick
                )
                .testTag("voice_orb_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                val energy = maxOf(
                    smoothAmp,
                    if (isListening || isActiveSpeaking) 0.28f + breath * 0.24f else breath * 0.16f
                )

                // Outer aurora halo glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = cachedHaloColors,
                        center = center,
                        radius = maxR
                    ),
                    radius = maxR,
                    center = center
                )

                // Ambient breathing ring
                val ringRadius = maxR * (0.67f + energy * 0.11f)
                drawCircle(
                    color = primaryColor.copy(alpha = 0.28f + energy * 0.30f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (1.6f + energy * 1.4f).dp.toPx())
                )

                // Rotating multi-color shimmer arc (faster during Thinking/Planning)
                rotate(degrees = rotation, pivot = center) {
                    val arcR = maxR * 0.75f
                    val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
                    val arcSize = Size(arcR * 2f, arcR * 2f)
                    val sweep = if (isThinking || isExecuting) 175f else 110f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = cachedArcColors,
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(
                            width = (if (isThinking || isExecuting) 4f else 2.6f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }

                // Core layered neon orb body
                val coreR = maxR * (0.50f + energy * 0.06f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = cachedCoreColors,
                        center = Offset(center.x - coreR * 0.22f, center.y - coreR * 0.22f),
                        radius = coreR * 1.5f
                    ),
                    radius = coreR,
                    center = center
                )

                // Crisp rim highlight
                drawCircle(
                    color = secondaryColor.copy(alpha = 0.72f),
                    radius = coreR,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            // Center icon inside the orb
            Icon(
                imageVector = when {
                    isActiveSpeaking -> Icons.Rounded.Stop
                    isThinking || isExecuting -> Icons.Rounded.AutoAwesome
                    isListening -> Icons.Rounded.GraphicEq
                    else -> Icons.Rounded.Mic
                },
                contentDescription = when {
                    isActiveSpeaking -> "Stop speaking"
                    isListening -> "Listening, tap to stop"
                    else -> "Tap to speak to $agentName"
                },
                tint = ObsidianBg,
                modifier = Modifier.size(38.dp)
            )
        }

        // Reactive multi-color audio waveform bars beneath the orb
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .height(28.dp)
        ) {
            val gap = size.width / barCount
            val barWidth = (gap * 0.48f).coerceAtLeast(3.dp.toPx())
            val centerY = size.height / 2f
            val baseActivity = when {
                isListening -> 0.42f + smoothAmp * 0.58f
                isActiveSpeaking -> 0.68f
                isThinking || isExecuting -> 0.40f
                else -> 0.18f
            }
            val barAlpha = (0.48f + baseActivity * 0.5f).coerceIn(0f, 1f)
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            for (i in 0 until barCount) {
                val wave = (sin(wavePhase + i * 0.64f) + 1f) * 0.5f
                val barHeight = (size.height * (0.16f + baseActivity * barEnvelopes[i] * (0.32f + wave * 0.68f)))
                    .coerceIn(4.dp.toPx(), size.height)
                val x = i * gap + (gap - barWidth) / 2f
                val color = if (i % 2 == 0) primaryColor else secondaryColor
                drawRoundRect(
                    color = color.copy(alpha = barAlpha),
                    topLeft = Offset(x, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner
                )
            }
        }

        // Animated status label
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.titleMedium,
            color = if (isError) MagentaAccent else primaryColor,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        // Active Provider / Offline Ready badge pill
        ActiveProviderPill(
            source = lastSource,
            isOfflineDevice = isOfflineDevice
        )

        // Live recognized / active caption (high-contrast Telugu & English typography)
        if (liveCaption.isNotBlank()) {
            Text(
                text = liveCaption,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary.copy(alpha = 0.94f),
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .minimumInteractiveComponentSize()
            )
        }
    }
}

@Composable
private fun ActiveProviderPill(
    source: CommandSource?,
    isOfflineDevice: Boolean,
    modifier: Modifier = Modifier
) {
    val (label, accent, icon) = when {
        isOfflineDevice && source != CommandSource.OFFLINE_GEMMA ->
            Triple("Offline Ready • Brain", AmberAi, Icons.Rounded.WifiOff)
        source == CommandSource.GROQ ->
            Triple("Groq • Fast", CyanPrimary, Icons.Rounded.Bolt)
        source == CommandSource.GEMINI ->
            Triple("Gemini • Vision", IndigoAccent, Icons.Rounded.AutoAwesome)
        source == CommandSource.OFFLINE_GEMMA ->
            Triple("Offline Ready • Gemma", GoldAccent, Icons.Rounded.Psychology)
        source == CommandSource.OFFLINE_BRAIN ->
            Triple("Offline Ready • Brain", AmberAi, Icons.Rounded.WifiOff)
        source == CommandSource.OPENROUTER ->
            Triple("OpenRouter", CyanPrimary, Icons.Rounded.Bolt)
        source == CommandSource.CLOUDFLARE ->
            Triple("Cloudflare AI", ElectricBlue, Icons.Rounded.Bolt)
        source == CommandSource.MISTRAL ->
            Triple("Mistral AI", IndigoAccent, Icons.Rounded.Bolt)
        source == CommandSource.QUICK ->
            Triple("Instant Action", EmeraldAccent, Icons.Rounded.Bolt)
        else ->
            Triple("Groq • Gemini • Offline Ready", CyanPrimary, Icons.Rounded.AutoAwesome)
    }

    Surface(
        modifier = modifier.testTag("active_provider_badge"),
        shape = RoundedCornerShape(50),
        color = ObsidianSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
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
