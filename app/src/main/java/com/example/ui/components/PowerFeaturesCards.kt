package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MemoryFact
import com.example.data.NoteExpenseItem
import com.example.data.NoteExpenseType
import com.example.data.RoutineStep
import com.example.data.RoutineStepKind
import com.example.data.VoiceRoutine
import com.example.service.ClipboardSnippet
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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationReaderCard(
    isAccessEnabled: Boolean,
    unreadCount: Int,
    onOpenSettings: () -> Unit,
    onClearInbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (isAccessEnabled) EmeraldAccent else AmberAi
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = stringResource(R.string.settings_notif_reader_title),
                    tint = accent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_notif_reader_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (isAccessEnabled) {
                            stringResource(R.string.settings_notif_reader_connected, unreadCount)
                        } else {
                            stringResource(R.string.settings_notif_reader_disabled)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_notif_reader_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAccessEnabled) ObsidianBg else CyanPrimary,
                        contentColor = if (isAccessEnabled) CyanPrimary else ObsidianBg
                    ),
                    border = if (isAccessEnabled) BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f)) else null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("notif_access_button")
                ) {
                    Text(
                        text = if (isAccessEnabled) {
                            stringResource(R.string.settings_notif_reader_manage)
                        } else {
                            stringResource(R.string.settings_notif_reader_enable)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (unreadCount > 0) {
                    OutlinedButton(
                        onClick = onClearInbox,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_inbox_button")
                    ) {
                        Text(stringResource(R.string.settings_notif_reader_clear), color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun RoutinesCard(
    routines: List<VoiceRoutine>,
    onRunRoutine: (VoiceRoutine) -> Unit,
    onAddRoutine: (String, List<RoutineStep>) -> Boolean,
    onRemoveRoutine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var routineName by rememberSaveable { mutableStateOf("") }
    var selectedKind by rememberSaveable { mutableStateOf(RoutineStepKind.BRIGHTNESS) }
    var stepTarget by rememberSaveable { mutableStateOf("20") }
    val draftSteps = remember { mutableStateListOf<RoutineStep>() }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.settings_routines_title),
                    tint = CyanPrimary
                )
                Text(
                    text = stringResource(R.string.settings_routines_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            Text(
                text = stringResource(R.string.settings_routines_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                routines.forEach { routine ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = routine.name + if (routine.isBuiltIn) " (Built-in)" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = routine.steps.joinToString(" • ") { it.shortLabel() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = { onRunRoutine(routine) },
                                modifier = Modifier.testTag("run_routine_${routine.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Run ${routine.name}",
                                    tint = EmeraldAccent
                                )
                            }
                            if (!routine.isBuiltIn) {
                                IconButton(
                                    onClick = { onRemoveRoutine(routine.id) },
                                    modifier = Modifier.testTag("delete_routine_${routine.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${routine.name}",
                                        tint = RoseError
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = routineName,
                onValueChange = {
                    routineName = it
                    feedback = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("routine_name_input"),
                placeholder = { Text(stringResource(R.string.settings_routines_name_hint), color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = powerFieldColors()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RoutineStepKind.entries.forEach { kind ->
                    val selected = selectedKind == kind
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) CyanPrimary else ObsidianBg,
                        border = BorderStroke(1.dp, if (selected) CyanPrimary else ObsidianBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                selectedKind = kind
                                stepTarget = when (kind) {
                                    RoutineStepKind.BRIGHTNESS -> "20"
                                    RoutineStepKind.MEDIA_VOLUME -> "60"
                                    RoutineStepKind.RING_VOLUME -> "30"
                                    RoutineStepKind.RINGER_MODE -> "silent"
                                    RoutineStepKind.DND -> "on"
                                    RoutineStepKind.FLASHLIGHT -> "on"
                                    RoutineStepKind.OPEN_APP -> "YouTube"
                                    RoutineStepKind.OPEN_SETTING -> "wifi"
                                    RoutineStepKind.SET_ALARM -> "7:00 AM"
                                    RoutineStepKind.SPEAK -> "Ready"
                                }
                            }
                            .testTag("routine_step_kind_${kind.code}")
                    ) {
                        Text(
                            text = kind.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) ObsidianBg else TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = stepTarget,
                    onValueChange = { stepTarget = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("routine_step_target_input"),
                    placeholder = { Text(stringResource(R.string.settings_routines_value_hint), color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = powerFieldColors()
                )
                OutlinedButton(
                    onClick = {
                        draftSteps.add(RoutineStep(selectedKind, stepTarget.trim()))
                        feedback = null
                    },
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_routine_step_button")
                ) {
                    Text(stringResource(R.string.settings_routines_add_step), color = CyanPrimary)
                }
            }

            if (draftSteps.isNotEmpty()) {
                Text(
                    text = "Steps: " + draftSteps.joinToString(" → ") { it.shortLabel() },
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldAccent
                )
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (onAddRoutine(routineName, draftSteps.toList())) {
                            feedback = "Saved routine \"${routineName.trim()}\""
                            routineName = ""
                            draftSteps.clear()
                        }
                    },
                    enabled = routineName.trim().length >= 2 && draftSteps.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_routine_button")
                ) {
                    Text(stringResource(R.string.settings_routines_save), fontWeight = FontWeight.Bold)
                }

                if (draftSteps.isNotEmpty()) {
                    TextButton(
                        onClick = { draftSteps.clear() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_draft_steps_button")
                    ) {
                        Text("Clear Steps", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun NotesExpensesCard(
    items: List<NoteExpenseItem>,
    todayTotal: Double,
    monthTotal: Double,
    onAddExpense: (Double, String) -> Boolean,
    onAddNote: (String) -> Boolean,
    onDeleteItem: (String) -> Unit,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpenseMode by rememberSaveable { mutableStateOf(true) }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var descInput by rememberSaveable { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd MMM, h:mm a", Locale.US) }
    val rupeeFmt = remember {
        NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
            maximumFractionDigits = 2
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = stringResource(R.string.settings_notes_expenses_title),
                    tint = EmeraldAccent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_notes_expenses_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Today: ₹${rupeeFmt.format(todayTotal)} • Month: ₹${rupeeFmt.format(monthTotal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldAccent
                    )
                }
                IconButton(
                    onClick = onShareCsv,
                    modifier = Modifier.testTag("export_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_export_csv),
                        tint = CyanPrimary
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_notes_expenses_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "Expense", false to "Note").forEach { (expMode, label) ->
                    val selected = isExpenseMode == expMode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) CyanPrimary else ObsidianBg,
                        border = BorderStroke(1.dp, if (selected) CyanPrimary else ObsidianBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { isExpenseMode = expMode }
                            .testTag(if (expMode) "mode_expense_chip" else "mode_note_chip")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) ObsidianBg else TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isExpenseMode) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        modifier = Modifier
                            .weight(0.38f)
                            .testTag("expense_amount_input"),
                        placeholder = { Text("₹ Amount", color = TextMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = powerFieldColors()
                    )
                }
                OutlinedTextField(
                    value = descInput,
                    onValueChange = { descInput = it },
                    modifier = Modifier
                        .weight(0.62f)
                        .testTag("note_expense_desc_input"),
                    placeholder = {
                        Text(
                            if (isExpenseMode) "e.g., Petrol" else "e.g., Pay electricity bill",
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = powerFieldColors()
                )
            }

            Button(
                onClick = {
                    val saved = if (isExpenseMode) {
                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                        onAddExpense(amt, descInput)
                    } else {
                        onAddNote(descInput)
                    }
                    if (saved) {
                        amountInput = ""
                        descInput = ""
                    }
                },
                enabled = if (isExpenseMode) {
                    (amountInput.toDoubleOrNull() ?: 0.0) > 0.0 && descInput.isNotBlank()
                } else {
                    descInput.isNotBlank()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("add_note_expense_button")
            ) {
                Text(
                    text = if (isExpenseMode) "Add Expense" else "Save Note",
                    fontWeight = FontWeight.Bold
                )
            }

            if (items.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_notes_expenses_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.take(10).forEach { entry ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (entry.type == NoteExpenseType.EXPENSE) {
                                            "₹${rupeeFmt.format(entry.amount)} · ${entry.description}"
                                        } else {
                                            entry.description
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 2
                                    )
                                    Text(
                                        text = "${entry.category} · ${dateFmt.format(Date(entry.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteItem(entry.id) },
                                    modifier = Modifier.testTag("delete_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete entry ${entry.description}",
                                        tint = RoseError,
                                        modifier = Modifier.size(20.dp)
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

@Composable
fun BatteryAlertsCard(
    enabled: Boolean,
    targetPercent: Int,
    chargerAlertsEnabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTarget: (Int) -> Unit,
    onToggleChargerAlerts: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = stringResource(R.string.settings_battery_alerts_title),
                    tint = if (enabled) EmeraldAccent else TextSecondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_battery_alerts_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.settings_battery_alerts_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = EmeraldAccent
                    ),
                    modifier = Modifier.testTag("battery_alerts_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_battery_target_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                listOf(85, 100).forEach { pct ->
                    val selected = targetPercent == pct
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) CyanPrimary else ObsidianBg,
                        border = BorderStroke(1.dp, if (selected) CyanPrimary else ObsidianBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(enabled = enabled) { onSelectTarget(pct) }
                            .testTag("battery_target_${pct}_chip")
                    ) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                selected -> ObsidianBg
                                enabled -> TextPrimary
                                else -> TextMuted
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_charger_alerts_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) TextPrimary else TextMuted,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = chargerAlertsEnabled,
                    onCheckedChange = onToggleChargerAlerts,
                    enabled = enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = CyanPrimary
                    ),
                    modifier = Modifier.testTag("charger_alerts_switch")
                )
            }
        }
    }
}

@Composable
fun BackupRestoreCard(
    statusMessage: String?,
    isError: Boolean,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onRunMorningBriefing: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        accentColor = CyanPrimary,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.settings_backup_title),
                    tint = CyanPrimary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassButton(
                    onClick = onExportJson,
                    accentColor = CyanPrimary,
                    contentColor = ObsidianBg,
                    filled = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_backup_json_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_backup_export),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                GlassButton(
                    onClick = onImportJson,
                    accentColor = CyanPrimary,
                    contentColor = CyanPrimary,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_backup_json_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_backup_import),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            OutlinedButton(
                onClick = onRunMorningBriefing,
                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("run_morning_briefing_button")
            ) {
                Text(stringResource(R.string.settings_morning_briefing_run), color = EmeraldAccent)
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) RoseError else EmeraldAccent
                )
            }
        }
    }
}

@Composable
fun PersonalMemoryCard(
    facts: List<MemoryFact>,
    onAddFact: (String) -> Boolean,
    onDeleteFact: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var factInput by rememberSaveable { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd MMM", Locale.US) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = stringResource(R.string.settings_memory_title),
                    tint = CyanPrimary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_memory_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${facts.size} saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (facts.isNotEmpty()) EmeraldAccent else TextMuted
                    )
                }
                if (facts.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_memory_facts_button")
                    ) {
                        Text(stringResource(R.string.settings_memory_clear), color = RoseError)
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_memory_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = factInput,
                    onValueChange = { factInput = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("memory_fact_input"),
                    placeholder = { Text(stringResource(R.string.settings_memory_hint), color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = powerFieldColors()
                )
                Button(
                    onClick = {
                        if (onAddFact(factInput)) {
                            factInput = ""
                        }
                    },
                    enabled = factInput.trim().length >= 2,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_memory_fact_button")
                ) {
                    Text(stringResource(R.string.settings_memory_add), fontWeight = FontWeight.Bold)
                }
            }

            if (facts.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_memory_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    facts.take(15).forEach { fact ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fact.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        maxLines = 3
                                    )
                                    Text(
                                        text = "Saved ${dateFmt.format(Date(fact.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteFact(fact.id) },
                                    modifier = Modifier.testTag("delete_memory_${fact.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_memory_fact),
                                        tint = RoseError,
                                        modifier = Modifier.size(20.dp)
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

@Composable
fun SmartClipboardCard(
    enabled: Boolean,
    snippets: List<ClipboardSnippet>,
    onToggleEnabled: (Boolean) -> Unit,
    onCaptureNow: () -> Boolean,
    onDeleteSnippet: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var captureFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.US) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = stringResource(R.string.settings_clipboard_title),
                    tint = if (enabled) EmeraldAccent else TextSecondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_clipboard_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${snippets.size}/10 in memory",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled) EmeraldAccent else TextMuted
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        captureFeedback = null
                        onToggleEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = EmeraldAccent
                    ),
                    modifier = Modifier.testTag("clipboard_helper_switch")
                )
            }

            Text(
                text = stringResource(R.string.settings_clipboard_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val captured = onCaptureNow()
                        captureFeedback = if (captured) {
                            "Captured current clipboard snippet."
                        } else {
                            "No text found on clipboard right now."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("capture_clipboard_button")
                ) {
                    Text(stringResource(R.string.settings_clipboard_capture), fontWeight = FontWeight.Bold)
                }

                if (snippets.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            captureFeedback = null
                            onClearAll()
                        },
                        border = BorderStroke(1.dp, ObsidianBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_clipboard_button")
                    ) {
                        Text(stringResource(R.string.settings_clipboard_clear), color = RoseError)
                    }
                }
            }

            if (!captureFeedback.isNullOrBlank()) {
                Text(
                    text = captureFeedback.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
            }

            if (snippets.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_clipboard_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snippets.forEach { snippet ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = snippet.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 2
                                    )
                                    Text(
                                        text = timeFmt.format(Date(snippet.timestampMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSnippet(snippet.id) },
                                    modifier = Modifier.testTag("delete_clipboard_${snippet.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_clipboard_snippet),
                                        tint = RoseError,
                                        modifier = Modifier.size(20.dp)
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

@Composable
private fun powerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanPrimary,
    unfocusedBorderColor = ObsidianBorder,
    focusedContainerColor = ObsidianBg,
    unfocusedContainerColor = ObsidianBg,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyanPrimary
)
