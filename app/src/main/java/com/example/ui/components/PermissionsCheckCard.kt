package com.example.ui.components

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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.PermissionStatusSnapshot
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PermissionsCheckCard(
    status: PermissionStatusSnapshot,
    onOpenAccessibility: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenModifySettings: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onOpenOfflineSpeechSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allEnabled = status.enabledCount == status.totalCount
    val headerAccent = if (allEnabled) EmeraldAccent else CyanPrimary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("permissions_check_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, if (allEnabled) EmeraldAccent.copy(alpha = 0.45f) else ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = headerAccent,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Permissions Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${status.enabledCount} of ${status.totalCount} active for full app control",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (allEnabled) EmeraldAccent else TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = headerAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (allEnabled) "READY" else "${status.enabledCount}/${status.totalCount}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = headerAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))

            PermissionCheckRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Accessibility Service",
                subtitle = "VoiceAgent Control Service — tap, scroll & type in apps",
                enabled = status.accessibilityEnabled,
                onAction = onOpenAccessibility,
                testTag = "perm_row_accessibility"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notification Access",
                subtitle = "Read & quick-reply to WhatsApp and SMS messages",
                enabled = status.notificationAccessEnabled,
                onAction = onOpenNotificationAccess,
                testTag = "perm_row_notification"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.Layers,
                title = "Display Over Other Apps",
                subtitle = "Smooth floating status & foreground control overlay",
                enabled = status.overlayEnabled,
                onAction = onOpenOverlay,
                testTag = "perm_row_overlay"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.Tune,
                title = "Modify System Settings",
                subtitle = "Adjust screen brightness & system preferences by voice",
                enabled = status.modifySettingsEnabled,
                onAction = onOpenModifySettings,
                testTag = "perm_row_modify_settings"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.LocationOn,
                title = "Location Access",
                subtitle = "Find nearby theaters, malls, food courts & hotels",
                enabled = status.locationEnabled,
                onAction = onRequestLocation,
                testTag = "perm_row_location"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Battery Optimization Unrestricted",
                subtitle = "Keep background wake-word listening alive reliably",
                enabled = status.batteryUnrestricted,
                onAction = onOpenBatteryOptimization,
                testTag = "perm_row_battery"
            )
            PermissionCheckRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Offline Voice Ready",
                subtitle = "On-device English/Telugu speech packs for offline control",
                enabled = status.offlineVoiceReady,
                onAction = onOpenOfflineSpeechSettings,
                testTag = "perm_row_offline_voice",
                enabledActionLabel = "Packs",
                disabledActionLabel = "Setup"
            )
        }
    }
}

@Composable
private fun PermissionCheckRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onAction: () -> Unit,
    testTag: String,
    enabledActionLabel: String = "ON",
    disabledActionLabel: String = "Enable"
) {
    val accent = if (enabled) EmeraldAccent else AmberAi

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = if (enabled) "Enabled" else "Disabled",
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        OutlinedButton(
            onClick = onAction,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (enabled) ObsidianBorder else CyanPrimary.copy(alpha = 0.65f)
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (enabled) TextSecondary else CyanPrimary
            )
        ) {
            Text(
                text = if (enabled) enabledActionLabel else disabledActionLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
