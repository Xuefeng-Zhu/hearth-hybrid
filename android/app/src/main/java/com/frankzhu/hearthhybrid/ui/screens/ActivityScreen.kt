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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.data.TimelineEvent
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.theme.EmberColors
import kotlin.math.roundToInt

@Composable
fun ActivityScreen(
    state: HearthUiState,
    onUndoCheckpoint: (String) -> Unit,
    onRefresh: () -> Unit,
) {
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
                    Text(text = "Routing Log & Timeline", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (useRemote) "Household telemetry from Sprite" else "Local session stats (connect Sprite to sync)",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.TextMuted,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = EmberColors.TextMuted,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (state.timelineEvents.isEmpty()) {
                item {
                    Surface(
                        color = EmberColors.SurfaceWarm,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmberColors.Border),
                    ) {
                        Text(
                            text = "No timeline checkpoints yet. Synced notes and reminders saved to Sprite appear here with one-tap Undo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmberColors.TextMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                        )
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
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = EmberColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = EmberColors.EmberDark,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.TextMuted,
            )
        }
    }
}

@Composable
private fun TimelineEventCard(
    event: TimelineEvent,
    onUndo: () -> Unit,
) {
    Surface(
        color = EmberColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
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
                )
                Text(
                    text = "${event.entityType} · ${event.createdAt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.TextMuted,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            if (event.undone) {
                Text(
                    text = "Undone",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberColors.TextMuted,
                )
            } else {
                OutlinedButton(
                    onClick = onUndo,
                    border = BorderStroke(1.dp, EmberColors.EmberBorder),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = EmberColors.Ember,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo", color = EmberColors.EmberDark)
                }
            }
        }
    }
}
