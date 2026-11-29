package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.ReminderPrepState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.components.RouteBadgePill
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private val REPEAT_OPTIONS = listOf(
    "none" to "Does not repeat",
    "daily" to "Daily",
    "weekdays" to "Weekdays",
    "weekly" to "Weekly",
    "monthly" to "Monthly",
)

@Composable
fun RemindersScreen(
    state: HearthUiState,
    onCreateReminder: (title: String, body: String, dueInMinutes: Long, repeat: String) -> Unit,
    onPrepOnDevice: (Reminder) -> Unit,
    onDismissPrep: () -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "reminders_intro") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Reminders",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                )
                Text(
                    text = "Schedule one-time or repeating household reminders synced with Sprite. Tap Prep checklist to summarize steps on device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText,
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentFill,
                            contentColor = colors.onSolid,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Schedule reminder", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.paper,
                            contentColor = colors.accent,
                        ),
                        border = BorderStroke(1.dp, colors.controlBorder),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (state.spriteError != null) {
            item(key = "reminders_error") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.dangerBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.dangerBorder),
                ) {
                    Text(
                        text = state.spriteError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.dangerFg,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        if (state.reminders.isEmpty()) {
            item(key = "reminders_empty") {
                Surface(
                    color = colors.paper,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EmberMascot(
                            pose = EmberPose.IDLE,
                            modifier = Modifier.size(64.dp),
                            showGlow = false,
                        )
                        Text(
                            text = "No scheduled reminders yet. Tap Schedule reminder to add one for your household.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(state.reminders, key = { it.id }) { reminder ->
                ReminderCard(
                    reminder = reminder,
                    onPrepClick = { onPrepOnDevice(reminder) },
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateReminderDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, body, minutes, repeat ->
                onCreateReminder(title, body, minutes, repeat)
                showCreateDialog = false
            },
        )
    }

    state.reminderPrep?.let { prepState ->
        ReminderPrepDialog(
            prepState = prepState,
            onDismiss = onDismissPrep,
        )
    }
}

@Composable
private fun ReminderCard(
    reminder: Reminder,
    onPrepClick: () -> Unit,
) {
    val colors = HearthTheme.colors
    val isComplete = reminder.status.equals("sent", ignoreCase = true) ||
        reminder.status.equals("complete", ignoreCase = true)
    val stateBg = if (isComplete) colors.badgeDeviceBg else colors.badgePrivateBg
    val stateFg = if (isComplete) colors.badgeDeviceFg else colors.badgePrivateFg
    val repeatLabel = remember(reminder.repeat) { HearthHelpers.formatRepeatLabel(reminder.repeat) }

    Surface(
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        color = colors.accentLight,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.Bell,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reminder.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        Text(
                            text = formatReminderTime(reminder.dueAt),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = colors.muted,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (repeatLabel.isNotBlank()) {
                            Surface(
                                color = colors.badgePrivateBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.badgePrivateBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = HearthIcons.Repeat,
                                        contentDescription = null,
                                        tint = colors.badgePrivateFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = repeatLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.badgePrivateFg,
                                    )
                                }
                            }
                        }

                        Surface(
                            color = stateBg,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = reminder.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = stateFg,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (reminder.body.isNotBlank()) {
                    Text(
                        text = reminder.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Runs strictly on device",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = colors.muted,
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onPrepClick)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = HearthIcons.Sparkle,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Prep checklist",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateReminderDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, body: String, dueInMinutes: Long, repeat: String) -> Unit,
) {
    val colors = HearthTheme.colors
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var dueMinutes by remember { mutableLongStateOf(60L) }
    var repeat by remember { mutableStateOf("none") }
    var repeatMenuExpanded by remember { mutableStateOf(false) }

    val presets = listOf(15L to "15 min", 60L to "1 hour", 1440L to "Tomorrow")
    val selectedRepeatLabel = REPEAT_OPTIONS.firstOrNull { it.first == repeat }?.second ?: "Does not repeat"

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.focus,
        unfocusedBorderColor = colors.fieldEdge,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.muted,
        cursorColor = colors.accent,
        focusedContainerColor = colors.fieldSurface,
        unfocusedContainerColor = colors.fieldSurface,
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paper,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = "New Reminder",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g. Soccer pickup", color = colors.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Details (optional)") },
                    minLines = 2,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("When", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (mins, label) ->
                        val selected = dueMinutes == mins
                        FilterChip(
                            selected = selected,
                            onClick = { dueMinutes = mins },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentLight,
                                selectedLabelColor = colors.selectionText,
                                containerColor = colors.paper,
                                labelColor = colors.secondaryText,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.border,
                                selectedBorderColor = colors.focus,
                            ),
                        )
                    }
                }

                Text("Repeat", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { repeatMenuExpanded = true },
                        color = colors.fieldSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (repeatMenuExpanded) colors.focus else colors.fieldEdge,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = HearthIcons.Repeat,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = selectedRepeatLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.text,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Select repeat schedule",
                                tint = colors.muted,
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = repeatMenuExpanded,
                        onDismissRequest = { repeatMenuExpanded = false },
                        containerColor = colors.paper,
                    ) {
                        REPEAT_OPTIONS.forEach { (value, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        color = if (repeat == value) colors.selectionText else colors.text,
                                        fontWeight = if (repeat == value) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    repeat = value
                                    repeatMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, body, dueMinutes, repeat) },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
    )
}

@Composable
private fun ReminderPrepDialog(
    prepState: ReminderPrepState,
    onDismiss: () -> Unit,
) {
    val colors = HearthTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paper,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = RoundedCornerShape(16.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Prep: ${prepState.reminder.title}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                )
                prepState.result?.let { res ->
                    RouteBadgePill(badge = res.badge, actualSide = res.actualSide)
                }
            }
        },
        text = {
            when {
                prepState.isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent,
                        )
                        Text(
                            text = "Generating on-device prep checklist…",
                            color = colors.muted,
                        )
                    }
                }
                prepState.error != null -> {
                    Text(text = prepState.error, color = colors.dangerFg)
                }
                prepState.result != null -> {
                    Text(
                        text = prepState.result.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.text,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
