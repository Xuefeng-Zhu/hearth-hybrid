package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.ReminderPrepState
import com.frankzhu.hearthhybrid.ui.components.RouteBadgePill
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

@Composable
fun RemindersScreen(
    state: HearthUiState,
    onCreateReminder: (title: String, body: String, dueInMinutes: Long) -> Unit,
    onPrepOnDevice: (Reminder) -> Unit,
    onDismissPrep: () -> Unit,
    onRefresh: () -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EmberColors.Background),
    ) {
        Surface(
            color = EmberColors.Surface,
            border = BorderStroke(1.dp, EmberColors.Border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(text = "Reminders", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Scheduled on Sprite · Tap Prep for an on-device checklist",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.TextMuted,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = EmberColors.TextMuted,
                        )
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add reminder",
                            tint = EmberColors.Ember,
                        )
                    }
                }
            }
        }

        if (state.spriteError != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = EmberColors.ErrorBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, EmberColors.ErrorBorder),
            ) {
                Text(
                    text = state.spriteError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.ErrorFg,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.reminders.isEmpty()) {
                item {
                    Surface(
                        color = EmberColors.SurfaceWarm,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmberColors.Border),
                    ) {
                        Text(
                            text = "No scheduled reminders yet. Tap + to add one on the Sprite backend.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmberColors.TextMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                        )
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
    }

    if (showCreateDialog) {
        CreateReminderDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, body, minutes ->
                onCreateReminder(title, body, minutes)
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
    Surface(
        color = EmberColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = EmberColors.SurfaceWarm,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = reminder.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (reminder.body.isNotBlank()) {
                Text(
                    text = reminder.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.Text,
                )
            }
            Text(
                text = "Due: ${reminder.dueAt}",
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.TextMuted,
            )
            OutlinedButton(
                onClick = onPrepClick,
                border = BorderStroke(1.dp, EmberColors.EmberBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = EmberColors.Ember,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Prep summary on device",
                    color = EmberColors.EmberDark,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun CreateReminderDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, body: String, dueInMinutes: Long) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var dueMinutes by remember { mutableLongStateOf(60L) }

    val presets = listOf(15L to "15 min", 60L to "1 hour", 1440L to "Tomorrow")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Background,
        title = { Text("New Reminder", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Details (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("When", style = MaterialTheme.typography.labelMedium, color = EmberColors.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (mins, label) ->
                        FilterChip(
                            selected = dueMinutes == mins,
                            onClick = { dueMinutes = mins },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, body, dueMinutes) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmberColors.Ember),
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.TextMuted)
            }
        },
    )
}

@Composable
private fun ReminderPrepDialog(
    prepState: ReminderPrepState,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Background,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Prep: ${prepState.reminder.title}",
                    fontWeight = FontWeight.Bold,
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
                            color = EmberColors.Ember,
                        )
                        Text("Generating on-device prep checklist…")
                    }
                }
                prepState.error != null -> {
                    Text(text = prepState.error, color = EmberColors.ErrorFg)
                }
                prepState.result != null -> {
                    Text(text = prepState.result.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = EmberColors.EmberDark, fontWeight = FontWeight.Bold)
            }
        },
    )
}
