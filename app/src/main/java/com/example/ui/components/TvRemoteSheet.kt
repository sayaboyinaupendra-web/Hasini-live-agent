package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.LocalDevice
import com.example.service.SmartTvControlEngine
import com.example.service.TvAppTarget
import com.example.service.TvPairingState
import com.example.service.TvRemoteCommand
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvRemoteSheet(
    device: LocalDevice,
    onDismiss: () -> Unit,
    onCastVideo: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val pairingState by SmartTvControlEngine.pairingState.collectAsStateWithLifecycle()
    val pairedHosts by SmartTvControlEngine.pairedHosts.collectAsStateWithLifecycle()
    val isPaired = device.host in pairedHosts

    var feedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var showPinInput by remember { mutableStateOf(false) }
    var pinText by remember { mutableStateOf("") }

    LaunchedEffect(device.host) {
        SmartTvControlEngine.ensureLoaded(context)
    }

    LaunchedEffect(pairingState) {
        when (val st = pairingState) {
            is TvPairingState.AwaitingPin -> {
                if (st.host == device.host) {
                    showPinInput = true
                    feedback = "Enter the 6-digit code shown on ${device.name}." to false
                }
            }
            is TvPairingState.Paired -> {
                if (st.host == device.host) {
                    showPinInput = false
                    pinText = ""
                    feedback = st.message to false
                }
            }
            is TvPairingState.Error -> {
                if (st.host == device.host || st.host.isBlank()) {
                    feedback = st.message to true
                }
            }
            else -> Unit
        }
    }

    val sendCmd: (TvRemoteCommand) -> Unit = { cmd ->
        scope.launch {
            val res = SmartTvControlEngine.sendCommand(context, device, cmd)
            feedback = res.message to !res.succeeded
        }
    }

    val launchApp: (TvAppTarget) -> Unit = { app ->
        scope.launch {
            val res = SmartTvControlEngine.launchTvApp(context, device, app)
            feedback = res.message to !res.succeeded
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1020),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF101B34), Color(0xFF090E1A))
                    )
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyanPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = CyanPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${device.host} • ")
                            append(if (isPaired) "Paired (Remote v2)" else "DLNA / Cast ready")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPaired) EmeraldAccent else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassIconButton(
                    onClick = onDismiss,
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close TV Remote",
                    modifier = Modifier.testTag("tv_remote_close_btn")
                )
            }

            // Status / Feedback banner
            AnimatedVisibility(visible = feedback != null) {
                feedback?.let { (msg, isError) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = (if (isError) RoseError else EmeraldAccent).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, (if (isError) RoseError else EmeraldAccent).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) Color(0xFFFFB5C9) else Color(0xFFC3FFE7),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // Power + Pair PIN + Cast row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassButton(
                    onClick = { sendCmd(TvRemoteCommand.POWER) },
                    accentColor = RoseError,
                    secondaryAccent = MagentaAccent,
                    contentColor = Color(0xFFFFC1D1),
                    modifier = Modifier.weight(1f).testTag("tv_remote_power_btn")
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Power", maxLines = 1)
                }
                GlassButton(
                    onClick = {
                        if (isPaired) {
                            SmartTvControlEngine.unpair(context, device.host)
                            feedback = "Unpaired ${device.name}." to false
                        } else {
                            showPinInput = true
                            SmartTvControlEngine.startPairing(context, device.host, device.name, device.pairingPort)
                        }
                    },
                    accentColor = if (isPaired) EmeraldAccent else IndigoAccent,
                    contentColor = Color.White,
                    filled = !isPaired,
                    modifier = Modifier.weight(1f).testTag("tv_remote_pair_btn")
                ) {
                    Icon(
                        if (isPaired) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPaired) "Unpair" else "Pair PIN", maxLines = 1)
                }
                GlassButton(
                    onClick = onCastVideo,
                    accentColor = CyanPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f).testTag("tv_remote_cast_btn")
                ) {
                    Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cast", maxLines = 1)
                }
            }

            // Inline 6-digit PIN Pairing Panel
            AnimatedVisibility(visible = showPinInput || pairingState is TvPairingState.Connecting || pairingState is TvPairingState.Verifying) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = IndigoAccent,
                    strongHighlight = true,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    val busy = pairingState is TvPairingState.Connecting || pairingState is TvPairingState.Verifying
                    Text(
                        text = if (pairingState is TvPairingState.Connecting) {
                            "Connecting to ${device.name}…"
                        } else {
                            "Enter 6-digit PIN shown on TV"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = pinText,
                            onValueChange = { if (it.length <= 6) pinText = it.uppercase() },
                            placeholder = { Text("A1B2C3", color = TextMuted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("tv_pairing_pin_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                        GlassButton(
                            onClick = { SmartTvControlEngine.submitPairingPin(context, pinText) },
                            enabled = !busy && pinText.trim().length == 6,
                            filled = true,
                            accentColor = EmeraldAccent,
                            secondaryAccent = CyanPrimary,
                            contentColor = Color(0xFF04241A),
                            modifier = Modifier.testTag("tv_pairing_verify_btn")
                        ) {
                            if (busy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Verify")
                            }
                        }
                    }
                }
            }

            // D-Pad Control Cluster
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = CyanPrimary,
                contentPadding = PaddingValues(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassIconButton(
                        onClick = { sendCmd(TvRemoteCommand.DPAD_UP) },
                        icon = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Up",
                        size = 56.dp,
                        iconSize = 30.dp,
                        modifier = Modifier.testTag("tv_dpad_up")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            onClick = { sendCmd(TvRemoteCommand.DPAD_LEFT) },
                            icon = Icons.Rounded.KeyboardArrowLeft,
                            contentDescription = "Left",
                            size = 56.dp,
                            iconSize = 30.dp,
                            modifier = Modifier.testTag("tv_dpad_left")
                        )
                        GlassButton(
                            onClick = { sendCmd(TvRemoteCommand.OK) },
                            filled = true,
                            accentColor = CyanPrimary,
                            secondaryAccent = IndigoAccent,
                            contentColor = Color(0xFF031722),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(64.dp).testTag("tv_dpad_ok")
                        ) {
                            Text("OK", fontWeight = FontWeight.ExtraBold)
                        }
                        GlassIconButton(
                            onClick = { sendCmd(TvRemoteCommand.DPAD_RIGHT) },
                            icon = Icons.Rounded.KeyboardArrowRight,
                            contentDescription = "Right",
                            size = 56.dp,
                            iconSize = 30.dp,
                            modifier = Modifier.testTag("tv_dpad_right")
                        )
                    }
                    GlassIconButton(
                        onClick = { sendCmd(TvRemoteCommand.DPAD_DOWN) },
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Down",
                        size = 56.dp,
                        iconSize = 30.dp,
                        modifier = Modifier.testTag("tv_dpad_down")
                    )
                }
            }

            // Navigation + Playback bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    onClick = { sendCmd(TvRemoteCommand.BACK) },
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    size = 52.dp,
                    modifier = Modifier.testTag("tv_btn_back")
                )
                GlassIconButton(
                    onClick = { sendCmd(TvRemoteCommand.HOME) },
                    icon = Icons.Rounded.Home,
                    contentDescription = "Home",
                    size = 52.dp,
                    accentColor = CyanPrimary,
                    modifier = Modifier.testTag("tv_btn_home")
                )
                GlassIconButton(
                    onClick = { sendCmd(TvRemoteCommand.PLAY_PAUSE) },
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = "Play or Pause",
                    size = 52.dp,
                    accentColor = EmeraldAccent,
                    selected = true,
                    modifier = Modifier.testTag("tv_btn_play_pause")
                )
                GlassIconButton(
                    onClick = { sendCmd(TvRemoteCommand.MENU) },
                    icon = Icons.Rounded.Menu,
                    contentDescription = "Menu",
                    size = 52.dp,
                    modifier = Modifier.testTag("tv_btn_menu")
                )
            }

            // Volume Control Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = { sendCmd(TvRemoteCommand.VOLUME_DOWN) },
                    modifier = Modifier.weight(1f).testTag("tv_vol_down")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vol -", maxLines = 1)
                }
                GlassButton(
                    onClick = { sendCmd(TvRemoteCommand.MUTE) },
                    accentColor = MagentaAccent,
                    modifier = Modifier.weight(1f).testTag("tv_vol_mute")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mute", maxLines = 1)
                }
                GlassButton(
                    onClick = { sendCmd(TvRemoteCommand.VOLUME_UP) },
                    modifier = Modifier.weight(1f).testTag("tv_vol_up")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vol +", maxLines = 1)
                }
            }

            // Quick App Launchers
            Text(
                text = "Launch Apps on TV",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvAppTarget.entries.forEach { app ->
                    GlassChip(
                        label = when (app) {
                            TvAppTarget.PRIME -> "Prime"
                            else -> app.label
                        },
                        selected = false,
                        leadingIcon = Icons.Rounded.SmartDisplay,
                        accentColor = when (app) {
                            TvAppTarget.YOUTUBE -> Color(0xFFFF4B4B)
                            TvAppTarget.NETFLIX -> Color(0xFFE50914)
                            TvAppTarget.PRIME -> CyanPrimary
                            TvAppTarget.HOTSTAR -> IndigoAccent
                        },
                        onClick = { launchApp(app) },
                        modifier = Modifier.weight(1f).testTag("tv_app_${app.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}
