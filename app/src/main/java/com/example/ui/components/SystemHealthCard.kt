package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppDiagnosticsStore
import com.example.data.OfflineModelStore
import com.example.service.AccessibilityBridge
import com.example.service.ScreenAwakeManager
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HealthItem(
    val label: String,
    val statusText: String,
    val isHealthy: Boolean,
    val isWarning: Boolean = false
)

@Composable
fun ScreenAwakeGuardCard(
    keepScreenOnWhileWorking: Boolean,
    keepScreenOnWhileMicActive: Boolean,
    onToggleWhileWorking: (Boolean) -> Unit,
    onToggleWhileMicActive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val awakeState by ScreenAwakeManager.state.collectAsStateWithLifecycle()

    GlassCard(
        accentColor = EmeraldAccent,
        secondaryAccent = CyanPrimary,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(EmeraldAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LightMode,
                    contentDescription = "Screen awake guard",
                    tint = EmeraldAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Voice & Stability — Screen Awake",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (awakeState.isScreenAwakeActive) {
                        "Active right now • Preventing sleep mid-task"
                    } else {
                        "Armed • Automatically wakes while working or listening"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (awakeState.isScreenAwakeActive) EmeraldAccent else TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Keep Screen Awake While Agent Works",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Prevents screen timeout inside Hasini and over other apps while executing tasks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Switch(
                checked = keepScreenOnWhileWorking,
                onCheckedChange = onToggleWhileWorking,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianSurfaceHigh,
                    checkedTrackColor = EmeraldAccent
                ),
                modifier = Modifier.testTag("toggle_keep_screen_awake_working")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Keep Screen Awake While Mic is ON",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Keeps the screen awake during manual continuous listening and clears immediately when Mic is OFF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Switch(
                checked = keepScreenOnWhileMicActive,
                onCheckedChange = onToggleWhileMicActive,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianSurfaceHigh,
                    checkedTrackColor = CyanPrimary
                ),
                modifier = Modifier.testTag("toggle_keep_screen_awake_mic")
            )
        }
    }
}

@Composable
fun SystemHealthCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val awakeState by ScreenAwakeManager.state.collectAsStateWithLifecycle()
    val a11yConnected by AccessibilityBridge.isConnected.collectAsStateWithLifecycle()
    val modelSnapshot by OfflineModelStore.sharedState.collectAsStateWithLifecycle()
    val events by AppDiagnosticsStore.events.collectAsStateWithLifecycle()

    val overlayGranted = remember { Settings.canDrawOverlays(context) }
    val speechAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val gemmaIntegrity = remember(modelSnapshot.modelPath, modelSnapshot.sizeMb) {
        evaluateGemmaIntegrity(context, modelSnapshot.modelPath)
    }

    val healthItems = remember(awakeState, overlayGranted, a11yConnected, speechAvailable, gemmaIntegrity) {
        listOf(
            HealthItem(
                label = "Screen-Awake Guard",
                statusText = when {
                    awakeState.isScreenAwakeActive && awakeState.isOverlayKeepAwakeAttached -> "Active (App + Overlay)"
                    awakeState.isScreenAwakeActive -> "Active (In-App)"
                    awakeState.keepAwakeWhileWorking || awakeState.keepAwakeWhileMicActive -> "Armed (Idle)"
                    else -> "Disabled"
                },
                isHealthy = awakeState.isScreenAwakeActive || awakeState.keepAwakeWhileWorking || awakeState.keepAwakeWhileMicActive
            ),
            HealthItem(
                label = "Floating Overlay",
                statusText = if (overlayGranted) "Permitted" else "Missing Permission",
                isHealthy = overlayGranted,
                isWarning = !overlayGranted
            ),
            HealthItem(
                label = "Accessibility Service",
                statusText = if (a11yConnected) "Connected" else "Not Active",
                isHealthy = a11yConnected,
                isWarning = !a11yConnected
            ),
            HealthItem(
                label = "Offline Speech Engine",
                statusText = if (speechAvailable) "Available" else "Unavailable",
                isHealthy = speechAvailable
            ),
            HealthItem(
                label = "Gemma Model (gemma3-1B-it-int4.task)",
                statusText = gemmaIntegrity.first,
                isHealthy = gemmaIntegrity.second,
                isWarning = !gemmaIntegrity.second
            )
        )
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    GlassCard(
        accentColor = CyanPrimary,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(CyanPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = "System health",
                    tint = CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "System Health & Crash Log",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Live stability checks • Last 20 sanitized events",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            healthItems.forEach { item ->
                val tone = when {
                    item.isHealthy -> EmeraldAccent
                    item.isWarning -> AmberAi
                    else -> RoseError
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurfaceHigh.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, tone.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = item.statusText,
                            tint = tone,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = tone,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassButton(
                onClick = {
                    val summary = healthItems.joinToString("\n") { "${it.label}: ${it.statusText}" }
                    val report = AppDiagnosticsStore.exportText(context, summary)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Hasini Diagnostics", report))
                    Toast.makeText(context, "Diagnostics copied (API keys redacted)", Toast.LENGTH_SHORT).show()
                },
                accentColor = CyanPrimary,
                contentColor = CyanPrimary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("copy_diagnostics_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Diagnostics", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            GlassButton(
                onClick = {
                    AppDiagnosticsStore.clear(context)
                    Toast.makeText(context, "Diagnostic log cleared", Toast.LENGTH_SHORT).show()
                },
                accentColor = RoseError,
                contentColor = RoseError,
                modifier = Modifier.testTag("clear_diagnostics_log_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurfaceHigh.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = "Recent log entries",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Recent Events (${events.size}/20)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (events.isEmpty()) {
                    Text(
                        text = "No crashes or warnings recorded. Hasini is running cleanly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    events.take(6).forEach { ev ->
                        Text(
                            text = "${timeFmt.format(Date(ev.timestampMs))} [${ev.module}] ${ev.message}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (events.size > 6) {
                        Text(
                            text = "+${events.size - 6} older events (included when you tap Copy Diagnostics)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

private fun evaluateGemmaIntegrity(context: Context, configuredPath: String): Pair<String, Boolean> {
    val candidateFile = configuredPath
        .takeIf { it.isNotBlank() }
        ?.let { File(it) }
        ?.takeIf { it.exists() && it.isFile }
        ?: OfflineModelStore.discoverDownloadedModel(context)

    if (candidateFile == null) {
        return "Not Installed" to false
    }
    val bytes = candidateFile.length()
    val sizeMb = bytes / (1024L * 1024L)
    return if (sizeMb >= 100L) {
        "OK ($sizeMb MB)" to true
    } else if (bytes > 0L) {
        "Incomplete ($sizeMb MB)" to false
    } else {
        "Corrupt (0 B)" to false
    }
}
