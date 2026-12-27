package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.service.OppoCatalogEntry
import com.example.service.OppoCatalogSection
import com.example.service.OppoExecutionTier
import com.example.service.OppoReno16CatalogData
import com.example.service.OppoReno16SettingsCatalog
import com.example.ui.theme.AmberAi
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Compact, dark-glassmorphic Settings card displaying the complete OPPO Reno16 5G
 * (CPH2865 / ColorOS 17) Offline Control Catalog:
 * - Exact counts: 15/15 Sections, 99 Settings & Features + Specs, Setup Checklist, Safety & Tutor
 * - Expandable sections with 1-tap "Open" testing via the 4-tier offline execution engine
 * - Automatically highlights matching sections/items when filtered by the Settings search bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OppoReno16CatalogCard(
    searchQuery: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCatalogExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedSectionNumber by rememberSaveable { mutableIntStateOf(-1) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val cleanFilter = searchQuery.trim().lowercase()
    val filteredSections = remember(cleanFilter) {
        if (cleanFilter.isBlank() ||
            cleanFilter in listOf("oppo", "reno", "reno16", "cph2865", "coloros", "catalog", "sections", "settings")
        ) {
            OppoReno16SettingsCatalog.sections
        } else {
            OppoReno16SettingsCatalog.sections.filter { section ->
                section.title.lowercase().contains(cleanFilter) ||
                    section.teluguTitle.lowercase().contains(cleanFilter) ||
                    when (section.number) {
                        13 -> "setup checklist recommended best settings".contains(cleanFilter)
                        14 -> "safety notes otp apk factory reset security".contains(cleanFilter)
                        15 -> "tutor screenshot step by step".contains(cleanFilter)
                        else -> OppoReno16SettingsCatalog.entriesForSection(section.number).any { entry ->
                            entry.title.lowercase().contains(cleanFilter) ||
                                entry.teluguTitle.lowercase().contains(cleanFilter) ||
                                entry.keywords.any { it.lowercase().contains(cleanFilter) }
                        }
                    }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("oppo_reno16_catalog_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = "OPPO Reno16 Catalog",
                    tint = CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OPPO Reno16 Offline Control Catalog",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${OppoReno16CatalogData.MODEL_NUMBER} · ColorOS ${OppoReno16CatalogData.SOFTWARE_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CatalogCountPill(
                    label = "${OppoReno16SettingsCatalog.TOTAL_SECTIONS}/15 Sections",
                    tint = EmeraldAccent
                )
                CatalogCountPill(
                    label = "${OppoReno16SettingsCatalog.totalItemsCount} Settings & Features",
                    tint = CyanPrimary
                )
                CatalogCountPill(
                    label = "Specs · Setup · Safety · Tutor",
                    tint = AmberAi
                )
            }

            Text(
                text = "100% offline 4-tier execution (Public Intent -> ColorOS Search -> Direct Action -> Offline Guide & Safety Guard).",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            statusBanner?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CyanPrimary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { isCatalogExpanded = !isCatalogExpanded },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("oppo_catalog_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isCatalogExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isCatalogExpanded) "Collapse catalog" else "Browse catalog",
                        tint = CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isCatalogExpanded) "Hide 15 Sections" else "Browse All 15 Sections",
                        color = CyanPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            statusBanner = "Opened Settings (CPH2865)"
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("oppo_catalog_open_settings_btn")
                ) {
                    Text(
                        text = "Open Settings",
                        color = EmeraldAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            AnimatedVisibility(visible = isCatalogExpanded || cleanFilter.length >= 3) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredSections.forEach { section ->
                        val isOpen = expandedSectionNumber == section.number ||
                            (cleanFilter.length >= 3 && filteredSections.size <= 3)
                        CatalogSectionRow(
                            section = section,
                            isExpanded = isOpen,
                            onToggle = {
                                expandedSectionNumber = if (expandedSectionNumber == section.number) -1 else section.number
                            },
                            onTestEntry = { entry ->
                                scope.launch {
                                    val res = OppoReno16SettingsCatalog.executeEntry(context, entry, entry.title)
                                    statusBanner = if (entry.isProtectedSecurity && entry.safetyWarningEn.isNotBlank()) {
                                        "${res.message} · Safety: ${entry.safetyWarningEn}"
                                    } else {
                                        res.message
                                    }
                                }
                            },
                            onShowMeta = { message ->
                                statusBanner = message
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogCountPill(label: String, tint: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CatalogSectionRow(
    section: OppoCatalogSection,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onTestEntry: (OppoCatalogEntry) -> Unit,
    onShowMeta: (String) -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianBg.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (isExpanded) CyanPrimary.copy(alpha = 0.45f) else ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggle,
                color = androidx.compose.ui.graphics.Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${section.number}.",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = section.teluguTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = section.itemCountLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                    when (section.number) {
                        13 -> OppoReno16CatalogData.RECOMMENDED_SETUP_CHECKLIST_EN.forEach { item ->
                            Text(text = item, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        14 -> OppoReno16CatalogData.SAFETY_NOTES_EN.forEach { item ->
                            Text(text = item, style = MaterialTheme.typography.bodySmall, color = AmberAi)
                        }
                        15 -> {
                            Text(
                                text = OppoReno16CatalogData.SCREENSHOT_TUTOR_EN,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                        onShowMeta("Tutor mode ready — opened Settings.")
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Start Screenshot Tutor", color = CyanPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        else -> OppoReno16SettingsCatalog.entriesForSection(section.number).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (entry.isProtectedSecurity) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = "Protected security setting",
                                                tint = AmberAi,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = entry.englishInfo,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { onTestEntry(entry) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("oppo_entry_${entry.id}")
                                ) {
                                    val label = if (entry.tier == OppoExecutionTier.OFFLINE_GUIDE_ONLY) "Info" else "Open"
                                    Text(label, color = CyanPrimary, style = MaterialTheme.typography.labelMedium)
                                    Spacer(modifier = Modifier.size(3.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = "$label ${entry.title}",
                                        tint = CyanPrimary,
                                        modifier = Modifier.size(14.dp)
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
