package com.frankzhu.hearthhybrid.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.Artifact
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.components.MarkdownText
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme
import kotlinx.coroutines.delay

@Composable
fun ArtifactsScreen(
    state: HearthUiState,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    var expandedArtifactId by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "artifacts_intro") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Saved work",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Plans, lists, and notes saved from your non-private conversations with Ember.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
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
                    Text("Refresh", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        when {
            state.isLoadingArtifacts && state.artifacts.isEmpty() -> {
                item(key = "artifacts_loading") {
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
                                text = "Loading saved artifacts…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }

            state.artifactsError != null && state.artifacts.isEmpty() -> {
                item(key = "artifacts_error") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.dangerBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = state.artifactsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.dangerFg,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            state.artifacts.isEmpty() -> {
                item(key = "artifacts_empty") {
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
                                    "No saved work yet. Tap Save under a non-private Chat reply to keep it here."
                                } else {
                                    "Connect Sprite backend to view saved plans and notes."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            else -> {
                items(
                    items = state.artifacts,
                    key = { it.id.ifBlank { "${it.title}:${it.createdAt}" } },
                ) { artifact ->
                    val itemKey = artifact.id.ifBlank { "${artifact.title}:${artifact.createdAt}" }
                    val isExpanded = expandedArtifactId == itemKey
                    ArtifactCard(
                        artifact = artifact,
                        expanded = isExpanded,
                        onToggleExpand = {
                            expandedArtifactId = if (isExpanded) null else itemKey
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtifactCard(
    artifact: Artifact,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val colors = HearthTheme.colors
    val context = LocalContext.current
    val relTime = remember(artifact.createdAt) { HearthHelpers.formatRelativeTime(artifact.createdAt) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggleExpand),
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) colors.focus else colors.border,
        ),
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            color = colors.badgePrivateBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.badgePrivateBorder),
                        ) {
                            Text(
                                text = artifact.kind.ifBlank { "note" },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.badgePrivateFg,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                            )
                        }
                        if (relTime.isNotBlank()) {
                            Text(
                                text = relTime,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Normal,
                                color = colors.muted,
                            )
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse artifact" else "Expand artifact",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Text(
                    text = artifact.title.ifBlank { "Saved note" },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = if (expanded) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!expanded && artifact.content.isNotBlank()) {
                    Text(
                        text = artifact.content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (expanded) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MarkdownText(
                        text = artifact.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.text,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText(
                                        artifact.title.ifBlank { "Hearth artifact" },
                                        artifact.content,
                                    )
                                )
                                copied = true
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.paper,
                                contentColor = colors.accent,
                            ),
                            border = BorderStroke(1.dp, colors.controlBorder),
                        ) {
                            Icon(
                                imageVector = if (copied) HearthIcons.Check else HearthIcons.Copy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
