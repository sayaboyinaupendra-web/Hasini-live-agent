package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.service.CastStatusSnapshot
import com.example.service.DiscoveredLanDevice
import com.example.service.LocalDeviceType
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Colorful, animated Settings card for native Screen Mirroring and lossless Direct Video Casting
 * over the local Wi-Fi network (HTTP byte-range + DLNA headers + Play/Pause/Stop remote + Copy URL).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CastAndMirrorCard(
    castState: CastStatusSnapshot,
    discoveredDevices: List<DiscoveredLanDevice>,
    onOpenScreenMirroring: () -> Unit,
    onCastLocalVideo: (Uri, DiscoveredLanDevice?) -> Unit,
    onCastVideoUrl: (String, DiscoveredLanDevice?) -> Unit,
    onStopCasting: () -> Unit,
    onScanForTvs: () -> Unit,
    onPauseCasting: () -> Unit = {},
    onResumeCasting: () -> Unit = {},
    onCopyStreamUrl: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tvTargets = remember(discoveredDevices) {
        discoveredDevices.filter { it.supportsDlnaCast || it.type == LocalDeviceType.SMART_TV }
    }
    var selectedTv by remember(tvTargets) {
        mutableStateOf(tvTargets.firstOrNull { it.supportsDlnaCast } ?: tvTargets.firstOrNull())
    }
    var pastedVideoUrl by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onCastLocalVideo(uri, selectedTv)
        }
    }

    val isLive = castState.isServerRunning || castState.activeTargetName.isNotBlank()
    val infinite = rememberInfiniteTransition(label = "castPulse")
    val livePulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "castDot"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f))
            .testTag("cast_and_mirror_card"),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    ElectricBlue.copy(alpha = 0.50f),
                    IndigoAccent.copy(alpha = 0.36f),
                    MagentaAccent.copy(alpha = 0.36f)
                )
            )
        )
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(ElectricBlue.copy(alpha = 0.25f), IndigoAccent.copy(alpha = 0.25f))
                            )
                        )
                        .graphicsLayer {
                            if (isLive) {
                                scaleX = livePulse
                                scaleY = livePulse
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cast,
                        contentDescription = "Cast and Mirror",
                        tint = if (isLive) EmeraldAccent else ElectricBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cast & Screen Mirroring",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Zero-lag Wireless Display & original-quality TV stream.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (isLive) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = EmeraldAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Colorful gradient Screen Mirroring Hero Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(ElectricBlue, IndigoAccent, MagentaAccent.copy(alpha = 0.9f))
                        )
                    )
                    .clickable(onClick = onOpenScreenMirroring)
                    .testTag("open_screen_mirroring_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenShare,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mirror Screen (Wireless Display)",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Original quality note
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurfaceHigh,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Native Wireless Display & DLNA HTTP byte-range streaming send original video quality directly over Wi-Fi with zero re-compression.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // Discovered TV target picker
            if (tvTargets.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No Smart TV scanned yet (optional — Copy URL works on any TV/VLC).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onScanForTvs,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f))
                    ) {
                        Text("Find TVs", color = CyanPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            } else {
                Text(
                    text = "Select Smart TV Target",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tvTargets.forEach { tv ->
                        val isSelected = selectedTv?.host == tv.host && selectedTv?.port == tv.port
                        val tag = if (tv.supportsDlnaCast) " • DLNA" else ""
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTv = tv },
                            label = {
                                Text(
                                    "${tv.name}$tag",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = CyanPrimary,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            // Pick local video & host via built-in HTTP range-request server
            OutlinedButton(
                onClick = { videoPicker.launch(arrayOf("video/*")) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cast_local_video_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.65f))
            ) {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pick Video & Cast (Original Quality)",
                    color = CyanPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Direct video URL input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = pastedVideoUrl,
                    onValueChange = { pastedVideoUrl = it },
                    placeholder = { Text("Paste http/https video URL…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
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
                        .testTag("cast_video_url_input")
                )
                Button(
                    onClick = { onCastVideoUrl(pastedVideoUrl.trim(), selectedTv) },
                    enabled = pastedVideoUrl.trim().startsWith("http", ignoreCase = true),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_video_url_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Cast", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            // Live status banner
            AnimatedVisibility(
                visible = !castState.statusMessage.isNullOrBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val color = if (castState.isError) RoseError else EmeraldAccent
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = color.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = castState.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            // Live URL copy + Play/Pause/Stop DLNA remote
            AnimatedVisibility(
                visible = isLive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (castState.servingUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = onCopyStreamUrl,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("copy_cast_url_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Copy Stream URL (VLC / TV Browser)",
                                color = EmeraldAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (castState.activeTargetName.isNotBlank()) {
                            OutlinedButton(
                                onClick = if (castState.isPlaying) onPauseCasting else onResumeCasting,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_cast_playback_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = if (castState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (castState.isPlaying) "Pause" else "Play",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (castState.isPlaying) "Pause" else "Play",
                                    color = CyanPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onStopCasting,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("stop_cast_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoseError.copy(alpha = 0.65f))
                        ) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Stop Cast",
                                color = RoseError,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
