package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Settings card controlling the draggable Floating AI Bubble overlay (`FloatingAssistantService`)
 * and Continuous Hands-Free Mic Mode, with a one-tap button to grant overlay permission.
 */
@Composable
fun FloatingBubbleCard(
    hasOverlayPermission: Boolean,
    isBubbleRunning: Boolean,
    isContinuousMicOn: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onToggleBubble: (Boolean) -> Unit,
    onToggleContinuousMic: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_bubble_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.35f))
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
                    imageVector = Icons.Rounded.BubbleChart,
                    contentDescription = "Floating Assistant Bubble",
                    tint = IndigoAccent,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Floating Bubble & Continuous Mic",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Keep a glowing AI orb floating over any app with hands-free mic loop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Overlay permission check + one-tap grant button
            val permColor = if (hasOverlayPermission) EmeraldAccent else AmberAi
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = permColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, permColor.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = permColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (hasOverlayPermission) {
                                "Overlay permission granted"
                            } else {
                                "Overlay permission needed for floating bubble"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = permColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!hasOverlayPermission) {
                        OutlinedButton(
                            onClick = onOpenOverlaySettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("grant_overlay_button"),
                            border = BorderStroke(1.dp, AmberAi)
                        ) {
                            Text("Grant", color = AmberAi, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Floating Bubble On/Off Switch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianSurfaceHigh,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show Floating AI Bubble",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (isBubbleRunning) {
                                "Active — drag orb or tap to expand mini-panel"
                            } else {
                                "Display draggable orb over other apps"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isBubbleRunning) EmeraldAccent else TextMuted
                        )
                    }
                    Switch(
                        checked = isBubbleRunning,
                        onCheckedChange = { wantOn ->
                            if (wantOn && !hasOverlayPermission) {
                                onOpenOverlaySettings()
                            } else {
                                onToggleBubble(wantOn)
                            }
                        },
                        modifier = Modifier.testTag("floating_bubble_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = CyanPrimary
                        )
                    )
                }
            }

            // Continuous Hands-Free Mic Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianSurfaceHigh,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hearing,
                        contentDescription = null,
                        tint = if (isContinuousMicOn) EmeraldAccent else CyanPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Continuous Hands-Free Mic",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Stays ON continuously across tasks until you manually tap OFF.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = isContinuousMicOn,
                        onCheckedChange = onToggleContinuousMic,
                        modifier = Modifier.testTag("continuous_mic_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = EmeraldAccent
                        )
                    )
                }
            }

            if (isBubbleRunning) {
                Button(
                    onClick = { onToggleBubble(false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoseError.copy(alpha = 0.2f),
                        contentColor = RoseError
                    )
                ) {
                    Text("Close Floating Bubble", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
