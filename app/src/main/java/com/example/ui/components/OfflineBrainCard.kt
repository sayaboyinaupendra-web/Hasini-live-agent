package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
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
import androidx.compose.material3.TextButton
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
import com.example.data.CustomOfflineFact
import com.example.ui.OfflineBrainUiState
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
 * Settings card for Hasini's always-available Offline Brain & Answer Cache.
 * Shows cached answer count, built-in topics count, lets the user add/edit/delete
 * custom offline Q&A facts permanently, and provides a Clear Cache action.
 */
@Composable
fun OfflineBrainCard(
    state: OfflineBrainUiState,
    onSaveFact: (question: String, answer: String, category: String, editingId: String?) -> Unit,
    onDeleteFact: (id: String) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var questionInput by rememberSaveable { mutableStateOf("") }
    var answerInput by rememberSaveable { mutableStateOf("") }
    var categoryInput by rememberSaveable { mutableStateOf("Personal") }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showForm by rememberSaveable { mutableStateOf(false) }

    val categories = listOf("Personal", "Tech", "Legal", "Business")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_brain_card"),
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
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = "Offline Brain & Cache",
                    tint = AmberAi,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline Brain & Cache",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Always-on local Telugu & English fallback when Groq/Gemini hit rate limits or internet is off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Stats chips row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(
                    label = "Cached",
                    value = "${state.cachedAnswersCount}",
                    accent = CyanPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Built-in Topics",
                    value = "${state.builtInTopicsCount}",
                    accent = AmberAi,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Custom Q&A",
                    value = "${state.customFacts.size}",
                    accent = AmberAi,
                    modifier = Modifier.weight(1f)
                )
            }

            // Action row: Add Custom Fact + Clear Cache
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (showForm && editingId == null) {
                            showForm = false
                        } else {
                            editingId = null
                            questionInput = ""
                            answerInput = ""
                            categoryInput = "Personal"
                            showForm = true
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("offline_add_fact_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberAi,
                        contentColor = ObsidianBg
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Q&A", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onClearCache,
                    enabled = state.cachedAnswersCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("offline_clear_cache_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (state.cachedAnswersCount > 0) RoseError.copy(alpha = 0.65f) else ObsidianBorder
                    )
                ) {
                    Text(
                        text = "Clear Cache",
                        color = if (state.cachedAnswersCount > 0) RoseError else TextMuted
                    )
                }
            }

            // Inline Add / Edit Custom Offline Q&A Form
            if (showForm) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianBg.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (editingId != null) "Edit Custom Q&A" else "Teach Hasini Offline Q&A",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldAccent,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.forEach { cat ->
                                val selected = categoryInput.equals(cat, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { categoryInput = cat },
                                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offline_cat_$cat"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.2f),
                                        selectedLabelColor = EmeraldAccent,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_fact_question_input"),
                            label = { Text("Question / Keywords (TE / EN)") },
                            placeholder = { Text("e.g., My office Wi-Fi password / నా బ్యాంక్ శాఖ", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldAccent,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedLabelColor = EmeraldAccent,
                                unfocusedLabelColor = TextSecondary
                            )
                        )

                        OutlinedTextField(
                            value = answerInput,
                            onValueChange = { answerInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_fact_answer_input"),
                            label = { Text("Offline Answer") },
                            placeholder = { Text("Exact answer Hasini should give offline", color = TextMuted) },
                            minLines = 2,
                            maxLines = 5,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldAccent,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedLabelColor = EmeraldAccent,
                                unfocusedLabelColor = TextSecondary
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    showForm = false
                                    editingId = null
                                    questionInput = ""
                                    answerInput = ""
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Cancel", color = TextSecondary)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    onSaveFact(questionInput, answerInput, categoryInput, editingId)
                                    showForm = false
                                    editingId = null
                                    questionInput = ""
                                    answerInput = ""
                                },
                                enabled = questionInput.isNotBlank() && answerInput.isNotBlank(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("offline_save_fact_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldAccent,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Text(if (editingId != null) "Update" else "Save Q&A", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (!state.statusMessage.isNullOrBlank()) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isError) RoseError else EmeraldAccent
                )
            }

            // Saved custom facts list
            if (state.customFacts.isNotEmpty()) {
                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                Text(
                    text = "Saved Custom Facts (${state.customFacts.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.customFacts.take(15).forEach { fact ->
                        CustomFactRow(
                            fact = fact,
                            onEdit = {
                                editingId = fact.id
                                questionInput = fact.question
                                answerInput = fact.answer
                                categoryInput = fact.category
                                showForm = true
                            },
                            onDelete = { onDeleteFact(fact.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomFactRow(
    fact: CustomOfflineFact,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianBg.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${fact.category} • ${fact.question}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = fact.answer,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("offline_edit_fact_${fact.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit custom fact",
                    tint = CyanPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("offline_delete_fact_${fact.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete custom fact",
                    tint = RoseError,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
