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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiFallbackKeyStore
import com.example.data.AiFallbackKeysSnapshot
import com.example.data.SearchProviderKind
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FallbackProvidersCard(
    keys: AiFallbackKeysSnapshot,
    onSaveOpenRouter: (apiKey: String, model: String) -> Unit,
    onClearOpenRouter: () -> Unit,
    onSaveCloudflare: (accountId: String, apiToken: String) -> Unit,
    onClearCloudflare: () -> Unit,
    onSaveMistral: (apiKey: String) -> Unit,
    onClearMistral: () -> Unit,
    onSaveSearchFallback: (apiKey: String, kind: SearchProviderKind) -> Unit,
    onClearSearchFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    var openRouterKeyInput by rememberSaveable { mutableStateOf("") }
    var openRouterModelInput by rememberSaveable(keys.openRouterModel) {
        mutableStateOf(keys.openRouterModel.ifBlank { AiFallbackKeyStore.DEFAULT_OPENROUTER_MODEL })
    }
    var showOpenRouterKey by rememberSaveable { mutableStateOf(false) }

    var cfAccountInput by rememberSaveable(keys.cloudflareAccountId) {
        mutableStateOf(keys.cloudflareAccountId)
    }
    var cfTokenInput by rememberSaveable { mutableStateOf("") }
    var showCfToken by rememberSaveable { mutableStateOf(false) }

    var mistralKeyInput by rememberSaveable { mutableStateOf("") }
    var showMistralKey by rememberSaveable { mutableStateOf(false) }

    var searchKeyInput by rememberSaveable { mutableStateOf("") }
    var showSearchKey by rememberSaveable { mutableStateOf(false) }
    var selectedSearchKind by rememberSaveable(keys.searchProviderKind) {
        mutableStateOf(keys.searchProviderKind)
    }

    var notice by rememberSaveable { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fallback_providers_card"),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Hub,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Free AI & Search Fallbacks",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Optional backups auto-tried when primary hits quota",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                StatusBadge(active = keys.configuredCount > 0, label = "${keys.configuredCount}/4")
            }

            Text(
                text = "Chat chain: Groq → OpenRouter → Cloudflare → Mistral → Gemini\nSearch chain: Gemini Search → Firecrawl/TinySearch + LLM",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )

            notice?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldAccent
                )
            }

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))

            // 1. OpenRouter
            ProviderHeader(
                icon = Icons.Rounded.AutoAwesome,
                title = "OpenRouter API Key",
                subtitle = if (keys.hasOpenRouter) {
                    "Saved: ${AiFallbackKeyStore.mask(keys.openRouterKey)}"
                } else {
                    "Auto-routes free models (default: openrouter/free)"
                },
                active = keys.hasOpenRouter
            )
            SecretKeyField(
                value = openRouterKeyInput,
                onValueChange = { openRouterKeyInput = it },
                label = "OpenRouter API Key (sk-or-...)",
                visible = showOpenRouterKey,
                onToggleVisible = { showOpenRouterKey = !showOpenRouterKey },
                testTag = "openrouter_key_input"
            )
            OutlinedTextField(
                value = openRouterModelInput,
                onValueChange = { openRouterModelInput = it },
                label = { Text("Free Model ID (editable, e.g. :free)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openrouter_model_input"),
                colors = fallbackFieldColors()
            )
            ProviderActionRow(
                saveEnabled = openRouterKeyInput.isNotBlank() || keys.hasOpenRouter,
                clearEnabled = keys.hasOpenRouter,
                onSave = {
                    onSaveOpenRouter(openRouterKeyInput, openRouterModelInput)
                    openRouterKeyInput = ""
                    notice = "OpenRouter fallback saved."
                },
                onClear = {
                    onClearOpenRouter()
                    openRouterKeyInput = ""
                    openRouterModelInput = AiFallbackKeyStore.DEFAULT_OPENROUTER_MODEL
                    notice = "OpenRouter key cleared."
                },
                saveTag = "save_openrouter_button",
                clearTag = "clear_openrouter_button"
            )

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))

            // 2. Cloudflare Workers AI
            ProviderHeader(
                icon = Icons.Rounded.CloudQueue,
                title = "Cloudflare Workers AI",
                subtitle = if (keys.hasCloudflare) {
                    "Saved token: ${AiFallbackKeyStore.mask(keys.cloudflareApiToken)}"
                } else {
                    "OpenAI-compatible Workers AI (optional Account ID + Token)"
                },
                active = keys.hasCloudflare
            )
            OutlinedTextField(
                value = cfAccountInput,
                onValueChange = { cfAccountInput = it },
                label = { Text("Cloudflare Account ID") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloudflare_account_input"),
                colors = fallbackFieldColors()
            )
            SecretKeyField(
                value = cfTokenInput,
                onValueChange = { cfTokenInput = it },
                label = "Cloudflare API Token",
                visible = showCfToken,
                onToggleVisible = { showCfToken = !showCfToken },
                testTag = "cloudflare_token_input"
            )
            ProviderActionRow(
                saveEnabled = cfAccountInput.isNotBlank() && (cfTokenInput.isNotBlank() || keys.hasCloudflare),
                clearEnabled = keys.hasCloudflare || keys.cloudflareAccountId.isNotBlank(),
                onSave = {
                    onSaveCloudflare(cfAccountInput, cfTokenInput)
                    cfTokenInput = ""
                    notice = "Cloudflare Workers AI saved."
                },
                onClear = {
                    onClearCloudflare()
                    cfAccountInput = ""
                    cfTokenInput = ""
                    notice = "Cloudflare Workers AI cleared."
                },
                saveTag = "save_cloudflare_button",
                clearTag = "clear_cloudflare_button"
            )

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))

            // 3. Mistral
            ProviderHeader(
                icon = Icons.Rounded.AutoAwesome,
                title = "Mistral API Key",
                subtitle = if (keys.hasMistral) {
                    "Saved: ${AiFallbackKeyStore.mask(keys.mistralApiKey)}"
                } else {
                    "Fast OpenAI-compatible backup (${AiFallbackKeyStore.DEFAULT_MISTRAL_MODEL})"
                },
                active = keys.hasMistral
            )
            SecretKeyField(
                value = mistralKeyInput,
                onValueChange = { mistralKeyInput = it },
                label = "Mistral API Key",
                visible = showMistralKey,
                onToggleVisible = { showMistralKey = !showMistralKey },
                testTag = "mistral_key_input"
            )
            ProviderActionRow(
                saveEnabled = mistralKeyInput.isNotBlank(),
                clearEnabled = keys.hasMistral,
                onSave = {
                    onSaveMistral(mistralKeyInput)
                    mistralKeyInput = ""
                    notice = "Mistral API key saved."
                },
                onClear = {
                    onClearMistral()
                    mistralKeyInput = ""
                    notice = "Mistral key cleared."
                },
                saveTag = "save_mistral_button",
                clearTag = "clear_mistral_button"
            )

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))

            // 4. TinySearch / Firecrawl
            ProviderHeader(
                icon = Icons.Rounded.TravelExplore,
                title = "TinySearch / Firecrawl Key",
                subtitle = if (keys.hasSearchFallback) {
                    "Saved (${keys.searchProviderKind.label}): ${AiFallbackKeyStore.mask(keys.searchApiKey)}"
                } else {
                    "Live web snippet fallback if Gemini Search fails"
                },
                active = keys.hasSearchFallback
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchProviderKind.entries.forEach { kind ->
                    FilterChip(
                        selected = selectedSearchKind == kind,
                        onClick = { selectedSearchKind = kind },
                        label = { Text(kind.label) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanPrimary.copy(alpha = 0.18f),
                            selectedLabelColor = CyanPrimary,
                            labelColor = TextSecondary
                        )
                    )
                }
            }
            SecretKeyField(
                value = searchKeyInput,
                onValueChange = { searchKeyInput = it },
                label = "Firecrawl (fc-...) or TinySearch Key / URL",
                visible = showSearchKey,
                onToggleVisible = { showSearchKey = !showSearchKey },
                testTag = "search_fallback_key_input"
            )
            ProviderActionRow(
                saveEnabled = searchKeyInput.isNotBlank() || keys.hasSearchFallback,
                clearEnabled = keys.hasSearchFallback,
                onSave = {
                    onSaveSearchFallback(searchKeyInput, selectedSearchKind)
                    searchKeyInput = ""
                    notice = "Search fallback (${selectedSearchKind.label}) saved."
                },
                onClear = {
                    onClearSearchFallback()
                    searchKeyInput = ""
                    selectedSearchKind = SearchProviderKind.AUTO
                    notice = "Search fallback key cleared."
                },
                saveTag = "save_search_fallback_button",
                clearTag = "clear_search_fallback_button"
            )
        }
    }
}

@Composable
private fun ProviderHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) EmeraldAccent else TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (active) EmeraldAccent else TextMuted
            )
        }
        StatusBadge(active = active, label = if (active) "SET" else "Optional")
    }
}

@Composable
private fun StatusBadge(active: Boolean, label: String) {
    val accent = if (active) EmeraldAccent else TextMuted
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) accent.copy(alpha = 0.14f) else ObsidianBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SecretKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key",
                    tint = TextSecondary
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        colors = fallbackFieldColors()
    )
}

@Composable
private fun ProviderActionRow(
    saveEnabled: Boolean,
    clearEnabled: Boolean,
    onSave: () -> Unit,
    onClear: () -> Unit,
    saveTag: String,
    clearTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (clearEnabled) {
            OutlinedButton(
                onClick = onClear,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(clearTag),
                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError)
            ) {
                Text("Clear")
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Button(
            onClick = onSave,
            enabled = saveEnabled,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(saveTag),
            colors = ButtonDefaults.buttonColors(
                containerColor = CyanPrimary,
                contentColor = ObsidianBg
            )
        ) {
            Text("Save")
        }
    }
}

@Composable
private fun fallbackFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanPrimary,
    unfocusedBorderColor = ObsidianBorder,
    focusedLabelColor = CyanPrimary,
    unfocusedLabelColor = TextMuted,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyanPrimary
)
