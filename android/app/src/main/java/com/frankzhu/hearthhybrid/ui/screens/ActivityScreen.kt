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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.data.TimelineEvent
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme
import kotlin.math.roundToInt

@Composable
fun ActivityScreen(
    state: HearthUiState,
    onUndoCheckpoint: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors

    // Prefer Sprite aggregated stats when available; fall back to local session telemetry when offline.
    val useRemote = state.routeStats.totalRequests > 0
    val totalRequests = if (useRemote) state.routeStats.totalRequests else state.localSessionResults.size
    val onDeviceCount = if (useRemote) {
        (state.routeStats.byActualSide["on_device"] ?: 0) +
            (state.routeStats.byActualSide["offline_fallback"] ?: 0)
    } else {
        state.localSessionResults.count {
            it.actualSide == ActualSide.ON_DEVICE || it.actualSide == ActualSide.OFFLINE_FALLBACK
        }
    }
    val cloudCount = if (useRemote) {
        (state.routeStats.byActualSide["cloud"] ?: 0) +
            (state.routeStats.byActualSide["redacted_cloud"] ?: 0)
    } else {
        state.localSessionResults.count {
            it.actualSide == ActualSide.CLOUD || it.actualSide == ActualSide.REDACTED_CLOUD
        }
    }
    val redactedCount = if (useRemote) {
        state.routeStats.byActualSide["redacted_cloud"] ?: 0
    } else {
        state.localSessionResults.count { it.actualSide == ActualSide.REDACTED_CLOUD }
    }
    val tokensLocal = if (useRemote) {
        state.routeStats.tokensKeptLocal
    } else {
        state.localSessionResults.sumOf { it.tokensLocal }
    }
    val avgLatencyMs = if (useRemote) {
        state.routeStats.avgLatencyMs.roundToInt()
    } else if (state.localSessionResults.isNotEmpty()) {
        state.localSessionResults.map { it.latencyMs }.average().roundToInt()
    } else {
        0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Timeline & Routing Log",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                    )
                    Text(
                        text = if (useRemote) {
                            "Checkpointed writes on Sprite and visible hybrid routing telemetry."
                        } else {
                            "Local session routing telemetry — connect Sprite to sync checkpoints."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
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
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        item {
            Text(
                text = "Routing Log",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCard("Total routed", "$totalRequests", Modifier.weight(1f))
                StatCard("On device", "$onDeviceCount", Modifier.weight(1f))
                StatCard("Cloud", "$cloudCount", Modifier.weight(1f))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCard("Redacted→Cloud", "$redactedCount", Modifier.weight(1f))
                StatCard("Tokens local", "$tokensLocal", Modifier.weight(1f))
                StatCard("Avg latency", "${avgLatencyMs}ms", Modifier.weight(1f))
            }
        }

        item {
            Text(
                text = "Timeline Checkpoints (${state.timelineEvents.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (state.timelineEvents.isEmpty()) {
            item {
                Surface(
                    color = colors.paper,
                    shape = RoundedCornerShape(12.dp),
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
                            text = "No timeline checkpoints yet. Synced notes and reminders saved to Sprite appear here with one-tap Undo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(state.timelineEvents, key = { it.id }) { event ->
                TimelineEventCard(
                    event = event,
                    onUndo = { onUndoCheckpoint(event.id) },
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    Surface(
        modifier = modifier,
        color = colors.paper,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 2,
            )
            Text(
                text = value,
                fontFamily = FontFamily.Serif,
                fontSize = 24.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.5).sp,
                color = colors.timelineNumber,
            )
        }
    }
}

@Composable
private fun TimelineEventCard(
    event: TimelineEvent,
    onUndo: () -> Unit,
) {
    val colors = HearthTheme.colors
    Surface(
        color = colors.paper,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = event.summary.ifBlank { "${event.action} ${event.entityType}" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.text,
                )
                Text(
                    text = "${event.entityType} · ${event.createdAt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            if (event.undone) {
                Text(
                    text = "Undone",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
            } else {
                OutlinedButton(
                    onClick = onUndo,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.accentLight,
                        contentColor = colors.actionText,
                    ),
                    border = BorderStroke(1.dp, colors.secondaryButtonBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo", color = colors.actionText)
                }
            }
        }
    }
}
