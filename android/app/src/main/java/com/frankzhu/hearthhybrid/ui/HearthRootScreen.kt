package com.frankzhu.hearthhybrid.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frankzhu.hearthhybrid.ui.components.WhyBottomSheet
import com.frankzhu.hearthhybrid.ui.screens.ActivityScreen
import com.frankzhu.hearthhybrid.ui.screens.ChatScreen
import com.frankzhu.hearthhybrid.ui.screens.MemoryScreen
import com.frankzhu.hearthhybrid.ui.screens.RemindersScreen
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

private enum class HearthTab(val label: String, val icon: ImageVector) {
    CHAT("Ember", Icons.Rounded.ChatBubble),
    MEMORY("Memory", Icons.Rounded.Bookmark),
    REMINDERS("Reminders", Icons.Rounded.Notifications),
    ACTIVITY("Activity", Icons.Rounded.History),
}

@Composable
fun HearthRootScreen(viewModel: HearthViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(HearthTab.CHAT) }

    Scaffold(
        containerColor = EmberColors.Background,
        bottomBar = {
            NavigationBar(
                containerColor = EmberColors.Surface,
            ) {
                HearthTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = EmberColors.Ember,
                            selectedTextColor = EmberColors.EmberDark,
                            indicatorColor = EmberColors.EmberSoft,
                            unselectedIconColor = EmberColors.TextMuted,
                            unselectedTextColor = EmberColors.TextMuted,
                        ),
                    )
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
                HearthTab.CHAT -> ChatScreen(
                    state = state,
                    onSendMessage = viewModel::sendMessage,
                    onToggleKeepOnDevice = viewModel::toggleKeepOnDevice,
                    onDownloadOnDevice = viewModel::downloadOnDeviceModel,
                    onRefreshOnDeviceStatus = viewModel::refreshOnDeviceStatus,
                    onOpenWhySheet = viewModel::openWhySheet,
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

                HearthTab.ACTIVITY -> ActivityScreen(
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
