package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.service.DiscoveredLanDevice
import com.example.service.LocalDevice
import com.example.service.LocalDeviceAction
import com.example.service.LocalDeviceType
import com.example.service.LocalHttpMethod
import com.example.ui.LocalDevicesUiState
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseError
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.CastAndMirrorManager
import com.example.service.SmartTvControlEngine
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.UUID

private enum class DeviceFilter(val label: String) {
    ALL("All"),
    SMART_TV("Smart TV / Cast"),
    SWITCHES("Switches / Plugs"),
    PAIRED("Paired"),
    ONLINE("Online")
}

/**
 * Settings card for Local Wi-Fi (LAN) device discovery and HTTP webhook control.
 * Supports Wi-Fi-bound mDNS + SSDP + full subnet scanning with live radar animations,
 * single-IP direct probing, adding/editing devices manually, and one-tap ON/OFF/custom actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalDevicesCard(
    state: LocalDevicesUiState,
    onScanNetwork: () -> Unit,
    onSaveDevice: (LocalDevice) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onTriggerAction: (LocalDevice, String) -> Unit,
    onProbeIp: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<LocalDevice?>(null) }
    var remoteDevice by remember { mutableStateOf<LocalDevice?>(null) }
    var selectedFilter by remember { mutableStateOf(DeviceFilter.ALL) }
    var quickIpInput by remember { mutableStateOf("") }

    val context = LocalContext.current
    val pairedHosts by SmartTvControlEngine.pairedHosts.collectAsStateWithLifecycle()

    val filteredSavedDevices by remember(state.savedDevices, pairedHosts, selectedFilter) {
        derivedStateOf {
            when (selectedFilter) {
                DeviceFilter.ALL -> state.savedDevices
                DeviceFilter.SMART_TV -> state.savedDevices.filter { it.isSmartTvOrCast }
                DeviceFilter.SWITCHES -> state.savedDevices.filter { it.type == LocalDeviceType.SMART_PLUG }
                DeviceFilter.PAIRED -> state.savedDevices.filter { it.host in pairedHosts }
                DeviceFilter.ONLINE -> state.savedDevices.filter {
                    it.isOnline || state.discoveredDevices.any { d -> d.host == it.host }
                }
            }
        }
    }

    val filteredDiscoveredDevices by remember(state.discoveredDevices, pairedHosts, selectedFilter) {
        derivedStateOf {
            when (selectedFilter) {
                DeviceFilter.ALL -> state.discoveredDevices
                DeviceFilter.SMART_TV -> state.discoveredDevices.filter {
                    it.type == LocalDeviceType.SMART_TV || it.supportsDlnaCast ||
                        it.port in setOf(8008, 8009, 6466, 8060)
                }
                DeviceFilter.SWITCHES -> state.discoveredDevices.filter { it.type == LocalDeviceType.SMART_PLUG }
                DeviceFilter.PAIRED -> state.discoveredDevices.filter { it.host in pairedHosts }
                DeviceFilter.ONLINE -> state.discoveredDevices
            }
        }
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f))
            .testTag("local_wifi_devices_card"),
        accentColor = CyanPrimary,
        secondaryAccent = IndigoAccent,
        strongHighlight = true,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Router,
                    contentDescription = "Local Wi-Fi Devices",
                    tint = CyanPrimary,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Local Wi-Fi Devices",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Control smart TVs, switches & PCs on the same Wi-Fi without internet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Wi-Fi Subnet Info Pill
            if (state.wifiInfoLabel.isNotBlank()) {
                val hasWifi = state.wifiInfoLabel.startsWith("Wi-Fi Ready")
                val chipColor = if (hasWifi) EmeraldAccent else AmberAi
                Surface(
                    shape = RoundedCornerShape(50),
                    color = chipColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, chipColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = chipColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = state.wifiInfoLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = chipColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Glass Action Row (Scan Wi-Fi + Add Device)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = onScanNetwork,
                    enabled = !state.isScanning,
                    filled = true,
                    accentColor = CyanPrimary,
                    secondaryAccent = ElectricBlue,
                    contentColor = ObsidianBg,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_lan_devices_button")
                ) {
                    if (state.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianBg
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Scanning…",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Scan Wi-Fi",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                GlassButton(
                    onClick = {
                        editingDevice = null
                        showEditorDialog = true
                    },
                    accentColor = IndigoAccent,
                    secondaryAccent = MagentaAccent,
                    contentColor = TextPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_lan_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = IndigoAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Add Device",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Smart Glass Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceFilter.entries.forEach { filter ->
                    GlassChip(
                        label = filter.label,
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        accentColor = CyanPrimary,
                        modifier = Modifier.testTag("device_filter_${filter.name.lowercase()}")
                    )
                }
            }

            // Live Animated Radar Sweep & Gradient Progress Bar during scan
            AnimatedVisibility(
                visible = state.isScanning,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LanRadarScanBanner(progress = state.scanProgress, foundCount = state.discoveredDevices.size)
            }

            // Quick single-IP direct probe (helpful if router isolates multicast/broadcast)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quickIpInput,
                    onValueChange = { quickIpInput = it },
                    placeholder = { Text("Test IP directly (e.g. 192.168.29.55)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedPlaceholderColor = TextMuted,
                        unfocusedPlaceholderColor = TextMuted
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("probe_ip_input")
                )
                OutlinedButton(
                    onClick = { onProbeIp(quickIpInput.trim()) },
                    enabled = quickIpInput.trim().isNotEmpty() && !state.isScanning,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("probe_ip_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = "Test IP",
                        tint = ElectricBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test", color = ElectricBlue, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }

            // Live status banner
            if (!state.statusMessage.isNullOrBlank()) {
                val badgeColor = if (state.isError) RoseError else EmeraldAccent
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            // Discovered devices from NsdManager / LAN scan
            if (filteredDiscoveredDevices.isNotEmpty()) {
                Text(
                    text = "Discovered on Wi-Fi (${filteredDiscoveredDevices.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredDiscoveredDevices.forEach { found ->
                        androidx.compose.runtime.key("${found.host}:${found.port}") {
                            DiscoveredDeviceRow(
                                device = found,
                                onAddClick = {
                                    editingDevice = LocalDevice(
                                        name = found.name,
                                        host = found.host,
                                        port = found.port,
                                        type = found.type,
                                        onUrl = "http://${found.host}:${found.port}/on",
                                        offUrl = "http://${found.host}:${found.port}/off",
                                        discoveredVia = found.source,
                                        serviceType = found.serviceType,
                                        avTransportUrl = found.avTransportUrl,
                                        renderingControlUrl = found.renderingControlUrl
                                    )
                                    showEditorDialog = true
                                }
                            )
                        }
                    }
                }
            }

            // Saved controllable devices
            if (filteredSavedDevices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (state.savedDevices.isEmpty()) {
                            "No saved devices yet. Tap \"Scan Wi-Fi\" or \"Add Device\" to configure a Smart TV, Q65 TV, Smart Plug, or PC webhook.\nVoice examples: \"Q65 TV volume penchu\", \"Turn on Wi Fi Switch\"."
                        } else {
                            "No saved devices match \"${selectedFilter.label}\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Text(
                    text = "Saved Devices (${filteredSavedDevices.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filteredSavedDevices.forEach { device ->
                        androidx.compose.runtime.key(device.id) {
                            val isPaired = device.host in pairedHosts
                            val isOnline = device.isOnline || state.discoveredDevices.any { it.host == device.host }
                            SavedLocalDeviceRow(
                                device = device,
                                isPaired = isPaired,
                                isOnline = isOnline,
                                onOpenRemote = { remoteDevice = device },
                                onTriggerAction = { actionKey -> onTriggerAction(device, actionKey) },
                                onEdit = {
                                    editingDevice = device
                                    showEditorDialog = true
                                },
                                onDelete = { onRemoveDevice(device.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        LocalDeviceEditorDialog(
            initial = editingDevice,
            onDismiss = { showEditorDialog = false },
            onSave = { saved ->
                onSaveDevice(saved)
                showEditorDialog = false
            }
        )
    }

    remoteDevice?.let { tv ->
        TvRemoteSheet(
            device = tv,
            onDismiss = { remoteDevice = null },
            onCastVideo = {
                remoteDevice = null
                CastAndMirrorManager.openScreenMirroringSettings(context)
            }
        )
    }
}

@Composable
private fun LanRadarScanBanner(
    progress: Float,
    foundCount: Int
) {
    val infinite = rememberInfiniteTransition(label = "lanRadar")
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarSweep"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "radarPulse"
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.04f, 1f),
        animationSpec = tween(260),
        label = "scanProg"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianBg.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val sweepBrush = remember {
                Brush.sweepGradient(
                    listOf(Color.Transparent, CyanPrimary.copy(alpha = 0.85f), Color.Transparent)
                )
            }
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    drawCircle(color = CyanPrimary.copy(alpha = 0.2f), radius = maxR, style = Stroke(1.2.dp.toPx()))
                    drawCircle(color = ElectricBlue.copy(alpha = 0.28f), radius = maxR * 0.62f, style = Stroke(1.2.dp.toPx()))
                    drawCircle(color = CyanPrimary.copy(alpha = 0.16f * pulse), radius = maxR * pulse)
                    rotate(sweepAngle, pivot = center) {
                        drawArc(
                            brush = sweepBrush,
                            startAngle = 0f,
                            sweepAngle = 110f,
                            useCenter = true
                        )
                    }
                    drawCircle(color = CyanPrimary, radius = 3.5.dp.toPx(), center = center)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (foundCount > 0) "Scanning • $foundCount found" else "Sweeping Wi-Fi subnet…",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(smoothProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianBorder.copy(alpha = 0.5f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(smoothProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(CyanPrimary, ElectricBlue, IndigoAccent, MagentaAccent)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceRow(
    device: DiscoveredLanDevice,
    onAddClick: () -> Unit
) {
    val accent = when {
        device.supportsDlnaCast -> EmeraldAccent
        device.type == LocalDeviceType.SMART_TV -> ElectricBlue
        device.type == LocalDeviceType.SMART_PLUG -> AmberAi
        device.type == LocalDeviceType.PC_COMPANION -> IndigoAccent
        else -> CyanPrimary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = deviceIcon(device.type),
                    contentDescription = device.type.label,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val dlnaTag = if (device.supportsDlnaCast) " • DLNA Cast" else ""
                Text(
                    text = "${device.host}:${device.port} • ${device.type.label} • ${device.source}$dlnaTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onAddClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_discovered_device_button")
            ) {
                Text("Add", color = accent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedLocalDeviceRow(
    device: LocalDevice,
    isPaired: Boolean,
    isOnline: Boolean,
    onOpenRemote: () -> Unit,
    onTriggerAction: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_lan_device_row"),
        shape = RoundedCornerShape(16.dp),
        accentColor = if (device.isSmartTvOrCast) CyanPrimary else EmeraldAccent,
        onClick = if (device.isSmartTvOrCast) onOpenRemote else null,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = deviceIcon(device.type),
                    contentDescription = device.type.label,
                    tint = if (isPaired) EmeraldAccent else CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${device.type.label} • ${device.host}:${device.port}")
                            if (isPaired) append(" • Paired")
                            else if (isOnline) append(" • Online")
                            if (device.isSmartTvOrCast) append(" • Tap for Remote")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPaired || isOnline) EmeraldAccent.copy(alpha = 0.9f) else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (device.isSmartTvOrCast) {
                    IconButton(
                        onClick = onOpenRemote,
                        modifier = Modifier.testTag("open_tv_remote_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsRemote,
                            contentDescription = "Open remote for ${device.name}",
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_lan_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${device.name}",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_lan_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${device.name}",
                        tint = RoseError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (device.isSmartTvOrCast) {
                    GlassButton(
                        onClick = onOpenRemote,
                        accentColor = CyanPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("lan_tv_remote_chip")
                    ) {
                        Icon(Icons.Rounded.SettingsRemote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Remote", maxLines = 1)
                    }
                }
                if (device.onUrl.isNotBlank()) {
                    GlassButton(
                        onClick = { onTriggerAction("on") },
                        accentColor = EmeraldAccent,
                        contentColor = EmeraldAccent,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("lan_device_on_button")
                    ) {
                        Text("ON", fontWeight = FontWeight.Bold)
                    }
                }
                if (device.offUrl.isNotBlank()) {
                    GlassButton(
                        onClick = { onTriggerAction("off") },
                        accentColor = RoseError,
                        contentColor = RoseError,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("lan_device_off_button")
                    ) {
                        Text("OFF", fontWeight = FontWeight.Bold)
                    }
                }
                device.customActions.forEach { action ->
                    GlassButton(
                        onClick = { onTriggerAction(action.label) },
                        accentColor = CyanPrimary,
                        contentColor = CyanPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(action.label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalDeviceEditorDialog(
    initial: LocalDevice?,
    onDismiss: () -> Unit,
    onSave: (LocalDevice) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var host by remember { mutableStateOf(initial?.host.orEmpty()) }
    var portText by remember { mutableStateOf((initial?.port ?: 80).toString()) }
    var selectedType by remember { mutableStateOf(initial?.type ?: LocalDeviceType.SMART_PLUG) }
    var selectedMethod by remember { mutableStateOf(initial?.httpMethod ?: LocalHttpMethod.GET) }
    var onUrl by remember { mutableStateOf(initial?.onUrl.orEmpty()) }
    var offUrl by remember { mutableStateOf(initial?.offUrl.orEmpty()) }
    var customLabelDraft by remember { mutableStateOf("") }
    var customUrlDraft by remember { mutableStateOf("") }
    val customActions = remember {
        mutableStateListOf<LocalDeviceAction>().apply {
            addAll(initial?.customActions.orEmpty())
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyanPrimary,
        unfocusedBorderColor = ObsidianBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CyanPrimary,
        unfocusedLabelColor = TextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = if (initial?.id != null && initial.discoveredVia == "Manual") {
                    "Edit Local Wi-Fi Device"
                } else {
                    "Add Local Wi-Fi Device"
                },
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Friendly Name (e.g., Bedroom TV)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_device_name_input")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LocalDeviceType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = CyanPrimary,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it; validationError = null },
                        label = { Text("IP / Host") },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(2f)
                            .testTag("lan_device_ip_input")
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lan_device_port_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LocalHttpMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text("HTTP ${method.label}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoAccent.copy(alpha = 0.24f),
                                selectedLabelColor = TextPrimary,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = onUrl,
                    onValueChange = { onUrl = it },
                    label = { Text("ON Webhook URL (optional)") },
                    placeholder = { Text("http://192.168.1.50/cm?cmnd=Power%20On") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_device_on_url_input")
                )

                OutlinedTextField(
                    value = offUrl,
                    onValueChange = { offUrl = it },
                    label = { Text("OFF Webhook URL (optional)") },
                    placeholder = { Text("http://192.168.1.50/cm?cmnd=Power%20off") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_device_off_url_input")
                )

                Text(
                    text = "Custom Actions (e.g., mute, sleep, lock)",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                customActions.forEachIndexed { idx, act ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(act.label, color = CyanPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(act.url, color = TextMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { customActions.removeAt(idx) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove action", tint = RoseError)
                        }
                    }
                }
                OutlinedTextField(
                    value = customLabelDraft,
                    onValueChange = { customLabelDraft = it },
                    label = { Text("Action name (e.g., mute)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customUrlDraft,
                    onValueChange = { customUrlDraft = it },
                    label = { Text("Action URL") },
                    placeholder = { Text("http://192.168.1.40:8001/mute") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (customLabelDraft.isNotBlank() && customUrlDraft.isNotBlank()) {
                            customActions.add(
                                LocalDeviceAction(
                                    label = customLabelDraft.trim(),
                                    url = customUrlDraft.trim(),
                                    method = selectedMethod
                                )
                            )
                            customLabelDraft = ""
                            customUrlDraft = ""
                        }
                    },
                    enabled = customLabelDraft.isNotBlank() && customUrlDraft.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("+ Add Custom Action")
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        color = RoseError,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanHost = host.trim()
                    val parsedPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 80
                    if (cleanName.isBlank() || cleanHost.isBlank()) {
                        validationError = "Please enter both a device name and local IP/host."
                        return@Button
                    }
                    val finalActions = customActions.toMutableList()
                    if (customLabelDraft.isNotBlank() && customUrlDraft.isNotBlank()) {
                        finalActions.add(
                            LocalDeviceAction(
                                label = customLabelDraft.trim(),
                                url = customUrlDraft.trim(),
                                method = selectedMethod
                            )
                        )
                    }
                    onSave(
                        LocalDevice(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = cleanName,
                            host = cleanHost,
                            port = parsedPort,
                            type = selectedType,
                            httpMethod = selectedMethod,
                            onUrl = onUrl.trim(),
                            offUrl = offUrl.trim(),
                            customActions = finalActions,
                            discoveredVia = initial?.discoveredVia ?: "Manual",
                            serviceType = initial?.serviceType.orEmpty()
                        )
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_lan_device_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPrimary,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

private fun deviceIcon(type: LocalDeviceType) = when (type) {
    LocalDeviceType.SMART_TV -> Icons.Rounded.Tv
    LocalDeviceType.SMART_PLUG -> Icons.Rounded.PowerSettingsNew
    LocalDeviceType.PC_COMPANION -> Icons.Rounded.Computer
    LocalDeviceType.CUSTOM -> Icons.Rounded.Router
}
