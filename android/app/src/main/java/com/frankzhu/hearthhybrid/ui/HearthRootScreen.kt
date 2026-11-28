package com.frankzhu.hearthhybrid.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.frankzhu.hearthhybrid.ui.screens.ChatScreen
import com.frankzhu.hearthhybrid.ui.screens.HomeScreen
import com.frankzhu.hearthhybrid.ui.screens.MemoryScreen
import com.frankzhu.hearthhybrid.ui.screens.RemindersScreen
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private enum class HearthTab(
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
    ),
    TIMELINE(
        label = "Timeline",
        viewTitle = "Timeline",
        icon = HearthIcons.Clock,
        selectedIcon = HearthIcons.ClockSelected,
    ),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HearthRootScreen(viewModel: HearthViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = HearthTheme.colors
    var currentTab by rememberSaveable { mutableStateOf(HearthTab.HOME) }
    var pendingChatDraft by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = colors.canvas,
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
                            text = currentTab.viewTitle,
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
                        HearthTab.entries.forEach { tab ->
                            val isSelected = currentTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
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
            when (currentTab) {
                HearthTab.HOME -> HomeScreen(
                    state = state,
                    onOpenChat = { prefill ->
                        if (!prefill.isNullOrBlank()) {
                            pendingChatDraft = prefill
                        }
                        currentTab = HearthTab.CHAT
                    },
                    onOpenReminders = { currentTab = HearthTab.REMINDERS },
                    onOpenMemory = { currentTab = HearthTab.MEMORY },
                    onOpenTimeline = { currentTab = HearthTab.TIMELINE },
                    onDownloadNano = viewModel::downloadOnDeviceModel,
                    onRefreshNano = viewModel::refreshOnDeviceStatus,
                    onRefreshData = viewModel::refreshSpriteData,
                )

                HearthTab.CHAT -> ChatScreen(
                    state = state,
                    onSendMessage = viewModel::sendMessage,
                    onToggleKeepOnDevice = viewModel::toggleKeepOnDevice,
                    onOpenWhySheet = viewModel::openWhySheet,
                    pendingDraft = pendingChatDraft,
                    onConsumePendingDraft = { pendingChatDraft = null },
                )

                HearthTab.MEMORY -> MemoryScreen(
                    state = state,
                    onSaveNote = viewModel::saveMemoryNote,
                    onDeletePrivateNote = viewModel::deletePrivateNote,
                    onRefresh = viewModel::refreshSpriteData,
                )

                HearthTab.REMINDERS -> RemindersScreen(
                    state = state,
                    onCreateReminder = viewModel::createReminder,
                    onPrepOnDevice = viewModel::prepReminderOnDevice,
                    onDismissPrep = viewModel::dismissReminderPrep,
                    onRefresh = viewModel::refreshSpriteData,
                )

                HearthTab.TIMELINE -> ActivityScreen(
                    state = state,
                    onUndoCheckpoint = viewModel::undoTimelineEvent,
                    onRefresh = viewModel::refreshSpriteData,
                )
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
