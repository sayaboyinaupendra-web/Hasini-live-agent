package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VoiceAlias
import com.example.data.VoiceAliasStore
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Personal voice calibration card ("Train My Voice — Telugu Shortcuts") allowing the user
 * to pick a preset command (or enter a custom one), speak it once in their natural voice,
 * inspect the exact raw transcript SpeechRecognizer heard, and save it as a <1ms instant trigger.
 */
@Composable
fun TrainMyVoiceCard(
    aliases: List<VoiceAlias>,
    isCapturing: Boolean,
    capturedRawText: String,
    statusMessage: String?,
    onStartCapture: () -> Unit,
    onSaveAlias: (heardPhrase: String, targetCommand: String, targetLabel: String) -> Boolean,
    onDeleteAlias: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPresetIdx by rememberSaveable { mutableStateOf(0) }
    var useCustomTarget by rememberSaveable { mutableStateOf(false) }
    var customTargetCommand by rememberSaveable { mutableStateOf("") }

    val activePreset = VoiceAliasStore.PRESETS.getOrElse(selectedPresetIdx) {
        VoiceAliasStore.PRESETS.first()
    }
    val effectiveCommand = if (useCustomTarget) customTargetCommand.trim() else activePreset.command
    val effectiveLabel = if (useCustomTarget) customTargetCommand.trim() else activePreset.label

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("train_my_voice_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CyanPrimary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = "Train My Voice",
                        tint = CyanPrimary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Train My Voice (Telugu Shortcuts)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Teach Hasini your exact Telugu/Tanglish pronunciation for <1ms instant action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Text(
                text = "1. Choose target command",
                style = MaterialTheme.typography.labelMedium,
                color = CyanPrimary,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceAliasStore.PRESETS.forEachIndexed { index, preset ->
                    val selected = !useCustomTarget && selectedPresetIdx == index
                    Surface(
                        onClick = {
                            useCustomTarget = false
                            selectedPresetIdx = index
                        },
                        shape = RoundedCornerShape(50),
                        color = if (selected) CyanPrimary.copy(alpha = 0.22f) else ObsidianSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (selected) CyanPrimary else ObsidianBorder
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("voice_alias_preset_$index")
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) CyanPrimary else TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                Surface(
                    onClick = { useCustomTarget = true },
                    shape = RoundedCornerShape(50),
                    color = if (useCustomTarget) IndigoAccent.copy(alpha = 0.24f) else ObsidianSurfaceHigh,
                    border = BorderStroke(
                        1.dp,
                        if (useCustomTarget) IndigoAccent else ObsidianBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("voice_alias_preset_custom")
                ) {
                    Text(
                        text = "Custom…",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (useCustomTarget) IndigoAccent else TextSecondary,
                        fontWeight = if (useCustomTarget) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            if (useCustomTarget) {
                OutlinedTextField(
                    value = customTargetCommand,
                    onValueChange = { customTargetCommand = it },
                    label = { Text("Command to execute (e.g. open camera)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IndigoAccent,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_alias_custom_input")
                )
            }

            Text(
                text = "2. Speak it once to capture raw heard text",
                style = MaterialTheme.typography.labelMedium,
                color = CyanPrimary,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onStartCapture,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isCapturing) EmeraldAccent else CyanPrimary.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_alias_capture_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (isCapturing) EmeraldAccent else CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = if (isCapturing) "Listening…" else "Speak Phrase",
                        color = if (isCapturing) EmeraldAccent else TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        if (capturedRawText.isNotBlank() && effectiveCommand.isNotBlank()) {
                            onSaveAlias(capturedRawText, effectiveCommand, effectiveLabel)
                        }
                    },
                    enabled = capturedRawText.isNotBlank() && effectiveCommand.isNotBlank() && !isCapturing,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldAccent,
                        contentColor = ObsidianSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_alias_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Save Shortcut", fontWeight = FontWeight.Bold)
                }
            }

            if (capturedRawText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Exact text heard by mic:",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent
                        )
                        Text(
                            text = "\"$capturedRawText\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (effectiveLabel.isNotBlank()) {
                            Text(
                                text = "→ Will trigger: $effectiveLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldAccent
                )
            }

            if (aliases.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Saved Shortcuts (${aliases.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    aliases.forEach { alias ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceHigh,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "\"${alias.heardPhrase}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "→ ${alias.targetLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteAlias(alias.id) },
                                    modifier = Modifier.testTag("voice_alias_delete_${alias.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete shortcut ${alias.heardPhrase}",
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
