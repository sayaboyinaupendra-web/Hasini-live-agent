package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.LocalGemmaStatus
import com.example.ui.LocalGemmaUiState
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Settings card for optional on-device Gemma offline LLM fallback using MediaPipe GenAI.
 * Lets the user toggle fallback, import a downloaded `.task` / `.bin` model via SAF,
 * test an offline reply, and unload or clear the selected model.
 */
@Composable
fun LocalGemmaCard(
    state: LocalGemmaUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onModelUriPicked: (Uri) -> Unit,
    onTestOfflineReply: () -> Unit,
    onClearOrUnload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onModelUriPicked(uri)
        }
    }

    val statusColor = when (state.status) {
        LocalGemmaStatus.LOADED -> EmeraldAccent
        LocalGemmaStatus.READY -> AmberAi
        LocalGemmaStatus.LOADING -> CyanPrimary
        LocalGemmaStatus.MODEL_MISSING, LocalGemmaStatus.ERROR -> RoseError
        LocalGemmaStatus.NOT_CONFIGURED -> TextMuted
    }
    val hasModelConfigured = state.fileName.isNotBlank() ||
        state.status == LocalGemmaStatus.READY ||
        state.status == LocalGemmaStatus.LOADED

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("local_gemma_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, AmberAi.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = "Local Offline AI (Gemma)",
                    tint = AmberAi,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Local Offline AI (Gemma)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "On-device MediaPipe Gemma fallback when cloud APIs fail or offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("local_gemma_enable_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = AmberAi
                    )
                )
            }

            // Live status pill + model metadata
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = statusColor.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Status: ${state.status.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.fileName.isNotBlank()) {
                        val sizePart = if (state.sizeMb > 0L) " • ${state.sizeMb} MB" else ""
                        Text(
                            text = "${state.fileName}$sizePart",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // Import model file button (Storage Access Framework — zero broad storage permission)
            Button(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("local_gemma_select_file_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberAi,
                    contentColor = ObsidianBg
                )
            ) {
                if (state.status == LocalGemmaStatus.LOADING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ObsidianBg
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Working…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Select Model File (.task / .bin)", fontWeight = FontWeight.SemiBold)
                }
            }

            // Test + Clear / Unload row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onTestOfflineReply,
                    enabled = !state.isBusy && hasModelConfigured && state.status != LocalGemmaStatus.MODEL_MISSING,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("local_gemma_test_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (hasModelConfigured && state.status != LocalGemmaStatus.MODEL_MISSING) {
                            CyanPrimary.copy(alpha = 0.65f)
                        } else {
                            ObsidianBorder
                        }
                    )
                ) {
                    if (state.isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CyanPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Testing…", color = CyanPrimary)
                    } else {
                        Text(
                            text = "Test Offline Reply",
                            color = if (hasModelConfigured && state.status != LocalGemmaStatus.MODEL_MISSING) CyanPrimary else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onClearOrUnload,
                    enabled = !state.isBusy && hasModelConfigured,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_gemma_clear_button")
                ) {
                    Text(
                        text = if (state.status == LocalGemmaStatus.LOADED) "Unload / Clear" else "Clear",
                        color = if (hasModelConfigured) RoseError else TextMuted
                    )
                }
            }

            if (!state.statusMessage.isNullOrBlank()) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isError) RoseError else EmeraldAccent
                )
            }

            Text(
                text = "Download a Gemma .task model once (~1–2 GB) and select it here for offline inference.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
