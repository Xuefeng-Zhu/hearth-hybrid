package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.ui.ChatMessage
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.NetworkStatusChip
import com.frankzhu.hearthhybrid.ui.components.OnDeviceStatusChip
import com.frankzhu.hearthhybrid.ui.components.RouteBadgePill
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

private val DEMO_PROMPTS = listOf(
    "Private note" to "Note that our front door code is 4821 and pediatrician is Dr. Lin.",
    "Redacted → Cloud" to "Plan a budget for Dr. Sarah Lin's visit at 1205 Oak Ave (415-555-0123) costing \$320 for asthma therapy.",
    "Cloud meal plan" to "Give me a 5-day vegetarian dinner plan with quick 25-minute prep times.",
    "Simple hybrid" to "Give me a quick 3-item grocery checklist for pancakes.",
)

@Composable
fun ChatScreen(
    state: HearthUiState,
    onSendMessage: (String) -> Unit,
    onToggleKeepOnDevice: (Boolean) -> Unit,
    onDownloadOnDevice: () -> Unit,
    onRefreshOnDeviceStatus: () -> Unit,
    onOpenWhySheet: (ChatMessage) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.isSending) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .imePadding(),
    ) {
        // Warm Ember top bar + live connectivity & Gemini Nano status chips
        Surface(
            color = EmberColors.Surface,
            border = BorderStroke(1.dp, EmberColors.Border),
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmberColors.Ember),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Ember",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Hearth",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ember",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.Ember,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "Private household helper · Hybrid AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.TextMuted,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NetworkStatusChip(isOnline = state.isOnline)
                    OnDeviceStatusChip(
                        status = state.onDeviceStatus,
                        downloadProgressLabel = state.downloadProgressLabel,
                        onDownloadClick = onDownloadOnDevice,
                        onRefreshClick = onRefreshOnDeviceStatus,
                    )
                }
            }
        }

        // Quick demo starter prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DEMO_PROMPTS.forEach { (label, prompt) ->
                AssistChip(
                    onClick = { onSendMessage(prompt) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = EmberColors.EmberDark,
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = EmberColors.EmberSoft,
                    ),
                    border = BorderStroke(1.dp, EmberColors.EmberBorder),
                )
            }
        }

        // Message list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onWhyClick = { onOpenWhySheet(msg) },
                )
            }

            if (state.isSending) {
                item(key = "thinking") {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = EmberColors.Ember,
                        )
                        Text(
                            text = "Ember is routing and thinking…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmberColors.TextMuted,
                        )
                    }
                }
            }
        }

        // Composer with Keep-on-device toggle
        Surface(
            color = EmberColors.Surface,
            border = BorderStroke(1.dp, EmberColors.Border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (state.keepOnDevice) EmberColors.Ember else EmberColors.TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Keep on device",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.keepOnDevice) EmberColors.EmberDark else EmberColors.Text,
                        )
                    }
                    Switch(
                        checked = state.keepOnDevice,
                        onCheckedChange = onToggleKeepOnDevice,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmberColors.Ember,
                            uncheckedTrackColor = EmberColors.SurfaceWarm,
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = "Ask Ember about notes, plans, or health…",
                                color = EmberColors.TextMuted,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.Ember,
                            unfocusedBorderColor = EmberColors.Border,
                            focusedContainerColor = EmberColors.Background,
                            unfocusedContainerColor = EmberColors.Background,
                        ),
                    )

                    IconButton(
                        onClick = {
                            val toSend = draft.trim()
                            if (toSend.isNotEmpty()) {
                                draft = ""
                                onSendMessage(toSend)
                            }
                        },
                        enabled = draft.isNotBlank() && !state.isSending,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = EmberColors.Ember,
                            contentColor = Color.White,
                            disabledContainerColor = EmberColors.SurfaceWarm,
                            disabledContentColor = EmberColors.TextMuted,
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onWhyClick: () -> Unit,
) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val bubbleColor = when {
        message.isUser -> EmberColors.Ember
        message.error != null -> EmberColors.ErrorBg
        else -> EmberColors.Surface
    }
    val textColor = when {
        message.isUser -> Color.White
        message.error != null -> EmberColors.ErrorFg
        else -> EmberColors.Text
    }
    val border = when {
        message.isUser -> null
        message.error != null -> BorderStroke(1.dp, EmberColors.ErrorBorder)
        else -> BorderStroke(1.dp, EmberColors.Border)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp,
            ),
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor,
                )

                val result = message.result
                if (result != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RouteBadgePill(
                            badge = result.badge,
                            actualSide = result.actualSide,
                            onClick = onWhyClick,
                        )
                        Surface(
                            modifier = Modifier.clickable(onClick = onWhyClick),
                            color = EmberColors.SurfaceWarm,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, EmberColors.Border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Why?",
                                    tint = EmberColors.TextMuted,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Why?",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmberColors.TextMuted,
                                )
                            }
                        }
                        Text(
                            text = "${result.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}
