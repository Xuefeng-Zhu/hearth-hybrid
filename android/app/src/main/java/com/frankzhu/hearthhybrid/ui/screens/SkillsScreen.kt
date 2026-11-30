package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.Skill
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

@Composable
fun SkillsScreen(
    state: HearthUiState,
    onRunSkill: (prompt: String) -> Unit,
    onCreateSkill: (title: String, description: String, prompt: String) -> Unit = { _, _, _ -> },
    onUpdateSkill: (id: String, title: String, description: String, prompt: String) -> Unit = { _, _, _, _ -> },
    onDeleteSkill: (id: String) -> Unit = {},
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showNewDialog by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<Skill?>(null) }

    val filteredSkills = remember(state.skills, searchQuery) {
        HearthHelpers.filterByQuery(state.skills, searchQuery) { skill ->
            listOf(skill.title, skill.description, skill.prompt, skill.name)
        }
    }

    val searchFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.focus,
        unfocusedBorderColor = colors.fieldEdge,
        cursorColor = colors.accent,
        focusedContainerColor = colors.fieldSurface,
        unfocusedContainerColor = colors.fieldSurface,
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "skills_intro") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Reusable playbooks",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Start a household routine in Chat, or create custom playbooks. High-sensitivity playbooks stay on device or redact personal details before cloud calls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { showNewDialog = true },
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("New skill", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelLarge)
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search skills…", color = colors.muted) },
                    leadingIcon = {
                        Icon(
                            imageVector = HearthIcons.Search,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = HearthIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.muted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = searchFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        when {
            state.isLoadingSkills && state.skills.isEmpty() -> {
                item(key = "skills_loading") {
                    Surface(
                        color = colors.paper,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                text = "Loading household playbooks…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }

            state.skillsError != null && state.skills.isEmpty() -> {
                item(key = "skills_error") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.dangerBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = state.skillsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.dangerFg,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            state.skills.isEmpty() -> {
                item(key = "skills_empty") {
                    Surface(
                        color = colors.paper,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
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
                                text = if (state.isOnline) {
                                    "No household playbooks yet. Tap New skill to create one."
                                } else {
                                    "Connect Sprite backend to browse reusable household playbooks."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            filteredSkills.isEmpty() -> {
                item(key = "skills_no_matches") {
                    Surface(
                        color = colors.paper,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No skills match “$searchQuery”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        )
                    }
                }
            }

            else -> {
                items(filteredSkills, key = { it.id }) { skill ->
                    val tryPrompt = skill.prompt.ifBlank {
                        skill.markdown.ifBlank { skill.title }
                    }
                    SkillCard(
                        skill = skill,
                        onTryIt = { onRunSkill(tryPrompt) },
                        onEdit = if (!skill.builtin) {
                            { editingSkill = skill }
                        } else {
                            null
                        },
                        onDelete = if (!skill.builtin) {
                            { onDeleteSkill(skill.id) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    if (showNewDialog) {
        SkillEditorDialog(
            dialogTitle = "New skill",
            confirmLabel = "Create",
            initialTitle = "",
            initialDescription = "",
            initialPrompt = "",
            onDismiss = { showNewDialog = false },
            onConfirm = { title, description, prompt ->
                onCreateSkill(title, description, prompt)
                showNewDialog = false
            },
        )
    }

    editingSkill?.let { target ->
        SkillEditorDialog(
            dialogTitle = "Edit skill",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialDescription = target.description,
            initialPrompt = target.prompt.ifBlank { target.markdown },
            onDismiss = { editingSkill = null },
            onConfirm = { title, description, prompt ->
                onUpdateSkill(target.id, title, description, prompt)
                editingSkill = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillCard(
    skill: Skill,
    onTryIt: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = HearthTheme.colors
    val isHighSensitivity = skill.sensitivity.equals("high", ignoreCase = true)
    val sensLabel = if (isHighSensitivity) "Private / Redacted" else "Smart hybrid"
    val sensBg = if (isHighSensitivity) colors.badgePrivateBg else colors.badgeCloudBg
    val sensFg = if (isHighSensitivity) colors.badgePrivateFg else colors.badgeCloudFg
    val sensBorder = if (isHighSensitivity) colors.badgePrivateBorder else colors.badgeCloudBorder

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        color = colors.accentLight,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.forName(skill.icon),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!skill.builtin) {
                            Surface(
                                color = colors.accentLight,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.secondaryButtonBorder),
                            ) {
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.actionText,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Surface(
                            color = sensBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, sensBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isHighSensitivity) HearthIcons.Shield else HearthIcons.Route,
                                    contentDescription = null,
                                    tint = sensFg,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = sensLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = sensFg,
                                )
                            }
                        }

                        skill.tools.forEach { toolName ->
                            val (toolLabel, toolIcon) = when (toolName) {
                                "web_search" -> "Web search" to HearthIcons.Globe
                                "draft_email" -> "Email draft" to HearthIcons.Mail
                                else -> toolName to HearthIcons.Sparkle
                            }
                            Surface(
                                color = colors.badgeOfflineBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.badgeOfflineBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = toolIcon,
                                        contentDescription = null,
                                        tint = colors.badgeOfflineFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = toolLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.badgeOfflineFg,
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = skill.title.ifBlank { skill.id.ifBlank { "Playbook" } },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )

                if (skill.description.isNotBlank()) {
                    Text(
                        text = skill.description,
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
                if (onEdit != null || onDelete != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onEdit != null) {
                            TextButton(
                                onClick = onEdit,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent,
                                )
                            }
                        }
                        if (onDelete != null) {
                            TextButton(
                                onClick = onDelete,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Delete",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.dangerFg,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Sensitivity: ${skill.sensitivity}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = colors.muted,
                    )
                }

                Button(
                    onClick = onTryIt,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentFill,
                        contentColor = colors.onSolid,
                    ),
                ) {
                    Icon(
                        imageVector = HearthIcons.Play,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Try it", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun SkillEditorDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialTitle: String,
    initialDescription: String,
    initialPrompt: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String, prompt: String) -> Unit,
) {
    val colors = HearthTheme.colors
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }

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
                text = dialogTitle,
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
                    placeholder = { Text("e.g. Weekend outing planner", color = colors.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Short summary of what this skill does…", color = colors.muted) },
                    minLines = 2,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt") },
                    placeholder = { Text("Instructions prefilled into Chat…", color = colors.muted) },
                    minLines = 3,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), description.trim(), prompt.trim()) },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
    )
}
