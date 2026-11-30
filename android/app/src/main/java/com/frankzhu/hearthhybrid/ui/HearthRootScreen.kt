package com.frankzhu.hearthhybrid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
}
