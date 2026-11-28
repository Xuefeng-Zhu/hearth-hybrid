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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.ui.ChatMessage
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.MarkdownText
import com.frankzhu.hearthhybrid.ui.components.RouteBadgePill
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private data class SamplePrompt(
    val label: String,
    val prompt: String,
    val icon: ImageVector,
)

private val SAMPLE_PROMPTS = listOf(
    SamplePrompt(
        label = "Private note → On device",
        prompt = "Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.",
        icon = Icons.Rounded.Shield,
    ),
    SamplePrompt(
        label = "Health budget → Redacted→Cloud",
        prompt = "Plan a budget for Dr. Sarah Lin's visit at 1205 Oak Ave (415-555-0123) costing \$320 for asthma therapy.",
        icon = Icons.Rounded.AutoAwesome,
    ),
    SamplePrompt(
        label = "Meal plan → Cloud",
        prompt = "Give me a 5-day vegetarian dinner plan with quick prep times.",
        icon = Icons.Rounded.Cloud,
    ),
    SamplePrompt(
        label = "Simple chore → Hybrid",
        prompt = "Remind me to pack soccer cleats tonight.",
        icon = Icons.Rounded.Notifications,
    ),
)

@Composable
fun ChatScreen(
    state: HearthUiState,
    onSendMessage: (String) -> Unit,
    onToggleKeepOnDevice: (Boolean) -> Unit,
    onOpenWhySheet: (ChatMessage) -> Unit,
) {
    val colors = HearthTheme.colors
    var draft by rememberSaveable { mutableStateOf("") }
    var isComposerFocused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Show the Hearth empty welcome state until a real user turn or assistant reply exists,
    // without modifying HearthViewModel's initial state.
    val conversationMessages = remember(state.messages) {
        state.messages.filter { it.isUser || it.result != null || it.error != null }
    }
    val hasConversation = conversationMessages.isNotEmpty() || state.isSending

    val headerPose = when {
        state.isSending -> EmberPose.THINKING
        conversationMessages.lastOrNull()?.error != null -> EmberPose.CONCERNED
        else -> EmberPose.IDLE
    }

    LaunchedEffect(conversationMessages.size, state.isSending) {
        val total = conversationMessages.size + if (state.isSending) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding(),
    ) {
        // Chat thread header with Ember mascot ("Ember · Ready · Private household helper")
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EmberMascot(
                    pose = headerPose,
                    modifier = Modifier.size(44.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ember",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = if (state.isSending) {
                            "Thinking · Private household helper"
                        } else {
                            "Ready · Private household helper"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                        color = colors.avatarCaption,
                    )
                }
                if (state.isSending) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(colors.activityDot, CircleShape),
                        )
                        Text(
                            text = "Thinking",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 1.dp,
                color = colors.border,
            )
        }

        // Empty welcome state OR conversation transcript
        if (!hasConversation) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(colors.faceGlow, Color.Transparent),
                            radius = 520f,
                        ),
                    )
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmberMascot(
                        pose = EmberPose.IDLE,
                        modifier = Modifier.size(108.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "What’s on your mind?",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.text,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Private notes stay on your device, and complex private requests are redacted locally before reaching cloud Gemini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 360.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(conversationMessages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        onWhyClick = { onOpenWhySheet(msg) },
                    )
                }

                if (state.isSending) {
                    item(key = "thinking") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EmberMascot(
                                pose = EmberPose.THINKING,
                                modifier = Modifier.size(34.dp),
                                showGlow = false,
                            )
                            Surface(
                                color = colors.paper,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                    )
                                    Text(
                                        text = "Ember is routing and thinking…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.muted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Suggestion chips with icons (matching web .prompts / .sample-chip)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SAMPLE_PROMPTS.forEach { sample ->
                Surface(
                    modifier = Modifier.clickable(enabled = !state.isSending) {
                        onSendMessage(sample.prompt)
                    },
                    color = colors.paper,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (colors.isDark) colors.controlBorder else colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = sample.icon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = sample.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.secondaryText,
                        )
                    }
                }
            }
        }

        // Centered rounded composer card (matching web .composer)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 2.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            val routePreviewLabel = when {
                state.keepOnDevice -> "Forcing on-device"
                !state.isOnline -> "Offline — local fallback"
                else -> "Smart routing active"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                color = colors.paper,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isComposerFocused) colors.composerFocus else colors.fieldEdge,
                ),
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Composer controls row: Keep on device switch + Smart routing active label
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Switch(
                                checked = state.keepOnDevice,
                                onCheckedChange = onToggleKeepOnDevice,
                                modifier = Modifier.scale(0.8f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onSolid,
                                    checkedTrackColor = colors.accentFill,
                                    checkedBorderColor = colors.accentFill,
                                    uncheckedThumbColor = colors.onSolid,
                                    uncheckedTrackColor = colors.controlBorder,
                                    uncheckedBorderColor = colors.controlBorder,
                                ),
                            )
                            Text(
                                text = "Keep on device",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.keepOnDevice) colors.accent else colors.secondaryText,
                            )
                        }
                        Text(
                            text = routePreviewLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.muted,
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.border)

                    // Input field + plum filled send button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = "Message Ember…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.muted,
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isComposerFocused = it.isFocused },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
                                cursorBrush = SolidColor(colors.accent),
                                maxLines = 4,
                            )
                        }

                        val canSend = draft.isNotBlank() && !state.isSending
                        IconButton(
                            onClick = {
                                val toSend = draft.trim()
                                if (toSend.isNotEmpty()) {
                                    draft = ""
                                    onSendMessage(toSend)
                                }
                            },
                            enabled = canSend,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = colors.accentFill,
                                contentColor = colors.onSolid,
                                disabledContainerColor = colors.accentFill.copy(alpha = 0.4f),
                                disabledContentColor = colors.onSolid.copy(alpha = 0.75f),
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message",
                                modifier = Modifier.size(19.dp),
                            )
                        }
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
    val colors = HearthTheme.colors

    if (message.isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 300.dp),
                color = colors.accentLight,
                shape = RoundedCornerShape(
                    topStart = 14.dp,
                    topEnd = 14.dp,
                    bottomStart = 14.dp,
                    bottomEnd = 4.dp,
                ),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        return
    }

    val isError = message.error != null
    val cardColor = if (isError) colors.dangerBg else colors.paper
    val cardBorder = if (isError) colors.dangerBorder else colors.border
    val bodyColor = if (isError) colors.dangerFg else colors.text

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EmberMascot(
            pose = if (isError) EmberPose.CONCERNED else EmberPose.IDLE,
            modifier = Modifier.size(34.dp),
            showGlow = false,
        )

        Surface(
            modifier = Modifier.weight(1f),
            color = cardColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Message meta row (matching web .msg__meta)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Ember",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isError) colors.dangerFg else colors.text,
                    )

                    val result = message.result
                    if (result != null) {
                        RouteBadgePill(
                            badge = result.badge,
                            actualSide = result.actualSide,
                            onClick = onWhyClick,
                        )
                        Text(
                            text = "Why?",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.muted,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onWhyClick)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                        Text(
                            text = "${result.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                    }
                }

                if (isError) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = bodyColor,
                    )
                } else {
                    MarkdownText(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = bodyColor,
                    )
                }
            }
        }
    }
}
