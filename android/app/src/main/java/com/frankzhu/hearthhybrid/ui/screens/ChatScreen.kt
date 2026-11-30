package com.frankzhu.hearthhybrid.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.core.ToolApprovalProposal
import com.frankzhu.hearthhybrid.data.EmailDraft
import com.frankzhu.hearthhybrid.data.WebSearchResponse
import com.frankzhu.hearthhybrid.ui.ApprovalStage
import com.frankzhu.hearthhybrid.ui.ApprovalUiState
import com.frankzhu.hearthhybrid.ui.ChatMessage
import com.frankzhu.hearthhybrid.ui.EmailDraftStage
import com.frankzhu.hearthhybrid.ui.EmailDraftUiState
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.components.MarkdownText
import com.frankzhu.hearthhybrid.ui.components.RouteBadgePill
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class SamplePrompt(
    val label: String,
    val prompt: String,
    val icon: ImageVector,
)

private val SAMPLE_PROMPTS = listOf(
    SamplePrompt(
        label = "Private note → On device",
        prompt = "Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.",
        icon = HearthIcons.Shield,
    ),
    SamplePrompt(
        label = "Health budget → Redacted",
        prompt = "Plan a budget for Dr. Sarah Lin's visit at 1205 Oak Ave (415-555-0123) costing \$320 for asthma therapy.",
        icon = HearthIcons.Sparkle,
    ),
    SamplePrompt(
        label = "Meal plan → Cloud",
        prompt = "Give me a 5-day vegetarian dinner plan with quick prep times.",
        icon = HearthIcons.Book,
    ),
    SamplePrompt(
        label = "Simple chore → Hybrid",
        prompt = "Remind me to pack soccer cleats tonight.",
        icon = HearthIcons.Bell,
    ),
)

@Composable
fun ChatScreen(
    state: HearthUiState,
    onSendMessage: (String) -> Unit,
    onToggleKeepOnDevice: (Boolean) -> Unit,
    onOpenWhySheet: (ChatMessage) -> Unit,
    onSendEmailDraft: (draftId: String, to: String, subject: String, body: String) -> Unit = { _, _, _, _ -> },
    onCancelEmailDraft: (draftId: String) -> Unit = {},
    onApproveProposal: (ToolApprovalProposal) -> Unit = {},
    onDeclineProposal: (proposalId: String) -> Unit = {},
    onUndoApproval: (proposalId: String, checkpointId: String) -> Unit = { _, _ -> },
    onSaveReply: (ChatMessage) -> Unit = {},
    onOpenArtifacts: () -> Unit = {},
    onSearchThreads: (String) -> Unit = {},
    onSelectSearchThread: (threadId: String, title: String) -> Unit = { _, _ -> },
    pendingDraft: String? = null,
    onConsumePendingDraft: () -> Unit = {},
) {
    val colors = HearthTheme.colors
    val context = LocalContext.current
    var draft by rememberSaveable { mutableStateOf("") }
    var isComposerFocused by remember { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var transientHint by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val activeThreadTitle = state.currentThreadTitle.ifBlank { "Main" }

    LaunchedEffect(pendingDraft) {
        if (!pendingDraft.isNullOrBlank()) {
            draft = pendingDraft
            onConsumePendingDraft()
        }
    }

    LaunchedEffect(showSearch, searchQuery) {
        onSearchThreads(if (showSearch) searchQuery else "")
    }

    LaunchedEffect(transientHint) {
        if (transientHint != null) {
            delay(2200L)
            transientHint = null
        }
    }

    // Show Hearth's empty welcome state until a real user turn or assistant reply exists,
    // without modifying HearthViewModel's initial state.
    val conversationMessages = remember(state.messages) {
        state.messages.filter { it.isUser || it.result != null || it.error != null || it.fromThread }
    }
    val visibleMessages = remember(conversationMessages, showSearch, searchQuery) {
        val q = searchQuery.trim()
        if (!showSearch || q.isEmpty()) {
            conversationMessages
        } else {
            conversationMessages.filter { it.text.contains(q, ignoreCase = true) }
        }
    }
    val hasConversation = conversationMessages.isNotEmpty() || state.isSending || state.isLoadingThreadMessages

    val headerPose = when {
        state.isSending -> EmberPose.THINKING
        conversationMessages.lastOrNull()?.error != null -> EmberPose.CONCERNED
        else -> EmberPose.IDLE
    }

    LaunchedEffect(conversationMessages.size, state.isSending) {
        if (!showSearch || searchQuery.isBlank()) {
            val total = visibleMessages.size + if (state.isSending) 1 else 0
            if (total > 0) {
                listState.animateScrollToItem(total - 1)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding(),
    ) {
        // Thread header matching Hearth mobile-stop.png ("Main" + "Listening"/"Thinking" + right search button)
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
                    modifier = Modifier.size(40.dp),
                    showGlow = true,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeThreadTitle,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            state.isSending -> "Thinking"
                            state.isLoadingThreadMessages -> "Loading chat…"
                            else -> "Listening"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                        color = colors.avatarCaption,
                    )
                }

                // Hearth .chat-search-icon rounded square button on the right
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    color = if (showSearch) colors.accentLight else colors.paper,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            showSearch -> colors.focus
                            colors.isDark -> colors.controlBorder
                            else -> colors.fieldEdge
                        },
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = HearthIcons.Search,
                            contentDescription = "Search messages",
                            tint = if (showSearch) colors.accent else colors.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (showSearch) {
                Surface(
                    color = colors.paper,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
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
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                            text = "Find in $activeThreadTitle…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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
                            }
                        }
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = "${visibleMessages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    showSearch = false
                                    searchQuery = ""
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HearthIcons.Close,
                                contentDescription = "Close search",
                                tint = colors.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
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
                        modifier = Modifier.size(84.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "What’s on your mind?",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.text,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Make a plan, recall a household detail, or jot down a private note that stays on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 340.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(visibleMessages, key = { _, msg -> msg.id }) { index, msg ->
                    val precedingUserPrompt = remember(visibleMessages, index, conversationMessages) {
                        if (msg.isUser) {
                            null
                        } else {
                            val fullIdx = conversationMessages.indexOfFirst { it.id == msg.id }
                            if (fullIdx > 0) {
                                conversationMessages.subList(0, fullIdx).lastOrNull { it.isUser }?.text
                            } else {
                                null
                            }
                        }
                    }

                    ChatBubble(
                        message = msg,
                        isSending = state.isSending,
                        defaultWebSearchProvider = state.toolsStatus?.webSearchProvider,
                        emailDraftStates = state.emailDraftStates,
                        isSavingReply = msg.id in state.savingReplyIds,
                        isReplySaved = msg.id in state.savedReplyIds,
                        onWhyClick = { onOpenWhySheet(msg) },
                        onCopyClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Hearth reply", msg.text))
                        },
                        onRetryClick = if (precedingUserPrompt != null) {
                            { onSendMessage(precedingUserPrompt) }
                        } else {
                            null
                        },
                        onSaveClick = { onSaveReply(msg) },
                        onOpenArtifactsClick = onOpenArtifacts,
                        onSendEmailDraft = onSendEmailDraft,
                        onCancelEmailDraft = onCancelEmailDraft,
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
                                modifier = Modifier.size(30.dp),
                                showGlow = true,
                            )
                            Surface(
                                color = colors.paper,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                    )
                                    Text(
                                        text = "Thinking…",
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

        if (transientHint != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = colors.accentLight,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Text(
                        text = transientHint.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.noticeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Compact horizontally scrollable chip row above composer:
        // "Keep on device" switch chip + suggestion chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeepOnDeviceChip(
                checked = state.keepOnDevice,
                onToggle = { onToggleKeepOnDevice(!state.keepOnDevice) },
            )

            SAMPLE_PROMPTS.forEach { sample ->
                Surface(
                    modifier = Modifier.clickable(enabled = !state.isSending) {
                        onSendMessage(sample.prompt)
                    },
                    color = colors.paper,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (colors.isDark) colors.controlBorder else colors.border,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = sample.icon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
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

        // Hearth composer card (matching mobile-stop.png: attach + multiline field + mic + plum send)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 2.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                color = colors.paper,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isComposerFocused -> colors.composerFocus
                        colors.isDark -> colors.controlBorder
                        else -> colors.fieldEdge
                    },
                ),
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Disabled attach placeholder matching Hearth's paperclip button
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = HearthIcons.Paperclip,
                            contentDescription = "Attach files (unavailable)",
                            tint = colors.muted.copy(alpha = 0.65f),
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    // Multiline message input
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = if (state.keepOnDevice) {
                                    "Message Hearth (on device)…"
                                } else {
                                    "Message Hearth…"
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                ),
                                color = colors.muted,
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isComposerFocused = it.isFocused },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                color = colors.text,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            minLines = 1,
                            maxLines = 5,
                        )
                    }

                    // Mic placeholder button matching Hearth's #mic control
                    Surface(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                transientHint = "Voice input placeholder — type a message to chat with Ember."
                            },
                        color = colors.micBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (colors.isDark) {
                                colors.controlBorder.copy(alpha = 0.78f)
                            } else {
                                colors.secondaryButtonBorder
                            },
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.Mic,
                                contentDescription = "Voice input",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Plum upward-arrow send button matching Hearth's #send control
                    val canSend = draft.isNotBlank() && !state.isSending
                    Surface(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = canSend) {
                                val toSend = draft.trim()
                                if (toSend.isNotEmpty()) {
                                    draft = ""
                                    onSendMessage(toSend)
                                }
                            },
                        color = if (canSend) colors.accentFill else colors.accentFill.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = if (colors.isDark) {
                            BorderStroke(
                                width = 1.dp,
                                color = colors.controlBorder.copy(alpha = if (canSend) 0.85f else 0.45f),
                            )
                        } else {
                            null
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.SendUp,
                                contentDescription = "Send message",
                                tint = colors.onSolid.copy(alpha = if (canSend) 1f else 0.75f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeepOnDeviceChip(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val colors = HearthTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle),
        color = if (checked) colors.accentLight else colors.paper,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                checked -> colors.focus
                colors.isDark -> colors.controlBorder
                else -> colors.border
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Compact mini switch track + thumb
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(15.dp)
                    .background(
                        color = if (checked) colors.accentFill else colors.controlBorder.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 2.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .background(color = colors.onSolid, shape = CircleShape),
                )
            }
            Text(
                text = "Keep on device",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                color = if (checked) colors.selectionText else colors.secondaryText,
            )
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    isSending: Boolean,
    defaultWebSearchProvider: String?,
    emailDraftStates: Map<String, EmailDraftUiState>,
    isSavingReply: Boolean,
    isReplySaved: Boolean,
    onWhyClick: () -> Unit,
    onCopyClick: () -> Unit,
    onRetryClick: (() -> Unit)?,
    onSaveClick: () -> Unit,
    onOpenArtifactsClick: () -> Unit,
    onSendEmailDraft: (draftId: String, to: String, subject: String, body: String) -> Unit,
    onCancelEmailDraft: (draftId: String) -> Unit,
) {
    val colors = HearthTheme.colors

    // User bubble: plum (accentLight / dark plum), right-aligned, no label
    if (message.isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                color = colors.accentLight,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 4.dp,
                ),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                    ),
                    color = colors.text,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                )
            }
        }
        return
    }

    // Assistant reply: mascot on the left + optional web_search block + paper card +
    // optional EmailDraftCard(s) + subtle route badge/Why?/latency row + action icons
    val isError = message.error != null
    val cardColor = if (isError) colors.dangerBg else colors.paper
    val cardBorder = if (isError) colors.dangerBorder else colors.border
    val bodyColor = if (isError) colors.dangerFg else colors.text

    var copiedRecently by remember { mutableStateOf(false) }
    var vote by rememberSaveable(message.id) { mutableStateOf<String?>(null) }
    val timeLabel = remember(message.createdAtMillis) { formatChatTimestamp(message.createdAtMillis) }
    val result = message.result

    val maySaveReply = remember(result, message.text, isError) {
        if (isError || result == null) {
            false
        } else {
            HearthHelpers.canSaveReply(
                route = result.routeDecision.route,
                actualSide = result.actualSide,
                sensitive = result.classifier.sensitive,
                keepOnDevice = result.routeDecision.ruleId == "user_keep_on_device",
                ruleId = result.routeDecision.ruleId,
                text = message.text,
            )
        }
    }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1600L)
            copiedRecently = false
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EmberMascot(
            pose = if (isError) EmberPose.CONCERNED else EmberPose.IDLE,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(30.dp),
            showGlow = true,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Web search block when reply used web_search
            if (result != null && result.webSearches.isNotEmpty()) {
                WebSearchBlock(
                    searches = result.webSearches,
                    defaultProvider = defaultWebSearchProvider,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = cardColor,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, cardBorder),
            ) {
                Box(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                    if (isError) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                            ),
                            color = bodyColor,
                        )
                    } else {
                        MarkdownText(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                            ),
                            color = bodyColor,
                        )
                    }
                }
            }

            // Email draft confirmation card(s) — never auto-sent
            if (result != null && result.emailDrafts.isNotEmpty()) {
                result.emailDrafts.forEach { emailDraft ->
                    EmailDraftCard(
                        draft = emailDraft,
                        draftState = emailDraftStates[emailDraft.id] ?: EmailDraftUiState(),
                        onSend = { to, subject, body ->
                            onSendEmailDraft(emailDraft.id, to, subject, body)
                        },
                        onCancel = { onCancelEmailDraft(emailDraft.id) },
                    )
                }
            }

            // Subtle small route badge + "Why?" + latency row above the actions
            if (result != null) {
                Row(
                    modifier = Modifier.padding(start = 2.dp, top = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RouteBadgePill(
                        badge = result.badge,
                        actualSide = result.actualSide,
                        compact = true,
                        onClick = onWhyClick,
                    )
                    Text(
                        text = "Why?",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onWhyClick)
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                    Text(
                        text = "· ${result.latencyMs}ms",
                        fontSize = 11.sp,
                        color = colors.muted,
                    )
                }
            }

            // Message toolbar: copy, retry, thumbs up, thumbs down, optional Save + time on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MessageToolbarIconButton(
                        icon = if (copiedRecently) HearthIcons.Check else HearthIcons.Copy,
                        contentDescription = "Copy reply",
                        active = copiedRecently,
                        onClick = {
                            onCopyClick()
                            copiedRecently = true
                        },
                    )
                    MessageToolbarIconButton(
                        icon = HearthIcons.Retry,
                        contentDescription = "Retry prompt",
                        enabled = onRetryClick != null && !isSending,
                        onClick = { onRetryClick?.invoke() },
                    )
                    MessageToolbarIconButton(
                        icon = HearthIcons.ThumbsUp,
                        contentDescription = "Helpful",
                        active = vote == "up",
                        onClick = { vote = if (vote == "up") null else "up" },
                    )
                    MessageToolbarIconButton(
                        icon = HearthIcons.ThumbsDown,
                        contentDescription = "Unhelpful",
                        active = vote == "down",
                        onClick = { vote = if (vote == "down") null else "down" },
                    )
                    if (maySaveReply) {
                        Spacer(modifier = Modifier.width(4.dp))
                        SaveReplyActionChip(
                            isSaving = isSavingReply,
                            isSaved = isReplySaved,
                            onClick = {
                                if (isReplySaved) {
                                    onOpenArtifactsClick()
                                } else if (!isSavingReply) {
                                    onSaveClick()
                                }
                            },
                        )
                    }
                }

                Text(
                    text = timeLabel,
                    fontSize = 11.5.sp,
                    color = colors.muted,
                    modifier = Modifier.padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun WebSearchBlock(
    searches: List<WebSearchResponse>,
    defaultProvider: String?,
) {
    val colors = HearthTheme.colors
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        searches.forEach { search ->
            val provider = search.provider?.trim()?.takeIf { it.isNotEmpty() }
                ?: defaultProvider?.trim()?.takeIf { it.isNotEmpty() }
                ?: "exa"
            val safeLinks = remember(search.results) {
                search.results.filter { HearthHelpers.isSafeHttpsUrl(it.url) }.take(5)
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Surface(
                    color = colors.badgeCloudBg,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.badgeCloudBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = HearthIcons.Globe,
                            contentDescription = null,
                            tint = colors.badgeCloudFg,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Searched the web · $provider",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.badgeCloudFg,
                        )
                    }
                }

                if (safeLinks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        safeLinks.forEach { item ->
                            val cleanUrl = item.url.trim()
                            val host = remember(cleanUrl) { HearthHelpers.extractHostLabel(cleanUrl) }
                            val title = item.title.ifBlank { host.ifBlank { cleanUrl } }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        if (HearthHelpers.isSafeHttpsUrl(cleanUrl)) {
                                            runCatching { uriHandler.openUri(cleanUrl) }
                                        }
                                    },
                                color = colors.paper,
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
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
                                    Icon(
                                        imageVector = HearthIcons.External,
                                        contentDescription = "Open link",
                                        tint = colors.accent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmailDraftCard(
    draft: EmailDraft,
    draftState: EmailDraftUiState,
    onSend: (to: String, subject: String, body: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    var to by rememberSaveable(draft.id) { mutableStateOf(draft.to) }
    var subject by rememberSaveable(draft.id) { mutableStateOf(draft.subject) }
    var body by rememberSaveable(draft.id) { mutableStateOf(draft.body) }

    val stage = draftState.stage
    val inputsEnabled = stage == EmailDraftStage.PENDING || stage == EmailDraftStage.FAILED
    val showFooterActions = stage != EmailDraftStage.SENT && stage != EmailDraftStage.CANCELLED

    val (badgeText, badgeBg, badgeFg, badgeBorder) = when (stage) {
        EmailDraftStage.SENT ->
            Quadruple("Sent", colors.badgeDeviceBg, colors.badgeDeviceFg, colors.badgeDeviceBorder)
        EmailDraftStage.CANCELLED ->
            Quadruple("Cancelled", colors.badgeOfflineBg, colors.badgeOfflineFg, colors.badgeOfflineBorder)
        EmailDraftStage.FAILED ->
            Quadruple("Not sent", colors.dangerBg, colors.dangerFg, colors.dangerBorder)
        EmailDraftStage.SENDING ->
            Quadruple("Sending…", colors.badgeCloudBg, colors.badgeCloudFg, colors.badgeCloudBorder)
        EmailDraftStage.PENDING ->
            Quadruple("Confirm to send", colors.badgeRedactedBg, colors.badgeRedactedFg, colors.badgeRedactedBorder)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.focus,
        unfocusedBorderColor = colors.fieldEdge,
        disabledBorderColor = colors.border,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.muted,
        disabledLabelColor = colors.muted,
        cursorColor = colors.accent,
        focusedContainerColor = colors.fieldSurface,
        unfocusedContainerColor = colors.fieldSurface,
        disabledContainerColor = colors.panelMuted,
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        disabledTextColor = colors.secondaryText,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.paper,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        modifier = Modifier.size(28.dp),
                        color = colors.accentLight,
                        shape = RoundedCornerShape(7.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.Mail,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Text(
                        text = "Email draft",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                }

                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, badgeBorder),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }

            OutlinedTextField(
                value = to,
                onValueChange = { to = it },
                enabled = inputsEnabled,
                label = { Text("To") },
                placeholder = { Text("recipient@example.com", color = colors.muted) },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                enabled = inputsEnabled,
                label = { Text("Subject") },
                placeholder = { Text("Subject", color = colors.muted) },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                enabled = inputsEnabled,
                label = { Text("Message") },
                placeholder = { Text("Write your message…", color = colors.muted) },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!draftState.statusMessage.isNullOrBlank()) {
                val msgBg = when {
                    draftState.isError -> colors.dangerBg
                    stage == EmailDraftStage.SENT -> colors.badgeDeviceBg
                    else -> colors.panelMuted
                }
                val msgFg = when {
                    draftState.isError -> colors.dangerFg
                    stage == EmailDraftStage.SENT -> colors.badgeDeviceFg
                    else -> colors.secondaryText
                }
                val msgBorder = when {
                    draftState.isError -> colors.dangerBorder
                    stage == EmailDraftStage.SENT -> colors.badgeDeviceBorder
                    else -> colors.border
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = msgBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, msgBorder),
                ) {
                    Text(
                        text = draftState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = msgFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }

            if (showFooterActions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onCancel,
                        enabled = stage != EmailDraftStage.SENDING,
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.muted,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSend(to, subject, body) },
                        enabled = stage != EmailDraftStage.SENDING,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentFill,
                            contentColor = colors.onSolid,
                        ),
                    ) {
                        if (stage == EmailDraftStage.SENDING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.onSolid,
                            )
                        } else {
                            Icon(
                                imageVector = HearthIcons.SendUp,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (stage == EmailDraftStage.SENDING) "Sending…" else "Send",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

@Composable
private fun SaveReplyActionChip(
    isSaving: Boolean,
    isSaved: Boolean,
    onClick: () -> Unit,
) {
    val colors = HearthTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !isSaving, onClick = onClick),
        color = if (isSaved) colors.accentLight else colors.paper,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSaved) colors.focus else colors.controlBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.6.dp,
                    color = colors.accent,
                )
            } else {
                Icon(
                    imageVector = if (isSaved) HearthIcons.Check else HearthIcons.Bookmark,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = when {
                    isSaving -> "Saving…"
                    isSaved -> "Saved"
                    else -> "Save"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isSaved) colors.selectionText else colors.actionText,
            )
        }
    }
}

@Composable
private fun MessageToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = HearthTheme.colors
    val tint = when {
        !enabled -> colors.muted.copy(alpha = 0.4f)
        active -> colors.accent
        else -> colors.muted
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) colors.accentLight else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

private fun formatChatTimestamp(epochMillis: Long): String {
    return try {
        Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    } catch (_: Throwable) {
        ""
    }
}
