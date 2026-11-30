package com.frankzhu.hearthhybrid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frankzhu.hearthhybrid.data.ChatThread
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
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
import com.frankzhu.hearthhybrid.ui.screens.SettingsScreen
import com.frankzhu.hearthhybrid.ui.screens.SkillsScreen
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme
import kotlinx.coroutines.launch

private enum class HearthDestination(
    val label: String,
    val viewTitle: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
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
    ACTIVITY(
        label = "Timeline",
        viewTitle = "Timeline",
        icon = HearthIcons.Clock,
        selectedIcon = HearthIcons.ClockSelected,
    ),
    ARTIFACTS(
        label = "Artifacts",
        viewTitle = "Artifacts",
        icon = HearthIcons.Files,
        selectedIcon = HearthIcons.Files,
    ),
    REMINDERS(
        label = "Reminders",
        viewTitle = "Reminders",
        icon = HearthIcons.Bell,
        selectedIcon = HearthIcons.BellSelected,
    ),
    INBOX(
        label = "Inbox",
        viewTitle = "Inbox",
        icon = HearthIcons.Inbox,
        selectedIcon = HearthIcons.InboxSelected,
    ),
    MEMORY(
        label = "Memory",
        viewTitle = "Memory",
        icon = HearthIcons.Book,
        selectedIcon = HearthIcons.BookSelected,
    ),
    SKILLS(
        label = "Skills",
        viewTitle = "Skills",
        icon = HearthIcons.Skill,
        selectedIcon = HearthIcons.Skill,
    ),
    SETTINGS(
        label = "Settings",
        viewTitle = "Settings",
        icon = Icons.Outlined.Settings,
        selectedIcon = Icons.Rounded.Settings,
    ),
}

private val DRAWER_DESTINATIONS = listOf(
    HearthDestination.HOME,
    HearthDestination.CHAT,
    HearthDestination.ACTIVITY,
    HearthDestination.ARTIFACTS,
    HearthDestination.REMINDERS,
    HearthDestination.INBOX,
    HearthDestination.MEMORY,
    HearthDestination.SKILLS,
)

@Composable
fun HearthRootScreen(viewModel: HearthViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = HearthTheme.colors
    var currentDestination by rememberSaveable { mutableStateOf(HearthDestination.HOME) }
    var pendingChatDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingThread by remember { mutableStateOf<ChatThread?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val modeLabel = when {
        !state.isOnline -> "Offline mode"
        state.keepOnDevice -> "On-device only"
        else -> "Hybrid mode"
    }

    LaunchedEffect(state.showEmail) {
        if (!state.showEmail && currentDestination == HearthDestination.INBOX) {
            currentDestination = HearthDestination.HOME
        }
    }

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

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(288.dp),
                drawerContainerColor = colors.paper,
                drawerContentColor = colors.text,
                drawerTonalElevation = 0.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            EmberMascot(
                                modifier = Modifier.height(28.dp),
                                pose = EmberPose.IDLE,
                                showGlow = false,
                            )
                            Text(
                                text = "Hearth",
                                fontFamily = FontFamily.Serif,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.text,
                            )
                        }
                        IconButton(
                            onClick = { scope.launch { drawerState.close() } },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = HearthIcons.Close,
                                contentDescription = "Close menu",
                                tint = colors.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.border)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val visibleDrawerDestinations = DRAWER_DESTINATIONS.filter { dest ->
                            state.showEmail || dest != HearthDestination.INBOX
                        }
                        visibleDrawerDestinations.forEach { dest ->
                            val isSelected = currentDestination == dest
                            NavigationDrawerItem(
                                selected = isSelected,
                                onClick = {
                                    if (dest == HearthDestination.INBOX && currentDestination != HearthDestination.INBOX) {
                                        viewModel.selectInboxMessage(null)
                                    }
                                    currentDestination = dest
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) dest.selectedIcon else dest.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = colors.navActive,
                                    unselectedContainerColor = Color.Transparent,
                                    selectedIconColor = colors.accent,
                                    unselectedIconColor = colors.muted,
                                    selectedTextColor = colors.selectionText,
                                    unselectedTextColor = colors.text,
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.border)
                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Chats",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.muted,
                            )
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.startNewChat()
                                        currentDestination = HearthDestination.CHAT
                                        scope.launch { drawerState.close() }
                                    },
                                color = colors.accentLight,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.secondaryButtonBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "New chat",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.actionText,
                                    )
                                }
                            }
                        }

                        val mainSelected = currentDestination == HearthDestination.CHAT && state.isMainThreadSelected
                        DrawerChatThreadRow(
                            title = "Main",
                            pinned = state.mainThread?.pinned == true,
                            selected = mainSelected,
                            onClick = {
                                viewModel.selectMainThread()
                                currentDestination = HearthDestination.CHAT
                                scope.launch { drawerState.close() }
                            },
                            onRename = state.mainThread?.let { mt -> { renamingThread = mt } },
                            onTogglePin = state.mainThread?.let { mt -> { viewModel.togglePinThread(mt) } },
                            onDelete = state.mainThread?.let { mt -> { viewModel.deleteThread(mt.id) } },
                        )

                        state.sideThreads.forEach { thread ->
                            val isThreadSelected = currentDestination == HearthDestination.CHAT &&
                                state.currentThreadId == thread.id
                            DrawerChatThreadRow(
                                title = thread.title.ifBlank { "New chat" },
                                pinned = thread.pinned,
                                selected = isThreadSelected,
                                onClick = {
                                    viewModel.selectThread(thread)
                                    currentDestination = HearthDestination.CHAT
                                    scope.launch { drawerState.close() }
                                },
                                onRename = { renamingThread = thread },
                                onTogglePin = { viewModel.togglePinThread(thread) },
                                onDelete = { viewModel.deleteThread(thread.id) },
                            )
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.border)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val isSettingsSelected = currentDestination == HearthDestination.SETTINGS
                        NavigationDrawerItem(
                            selected = isSettingsSelected,
                            onClick = {
                                currentDestination = HearthDestination.SETTINGS
                                scope.launch { drawerState.close() }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (isSettingsSelected) {
                                        HearthDestination.SETTINGS.selectedIcon
                                    } else {
                                        HearthDestination.SETTINGS.icon
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = HearthDestination.SETTINGS.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSettingsSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = colors.navActive,
                                unselectedContainerColor = Color.Transparent,
                                selectedIconColor = colors.accent,
                                unselectedIconColor = colors.muted,
                                selectedTextColor = colors.selectionText,
                                unselectedTextColor = colors.text,
                            ),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        color = if (state.isOnline) colors.connectionDot else colors.dangerFg,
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
                }
            }
        },
    ) {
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
                                .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = HearthIcons.Menu,
                                    contentDescription = "Open menu",
                                    tint = colors.text,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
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
                        onAddGoal = viewModel::addGoal,
                        onIncrementGoal = viewModel::incrementGoalProgress,
                        onToggleGoalDone = viewModel::toggleGoalDone,
                        onDeleteGoal = viewModel::deleteGoal,
                        onRefreshGoals = viewModel::refreshGoals,
                        onRefreshFeed = { viewModel.refreshFeed() },
                    )

                    HearthDestination.CHAT -> ChatScreen(
                        state = state,
                        onSendMessage = viewModel::sendMessage,
                        onToggleKeepOnDevice = viewModel::toggleKeepOnDevice,
                        onOpenWhySheet = viewModel::openWhySheet,
                        onSendEmailDraft = viewModel::sendEmailDraft,
                        onCancelEmailDraft = viewModel::cancelEmailDraft,
                        onApproveProposal = viewModel::approveToolProposal,
                        onDeclineProposal = viewModel::declineToolProposal,
                        onUndoApproval = viewModel::undoApproval,
                        onSaveReply = viewModel::saveReplyAsArtifact,
                        onOpenArtifacts = { currentDestination = HearthDestination.ARTIFACTS },
                        onSearchThreads = viewModel::searchThreads,
                        onSelectSearchThread = viewModel::selectThreadById,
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
                        onSendReply = viewModel::sendInboxReply,
                        onRefresh = viewModel::refreshInbox,
                    )

                    HearthDestination.REMINDERS -> RemindersScreen(
                        state = state,
                        onCreateReminder = viewModel::createReminder,
                        onCancelReminder = viewModel::cancelReminder,
                        onPrepOnDevice = viewModel::prepReminderOnDevice,
                        onDismissPrep = viewModel::dismissReminderPrep,
                        onRefresh = viewModel::refreshSpriteData,
                        onRefreshHistory = viewModel::refreshReminderRuns,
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
                            viewModel.startNewChat()
                            if (prompt.isNotBlank()) {
                                pendingChatDraft = prompt
                            }
                            currentDestination = HearthDestination.CHAT
                        },
                        onCreateSkill = viewModel::createSkill,
                        onUpdateSkill = viewModel::updateSkill,
                        onDeleteSkill = viewModel::deleteSkill,
                        onRefresh = viewModel::refreshSkills,
                    )

                    HearthDestination.ARTIFACTS -> ArtifactsScreen(
                        state = state,
                        onRefresh = viewModel::refreshArtifacts,
                    )

                    HearthDestination.SETTINGS -> SettingsScreen(
                        state = state,
                        onToggleKeepOnDevice = viewModel::toggleKeepOnDevice,
                        onSelectWeatherMode = viewModel::setWeatherMode,
                        onSaveWeatherCity = viewModel::saveWeatherCity,
                        onToggleShowEmail = viewModel::setShowEmail,
                    )
                }
            }
        }
    }

    state.selectedWhyMessage?.let { selected ->
        WhyBottomSheet(
            message = selected,
            onDismiss = viewModel::dismissWhySheet,
        )
    }

    renamingThread?.let { target ->
        RenameThreadDialog(
            initialTitle = target.title,
            onDismiss = { renamingThread = null },
            onConfirm = { updatedTitle ->
                viewModel.renameThread(target.id, updatedTitle)
                renamingThread = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerChatThreadRow(
    title: String,
    pinned: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = HearthTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val hasContextMenu = onRename != null || onTogglePin != null || onDelete != null

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = if (hasContextMenu) {
                        { menuExpanded = true }
                    } else {
                        null
                    },
                ),
            color = if (selected) colors.navActive else Color.Transparent,
            shape = RoundedCornerShape(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (selected) HearthIcons.MessageSelected else HearthIcons.Message,
                    contentDescription = null,
                    tint = if (selected) colors.accent else colors.muted,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) colors.selectionText else colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (hasContextMenu) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = HearthIcons.OverflowDots,
                            contentDescription = "Chat options",
                            tint = colors.muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        if (hasContextMenu) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = colors.paper,
            ) {
                if (onRename != null) {
                    DropdownMenuItem(
                        text = { Text("Rename", color = colors.text) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                }
                if (onTogglePin != null) {
                    DropdownMenuItem(
                        text = { Text(if (pinned) "Unpin" else "Pin", color = colors.text) },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                }
                if (onDelete != null) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.dangerFg) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameThreadDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = HearthTheme.colors
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paper,
        titleContentColor = colors.text,
        textContentColor = colors.text,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = "Rename chat",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
            )
        },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.focus,
                    unfocusedBorderColor = colors.fieldEdge,
                    focusedLabelColor = colors.accent,
                    unfocusedLabelColor = colors.muted,
                    cursorColor = colors.accent,
                    focusedContainerColor = colors.fieldSurface,
                    unfocusedContainerColor = colors.fieldSurface,
                    focusedTextColor = colors.text,
                    unfocusedTextColor = colors.text,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentFill,
                    contentColor = colors.onSolid,
                ),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
    )
}
