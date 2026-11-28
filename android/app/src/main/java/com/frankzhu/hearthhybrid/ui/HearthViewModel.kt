package com.frankzhu.hearthhybrid.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.frankzhu.hearthhybrid.HearthApp
import com.frankzhu.hearthhybrid.ai.OnDeviceDownloadEvent
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.assistant.AssistantResult
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.RouteLogStats
import com.frankzhu.hearthhybrid.data.TimelineEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import kotlin.math.roundToInt

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val result: AssistantResult? = null,
    val error: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class DerivedRoutingSummary(
    val useRemote: Boolean,
    val totalRequests: Int,
    val onDeviceCount: Int,
    val cloudDirectCount: Int,
    val cloudTotalCount: Int,
    val redactedCount: Int,
    val tokensLocal: Int,
    val avgLatencyMs: Int,
)

data class ReminderPrepState(
    val reminder: Reminder,
    val result: AssistantResult? = null,
    val error: String? = null,
    val isLoading: Boolean = false,
)

data class HearthUiState(
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            isUser = false,
            text = "Hi, I'm Ember — your private household helper. Every message shows where it ran: private details stay on your phone, while complex requests are redacted on device before calling Gemini in the cloud.",
        )
    ),
    val isSending: Boolean = false,
    val keepOnDevice: Boolean = false,
    val isOnline: Boolean = true,
    val onDeviceStatus: OnDeviceStatus = OnDeviceStatus.UNKNOWN,
    val downloadProgressLabel: String? = null,
    val selectedWhyMessage: ChatMessage? = null,
    val privateNotes: List<MemoryNote> = emptyList(),
    val syncedNotes: List<MemoryNote> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val timelineEvents: List<TimelineEvent> = emptyList(),
    val routeStats: RouteLogStats = RouteLogStats(),
    val localSessionResults: List<AssistantResult> = emptyList(),
    val isLoadingSprite: Boolean = false,
    val spriteError: String? = null,
    val reminderPrep: ReminderPrepState? = null,
) {
    val allContextNotes: List<MemoryNote>
        get() = privateNotes + syncedNotes

    val derivedRouting: DerivedRoutingSummary
        get() {
            val useRemote = routeStats.totalRequests > 0
            val totalRequests = if (useRemote) routeStats.totalRequests else localSessionResults.size
            val onDeviceCount = if (useRemote) {
                (routeStats.byActualSide["on_device"] ?: 0) +
                    (routeStats.byActualSide["offline_fallback"] ?: 0)
            } else {
                localSessionResults.count {
                    it.actualSide == ActualSide.ON_DEVICE || it.actualSide == ActualSide.OFFLINE_FALLBACK
                }
            }
            val cloudDirectCount = if (useRemote) {
                routeStats.byActualSide["cloud"] ?: 0
            } else {
                localSessionResults.count { it.actualSide == ActualSide.CLOUD }
            }
            val redactedCount = if (useRemote) {
                routeStats.byActualSide["redacted_cloud"] ?: 0
            } else {
                localSessionResults.count { it.actualSide == ActualSide.REDACTED_CLOUD }
            }
            val tokensLocal = if (useRemote) {
                routeStats.tokensKeptLocal
            } else {
                localSessionResults.sumOf { it.tokensLocal }
            }
            val avgLatencyMs = if (useRemote) {
                routeStats.avgLatencyMs.roundToInt()
            } else if (localSessionResults.isNotEmpty()) {
                localSessionResults.map { it.latencyMs }.average().roundToInt()
            } else {
                0
            }
            return DerivedRoutingSummary(
                useRemote = useRemote,
                totalRequests = totalRequests,
                onDeviceCount = onDeviceCount,
                cloudDirectCount = cloudDirectCount,
                cloudTotalCount = cloudDirectCount + redactedCount,
                redactedCount = redactedCount,
                tokensLocal = tokensLocal,
                avgLatencyMs = avgLatencyMs,
            )
        }
}

class HearthViewModel(
    private val app: HearthApp,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HearthUiState(
            isOnline = app.networkMonitor.isOnline.value,
            privateNotes = app.privateMemoryStore.loadAll(),
        )
    )
    val uiState: StateFlow<HearthUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            app.networkMonitor.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        refreshOnDeviceStatus()
        refreshSpriteData()
    }

    fun toggleKeepOnDevice(enabled: Boolean) {
        _uiState.update { it.copy(keepOnDevice = enabled) }
    }

    fun openWhySheet(message: ChatMessage) {
        if (message.result != null) {
            _uiState.update { it.copy(selectedWhyMessage = message) }
        }
    }

    fun dismissWhySheet() {
        _uiState.update { it.copy(selectedWhyMessage = null) }
    }

    fun refreshOnDeviceStatus() {
        viewModelScope.launch {
            val status = app.hybridAi.checkOnDeviceStatus()
            _uiState.update {
                it.copy(
                    onDeviceStatus = status,
                    downloadProgressLabel = if (status == OnDeviceStatus.AVAILABLE) null else it.downloadProgressLabel,
                )
            }
        }
    }

    fun downloadOnDeviceModel() {
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    onDeviceStatus = OnDeviceStatus.DOWNLOADING,
                    downloadProgressLabel = "Starting download…",
                )
            }
            app.hybridAi.downloadOnDeviceModel().collect { event ->
                when (event) {
                    is OnDeviceDownloadEvent.Started -> {
                        _uiState.update {
                            it.copy(
                                onDeviceStatus = OnDeviceStatus.DOWNLOADING,
                                downloadProgressLabel = "Downloading…",
                            )
                        }
                    }

                    is OnDeviceDownloadEvent.InProgress -> {
                        val label = event.bytesDownloaded?.let { bytes ->
                            val mb = bytes / (1024.0 * 1024.0)
                            String.format("Downloading (%.1f MB)…", mb)
                        } ?: "Downloading…"
                        _uiState.update {
                            it.copy(
                                onDeviceStatus = OnDeviceStatus.DOWNLOADING,
                                downloadProgressLabel = label,
                            )
                        }
                    }

                    is OnDeviceDownloadEvent.Completed -> {
                        _uiState.update {
                            it.copy(
                                onDeviceStatus = OnDeviceStatus.AVAILABLE,
                                downloadProgressLabel = null,
                            )
                        }
                    }

                    is OnDeviceDownloadEvent.Failed -> {
                        val refreshed = app.hybridAi.checkOnDeviceStatus()
                        _uiState.update {
                            it.copy(
                                onDeviceStatus = refreshed,
                                downloadProgressLabel = event.message,
                            )
                        }
                    }
                }
            }
        }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.isSending) return

        val userMsg = ChatMessage(isUser = true, text = prompt)
        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                isSending = true,
            )
        }

        viewModelScope.launch {
            val snapshot = _uiState.value
            val onlineNow = app.networkMonitor.checkCurrentlyOnline()
            _uiState.update { it.copy(isOnline = onlineNow) }

            try {
                val result = app.assistant.run(
                    prompt = prompt,
                    keepOnDevice = snapshot.keepOnDevice,
                    online = onlineNow,
                    contextNotes = snapshot.allContextNotes,
                )
                val replyMsg = ChatMessage(
                    isUser = false,
                    text = result.text,
                    result = result,
                )
                _uiState.update {
                    it.copy(
                        messages = it.messages + replyMsg,
                        isSending = false,
                        localSessionResults = it.localSessionResults + result,
                    )
                }
                if (onlineNow) {
                    refreshRouteStatsQuietly()
                }
            } catch (t: Throwable) {
                val friendly = buildErrorMessage(t, snapshot.keepOnDevice, onlineNow)
                val errMsg = ChatMessage(
                    isUser = false,
                    text = friendly,
                    error = t.message ?: t.javaClass.simpleName,
                )
                _uiState.update {
                    it.copy(
                        messages = it.messages + errMsg,
                        isSending = false,
                    )
                }
            }
        }
    }

    fun refreshSpriteData() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingSprite = true,
                    spriteError = null,
                    privateNotes = app.privateMemoryStore.loadAll(),
                )
            }
            try {
                val notes = app.spriteClient.listMemory()
                val reminders = app.spriteClient.listReminders()
                val timeline = app.spriteClient.listTimeline()
                val stats = app.spriteClient.getRouteLog()
                _uiState.update {
                    it.copy(
                        syncedNotes = notes,
                        reminders = reminders,
                        timelineEvents = timeline,
                        routeStats = stats,
                        isLoadingSprite = false,
                        spriteError = null,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingSprite = false,
                        spriteError = "Sprite unavailable (${app.spriteClient.baseUrl}): ${t.message ?: "offline"}",
                    )
                }
            }
        }
    }

    fun saveMemoryNote(
        key: String,
        value: String,
        tagsRaw: String,
        isPrivate: Boolean,
    ) {
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        if (cleanKey.isEmpty() || cleanValue.isEmpty()) return

        val tags = tagsRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (isPrivate) {
            val updated = app.privateMemoryStore.upsert(cleanKey, cleanValue, tags)
            _uiState.update { it.copy(privateNotes = updated) }
            return
        }

        viewModelScope.launch {
            try {
                app.spriteClient.putMemory(
                    MemoryNote(
                        key = cleanKey,
                        value = cleanValue,
                        tags = tags,
                        isPrivate = false,
                    )
                )
                refreshSpriteData()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(spriteError = "Could not sync note to Sprite: ${t.message}")
                }
            }
        }
    }

    fun deletePrivateNote(key: String) {
        val updated = app.privateMemoryStore.delete(key)
        _uiState.update { it.copy(privateNotes = updated) }
    }

    fun createReminder(
        title: String,
        body: String,
        dueInMinutes: Long,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val dueAtIso = Instant.now().plusSeconds(dueInMinutes * 60L).toString()

        viewModelScope.launch {
            try {
                app.spriteClient.createReminder(
                    title = cleanTitle,
                    body = body.trim(),
                    dueAtIso = dueAtIso,
                )
                refreshSpriteData()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(spriteError = "Could not create reminder: ${t.message}")
                }
            }
        }
    }

    fun prepReminderOnDevice(reminder: Reminder) {
        _uiState.update {
            it.copy(reminderPrep = ReminderPrepState(reminder = reminder, isLoading = true))
        }
        viewModelScope.launch {
            val snapshot = _uiState.value
            try {
                val res = app.assistant.runReminderPrep(
                    reminder = reminder,
                    online = app.networkMonitor.checkCurrentlyOnline(),
                    contextNotes = snapshot.allContextNotes,
                )
                _uiState.update {
                    it.copy(
                        reminderPrep = ReminderPrepState(
                            reminder = reminder,
                            result = res,
                            isLoading = false,
                        ),
                        localSessionResults = it.localSessionResults + res,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        reminderPrep = ReminderPrepState(
                            reminder = reminder,
                            error = t.message ?: "On-device model unavailable for prep summary.",
                            isLoading = false,
                        )
                    )
                }
            }
        }
    }

    fun dismissReminderPrep() {
        _uiState.update { it.copy(reminderPrep = null) }
    }

    fun undoTimelineEvent(checkpointId: String) {
        viewModelScope.launch {
            try {
                app.spriteClient.undoCheckpoint(checkpointId)
                refreshSpriteData()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(spriteError = "Undo failed: ${t.message}")
                }
            }
        }
    }

    private fun refreshRouteStatsQuietly() {
        viewModelScope.launch {
            try {
                val stats = app.spriteClient.getRouteLog()
                _uiState.update { it.copy(routeStats = stats) }
            } catch (_: Throwable) {
                // Ignore background refresh failures
            }
        }
    }

    private fun buildErrorMessage(
        error: Throwable,
        keepOnDevice: Boolean,
        online: Boolean,
    ): String {
        android.util.Log.e("HearthAI", "request failed", error)
        val raw = error.message ?: error.javaClass.simpleName
        return when {
            keepOnDevice || !online ->
                "On-device Gemini Nano could not run this request ($raw). If your device supports Gemini Nano, check the status chip above and tap Download."
            else ->
                "Ember couldn't complete this request ($raw). Confirm google-services.json and your Firebase App Check debug token are registered."
        }
    }
}

class HearthViewModelFactory(
    private val app: HearthApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HearthViewModel::class.java)) {
            return HearthViewModel(app) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
