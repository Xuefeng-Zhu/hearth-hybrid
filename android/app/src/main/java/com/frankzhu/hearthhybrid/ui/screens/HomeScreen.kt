package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.FeedSection
import com.frankzhu.hearthhybrid.data.Goal
import com.frankzhu.hearthhybrid.data.InboxMessageSummary
import com.frankzhu.hearthhybrid.data.WebSearchItem
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: HearthUiState,
    onOpenChat: (prefillPrompt: String?) -> Unit,
    onOpenInbox: (messageId: String?) -> Unit = {},
    onAskAboutInboxMessage: (InboxMessageSummary) -> Unit = {},
    onOpenReminders: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenTimeline: () -> Unit,
    onDownloadNano: () -> Unit,
    onRefreshNano: () -> Unit,
    onRefreshData: () -> Unit,
    onRefreshWeather: () -> Unit = onRefreshData,
    onRefreshInbox: () -> Unit = onRefreshData,
    onAddGoal: (title: String, targetDate: String?) -> Unit = { _, _ -> },
    onIncrementGoal: (Goal) -> Unit = {},
    onToggleGoalDone: (Goal) -> Unit = {},
    onDeleteGoal: (String) -> Unit = {},
    onRefreshGoals: () -> Unit = onRefreshData,
    onRefreshFeed: () -> Unit = onRefreshData,
) {
    val colors = HearthTheme.colors
    val uriHandler = LocalUriHandler.current
    var showAddGoalDialog by remember { mutableStateOf(false) }
    val todayHeading = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    }
    val isNightQuietHours = remember {
        val hour = LocalTime.now().hour
        hour >= 22 || hour < 7
    }
    val allNotes = state.allContextNotes
    val routing = state.derivedRouting
    val now = Instant.now()
    val upcomingReminders = state.reminders.filter { reminder ->
        reminder.status == "scheduled" &&
            runCatching { Instant.parse(reminder.dueAt) }.getOrNull()?.isAfter(now) == true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Large Georgia/Serif date heading matching Hearth Home ("Friday, November 27")
        item(key = "home_date_heading") {
            Text(
                text = todayHeading,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                letterSpacing = (-1.0).sp,
                color = colors.text,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        // 1. Today card (next reminders + quiet-hours style row when none or during quiet hours)
        item(key = "card_today") {
            HearthHomeCard(
                icon = HearthIcons.Bell,
                title = "Today",
                primaryFooterLabel = "Open Reminders",
                onPrimaryFooterClick = onOpenReminders,
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("Summarize today's reminders and help me plan ahead.")
                },
                onRefreshClick = onRefreshData,
            ) {
                if (upcomingReminders.isEmpty() || isNightQuietHours) {
                    Surface(
                        color = colors.accentLight,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = HearthIcons.Moon,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (isNightQuietHours) "Quiet hours active" else "Quiet hours · All clear",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.text,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (isNightQuietHours) "Until 7:00 AM" else "No alerts due",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Normal,
                                color = colors.secondaryText,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Text(
                    text = "Next reminders",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (upcomingReminders.isEmpty()) {
                    Text(
                        text = "No upcoming reminders scheduled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        upcomingReminders.take(4).forEach { reminder ->
                            val repeatLabel = HearthHelpers.formatRepeatLabel(reminder.repeat)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenReminders)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = formatReminderTime(reminder.dueAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.muted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                Text(
                                    text = reminder.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (repeatLabel.isNotBlank()) {
                                    Text(
                                        text = repeatLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Weather card (default Redmond 47.68,-122.15, WMO text from HearthHelpers)
        item(key = "card_weather") {
            val weather = state.weather
            val current = weather?.current
            val iconName = HearthHelpers.wmoCodeToIconName(current?.weatherCode)
            val weatherIcon = HearthIcons.forName(iconName)

            HearthHomeCard(
                icon = weatherIcon,
                title = "Weather",
                primaryFooterLabel = "Refresh forecast",
                onPrimaryFooterClick = onRefreshWeather,
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("What should we wear and plan around today's weather?")
                },
                onRefreshClick = onRefreshWeather,
            ) {
                when {
                    !state.isOnline && weather == null -> {
                        Text(
                            text = "Connect Sprite backend to load local weather.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.isLoadingWeather && weather == null -> {
                        Text(
                            text = "Checking local forecast…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.weatherError != null && weather == null -> {
                        Text(
                            text = state.weatherError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    current != null && weather != null -> {
                        Text(
                            text = state.weatherLocationLabel.ifBlank { HearthHelpers.DEFAULT_WEATHER_LABEL },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val tempText = current.temperature?.let { "${it.roundToInt()}${weather.tempUnit}" } ?: "—"
                        val condText = HearthHelpers.wmoCodeToText(current.weatherCode)
                        val windText = current.windSpeed?.let { "Wind ${it.roundToInt()} ${weather.windUnit}" }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = tempText,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 32.sp,
                                    lineHeight = 34.sp,
                                    letterSpacing = (-0.8).sp,
                                    color = colors.text,
                                )
                                Text(
                                    text = condText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryText,
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = weatherIcon,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = condText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.text,
                                    )
                                }
                                if (!windText.isNullOrBlank()) {
                                    Text(
                                        text = windText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Normal,
                                        color = colors.muted,
                                    )
                                }
                            }
                        }

                        val forecastDays = weather.daily.take(3)
                        if (forecastDays.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            forecastDays.forEachIndexed { idx, day ->
                                if (idx > 0) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                                }
                                val dayLabel = formatForecastDayLabel(day.date, idx)
                                val dayCond = HearthHelpers.wmoCodeToText(day.weatherCode)
                                val hiLo = if (day.tempMax != null && day.tempMin != null) {
                                    "${day.tempMax.roundToInt()}° / ${day.tempMin.roundToInt()}°"
                                } else {
                                    ""
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = dayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.muted,
                                        modifier = Modifier.width(56.dp),
                                    )
                                    Text(
                                        text = dayCond,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (hiLo.isNotBlank()) {
                                        Text(
                                            text = hiLo,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.text,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Weather forecast unavailable right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                }
            }
        }

        // 3. Inbox card (latest 3)
        if (state.showEmail) {
        item(key = "card_inbox") {
            HearthHomeCard(
                icon = HearthIcons.Inbox,
                title = "Inbox",
                primaryFooterLabel = "Open Inbox",
                onPrimaryFooterClick = { onOpenInbox(null) },
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    val latest = state.inboxMessages.firstOrNull()
                    if (latest != null) {
                        onAskAboutInboxMessage(latest)
                    } else {
                        onOpenInbox(null)
                    }
                },
                onRefreshClick = onRefreshInbox,
            ) {
                when {
                    !state.isOnline && state.inboxMessages.isEmpty() -> {
                        Text(
                            text = "Connect Sprite backend to check household mail.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.inboxDisabled -> {
                        Text(
                            text = "Email is turned off on this server",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.isLoadingInbox && state.inboxMessages.isEmpty() -> {
                        Text(
                            text = "Checking household inbox…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.inboxError != null && state.inboxMessages.isEmpty() -> {
                        Text(
                            text = state.inboxError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.inboxMessages.isEmpty() -> {
                        Text(
                            text = "Inbox is calm — no messages yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    else -> {
                        HearthMetricRow(
                            value = "${state.inboxMessages.size}",
                            unit = if (state.inboxMessages.size == 1) "message" else "messages",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            state.inboxMessages.take(3).forEach { msg ->
                                val sender = formatSenderName(msg.from)
                                val subj = msg.subject.ifBlank { "(No subject)" }
                                val rel = HearthHelpers.formatRelativeTime(msg.timestamp).ifBlank { "Mail" }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onOpenInbox(msg.id) }
                                        .padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = rel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Normal,
                                        color = colors.muted,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                    Text(
                                        text = "$sender: $subj",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.text,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 4. Memory card (count + latest notes)
        item(key = "card_memory") {
            HearthHomeCard(
                icon = HearthIcons.Book,
                title = "Memory",
                primaryFooterLabel = "Open Memory",
                onPrimaryFooterClick = onOpenMemory,
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("What household notes do you remember about us?")
                },
                onRefreshClick = onRefreshData,
            ) {
                HearthMetricRow(
                    value = "${allNotes.size}",
                    unit = if (allNotes.size == 1) "saved note" else "saved notes",
                )

                Spacer(modifier = Modifier.height(8.dp))

                HomeDetailRow(
                    label = "Private · On device",
                    value = "${state.privateNotes.size}",
                    dotColor = colors.connectionDot,
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                HomeDetailRow(
                    label = "Synced household",
                    value = if (state.spriteError != null && state.syncedNotes.isEmpty()) {
                        "Offline"
                    } else {
                        "${state.syncedNotes.size}"
                    },
                    dotColor = if (state.spriteError == null) colors.accent else colors.muted,
                )

                if (allNotes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Latest notes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allNotes.take(3).forEach { note ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(5.dp)
                                        .background(
                                            color = if (note.isPrivate) colors.accent else colors.muted,
                                            shape = CircleShape,
                                        ),
                                )
                                Text(
                                    text = "${note.key}: ${note.value}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No notes saved yet. Store private codes on device or sync shared family notes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
            }
        }

        // 5. Routing card (on-device vs cloud vs redacted counts + Nano status)
        item(key = "card_routing") {
            val nanoLabel = when (state.onDeviceStatus) {
                OnDeviceStatus.AVAILABLE -> "Ready on device"
                OnDeviceStatus.DOWNLOADABLE -> "Download available"
                OnDeviceStatus.DOWNLOADING -> state.downloadProgressLabel ?: "Downloading…"
                OnDeviceStatus.UNAVAILABLE -> "Unavailable"
                OnDeviceStatus.UNKNOWN -> "Checking…"
            }
            val nanoDot = when (state.onDeviceStatus) {
                OnDeviceStatus.AVAILABLE -> colors.badgeDeviceFg
                OnDeviceStatus.DOWNLOADING -> colors.badgeCloudFg
                OnDeviceStatus.DOWNLOADABLE, OnDeviceStatus.UNAVAILABLE -> colors.badgeRedactedFg
                OnDeviceStatus.UNKNOWN -> colors.muted
            }

            HearthHomeCard(
                icon = HearthIcons.Route,
                title = "Routing",
                primaryFooterLabel = "Open Activity",
                onPrimaryFooterClick = onOpenTimeline,
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("Explain how my private notes and complex requests are routed.")
                },
                onRefreshClick = {
                    onRefreshNano()
                    onRefreshData()
                },
            ) {
                HearthMetricRow(
                    value = "${routing.totalRequests}",
                    unit = if (routing.totalRequests == 1) "routed turn" else "routed turns",
                )

                Spacer(modifier = Modifier.height(8.dp))

                HomeDetailRow(
                    label = "On device",
                    value = "${routing.onDeviceCount}",
                    dotColor = colors.badgeDeviceFg,
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                HomeDetailRow(
                    label = "Redacted → Cloud",
                    value = "${routing.redactedCount}",
                    dotColor = colors.badgeRedactedFg,
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                HomeDetailRow(
                    label = "Cloud",
                    value = "${routing.cloudDirectCount}",
                    dotColor = colors.badgeCloudFg,
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (state.onDeviceStatus == OnDeviceStatus.DOWNLOADABLE) {
                                onDownloadNano()
                            } else {
                                onRefreshNano()
                            }
                        }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Gemini Nano",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(nanoDot, CircleShape),
                        )
                        Text(
                            text = nanoLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = nanoDot,
                        )
                    }
                }
            }
        }

        // 6. Ask Ember shortcut card that opens Chat
        item(key = "card_ask_ember") {
            HearthHomeCard(
                icon = HearthIcons.Sparkle,
                title = "Ask Ember",
                primaryFooterLabel = "Open Chat",
                onPrimaryFooterClick = { onOpenChat(null) },
                secondaryFooterLabel = "Ask about today",
                onSecondaryFooterClick = {
                    onOpenChat("Give me a quick morning brief for our household today.")
                },
                onCardClick = { onOpenChat(null) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EmberMascot(
                        pose = EmberPose.IDLE,
                        modifier = Modifier.size(50.dp),
                        showGlow = true,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Start a conversation in Main",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        Text(
                            text = "Private notes stay on your phone; complex private plans are redacted locally before reaching cloud Gemini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onOpenChat(null) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentFill,
                            contentColor = colors.onSolid,
                        ),
                    ) {
                        Icon(
                            imageVector = HearthIcons.Message,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open Chat",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onOpenChat("Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.")
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.accentLight,
                            contentColor = colors.actionText,
                        ),
                        border = BorderStroke(1.dp, colors.secondaryButtonBorder),
                    ) {
                        Icon(
                            imageVector = HearthIcons.Shield,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Private note",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // 7. Goals card (progress bars, add goal, +10%, done)
        item(key = "card_goals") {
            HearthHomeCard(
                icon = HearthIcons.Check,
                title = "Goals",
                primaryFooterLabel = "Add goal",
                onPrimaryFooterClick = { showAddGoalDialog = true },
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("Help me break down our household goals into small weekly steps.")
                },
                onRefreshClick = onRefreshGoals,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HearthMetricRow(
                        value = "${state.goals.size}",
                        unit = if (state.goals.size == 1) "goal" else "goals",
                    )
                    Button(
                        onClick = { showAddGoalDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentFill,
                            contentColor = colors.onSolid,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add goal", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                when {
                    state.isLoadingGoals && state.goals.isEmpty() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                text = "Loading household goals…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }
                    }

                    state.goals.isEmpty() -> {
                        Text(
                            text = "No goals yet. Tap Add goal to track family milestones.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.goals.forEachIndexed { index, goal ->
                                if (index > 0) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                                }
                                GoalItemRow(
                                    goal = goal,
                                    onIncrement = { onIncrementGoal(goal) },
                                    onToggleDone = { onToggleGoalDone(goal) },
                                    onDelete = { onDeleteGoal(goal.id) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Feed card (sections with link rows opening browser, refresh)
        item(key = "card_feed") {
            HearthHomeCard(
                icon = HearthIcons.Globe,
                title = "Feed",
                primaryFooterLabel = "Refresh",
                onPrimaryFooterClick = onRefreshFeed,
                secondaryFooterLabel = "Ask about this",
                onSecondaryFooterClick = {
                    onOpenChat("Summarize the latest highlights from my household feed.")
                },
                onRefreshClick = onRefreshFeed,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.feedTopics.joinToString(" · ").ifBlank { "Curated topics" },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onRefreshFeed,
                        enabled = !state.isLoadingFeed,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.paper,
                            contentColor = colors.accent,
                        ),
                        border = BorderStroke(1.dp, colors.controlBorder),
                    ) {
                        if (state.isLoadingFeed) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = colors.accent,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                when {
                    !state.isOnline && state.feedSections.isEmpty() -> {
                        Text(
                            text = "Connect Sprite backend to load your topic feed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.isLoadingFeed && state.feedSections.isEmpty() -> {
                        Text(
                            text = "Loading topic feed…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    state.feedSections.isEmpty() -> {
                        Text(
                            text = "No feed stories available right now. Tap Refresh to check again.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            state.feedSections.forEachIndexed { idx, section ->
                                if (idx > 0) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                                }
                                FeedSectionBlock(
                                    section = section,
                                    onOpenUrl = { url ->
                                        if (HearthHelpers.isSafeHttpsUrl(url)) {
                                            runCatching { uriHandler.openUri(url) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGoalDialog) {
        AddGoalDialog(
            onDismiss = { showAddGoalDialog = false },
            onConfirm = { title, targetDate ->
                onAddGoal(title, targetDate)
                showAddGoalDialog = false
            },
        )
    }
}

@Composable
private fun GoalItemRow(
    goal: Goal,
    onIncrement: () -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = HearthTheme.colors
    val clampedProgress = goal.progress.coerceIn(0, 100)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = goal.title.ifBlank { "Untitled goal" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (goal.done) colors.muted else colors.text,
                    textDecoration = if (goal.done) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!goal.targetDate.isNullOrBlank()) {
                    Text(
                        text = "Target: ${goal.targetDate}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = colors.muted,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$clampedProgress%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (goal.done) colors.badgeDeviceFg else colors.accent,
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = HearthIcons.Close,
                    contentDescription = "Delete goal",
                    tint = colors.muted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        LinearProgressIndicator(
            progress = { clampedProgress / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = if (goal.done) colors.badgeDeviceFg else colors.accentFill,
            trackColor = colors.panelMuted,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onIncrement,
                enabled = !goal.done && clampedProgress < 100,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.paper,
                    contentColor = colors.accent,
                ),
                border = BorderStroke(1.dp, colors.controlBorder),
            ) {
                Text("+10%", style = MaterialTheme.typography.labelSmall)
            }

            OutlinedButton(
                onClick = onToggleDone,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (goal.done) colors.badgeDeviceBg else colors.paper,
                    contentColor = if (goal.done) colors.badgeDeviceFg else colors.text,
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (goal.done) colors.badgeDeviceBorder else colors.controlBorder,
                ),
            ) {
                Icon(
                    imageVector = HearthIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (goal.done) "Done" else "Mark done",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun FeedSectionBlock(
    section: FeedSection,
    onOpenUrl: (String) -> Unit,
) {
    val colors = HearthTheme.colors
    val safeResults: List<WebSearchItem> = remember(section.results) {
        section.results.filter { HearthHelpers.isSafeHttpsUrl(it.url) }.take(4)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = section.topic.ifBlank { "Highlights" },
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!section.provider.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = section.provider,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = colors.muted,
                )
            }
        }

        when {
            !section.error.isNullOrBlank() && safeResults.isEmpty() -> {
                Text(
                    text = section.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }

            safeResults.isEmpty() -> {
                Text(
                    text = "No links found for this section.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    safeResults.forEach { item ->
                        val cleanUrl = item.url.trim()
                        val host = remember(cleanUrl) { HearthHelpers.extractHostLabel(cleanUrl) }
                        val title = item.title.ifBlank { host.ifBlank { cleanUrl } }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onOpenUrl(cleanUrl) },
                            color = colors.panelMuted,
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.text,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (host.isNotBlank()) {
                                        Text(
                                            text = host,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Normal,
                                            color = colors.muted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = HearthIcons.External,
                                    contentDescription = "Open in browser",
                                    tint = colors.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddGoalDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, targetDate: String?) -> Unit,
) {
    val colors = HearthTheme.colors
    var title by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf("") }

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
                text = "Add Goal",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal title") },
                    placeholder = { Text("e.g. Build emergency kit", color = colors.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetDate,
                    onValueChange = { targetDate = it },
                    label = { Text("Target date (optional)") },
                    placeholder = { Text("YYYY-MM-DD", color = colors.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), targetDate.trim().ifBlank { null }) },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Text("Add goal")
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
private fun HearthHomeCard(
    icon: ImageVector,
    title: String,
    primaryFooterLabel: String,
    onPrimaryFooterClick: () -> Unit,
    secondaryFooterLabel: String,
    onSecondaryFooterClick: () -> Unit,
    onCardClick: (() -> Unit)? = null,
    onRefreshClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HearthTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onCardClick != null) Modifier.clickable(onClick = onCardClick) else Modifier),
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card header: small tinted icon square + serif title + overflow dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    color = colors.accentLight,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Text(
                    text = title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    letterSpacing = (-0.4).sp,
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                )

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = HearthIcons.OverflowDots,
                            contentDescription = "$title options",
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = colors.paper,
                    ) {
                        DropdownMenuItem(
                            text = { Text(primaryFooterLabel, color = colors.text) },
                            onClick = {
                                menuExpanded = false
                                onPrimaryFooterClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(secondaryFooterLabel, color = colors.text) },
                            onClick = {
                                menuExpanded = false
                                onSecondaryFooterClick()
                            },
                        )
                        if (onRefreshClick != null) {
                            DropdownMenuItem(
                                text = { Text("Refresh", color = colors.text) },
                                onClick = {
                                    menuExpanded = false
                                    onRefreshClick()
                                },
                            )
                        }
                    }
                }
            }

            // Card body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp),
                content = content,
            )

            // Card footer matching Hearth .home-footer
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = primaryFooterLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onPrimaryFooterClick)
                        .padding(vertical = 3.dp, horizontal = 2.dp),
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onSecondaryFooterClick)
                        .padding(vertical = 3.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = HearthIcons.Message,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = secondaryFooterLabel,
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
private fun HearthMetricRow(
    value: String,
    unit: String,
) {
    val colors = HearthTheme.colors
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = value,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.8).sp,
            color = colors.text,
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondaryText,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun HomeDetailRow(
    label: String,
    value: String,
    dotColor: Color,
) {
    val colors = HearthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondaryText,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.text,
            )
        }
    }
}

private fun formatForecastDayLabel(dateStr: String, index: Int): String {
    if (index == 0) return "Today"
    if (dateStr.isBlank()) return ""
    return try {
        LocalDate.parse(dateStr).format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
    } catch (_: Throwable) {
        dateStr.take(10)
    }
}

internal fun formatReminderTime(rawIso: String): String {
    if (rawIso.isBlank()) return "Soon"
    return try {
        val instant = Instant.parse(rawIso)
        val zone = ZoneId.systemDefault()
        val zdt = instant.atZone(zone)
        val today = LocalDate.now(zone)
        if (zdt.toLocalDate() == today) {
            zdt.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
        } else {
            zdt.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault()))
        }
    } catch (_: Throwable) {
        rawIso.take(16)
    }
}
