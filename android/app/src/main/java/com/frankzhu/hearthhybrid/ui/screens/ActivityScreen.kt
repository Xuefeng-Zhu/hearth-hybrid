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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.data.TimelineEvent
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private enum class TimelineFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    UNDONE("Undone"),
}

@Composable
fun ActivityScreen(
    state: HearthUiState,
    onUndoCheckpoint: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors
    val routing = state.derivedRouting
    var filter by rememberSaveable { mutableStateOf(TimelineFilter.ALL) }

    val filteredEvents = remember(state.timelineEvents, filter) {
        when (filter) {
            TimelineFilter.ALL -> state.timelineEvents
            TimelineFilter.ACTIVE -> state.timelineEvents.filter { !it.undone }
            TimelineFilter.UNDONE -> state.timelineEvents.filter { it.undone }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "timeline_header") {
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
                        text = "Timeline",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                    )
                    Text(
                        text = if (routing.useRemote) {
                            "Checkpointed household changes and hybrid routing telemetry."
                        } else {
                            "Session routing telemetry — connect Sprite to sync checkpoints."
                        },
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

        // Hearth .timeline-today summary card with warm plum-to-paper gradient and Georgia Serif metrics
        item(key = "timeline_today_summary") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                color = colors.paper,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(colors.accentLight, colors.paper),
                            ),
                        )
                        .padding(16.dp),
                ) {
                    Text(
                        text = "HYBRID ROUTING SUMMARY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.accent,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SummaryMetric("Routed", "${routing.totalRequests}", Modifier.weight(1f))
                        SummaryMetric("On device", "${routing.onDeviceCount}", Modifier.weight(1f))
                        SummaryMetric("Redacted", "${routing.redactedCount}", Modifier.weight(1f))
                        SummaryMetric("Cloud", "${routing.cloudDirectCount}", Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Local tokens kept private: ${routing.tokensLocal}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = colors.secondaryText,
                        )
                        Text(
                            text = "Avg ${routing.avgLatencyMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                    }
                }
            }
        }

        // Hearth .timeline-filters pill row
        item(key = "timeline_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimelineFilter.entries.forEach { item ->
                    val count = when (item) {
                        TimelineFilter.ALL -> state.timelineEvents.size
                        TimelineFilter.ACTIVE -> state.timelineEvents.count { !it.undone }
                        TimelineFilter.UNDONE -> state.timelineEvents.count { it.undone }
                    }
                    val selected = filter == item
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { filter = item },
                        color = if (selected) colors.accentLight else colors.paper,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) colors.focus else colors.border,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.selectionText else colors.muted,
                            )
                            Surface(
                                color = if (selected) colors.accentFill else colors.panelMuted,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "$count",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) colors.onSolid else colors.muted,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredEvents.isEmpty()) {
            item(key = "timeline_empty") {
                Surface(
                    color = colors.paper,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EmberMascot(
                            pose = EmberPose.IDLE,
                            modifier = Modifier.size(72.dp),
                            showGlow = false,
                        )
                        Text(
                            text = "Quiet so far",
                            fontFamily = FontFamily.Serif,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.text,
                        )
                        Text(
                            text = "No timeline checkpoints in this view. Synced notes and reminders saved to Sprite appear here with one-tap Undo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(filteredEvents, key = { it.id }) { event ->
                TimelineEventCard(
                    event = event,
                    onUndo = { onUndoCheckpoint(event.id) },
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            fontFamily = FontFamily.Serif,
            fontSize = 25.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.5).sp,
            color = colors.timelineNumber,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TimelineEventCard(
    event: TimelineEvent,
    onUndo: () -> Unit,
) {
    val colors = HearthTheme.colors
    val kindLower = event.entityType.lowercase()
    val (kindBg, kindFg, kindIcon) = when {
        event.undone -> Triple(colors.panelMuted, colors.muted, HearthIcons.Clock)
        "memory" in kindLower || "note" in kindLower ->
            Triple(colors.badgeDeviceBg, colors.badgeDeviceFg, HearthIcons.Book)
        "reminder" in kindLower ->
            Triple(colors.badgeRedactedBg, colors.badgeRedactedFg, HearthIcons.Bell)
        else ->
            Triple(colors.accentLight, colors.accent, HearthIcons.Activity)
    }

    Surface(
        color = if (event.undone) colors.panelMuted else colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                color = kindBg,
                shape = RoundedCornerShape(8.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = kindIcon,
                        contentDescription = null,
                        tint = kindFg,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = event.summary.ifBlank { "${event.action} ${event.entityType}" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (event.undone) colors.muted else colors.text,
                    textDecoration = if (event.undone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = colors.panelMuted,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = event.entityType,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.secondaryText,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = formatReminderTime(event.createdAt),
                        fontSize = 11.sp,
                        color = colors.muted,
                    )
                }
            }

            if (event.undone) {
                Text(
                    text = "Undone",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            } else {
                Button(
                    onClick = onUndo,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentFill,
                        contentColor = colors.onSolid,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
