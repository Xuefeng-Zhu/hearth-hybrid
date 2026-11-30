package com.frankzhu.hearthhybrid.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.data.InboxMessageDetail
import com.frankzhu.hearthhybrid.data.InboxMessageSummary
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.InboxReplyUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

@Composable
fun InboxScreen(
    state: HearthUiState,
    onSelectMessage: (String?) -> Unit,
    onAskAboutMessage: (InboxMessageSummary) -> Unit,
    onSendReply: (messageId: String, text: String) -> Unit = { _, _ -> },
    onRefresh: () -> Unit,
) {
    if (!state.showEmail) return

    val colors = HearthTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val selectedSummary = remember(state.inboxMessages, state.selectedInboxMessageId) {
        state.selectedInboxMessageId?.let { id ->
            state.inboxMessages.firstOrNull { it.id == id }
        }
    }

    val filteredMessages = remember(state.inboxMessages, searchQuery) {
        HearthHelpers.filterByQuery(state.inboxMessages, searchQuery) { msg ->
            listOf(msg.from, msg.subject, msg.preview)
        }
    }

    if (selectedSummary != null) {
        BackHandler { onSelectMessage(null) }
        InboxDetailPane(
            summary = selectedSummary,
            detail = state.inboxDetails[selectedSummary.id],
            isLoadingDetail = state.isLoadingInboxDetail,
            isSending = state.isSending,
            showReply = state.showEmail && !state.inboxDisabled,
            replyState = state.inboxReplyStates[selectedSummary.id],
            onBack = { onSelectMessage(null) },
            onAskAbout = { onAskAboutMessage(selectedSummary) },
            onSendReply = { replyText -> onSendReply(selectedSummary.id, replyText) },
        )
        return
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
        item(key = "inbox_intro") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            text = "Inbox",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.text,
                        )
                        Text(
                            text = "Review household mail and ask Ember for redacted summaries.",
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
                        Text("Check mail", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!state.inboxAddress.isNullOrBlank()) {
                    Surface(
                        color = colors.panelMuted,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = HearthIcons.Mail,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = state.inboxAddress,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondaryText,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search inbox…", color = colors.muted) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                )
            }
        }

        when {
            state.inboxDisabled -> {
                item(key = "inbox_disabled") {
                    InboxEmptyOrStatusCard(
                        message = "Email is turned off on this server",
                        showMascot = true,
                    )
                }
            }

            state.isLoadingInbox && state.inboxMessages.isEmpty() -> {
                item(key = "inbox_loading") {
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
                                text = "Checking household mail…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }

            state.inboxError != null && state.inboxMessages.isEmpty() -> {
                item(key = "inbox_error") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.dangerBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = state.inboxError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.dangerFg,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            state.inboxMessages.isEmpty() -> {
                item(key = "inbox_empty") {
                    InboxEmptyOrStatusCard(
                        message = if (state.isOnline) {
                            "Your household inbox is calm — no messages yet."
                        } else {
                            "Connect Sprite backend to check household mail."
                        },
                        showMascot = true,
                    )
                }
            }

            filteredMessages.isEmpty() -> {
                item(key = "inbox_no_matches") {
                    InboxEmptyOrStatusCard(
                        message = "No messages match “$searchQuery”.",
                        showMascot = false,
                    )
                }
            }

            else -> {
                items(filteredMessages, key = { it.id }) { msg ->
                    InboxMessageListCard(
                        message = msg,
                        isSending = state.isSending,
                        onOpen = { onSelectMessage(msg.id) },
                        onAskAbout = { onAskAboutMessage(msg) },
                    )
                }
            }
        }
    }
}

@Composable
private fun InboxMessageListCard(
    message: InboxMessageSummary,
    isSending: Boolean,
    onOpen: () -> Unit,
    onAskAbout: () -> Unit,
) {
    val colors = HearthTheme.colors
    val sender = remember(message.from) { formatSenderName(message.from) }
    val relTime = remember(message.timestamp) { HearthHelpers.formatRelativeTime(message.timestamp) }
    val subject = message.subject.ifBlank { "(No subject)" }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sender,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (relTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = relTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = colors.muted,
                        )
                    }
                }

                Text(
                    text = subject,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (message.preview.isNotBlank()) {
                    Text(
                        text = message.preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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
                Text(
                    text = "Tap to read",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = colors.muted,
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isSending, onClick = onAskAbout)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = HearthIcons.Shield,
                        contentDescription = null,
                        tint = if (isSending) colors.muted else colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Ask about this",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSending) colors.muted else colors.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun InboxDetailPane(
    summary: InboxMessageSummary,
    detail: InboxMessageDetail?,
    isLoadingDetail: Boolean,
    isSending: Boolean,
    showReply: Boolean,
    replyState: InboxReplyUiState?,
    onBack: () -> Unit,
    onAskAbout: () -> Unit,
    onSendReply: (String) -> Unit,
) {
    val colors = HearthTheme.colors
    var replyText by rememberSaveable(summary.id) { mutableStateOf("") }

    LaunchedEffect(replyState?.sent) {
        if (replyState?.sent == true) {
            replyText = ""
        }
    }

    val subject = (detail?.subject?.ifBlank { summary.subject } ?: summary.subject).ifBlank { "(No subject)" }
    val from = (detail?.from?.ifBlank { summary.from } ?: summary.from).ifBlank { "Household inbox" }
    val timestampRaw = detail?.timestamp?.ifBlank { summary.timestamp } ?: summary.timestamp
    val formattedTime = remember(timestampRaw) {
        if (timestampRaw.isBlank()) "" else formatReminderTime(timestampRaw)
    }
    val bodyText = when {
        detail != null && detail.text.isNotBlank() -> detail.text
        isLoadingDetail && summary.preview.isNotBlank() -> "${summary.preview}\n\nLoading full message…"
        isLoadingDetail -> "Loading message…"
        summary.preview.isNotBlank() -> summary.preview
        else -> "(Empty message body)"
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.paper,
                    contentColor = colors.accent,
                ),
                border = BorderStroke(1.dp, colors.controlBorder),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Inbox",
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("All messages", style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = onAskAbout,
                enabled = !isSending,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Icon(
                    imageVector = HearthIcons.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ask about this", style = MaterialTheme.typography.labelMedium)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.paper,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = subject,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "From $from",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.weight(1f),
                    )
                    if (formattedTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = colors.muted,
                        )
                    }
                }

                Surface(
                    color = colors.badgePrivateBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.badgePrivateBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = HearthIcons.Shield,
                            contentDescription = null,
                            tint = colors.badgePrivateFg,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Personal details are redacted on device before asking Ember.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.badgePrivateFg,
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.border)

                if (isLoadingDetail && detail == null) {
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
                            text = "Loading full message…",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                        )
                    }
                }

                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.text,
                )
            }
        }

        if (showReply) {
            val isSendingReply = replyState?.isSending == true
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.paper,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reply",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        Text(
                            text = "To ${formatSenderName(from)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Write a reply…", color = colors.muted) },
                        enabled = !isSendingReply,
                        minLines = 3,
                        shape = RoundedCornerShape(8.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val statusMsg = replyState?.statusMessage
                        if (!statusMsg.isNullOrBlank()) {
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    replyState.isError -> colors.dangerFg
                                    replyState.sent -> colors.badgeDeviceFg
                                    else -> colors.muted
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Explicit Send tap is the sole path invoking sendInboxReply (confirmed = true).
                        Button(
                            onClick = { onSendReply(replyText) },
                            enabled = replyText.isNotBlank() && !isSendingReply,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentFill,
                                contentColor = colors.onSolid,
                            ),
                        ) {
                            if (isSendingReply) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onSolid,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sending…", style = MaterialTheme.typography.labelMedium)
                            } else {
                                Icon(
                                    imageVector = HearthIcons.SendUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Send", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxEmptyOrStatusCard(
    message: String,
    showMascot: Boolean,
) {
    val colors = HearthTheme.colors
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
            if (showMascot) {
                EmberMascot(
                    pose = EmberPose.IDLE,
                    modifier = Modifier.size(64.dp),
                    showGlow = false,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun formatSenderName(rawFrom: String): String {
    val clean = rawFrom.substringBefore('<').trim().trim('"')
    return clean.ifBlank { rawFrom.trim().ifBlank { "Mail" } }
}
