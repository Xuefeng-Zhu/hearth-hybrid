package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.PrivateNoteBadge
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

@Composable
fun MemoryScreen(
    state: HearthUiState,
    onSaveNote: (key: String, value: String, tagsRaw: String, isPrivate: Boolean) -> Unit,
    onDeletePrivateNote: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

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
                    Text(text = "Household Memory", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Private notes stay encrypted on device; shared notes sync via Sprite",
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
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add note",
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
            item {
                Text(
                    text = "Private (On Device Only · ${state.privateNotes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.BadgePrivateFg,
                )
            }
            if (state.privateNotes.isEmpty()) {
                item {
                    EmptyNoteHint("No private notes yet. Tap + to store door codes, medical info, or private facts locally.")
                }
            } else {
                items(state.privateNotes, key = { "priv:${it.key}" }) { note ->
                    MemoryNoteCard(
                        note = note,
                        onDelete = { onDeletePrivateNote(note.key) },
                    )
                }
            }

            item {
                Text(
                    text = "Synced via Sprite (${state.syncedNotes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.EmberDark,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (state.syncedNotes.isEmpty()) {
                item {
                    EmptyNoteHint("No synced household notes yet. Shared notes (like Wi-Fi guest info or meal preferences) sync across Web, iOS, and Android.")
                }
            } else {
                items(state.syncedNotes, key = { "sync:${it.key}" }) { note ->
                    MemoryNoteCard(note = note, onDelete = null)
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemoryDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { key, value, tags, isPrivate ->
                onSaveNote(key, value, tags, isPrivate)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun MemoryNoteCard(
    note: MemoryNote,
    onDelete: (() -> Unit)?,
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
                    text = note.key,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (note.isPrivate) {
                    PrivateNoteBadge()
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete private note",
                            tint = EmberColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                text = note.value,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (note.tags.isNotEmpty()) {
                Text(
                    text = note.tags.joinToString(" · ") { "#$it" },
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.TextMuted,
                )
            }
        }
    }
}

@Composable
private fun EmptyNoteHint(text: String) {
    Surface(
        color = EmberColors.SurfaceWarm,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = EmberColors.TextMuted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        )
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (key: String, value: String, tagsRaw: String, isPrivate: Boolean) -> Unit,
) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Background,
        title = { Text("New Household Note", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Title / Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Details") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private (on-device only)", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = if (isPrivate) "Encrypted locally, never sent to Sprite" else "Synced across your household devices",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.TextMuted,
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmberColors.BadgePrivateFg,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(key, value, tags, isPrivate) },
                enabled = key.isNotBlank() && value.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmberColors.Ember),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.TextMuted)
            }
        },
    )
}
