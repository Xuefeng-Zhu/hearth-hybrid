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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.components.PrivateNoteBadge
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private enum class MemoryFilter {
    ALL,
    PRIVATE,
    SYNCED,
}

@Composable
fun MemoryScreen(
    state: HearthUiState,
    onSaveNote: (key: String, value: String, tagsRaw: String, isPrivate: Boolean, kind: String) -> Unit,
    onDeletePrivateNote: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    var showAddDialog by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(MemoryFilter.ALL) }

    val baseList = remember(state.privateNotes, state.syncedNotes, activeFilter) {
        when (activeFilter) {
            MemoryFilter.ALL -> state.privateNotes + state.syncedNotes
            MemoryFilter.PRIVATE -> state.privateNotes
            MemoryFilter.SYNCED -> state.syncedNotes
        }
    }

    val filteredNotes = remember(baseList, searchQuery) {
        HearthHelpers.filterByQuery(baseList, searchQuery) { note ->
            listOf(note.key, note.value, HearthHelpers.memoryKindLabel(note.kind)) + note.tags
        }
    }

    val groupedNotes = remember(filteredNotes) {
        HearthHelpers.groupMemoryByKind(filteredNotes) { it.kind }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "memory_intro") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "What Hearth knows about you",
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                )
                Text(
                    text = "Review the details Ember can use in conversation. Sensitive notes marked Private never leave this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        color = colors.fieldSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.fieldEdge),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = HearthIcons.Search,
                                contentDescription = null,
                                tint = colors.muted,
                                modifier = Modifier.size(16.dp),
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search saved notes…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.muted,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.text),
                                    cursorBrush = SolidColor(colors.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = HearthIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.muted,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { searchQuery = "" },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showAddDialog = true },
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Save note", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MemoryScopeTab(
                        icon = HearthIcons.Book,
                        title = "All",
                        subtitle = "${state.allContextNotes.size} notes",
                        selected = activeFilter == MemoryFilter.ALL,
                        onClick = { activeFilter = MemoryFilter.ALL },
                        modifier = Modifier.weight(1f),
                    )
                    MemoryScopeTab(
                        icon = HearthIcons.Shield,
                        title = "Private",
                        subtitle = "${state.privateNotes.size} local",
                        selected = activeFilter == MemoryFilter.PRIVATE,
                        onClick = { activeFilter = MemoryFilter.PRIVATE },
                        modifier = Modifier.weight(1f),
                    )
                    MemoryScopeTab(
                        icon = HearthIcons.Route,
                        title = "Synced",
                        subtitle = "${state.syncedNotes.size} shared",
                        selected = activeFilter == MemoryFilter.SYNCED,
                        onClick = { activeFilter = MemoryFilter.SYNCED },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "Local · ${filteredNotes.size} hit${if (filteredNotes.size == 1) "" else "s"}"
                        } else {
                            "${filteredNotes.size} note${if (filteredNotes.size == 1) "" else "s"} across ${groupedNotes.size} kind${if (groupedNotes.size == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.paper,
                            contentColor = colors.accent,
                        ),
                        border = BorderStroke(1.dp, colors.controlBorder),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (state.spriteError != null) {
            item(key = "memory_sprite_error") {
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

        if (groupedNotes.isEmpty()) {
            item(key = "memory_empty") {
                EmptyNoteHint(
                    text = if (searchQuery.isNotBlank()) {
                        "No notes match “$searchQuery”."
                    } else {
                        "No notes in this view yet. Tap Save note to store door codes, medical info, or shared household facts."
                    },
                    showMascot = true,
                )
            }
        } else {
            groupedNotes.forEach { group ->
                item(key = "memory_group_${group.kind}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text,
                        )
                        Surface(
                            color = colors.panelMuted,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = "${group.items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                items(
                    items = group.items,
                    key = { "${if (it.isPrivate) "priv" else "sync"}:${group.kind}:${it.key}" },
                ) { note ->
                    MemoryNoteCard(
                        note = note,
                        onDelete = if (note.isPrivate) {
                            { onDeletePrivateNote(note.key) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemoryDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { key, value, tags, isPrivate, kind ->
                onSaveNote(key, value, tags, isPrivate, kind)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun MemoryScopeTab(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = if (selected) colors.navActive else colors.paper,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.focus else colors.controlBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.selectionText else colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) colors.selectionText else colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MemoryNoteCard(
    note: MemoryNote,
    onDelete: (() -> Unit)?,
) {
    val colors = HearthTheme.colors
    val kindLabel = remember(note.kind) { HearthHelpers.memoryKindLabel(note.kind) }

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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(28.dp),
                            color = colors.accentLight,
                            shape = RoundedCornerShape(7.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (note.isPrivate) HearthIcons.Shield else HearthIcons.Book,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Text(
                            text = note.key,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = colors.panelMuted,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = kindLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondaryText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (note.isPrivate) {
                            PrivateNoteBadge()
                        }
                    }
                }

                Text(
                    text = note.value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.text,
                )

                if (note.tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        note.tags.take(4).forEach { tag ->
                            Surface(
                                color = colors.panelMuted,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (onDelete != null) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Encrypted in Android KeyStore",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = colors.muted,
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDelete),
                        color = colors.paper,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                    ) {
                        Text(
                            text = "Forget",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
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
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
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
    onConfirm: (key: String, value: String, tagsRaw: String, isPrivate: Boolean, kind: String) -> Unit,
) {
    val colors = HearthTheme.colors
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("note") }
    var kindMenuExpanded by remember { mutableStateOf(false) }
    var isPrivate by remember { mutableStateOf(true) }

    val selectedKindLabel = HearthHelpers.memoryKindLabel(kind)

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
                text = "New Household Note",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Kind", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { kindMenuExpanded = true },
                        color = colors.fieldSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (kindMenuExpanded) colors.focus else colors.fieldEdge,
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
                                    imageVector = HearthIcons.Book,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = selectedKindLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.text,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Select note kind",
                                tint = colors.muted,
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = kindMenuExpanded,
                        onDismissRequest = { kindMenuExpanded = false },
                        containerColor = colors.paper,
                    ) {
                        HearthHelpers.MEMORY_KIND_ORDER.forEach { optionKind ->
                            val optionLabel = HearthHelpers.memoryKindLabel(optionKind)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = optionLabel,
                                        color = if (kind == optionKind) colors.selectionText else colors.text,
                                        fontWeight = if (kind == optionKind) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    kind = optionKind
                                    kindMenuExpanded = false
                                },
                            )
                        }
                    }
                }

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
                Spacer(modifier = Modifier.height(2.dp))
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
                onClick = { onConfirm(key, value, tags, isPrivate, kind) },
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
