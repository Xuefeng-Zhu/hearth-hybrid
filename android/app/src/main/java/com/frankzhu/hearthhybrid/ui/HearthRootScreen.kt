package com.frankzhu.hearthhybrid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.components.NetworkStatusChip
import com.frankzhu.hearthhybrid.ui.components.OnDeviceStatusChip
import com.frankzhu.hearthhybrid.ui.components.WhyBottomSheet
import com.frankzhu.hearthhybrid.ui.screens.ActivityScreen
import com.frankzhu.hearthhybrid.ui.screens.ArtifactsScreen
import com.frankzhu.hearthhybrid.ui.screens.ChatScreen
import com.frankzhu.hearthhybrid.ui.screens.HomeScreen
import com.frankzhu.hearthhybrid.ui.screens.InboxScreen
import com.frankzhu.hearthhybrid.ui.screens.MemoryScreen
import com.frankzhu.hearthhybrid.ui.screens.RemindersScreen
import com.frankzhu.hearthhybrid.ui.screens.SkillsScreen
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private enum class HearthDestination(
    val label: String,
    val viewTitle: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val subtitle: String = "",
    val isMoreItem: Boolean = false,
) {
    HOME(
        label = "Home",
        viewTitle = "Home",
        icon = HearthIcons.Home,
        selectedIcon = HearthIcons.HomeSelected,
    ),
    CHAT(
        label = "Chat",
        viewTitle = "Chat",
        icon = HearthIcons.Message,
        selectedIcon = HearthIcons.MessageSelected,
    ),
    INBOX(
        label = "Inbox",
        viewTitle = "Inbox",
        icon = HearthIcons.Inbox,
        selectedIcon = HearthIcons.InboxSelected,
    ),
    REMINDERS(
        label = "Reminders",
        viewTitle = "Reminders",
        icon = HearthIcons.Bell,
        selectedIcon = HearthIcons.BellSelected,
    ),
    MEMORY(
        label = "Memory",
        viewTitle = "Memory",
        icon = HearthIcons.Book,
        selectedIcon = HearthIcons.BookSelected,
        subtitle = "Private & synced household notes",
        isMoreItem = true,
    ),
    ACTIVITY(
        label = "Activity",
        viewTitle = "Activity",
        icon = HearthIcons.Clock,
        selectedIcon = HearthIcons.ClockSelected,
        subtitle = "Timeline checkpoints & hybrid routing",
        isMoreItem = true,
    ),
    SKILLS(
        label = "Skills",
        viewTitle = "Skills",
        icon = HearthIcons.Skill,
        selectedIcon = HearthIcons.Skill,
        subtitle = "Reusable household playbooks",
        isMoreItem = true,
    ),
    ARTIFACTS(
        label = "Artifacts",
        viewTitle = "Artifacts",
        icon = HearthIcons.Files,
        selectedIcon = HearthIcons.Files,
        subtitle = "Saved plans, lists & notes",
        isMoreItem = true,
    ),
}

private val PRIMARY_NAV_DESTINATIONS = listOf(
    HearthDestination.HOME,
    HearthDestination.CHAT,
    HearthDestination.INBOX,
    HearthDestination.REMINDERS,
)

private val MORE_DESTINATIONS = listOf(
    HearthDestination.MEMORY,
    HearthDestination.ACTIVITY,
    HearthDestination.SKILLS,
    HearthDestination.ARTIFACTS,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HearthRootScreen(viewModel: HearthViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = HearthTheme.colors
    var currentDestination by rememberSaveable { mutableStateOf(HearthDestination.HOME) }
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }
    var pendingChatDraft by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage?.id) {
        val notice = state.snackbarMessage ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = notice.message,
            actionLabel = if (notice.undoCheckpointId != null) "Undo" else null,
            withDismissAction = true,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && notice.undoCheckpointId != null) {
            viewModel.undoSnackbarAction(
                checkpointId = notice.undoCheckpointId,
                relatedMessageId = notice.relatedMessageId,
            )
        }
        viewModel.consumeSnackbarMessage(notice.id)
    }

    Scaffold(
        containerColor = colors.canvas,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.paper,
                    contentColor = colors.text,
                    actionColor = colors.accent,
                    dismissActionContentColor = colors.muted,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
        topBar = {
            Surface(color = colors.paper) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = currentDestination.viewTitle,
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text,
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OnDeviceStatusChip(
                                status = state.onDeviceStatus,
                                downloadProgressLabel = state.downloadProgressLabel,
                                onDownloadClick = viewModel::downloadOnDeviceModel,
                                onRefreshClick = viewModel::refreshOnDeviceStatus,
                            )
                            NetworkStatusChip(isOnline = state.isOnline)
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                }
            }
        },
        bottomBar = {
            if (!WindowInsets.isImeVisible) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    NavigationBar(
                        containerColor = colors.paper,
                        tonalElevation = 0.dp,
                    ) {
                        PRIMARY_NAV_DESTINATIONS.forEach { dest ->
                            val isSelected = currentDestination == dest
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (dest == HearthDestination.INBOX && currentDestination != HearthDestination.INBOX) {
                                        viewModel.selectInboxMessage(null)
                                    }
                                    currentDestination = dest
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) dest.selectedIcon else dest.icon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.selectionText,
                                    selectedTextColor = colors.selectionText,
                                    indicatorColor = colors.navActive,
                                    unselectedIconColor = colors.muted,
                                    unselectedTextColor = colors.muted,
                                ),
                            )
                        }

                        val isMoreSelected = currentDestination.isMoreItem || showMoreSheet
                        NavigationBarItem(
                            selected = isMoreSelected,
                            onClick = { showMoreSheet = true },
                            icon = {
                                Icon(
                                    imageVector = HearthIcons.OverflowDots,
                                    contentDescription = "More",
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = "More",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (isMoreSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.selectionText,
                                selectedTextColor = colors.selectionText,
                                indicatorColor = colors.navActive,
                                unselectedIconColor = colors.muted,
                                unselectedTextColor = colors.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (currentDestination) {
                HearthDestination.HOME -> HomeScreen(
                    state = state,
                    onOpenChat = { prefill ->
                        if (!prefill.isNullOrBlank()) {
                            pendingChatDraft = prefill
                        }
                        currentDestination = HearthDestination.CHAT
                    },
                    onOpenInbox = { messageId ->
                        viewModel.selectInboxMessage(messageId)
                        currentDestination = HearthDestination.INBOX
                    },
                    onAskAboutInboxMessage = { summary ->
                        currentDestination = HearthDestination.CHAT
                        viewModel.askAboutInboxMessage(summary)
                    },
                    onOpenReminders = { currentDestination = HearthDestination.REMINDERS },
                    onOpenMemory = { currentDestination = HearthDestination.MEMORY },
                    onOpenTimeline = { currentDestination = HearthDestination.ACTIVITY },
                    onDownloadNano = viewModel::downloadOnDeviceModel,
                    onRefreshNano = viewModel::refreshOnDeviceStatus,
                    onRefreshData = viewModel::refreshSpriteData,
                    onRefreshWeather = viewModel::refreshWeather,
                    onRefreshInbox = viewModel::refreshInbox,
                )

                HearthDestination.CHAT -> ChatScreen(
                    state = state,
                    onSendMessage = viewModel::sendMessage,
                    onToggleKeepOnDevice = viewModel::toggleKeepOnDevice,
                    onOpenWhySheet = viewModel::openWhySheet,
                    onSendEmailDraft = viewModel::sendEmailDraft,
                    onCancelEmailDraft = viewModel::cancelEmailDraft,
                    onSaveReply = viewModel::saveReplyAsArtifact,
                    onOpenArtifacts = { currentDestination = HearthDestination.ARTIFACTS },
                    pendingDraft = pendingChatDraft,
                    onConsumePendingDraft = { pendingChatDraft = null },
                )

                HearthDestination.INBOX -> InboxScreen(
                    state = state,
                    onSelectMessage = viewModel::selectInboxMessage,
                    onAskAboutMessage = { summary ->
                        currentDestination = HearthDestination.CHAT
                        viewModel.askAboutInboxMessage(summary)
                    },
                    onRefresh = viewModel::refreshInbox,
                )

                HearthDestination.REMINDERS -> RemindersScreen(
                    state = state,
                    onCreateReminder = viewModel::createReminder,
                    onPrepOnDevice = viewModel::prepReminderOnDevice,
                    onDismissPrep = viewModel::dismissReminderPrep,
                    onRefresh = viewModel::refreshSpriteData,
                )

                HearthDestination.MEMORY -> MemoryScreen(
                    state = state,
                    onSaveNote = viewModel::saveMemoryNote,
                    onDeletePrivateNote = viewModel::deletePrivateNote,
                    onRefresh = viewModel::refreshSpriteData,
                )

                HearthDestination.ACTIVITY -> ActivityScreen(
                    state = state,
                    onUndoCheckpoint = viewModel::undoTimelineEvent,
                    onRefresh = viewModel::refreshSpriteData,
                )

                HearthDestination.SKILLS -> SkillsScreen(
                    state = state,
                    onRunSkill = { prompt ->
                        if (prompt.isNotBlank()) {
                            pendingChatDraft = prompt
                        }
                        currentDestination = HearthDestination.CHAT
                    },
                    onRefresh = viewModel::refreshSkills,
                )

                HearthDestination.ARTIFACTS -> ArtifactsScreen(
                    state = state,
                    onRefresh = viewModel::refreshArtifacts,
                )
            }
        }
    }

    if (showMoreSheet) {
        MoreNavigationSheet(
            currentDestination = currentDestination,
            isOnline = state.isOnline,
            keepOnDevice = state.keepOnDevice,
            onSelectDestination = { dest ->
                showMoreSheet = false
                currentDestination = dest
            },
            onDismiss = { showMoreSheet = false },
        )
    }

    state.selectedWhyMessage?.let { selected ->
        WhyBottomSheet(
            message = selected,
            onDismiss = viewModel::dismissWhySheet,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreNavigationSheet(
    currentDestination: HearthDestination,
    isOnline: Boolean,
    keepOnDevice: Boolean,
    onSelectDestination: (HearthDestination) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = HearthTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val modeLabel = when {
        !isOnline -> "Offline mode"
        keepOnDevice -> "On-device only"
        else -> "Hybrid mode"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        contentColor = colors.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "More",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(
                                color = if (isOnline) colors.connectionDot else colors.dangerFg,
                                shape = CircleShape,
                            ),
                    )
                    Text(
                        text = modeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            MORE_DESTINATIONS.forEach { dest ->
                val selected = currentDestination == dest
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectDestination(dest) },
                    color = if (selected) colors.navActive else colors.paper,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) colors.focus else colors.border,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            color = colors.accentLight,
                            shape = RoundedCornerShape(9.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.icon,
                                    contentDescription = null,
                                    tint = if (selected) colors.selectionText else colors.accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) colors.selectionText else colors.text,
                            )
                            if (dest.subtitle.isNotBlank()) {
                                Text(
                                    text = dest.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.secondaryText,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
