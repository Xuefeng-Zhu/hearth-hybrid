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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.PrivateNoteBadge
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

@Composable
fun MemoryScreen(
    state: HearthUiState,
    onSaveNote: (key: String, value: String, tagsRaw: String, isPrivate: Boolean) -> Unit,
    onDeletePrivateNote: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Memory",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                )
                Text(
                    text = "Keep household facts synced across devices, or mark sensitive notes private so they never leave this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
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
                        Text("Save note", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.accentLight,
                            contentColor = colors.actionText,
                        ),
                        border = BorderStroke(1.dp, colors.secondaryButtonBorder),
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
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.dangerBg,
                    shape = RoundedCornerShape(12.dp),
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

        item {
            Text(
                text = "Private · On Device Only (${state.privateNotes.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.badgePrivateFg,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (state.privateNotes.isEmpty()) {
            item {
                EmptyNoteHint(
                    text = "No private notes yet. Tap Save note to store door codes, medical info, or private facts locally.",
                    showMascot = state.syncedNotes.isEmpty(),
                )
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
                color = colors.text,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (state.syncedNotes.isEmpty()) {
            item {
                EmptyNoteHint(
                    text = "No synced household notes yet. Shared notes (like Wi-Fi guest info or meal preferences) sync across Web, iOS, and Android.",
                    showMascot = false,
                )
            }
        } else {
            items(state.syncedNotes, key = { "sync:${it.key}" }) { note ->
                MemoryNoteCard(note = note, onDelete = null)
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
    val colors = HearthTheme.colors
    Surface(
        color = colors.paper,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = note.key,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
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
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                text = note.value,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryText,
            )
            if (note.tags.isNotEmpty()) {
                Text(
                    text = note.tags.joinToString(" · ") { "#$it" },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun EmptyNoteHint(
    text: String,
    showMascot: Boolean,
) {
    val colors = HearthTheme.colors
    Surface(
        color = colors.paper,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showMascot) {
                EmberMascot(
                    pose = EmberPose.IDLE,
                    modifier = Modifier.size(56.dp),
                    showGlow = false,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                textAlign = if (showMascot) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (key: String, value: String, tagsRaw: String, isPrivate: Boolean) -> Unit,
) {
    val colors = HearthTheme.colors
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(true) }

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
        title = {
            Text(
                text = "New Household Note",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Key") },
                    placeholder = { Text("e.g. wifi_guest", color = colors.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Note") },
                    placeholder = { Text("Household fact or note…", color = colors.muted) },
                    minLines = 2,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Private (device only)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text,
                        )
                        Text(
                            text = if (isPrivate) {
                                "Encrypted locally, never sent to Sprite"
                            } else {
                                "Synced across your household devices"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onSolid,
                            checkedTrackColor = colors.accentFill,
                            checkedBorderColor = colors.accentFill,
                            uncheckedThumbColor = colors.onSolid,
                            uncheckedTrackColor = colors.controlBorder,
                            uncheckedBorderColor = colors.controlBorder,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(key, value, tags, isPrivate) },
                enabled = key.isNotBlank() && value.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Text("Save note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
    )
}
