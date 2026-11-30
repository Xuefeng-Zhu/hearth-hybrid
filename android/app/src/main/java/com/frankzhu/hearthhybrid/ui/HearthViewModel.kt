package com.frankzhu.hearthhybrid.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.frankzhu.hearthhybrid.HearthApp
import com.frankzhu.hearthhybrid.ai.CloudFunctionCalling
import com.frankzhu.hearthhybrid.ai.OnDeviceDownloadEvent
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.assistant.AssistantResult
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.GeocodedCity
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.core.ToolApprovalProposal
import com.frankzhu.hearthhybrid.data.Artifact
import com.frankzhu.hearthhybrid.data.ChatThread
import com.frankzhu.hearthhybrid.data.FeedSection
import com.frankzhu.hearthhybrid.data.Goal
import com.frankzhu.hearthhybrid.data.InboxMessageDetail
import com.frankzhu.hearthhybrid.data.InboxMessageSummary
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.ReminderRun
import com.frankzhu.hearthhybrid.data.RouteLogStats
import com.frankzhu.hearthhybrid.data.Skill
import com.frankzhu.hearthhybrid.data.SpriteHttpException
import com.frankzhu.hearthhybrid.data.ThreadSearchResult
import com.frankzhu.hearthhybrid.data.TimelineEvent
import com.frankzhu.hearthhybrid.data.ToolsStatus
import com.frankzhu.hearthhybrid.data.WeatherResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

enum class WeatherLocationMode {
    LOCATION,
    CITY,
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val result: AssistantResult? = null,
    val error: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val fromThread: Boolean = false,
    val persistedBadge: String? = null,
    val persistedRoute: String? = null,
)

enum class EmailDraftStage {
    PENDING,
    SENDING,
    SENT,
    FAILED,
    CANCELLED,
}

data class EmailDraftUiState(
    val stage: EmailDraftStage = EmailDraftStage.PENDING,
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

enum class ApprovalStage {
    PENDING,
    APPROVING,
    APPROVED,
    DECLINED,
    FAILED,
}

data class ApprovalUiState(
    val stage: ApprovalStage = ApprovalStage.PENDING,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val checkpointId: String? = null,
)

data class InboxReplyUiState(
    val isSending: Boolean = false,
    val sent: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

data class HearthSnackbarMessage(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val undoCheckpointId: String? = null,
    val relatedMessageId: String? = null,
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
    val toolsStatus: ToolsStatus? = null,
    val weather: WeatherResponse? = null,
    val weatherLocationLabel: String = HearthHelpers.DEFAULT_WEATHER_LABEL,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
    val inboxAddress: String? = null,
    val inboxMessages: List<InboxMessageSummary> = emptyList(),
    val inboxDetails: Map<String, InboxMessageDetail> = emptyMap(),
    val selectedInboxMessageId: String? = null,
    val isLoadingInbox: Boolean = false,
    val isLoadingInboxDetail: Boolean = false,
    val inboxDisabled: Boolean = false,
    val inboxError: String? = null,
    val skills: List<Skill> = emptyList(),
    val isLoadingSkills: Boolean = false,
    val skillsError: String? = null,
    val artifacts: List<Artifact> = emptyList(),
    val isLoadingArtifacts: Boolean = false,
    val artifactsError: String? = null,
    val emailDraftStates: Map<String, EmailDraftUiState> = emptyMap(),
    val savingReplyIds: Set<String> = emptySet(),
    val savedReplyIds: Set<String> = emptySet(),
    val snackbarMessage: HearthSnackbarMessage? = null,
    val showEmail: Boolean = true,
    val weatherMode: WeatherLocationMode = WeatherLocationMode.LOCATION,
    val weatherCityLabel: String = "",
    val weatherCityLat: Double? = null,
    val weatherCityLon: Double? = null,
    val isGeocodingCity: Boolean = false,
    val weatherGeocodeError: String? = null,
    val spriteDeviceLabel: String? = null,
    val threads: List<ChatThread> = emptyList(),
    val currentThreadId: String? = null,
    val currentThreadTitle: String = "Main",
    val isLoadingThreadMessages: Boolean = false,
    val threadSearchResults: List<ThreadSearchResult> = emptyList(),
    val approvalStates: Map<String, ApprovalUiState> = emptyMap(),
    val reminderRuns: List<ReminderRun> = emptyList(),
    val isLoadingReminderRuns: Boolean = false,
    val inboxReplyStates: Map<String, InboxReplyUiState> = emptyMap(),
    val goals: List<Goal> = emptyList(),
    val isLoadingGoals: Boolean = false,
    val feedTopics: List<String> = HearthHelpers.DEFAULT_FEED_TOPICS,
    val feedSections: List<FeedSection> = emptyList(),
    val isLoadingFeed: Boolean = false,
) {
    val allContextNotes: List<MemoryNote>
        get() = privateNotes + syncedNotes

    val mainThread: ChatThread?
        get() = threads.firstOrNull { it.title.equals("Main", ignoreCase = true) }

    val sideThreads: List<ChatThread>
        get() = threads
            .filter { it.id != mainThread?.id }
            .sortedWith(
                compareByDescending<ChatThread> { it.pinned }
                    .thenByDescending { it.updatedAt }
            )

    val isMainThreadSelected: Boolean
        get() = (currentThreadId == null && currentThreadTitle.equals("Main", ignoreCase = true)) ||
            (mainThread != null && currentThreadId == mainThread?.id)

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

    private val settingsPrefs = app.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(buildInitialUiState())
    val uiState: StateFlow<HearthUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null

    init {
        CloudFunctionCalling.showEmailEnabled = _uiState.value.showEmail
        viewModelScope.launch {
            app.networkMonitor.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (online) {
                    refreshToolsStatusQuietly()
                }
            }
        }
        refreshOnDeviceStatus()
        refreshSpriteData()
    }

    private fun buildInitialUiState(): HearthUiState {
        val keepOnDevice = settingsPrefs.getBoolean(KEY_KEEP_ON_DEVICE, false)
        val showEmail = settingsPrefs.getBoolean(KEY_SHOW_EMAIL, true)
        val rawMode = settingsPrefs.getString(KEY_WEATHER_MODE, "location")
        val weatherMode = if (rawMode == "city") WeatherLocationMode.CITY else WeatherLocationMode.LOCATION
        val savedCity = settingsPrefs.getString(KEY_WEATHER_CITY, "")?.trim().orEmpty()
        val rawLat = settingsPrefs.getString(KEY_WEATHER_LAT, null)?.toDoubleOrNull()
        val rawLon = settingsPrefs.getString(KEY_WEATHER_LON, null)?.toDoubleOrNull()
        val validCoords = rawLat != null && rawLon != null &&
            rawLat.isFinite() && rawLon.isFinite() &&
            rawLat in -90.0..90.0 && rawLon in -180.0..180.0
        val cityLat = if (validCoords) rawLat else null
        val cityLon = if (validCoords) rawLon else null
        val initialWeatherLabel = if (weatherMode == WeatherLocationMode.CITY && cityLat != null && cityLon != null && savedCity.isNotEmpty()) {
            savedCity
        } else {
            HearthHelpers.DEFAULT_WEATHER_LABEL
        }

        return HearthUiState(
            keepOnDevice = keepOnDevice,
            isOnline = app.networkMonitor.isOnline.value,
            privateNotes = app.privateMemoryStore.loadAll(),
            weatherLocationLabel = initialWeatherLabel,
            showEmail = showEmail,
            weatherMode = weatherMode,
            weatherCityLabel = savedCity,
            weatherCityLat = cityLat,
            weatherCityLon = cityLon,
            spriteDeviceLabel = app.spriteClient.deviceId,
        )
    }

    fun toggleKeepOnDevice(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_KEEP_ON_DEVICE, enabled).apply()
        _uiState.update { it.copy(keepOnDevice = enabled) }
    }

    fun setShowEmail(enabled: Boolean) {
        CloudFunctionCalling.showEmailEnabled = enabled
        settingsPrefs.edit().putBoolean(KEY_SHOW_EMAIL, enabled).apply()
        _uiState.update { it.copy(showEmail = enabled) }
        if (enabled && _uiState.value.isOnline) {
            refreshInbox()
        }
    }

    fun setWeatherMode(mode: WeatherLocationMode) {
        when (mode) {
            WeatherLocationMode.LOCATION -> {
                settingsPrefs.edit().putString(KEY_WEATHER_MODE, "location").apply()
                _uiState.update {
                    it.copy(
                        weatherMode = WeatherLocationMode.LOCATION,
                        weatherGeocodeError = null,
                    )
                }
                refreshWeather()
            }

            WeatherLocationMode.CITY -> {
                val snapshot = _uiState.value
                val hasCoords = snapshot.weatherCityLat != null && snapshot.weatherCityLon != null
                if (hasCoords) {
                    settingsPrefs.edit().putString(KEY_WEATHER_MODE, "city").apply()
                }
                _uiState.update {
                    it.copy(
                        weatherMode = WeatherLocationMode.CITY,
                        weatherGeocodeError = null,
                    )
                }
                if (hasCoords) {
                    refreshWeather()
                }
            }
        }
    }

    fun saveWeatherCity(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    weatherMode = WeatherLocationMode.CITY,
                    weatherGeocodeError = "Enter a city name to look up.",
                )
            }
            return
        }

        if (_uiState.value.isGeocodingCity) return

        _uiState.update {
            it.copy(
                weatherMode = WeatherLocationMode.CITY,
                isGeocodingCity = true,
                weatherGeocodeError = null,
            )
        }

        viewModelScope.launch {
            try {
                val resolved = fetchGeocodedCity(trimmed)
                if (resolved == null) {
                    _uiState.update {
                        it.copy(
                            isGeocodingCity = false,
                            weatherGeocodeError = "No matching city found. Try another city name.",
                        )
                    }
                    return@launch
                }

                settingsPrefs.edit()
                    .putString(KEY_WEATHER_MODE, "city")
                    .putString(KEY_WEATHER_CITY, resolved.label)
                    .putString(KEY_WEATHER_LAT, resolved.lat.toString())
                    .putString(KEY_WEATHER_LON, resolved.lon.toString())
                    .apply()

                _uiState.update {
                    it.copy(
                        weatherMode = WeatherLocationMode.CITY,
                        weatherCityLabel = resolved.label,
                        weatherCityLat = resolved.lat,
                        weatherCityLon = resolved.lon,
                        weatherLocationLabel = resolved.label,
                        isGeocodingCity = false,
                        weatherGeocodeError = null,
                    )
                }
                refreshWeather()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isGeocodingCity = false,
                        weatherGeocodeError = t.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Could not look up that city right now.",
                    )
                }
            }
        }
    }

    private suspend fun fetchGeocodedCity(query: String): GeocodedCity? = withContext(Dispatchers.IO) {
        val urlStr = HearthHelpers.buildGeocodeUrl(query)
        if (urlStr.isEmpty()) return@withContext null
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IOException("Geocoding failed ($code)")
            }
            HearthHelpers.parseGeocodeResponse(body)
        } finally {
            conn.disconnect()
        }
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
                            String.format(Locale.US, "Downloading (%.1f MB)…", mb)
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
        sendMessage(
            rawPrompt = rawPrompt,
            initialRedactionMapping = emptyMap(),
            forceSensitive = false,
        )
    }

    fun sendMessage(
        rawPrompt: String,
        initialRedactionMapping: Map<String, String>,
        forceSensitive: Boolean,
    ) {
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
                    initialRedactionMapping = initialRedactionMapping,
                    forceSensitive = forceSensitive,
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
                        toolsStatus = app.spriteClient.toolsStatus ?: it.toolsStatus,
                    )
                }
                if (onlineNow) {
                    refreshRouteStatsQuietly()
                    if (!snapshot.keepOnDevice) {
                        persistTurnToThreadQuietly(
                            userText = prompt,
                            result = result,
                            initialThreadId = snapshot.currentThreadId,
                            initialThreadTitle = snapshot.currentThreadTitle,
                        )
                    }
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

    /**
     * Explicitly sends an email draft ONLY when the user taps Send on an EmailDraftCard.
     * Never auto-sends.
     */
    fun sendEmailDraft(
        draftId: String,
        to: String,
        subject: String,
        body: String,
    ) {
        val cleanTo = to.trim()
        val cleanSubject = subject.trim()
        val cleanBody = body.trim()

        if (cleanTo.isEmpty() || cleanSubject.isEmpty() || cleanBody.isEmpty()) {
            _uiState.update { state ->
                state.copy(
                    emailDraftStates = state.emailDraftStates + (
                        draftId to EmailDraftUiState(
                            stage = EmailDraftStage.FAILED,
                            statusMessage = "Recipient, subject, and message body are required.",
                            isError = true,
                        )
                    )
                )
            }
            return
        }

        val currentStage = _uiState.value.emailDraftStates[draftId]?.stage
        if (currentStage == EmailDraftStage.SENDING || currentStage == EmailDraftStage.SENT) {
            return
        }

        _uiState.update { state ->
            state.copy(
                emailDraftStates = state.emailDraftStates + (
                    draftId to EmailDraftUiState(
                        stage = EmailDraftStage.SENDING,
                        statusMessage = "Sending email…",
                        isError = false,
                    )
                )
            )
        }

        viewModelScope.launch {
            try {
                val res = app.spriteClient.sendEmail(
                    to = cleanTo,
                    subject = cleanSubject,
                    text = cleanBody,
                )
                if (res.sent) {
                    val recipient = res.to.ifBlank { cleanTo }
                    _uiState.update { state ->
                        state.copy(
                            emailDraftStates = state.emailDraftStates + (
                                draftId to EmailDraftUiState(
                                    stage = EmailDraftStage.SENT,
                                    statusMessage = "Sent to $recipient.",
                                    isError = false,
                                )
                            )
                        )
                    }
                    refreshTimelineQuietly()
                } else {
                    _uiState.update { state ->
                        state.copy(
                            emailDraftStates = state.emailDraftStates + (
                                draftId to EmailDraftUiState(
                                    stage = EmailDraftStage.FAILED,
                                    statusMessage = "Failed to send email.",
                                    isError = true,
                                )
                            )
                        )
                    }
                }
            } catch (err: SpriteHttpException) {
                val friendly = if (err.statusCode == 403) {
                    "Email is turned off on this server"
                } else {
                    err.detail.ifBlank { err.message ?: "Failed to send email." }
                }
                _uiState.update { state ->
                    state.copy(
                        emailDraftStates = state.emailDraftStates + (
                            draftId to EmailDraftUiState(
                                stage = EmailDraftStage.FAILED,
                                statusMessage = friendly,
                                isError = true,
                            )
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        emailDraftStates = state.emailDraftStates + (
                            draftId to EmailDraftUiState(
                                stage = EmailDraftStage.FAILED,
                                statusMessage = t.message ?: "Failed to send email.",
                                isError = true,
                            )
                        )
                    )
                }
            }
        }
    }

    fun cancelEmailDraft(draftId: String) {
        _uiState.update { state ->
            state.copy(
                emailDraftStates = state.emailDraftStates + (
                    draftId to EmailDraftUiState(
                        stage = EmailDraftStage.CANCELLED,
                        statusMessage = "Draft cancelled — nothing was sent.",
                        isError = false,
                    )
                )
            )
        }
    }

    /**
     * Saves an assistant reply as a Sprite Artifact strictly when HearthHelpers permits
     * (cloud/hybrid, non-private, non-redacted). Emits a Snackbar with timeline Undo.
     */
    fun saveReplyAsArtifact(message: ChatMessage) {
        val res = message.result ?: return
        val maySave = HearthHelpers.canSaveReply(
            route = res.routeDecision.route,
            actualSide = res.actualSide,
            sensitive = res.classifier.sensitive,
            keepOnDevice = res.routeDecision.ruleId == "user_keep_on_device",
            ruleId = res.routeDecision.ruleId,
            text = message.text,
        )
        if (!maySave) return

        val snapshot = _uiState.value
        if (message.id in snapshot.savingReplyIds || message.id in snapshot.savedReplyIds) return

        _uiState.update { it.copy(savingReplyIds = it.savingReplyIds + message.id) }

        viewModelScope.launch {
            try {
                val title = HearthHelpers.inferArtifactTitle(message.text)
                val kind = HearthHelpers.inferArtifactKind(message.text)
                val created = app.spriteClient.createArtifact(
                    title = title,
                    kind = kind,
                    content = message.text,
                )
                val latestArtifacts = runCatching { app.spriteClient.artifacts() }.getOrNull()
                val latestTimeline = runCatching { app.spriteClient.listTimeline() }.getOrNull()
                val resolvedCheckpointId = created.checkpointId
                    ?: latestTimeline?.firstOrNull {
                        !it.undone &&
                            created.artifact.id.isNotBlank() &&
                            it.entityId == created.artifact.id
                    }?.id

                val truncatedTitle = if (title.length > 38) "${title.take(38)}…" else title
                _uiState.update { state ->
                    state.copy(
                        savingReplyIds = state.savingReplyIds - message.id,
                        savedReplyIds = state.savedReplyIds + message.id,
                        artifacts = latestArtifacts ?: (listOf(created.artifact) + state.artifacts),
                        timelineEvents = latestTimeline ?: state.timelineEvents,
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Saved \"$truncatedTitle\" to Artifacts",
                            undoCheckpointId = resolvedCheckpointId,
                            relatedMessageId = message.id,
                        ),
                    )
                }
            } catch (err: SpriteHttpException) {
                val detail = err.detail.ifBlank { err.message ?: "Sprite unavailable" }
                _uiState.update { state ->
                    state.copy(
                        savingReplyIds = state.savingReplyIds - message.id,
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Could not save artifact: $detail",
                        ),
                    )
                }
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        savingReplyIds = state.savingReplyIds - message.id,
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Could not save artifact: ${t.message ?: "offline"}",
                        ),
                    )
                }
            }
        }
    }

    fun undoSnackbarAction(
        checkpointId: String,
        relatedMessageId: String? = null,
    ) {
        viewModelScope.launch {
            try {
                app.spriteClient.undoCheckpoint(checkpointId)
                _uiState.update { state ->
                    val approvalId = relatedMessageId?.removePrefix("approval:")
                        ?.takeIf { relatedMessageId.startsWith("approval:") }
                    state.copy(
                        savedReplyIds = if (relatedMessageId != null && approvalId == null) {
                            state.savedReplyIds - relatedMessageId
                        } else {
                            state.savedReplyIds
                        },
                        approvalStates = if (approvalId != null) {
                            state.approvalStates - approvalId
                        } else {
                            state.approvalStates
                        },
                        snackbarMessage = HearthSnackbarMessage(message = "Change undone"),
                    )
                }
                refreshSpriteData()
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Could not undo: ${t.message ?: "error"}",
                        )
                    )
                }
            }
        }
    }

    fun consumeSnackbarMessage(id: String) {
        _uiState.update { state ->
            if (state.snackbarMessage?.id == id) {
                state.copy(snackbarMessage = null)
            } else {
                state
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
                        spriteDeviceLabel = app.spriteClient.deviceId,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingSprite = false,
                        spriteError = "Sprite unavailable (${app.spriteClient.baseUrl}): ${t.message ?: "offline"}",
                        spriteDeviceLabel = app.spriteClient.deviceId,
                    )
                }
            }
        }
        refreshToolsStatusQuietly()
        refreshWeather()
        if (_uiState.value.showEmail) {
            refreshInbox()
        }
        refreshSkills()
        refreshArtifacts()
        refreshThreads()
        refreshReminderRuns()
        refreshGoals()
        refreshFeed()
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val snapshot = _uiState.value
            val useCity = snapshot.weatherMode == WeatherLocationMode.CITY &&
                snapshot.weatherCityLat != null &&
                snapshot.weatherCityLon != null
            val targetLat = if (useCity) snapshot.weatherCityLat!! else HearthHelpers.DEFAULT_WEATHER_LAT
            val targetLon = if (useCity) snapshot.weatherCityLon!! else HearthHelpers.DEFAULT_WEATHER_LON
            val targetLabel = if (useCity) {
                snapshot.weatherCityLabel.ifBlank { HearthHelpers.DEFAULT_WEATHER_LABEL }
            } else {
                HearthHelpers.DEFAULT_WEATHER_LABEL
            }

            _uiState.update {
                it.copy(
                    isLoadingWeather = true,
                    weatherError = null,
                )
            }
            try {
                val data = app.spriteClient.weather(
                    lat = targetLat,
                    lon = targetLon,
                )
                _uiState.update {
                    it.copy(
                        weather = data,
                        weatherLocationLabel = targetLabel,
                        isLoadingWeather = false,
                        weatherError = null,
                    )
                }
            } catch (err: SpriteHttpException) {
                _uiState.update {
                    it.copy(
                        isLoadingWeather = false,
                        weatherError = err.detail.ifBlank { err.message ?: "Forecast unavailable." },
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingWeather = false,
                        weatherError = t.message ?: "Forecast unavailable.",
                    )
                }
            }
        }
    }

    fun refreshInbox() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingInbox = true,
                    inboxError = null,
                )
            }
            try {
                val data = app.spriteClient.inbox()
                val currentSelected = _uiState.value.selectedInboxMessageId
                val validSelected = currentSelected?.takeIf { sel ->
                    data.messages.any { it.id == sel }
                }
                _uiState.update {
                    it.copy(
                        inboxAddress = data.address,
                        inboxMessages = data.messages,
                        selectedInboxMessageId = validSelected,
                        isLoadingInbox = false,
                        inboxDisabled = false,
                        inboxError = null,
                    )
                }
                if (validSelected != null && validSelected !in _uiState.value.inboxDetails) {
                    fetchInboxDetail(validSelected)
                }
            } catch (err: SpriteHttpException) {
                val isDisabled = err.statusCode == 403
                _uiState.update {
                    it.copy(
                        isLoadingInbox = false,
                        inboxDisabled = isDisabled,
                        inboxError = if (isDisabled) {
                            "Email is turned off on this server"
                        } else {
                            err.detail.ifBlank { err.message ?: "Could not load inbox." }
                        },
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingInbox = false,
                        inboxError = t.message ?: "Could not load inbox.",
                    )
                }
            }
        }
    }

    fun selectInboxMessage(id: String?) {
        _uiState.update { it.copy(selectedInboxMessageId = id) }
        if (id != null && id !in _uiState.value.inboxDetails) {
            viewModelScope.launch {
                fetchInboxDetail(id)
            }
        }
    }

    private suspend fun fetchInboxDetail(id: String): InboxMessageDetail? {
        _uiState.update { it.copy(isLoadingInboxDetail = true) }
        return try {
            val detail = app.spriteClient.inboxMessage(id)
            _uiState.update { state ->
                state.copy(
                    inboxDetails = state.inboxDetails + (id to detail),
                    isLoadingInboxDetail = false,
                )
            }
            detail
        } catch (_: Throwable) {
            _uiState.update { it.copy(isLoadingInboxDetail = false) }
            null
        }
    }

    /**
     * Builds a locally-redacted prompt for an inbox message and sends it via [sendMessage].
     */
    fun askAboutInboxMessage(summary: InboxMessageSummary) {
        if (_uiState.value.isSending) return
        viewModelScope.launch {
            val cached = _uiState.value.inboxDetails[summary.id]
            val detail = if (cached == null && summary.id.isNotBlank() && _uiState.value.isOnline) {
                fetchInboxDetail(summary.id)
            } else {
                cached
            }
            val from = detail?.from?.ifBlank { summary.from } ?: summary.from
            val subject = detail?.subject?.ifBlank { summary.subject } ?: summary.subject
            val body = detail?.text?.ifBlank { summary.preview } ?: summary.preview

            val redacted = HearthHelpers.buildRedactedEmailPrompt(
                from = from,
                subject = subject,
                bodyOrPreview = body,
            )
            sendMessage(
                rawPrompt = redacted.prompt,
                initialRedactionMapping = redacted.mapping,
                forceSensitive = true,
            )
        }
    }

    fun refreshSkills() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSkills = true, skillsError = null) }
            try {
                val list = app.spriteClient.skills()
                _uiState.update {
                    it.copy(
                        skills = list,
                        isLoadingSkills = false,
                        skillsError = null,
                    )
                }
            } catch (err: SpriteHttpException) {
                _uiState.update {
                    it.copy(
                        isLoadingSkills = false,
                        skillsError = err.detail.ifBlank { err.message ?: "Could not load skills." },
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingSkills = false,
                        skillsError = t.message ?: "Could not load skills.",
                    )
                }
            }
        }
    }

    fun refreshArtifacts() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingArtifacts = true, artifactsError = null) }
            try {
                val list = app.spriteClient.artifacts()
                _uiState.update {
                    it.copy(
                        artifacts = list,
                        isLoadingArtifacts = false,
                        artifactsError = null,
                    )
                }
            } catch (err: SpriteHttpException) {
                _uiState.update {
                    it.copy(
                        isLoadingArtifacts = false,
                        artifactsError = err.detail.ifBlank { err.message ?: "Could not load artifacts." },
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingArtifacts = false,
                        artifactsError = t.message ?: "Could not load artifacts.",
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
        kind: String = "note",
    ) {
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        if (cleanKey.isEmpty() || cleanValue.isEmpty()) return

        val cleanKind = HearthHelpers.normalizeMemoryKind(kind)
        val tags = tagsRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (isPrivate) {
            val updated = app.privateMemoryStore.upsert(
                key = cleanKey,
                value = cleanValue,
                tags = tags,
                kind = cleanKind,
            )
            _uiState.update { it.copy(privateNotes = updated) }
            return
        }

        viewModelScope.launch {
            try {
                val saved = app.spriteClient.putMemory(
                    MemoryNote(
                        key = cleanKey,
                        value = cleanValue,
                        tags = tags,
                        isPrivate = false,
                        kind = cleanKind,
                    )
                )
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Saved \"${saved.key}\" to ${HearthHelpers.memoryKindLabel(saved.kind)}",
                            undoCheckpointId = saved.checkpointId,
                        )
                    )
                }
                refreshSpriteData()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors to keep UI working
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
        repeat: String = "none",
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val dueAtIso = Instant.now().plusSeconds(dueInMinutes * 60L).toString()

        viewModelScope.launch {
            try {
                val created = app.spriteClient.createReminder(
                    title = cleanTitle,
                    body = body.trim(),
                    dueAtIso = dueAtIso,
                    repeat = repeat,
                )
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Scheduled \"${created.title}\"",
                            undoCheckpointId = created.checkpointId,
                        )
                    )
                }
                refreshSpriteData()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(spriteError = "Could not create reminder: ${t.message}")
                }
            }
        }
    }

    fun cancelReminder(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch {
            try {
                val res = app.spriteClient.cancelReminder(id)
                _uiState.update { state ->
                    state.copy(
                        reminders = state.reminders.map { rem ->
                            if (rem.id == id) rem.copy(status = "cancelled") else rem
                        },
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Reminder cancelled",
                            undoCheckpointId = res.checkpointId,
                        ),
                    )
                }
                refreshRemindersAndRunsQuietly()
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    fun refreshReminderRuns() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReminderRuns = true) }
            try {
                val runs = app.spriteClient.listReminderRuns(limit = 50)
                _uiState.update {
                    it.copy(
                        reminderRuns = runs,
                        isLoadingReminderRuns = false,
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingReminderRuns = false) }
            }
        }
    }

    private fun refreshRemindersAndRunsQuietly() {
        viewModelScope.launch {
            runCatching { app.spriteClient.listReminders() }.onSuccess { list ->
                _uiState.update { it.copy(reminders = list) }
            }
            runCatching { app.spriteClient.listReminderRuns(limit = 50) }.onSuccess { runs ->
                _uiState.update { it.copy(reminderRuns = runs) }
            }
        }
    }

    /**
     * Approves a proposed `create_reminder` or `save_memory` tool call ONLY on explicit user tap.
     */
    fun approveToolProposal(proposal: ToolApprovalProposal) {
        val currentStage = _uiState.value.approvalStates[proposal.id]?.stage
        if (currentStage == ApprovalStage.APPROVING || currentStage == ApprovalStage.APPROVED) {
            return
        }

        _uiState.update { state ->
            state.copy(
                approvalStates = state.approvalStates + (
                    proposal.id to ApprovalUiState(
                        stage = ApprovalStage.APPROVING,
                        statusMessage = "Saving…",
                        isError = false,
                    )
                )
            )
        }

        viewModelScope.launch {
            try {
                when (proposal) {
                    is ToolApprovalProposal.CreateReminderProposal -> {
                        val created = app.spriteClient.createReminder(
                            title = proposal.title,
                            body = "",
                            dueAtIso = proposal.dueAt,
                            repeat = proposal.repeat,
                        )
                        val latestTimeline = runCatching { app.spriteClient.listTimeline() }.getOrNull()
                        val checkpointId = created.checkpointId
                            ?: latestTimeline?.firstOrNull {
                                !it.undone && created.id.isNotBlank() && it.entityId == created.id
                            }?.id

                        _uiState.update { state ->
                            state.copy(
                                approvalStates = state.approvalStates + (
                                    proposal.id to ApprovalUiState(
                                        stage = ApprovalStage.APPROVED,
                                        statusMessage = "Scheduled reminder.",
                                        isError = false,
                                        checkpointId = checkpointId,
                                    )
                                ),
                                timelineEvents = latestTimeline ?: state.timelineEvents,
                                snackbarMessage = HearthSnackbarMessage(
                                    message = "Scheduled \"${created.title}\"",
                                    undoCheckpointId = checkpointId,
                                    relatedMessageId = "approval:${proposal.id}",
                                ),
                            )
                        }
                        refreshRemindersAndRunsQuietly()
                    }

                    is ToolApprovalProposal.SaveMemoryProposal -> {
                        val cleanKind = HearthHelpers.normalizeMemoryKind(proposal.kind)
                        val saved = app.spriteClient.putMemory(
                            MemoryNote(
                                key = proposal.key,
                                value = proposal.value,
                                kind = cleanKind,
                                isPrivate = false,
                            )
                        )
                        val latestTimeline = runCatching { app.spriteClient.listTimeline() }.getOrNull()
                        val checkpointId = saved.checkpointId
                            ?: latestTimeline?.firstOrNull {
                                !it.undone && saved.key.isNotBlank() && it.entityId == saved.key
                            }?.id
                        val kindLabel = HearthHelpers.memoryKindLabel(saved.kind)

                        _uiState.update { state ->
                            state.copy(
                                approvalStates = state.approvalStates + (
                                    proposal.id to ApprovalUiState(
                                        stage = ApprovalStage.APPROVED,
                                        statusMessage = "Saved to $kindLabel.",
                                        isError = false,
                                        checkpointId = checkpointId,
                                    )
                                ),
                                timelineEvents = latestTimeline ?: state.timelineEvents,
                                snackbarMessage = HearthSnackbarMessage(
                                    message = "Saved \"${saved.key}\" to $kindLabel",
                                    undoCheckpointId = checkpointId,
                                    relatedMessageId = "approval:${proposal.id}",
                                ),
                            )
                        }
                        runCatching { app.spriteClient.listMemory() }.onSuccess { notes ->
                            _uiState.update { it.copy(syncedNotes = notes) }
                        }
                    }
                }
            } catch (_: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        approvalStates = state.approvalStates + (
                            proposal.id to ApprovalUiState(
                                stage = ApprovalStage.FAILED,
                                statusMessage = "Could not save right now.",
                                isError = true,
                            )
                        )
                    )
                }
            }
        }
    }

    fun declineToolProposal(proposalId: String) {
        _uiState.update { state ->
            state.copy(
                approvalStates = state.approvalStates + (
                    proposalId to ApprovalUiState(
                        stage = ApprovalStage.DECLINED,
                        statusMessage = "Declined — nothing was saved.",
                        isError = false,
                    )
                )
            )
        }
    }

    fun undoApproval(proposalId: String, checkpointId: String) {
        undoSnackbarAction(
            checkpointId = checkpointId,
            relatedMessageId = "approval:$proposalId",
        )
    }

    /**
     * Sends a reply to an Inbox message ONLY from an explicit user tap on Send (`confirmed = true`).
     */
    fun sendInboxReply(messageId: String, text: String) {
        val cleanText = text.trim()
        if (messageId.isBlank() || cleanText.isEmpty() || !_uiState.value.showEmail) return
        val existing = _uiState.value.inboxReplyStates[messageId]
        if (existing?.isSending == true) return

        _uiState.update { state ->
            state.copy(
                inboxReplyStates = state.inboxReplyStates + (
                    messageId to InboxReplyUiState(
                        isSending = true,
                        sent = false,
                        statusMessage = "Sending reply…",
                        isError = false,
                    )
                )
            )
        }

        viewModelScope.launch {
            try {
                val res = app.spriteClient.replyInboxMessage(
                    messageId = messageId,
                    text = cleanText,
                    confirmed = true,
                )
                if (res.sent) {
                    _uiState.update { state ->
                        state.copy(
                            inboxReplyStates = state.inboxReplyStates + (
                                messageId to InboxReplyUiState(
                                    isSending = false,
                                    sent = true,
                                    statusMessage = "Reply sent.",
                                    isError = false,
                                )
                            ),
                            snackbarMessage = HearthSnackbarMessage(message = "Reply sent"),
                        )
                    }
                    refreshTimelineQuietly()
                } else {
                    _uiState.update { state ->
                        state.copy(
                            inboxReplyStates = state.inboxReplyStates + (
                                messageId to InboxReplyUiState(
                                    isSending = false,
                                    sent = false,
                                    statusMessage = "Reply was not sent.",
                                    isError = true,
                                )
                            )
                        )
                    }
                }
            } catch (err: SpriteHttpException) {
                val msg = if (err.statusCode == 403) {
                    "Email is turned off on this server"
                } else {
                    "Could not send reply right now."
                }
                _uiState.update { state ->
                    state.copy(
                        inboxReplyStates = state.inboxReplyStates + (
                            messageId to InboxReplyUiState(
                                isSending = false,
                                sent = false,
                                statusMessage = msg,
                                isError = true,
                            )
                        )
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        inboxReplyStates = state.inboxReplyStates + (
                            messageId to InboxReplyUiState(
                                isSending = false,
                                sent = false,
                                statusMessage = "Could not send reply right now.",
                                isError = true,
                            )
                        )
                    )
                }
            }
        }
    }

    fun createSkill(title: String, description: String, prompt: String) {
        val cleanTitle = title.trim()
        val cleanPrompt = prompt.trim()
        if (cleanTitle.isEmpty() || cleanPrompt.isEmpty()) return

        viewModelScope.launch {
            try {
                val saved = app.spriteClient.createSkill(
                    title = cleanTitle,
                    description = description.trim(),
                    prompt = cleanPrompt,
                )
                _uiState.update { state ->
                    val updatedList = listOf(saved.skill) + state.skills.filterNot { it.id == saved.skill.id }
                    state.copy(
                        skills = updatedList,
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Created skill \"${saved.skill.title}\"",
                            undoCheckpointId = saved.checkpointId,
                        ),
                    )
                }
                refreshSkillsQuietly()
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    fun updateSkill(id: String, title: String, description: String, prompt: String) {
        val cleanTitle = title.trim()
        val cleanPrompt = prompt.trim()
        if (id.isBlank() || cleanTitle.isEmpty() || cleanPrompt.isEmpty()) return

        viewModelScope.launch {
            try {
                val saved = app.spriteClient.updateSkill(
                    id = id,
                    title = cleanTitle,
                    description = description.trim(),
                    prompt = cleanPrompt,
                )
                _uiState.update { state ->
                    state.copy(
                        skills = state.skills.map { if (it.id == id) saved.skill else it },
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Updated skill \"${saved.skill.title}\"",
                            undoCheckpointId = saved.checkpointId,
                        ),
                    )
                }
                refreshSkillsQuietly()
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    fun deleteSkill(id: String) {
        if (id.isBlank()) return
        _uiState.update { state ->
            state.copy(skills = state.skills.filterNot { it.id == id })
        }
        viewModelScope.launch {
            try {
                val res = app.spriteClient.deleteSkill(id)
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Skill deleted",
                            undoCheckpointId = res.checkpointId,
                        )
                    )
                }
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    private fun refreshSkillsQuietly() {
        viewModelScope.launch {
            runCatching { app.spriteClient.skills() }.onSuccess { list ->
                _uiState.update { it.copy(skills = list, skillsError = null) }
            }
        }
    }

    fun refreshThreads() {
        viewModelScope.launch {
            try {
                val list = app.spriteClient.listThreads()
                val snapshot = _uiState.value
                val mainFromServer = list.firstOrNull { it.title.equals("Main", ignoreCase = true) }
                val activeId = snapshot.currentThreadId
                val updatedActiveTitle = if (activeId != null) {
                    list.firstOrNull { it.id == activeId }?.title ?: snapshot.currentThreadTitle
                } else {
                    snapshot.currentThreadTitle
                }
                val shouldAttachMain = activeId == null &&
                    snapshot.currentThreadTitle.equals("Main", ignoreCase = true) &&
                    mainFromServer != null

                _uiState.update { state ->
                    state.copy(
                        threads = list,
                        currentThreadId = if (shouldAttachMain) mainFromServer!!.id else state.currentThreadId,
                        currentThreadTitle = if (shouldAttachMain) "Main" else updatedActiveTitle,
                    )
                }

                if (shouldAttachMain && mainFromServer != null) {
                    val hasLocalTurns = _uiState.value.messages.any {
                        it.isUser || it.result != null || it.error != null || it.fromThread
                    }
                    if (!hasLocalTurns) {
                        loadThreadMessagesIntoChat(mainFromServer.id, fallbackTitle = "Main")
                    }
                }
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    fun selectMainThread() {
        val main = _uiState.value.mainThread
        if (main != null) {
            selectThread(main)
        } else {
            _uiState.update {
                it.copy(
                    currentThreadId = null,
                    currentThreadTitle = "Main",
                    messages = defaultWelcomeMessages(),
                    threadSearchResults = emptyList(),
                    isLoadingThreadMessages = false,
                )
            }
        }
    }

    fun selectThread(thread: ChatThread) {
        if (thread.id.isBlank()) {
            selectMainThread()
            return
        }
        _uiState.update {
            it.copy(
                currentThreadId = thread.id,
                currentThreadTitle = thread.title.ifBlank { "Chat" },
                isLoadingThreadMessages = true,
                threadSearchResults = emptyList(),
            )
        }
        viewModelScope.launch {
            loadThreadMessagesIntoChat(thread.id, fallbackTitle = thread.title.ifBlank { "Chat" })
        }
    }

    fun selectThreadById(threadId: String, fallbackTitle: String = "Chat") {
        val existing = _uiState.value.threads.firstOrNull { it.id == threadId }
        if (existing != null) {
            selectThread(existing)
        } else {
            selectThread(ChatThread(id = threadId, title = fallbackTitle))
        }
    }

    private suspend fun loadThreadMessagesIntoChat(threadId: String, fallbackTitle: String) {
        try {
            val resp = app.spriteClient.listThreadMessages(threadId)
            val mapped = resp.messages.map { tm ->
                val epochMillis = runCatching { Instant.parse(tm.createdAt).toEpochMilli() }.getOrNull()
                    ?: System.currentTimeMillis()
                ChatMessage(
                    id = tm.id.ifBlank { UUID.randomUUID().toString() },
                    isUser = tm.role.equals("user", ignoreCase = true),
                    text = tm.content,
                    createdAtMillis = epochMillis,
                    fromThread = true,
                    persistedBadge = tm.badge,
                    persistedRoute = tm.route,
                )
            }
            _uiState.update { state ->
                if (state.currentThreadId != threadId) {
                    state
                } else {
                    state.copy(
                        messages = mapped.ifEmpty { defaultWelcomeMessages() },
                        currentThreadTitle = resp.thread?.title?.ifBlank { fallbackTitle } ?: fallbackTitle,
                        isLoadingThreadMessages = false,
                    )
                }
            }
        } catch (_: Throwable) {
            _uiState.update { state ->
                if (state.currentThreadId != threadId) {
                    state
                } else {
                    state.copy(
                        messages = defaultWelcomeMessages(),
                        isLoadingThreadMessages = false,
                    )
                }
            }
        }
    }

    fun startNewChat() {
        _uiState.update {
            it.copy(
                currentThreadId = null,
                currentThreadTitle = "New chat",
                messages = defaultWelcomeMessages(),
                threadSearchResults = emptyList(),
                isLoadingThreadMessages = false,
            )
        }
        viewModelScope.launch {
            try {
                val created = app.spriteClient.createThread(title = "New chat")
                _uiState.update { state ->
                    val stillInFreshNewChat = state.currentThreadId == null &&
                        state.currentThreadTitle == "New chat"
                    state.copy(
                        currentThreadId = if (stillInFreshNewChat) created.id else state.currentThreadId,
                        currentThreadTitle = if (stillInFreshNewChat) {
                            created.title.ifBlank { "New chat" }
                        } else {
                            state.currentThreadTitle
                        },
                        threads = listOf(created) + state.threads.filterNot { it.id == created.id },
                    )
                }
            } catch (_: Throwable) {
                // Offline or 401/404: keep working locally; sendMessage creates lazily when online.
            }
        }
    }

    fun renameThread(threadId: String, newTitle: String) {
        val clean = newTitle.trim().take(120)
        if (threadId.isBlank() || clean.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                threads = state.threads.map { if (it.id == threadId) it.copy(title = clean) else it },
                currentThreadTitle = if (state.currentThreadId == threadId) clean else state.currentThreadTitle,
            )
        }
        viewModelScope.launch {
            try {
                val updated = app.spriteClient.updateThread(id = threadId, title = clean)
                _uiState.update { state ->
                    state.copy(
                        threads = state.threads.map { if (it.id == threadId) updated else it },
                        currentThreadTitle = if (state.currentThreadId == threadId) updated.title else state.currentThreadTitle,
                    )
                }
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun togglePinThread(thread: ChatThread) {
        if (thread.id.isBlank()) return
        val nextPinned = !thread.pinned
        _uiState.update { state ->
            state.copy(
                threads = state.threads.map { if (it.id == thread.id) it.copy(pinned = nextPinned) else it },
            )
        }
        viewModelScope.launch {
            try {
                val updated = app.spriteClient.updateThread(id = thread.id, pinned = nextPinned)
                _uiState.update { state ->
                    state.copy(
                        threads = state.threads.map { if (it.id == thread.id) updated else it },
                    )
                }
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun deleteThread(threadId: String) {
        if (threadId.isBlank()) return
        val wasActive = _uiState.value.currentThreadId == threadId
        val remainingMain = _uiState.value.threads.firstOrNull {
            it.id != threadId && it.title.equals("Main", ignoreCase = true)
        }
        _uiState.update { state ->
            state.copy(
                threads = state.threads.filterNot { it.id == threadId },
                currentThreadId = if (wasActive) remainingMain?.id else state.currentThreadId,
                currentThreadTitle = if (wasActive) "Main" else state.currentThreadTitle,
                messages = if (wasActive) defaultWelcomeMessages() else state.messages,
            )
        }
        viewModelScope.launch {
            if (wasActive && remainingMain != null) {
                loadThreadMessagesIntoChat(remainingMain.id, fallbackTitle = "Main")
            }
            try {
                val res = app.spriteClient.deleteThread(threadId)
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Chat deleted",
                            undoCheckpointId = res.checkpointId,
                        )
                    )
                }
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun searchThreads(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(threadSearchResults = emptyList()) }
            return
        }
        viewModelScope.launch {
            try {
                val hits = app.spriteClient.searchThreads(clean)
                _uiState.update { it.copy(threadSearchResults = hits) }
            } catch (_: Throwable) {
                _uiState.update { it.copy(threadSearchResults = emptyList()) }
            }
        }
    }

    private fun persistTurnToThreadQuietly(
        userText: String,
        result: AssistantResult,
        initialThreadId: String?,
        initialThreadTitle: String,
    ) {
        if (!result.canSyncThreadTurn()) return

        viewModelScope.launch {
            try {
                var threadId = initialThreadId ?: _uiState.value.currentThreadId
                if (threadId.isNullOrBlank()) {
                    val existingMain = if (initialThreadTitle.equals("Main", ignoreCase = true)) {
                        _uiState.value.mainThread
                    } else {
                        null
                    }
                    if (existingMain != null) {
                        threadId = existingMain.id
                        _uiState.update { state ->
                            if (state.currentThreadId == null && state.currentThreadTitle.equals("Main", ignoreCase = true)) {
                                state.copy(currentThreadId = existingMain.id)
                            } else {
                                state
                            }
                        }
                    } else {
                        val created = app.spriteClient.createThread(
                            title = initialThreadTitle.ifBlank { "Main" },
                        )
                        threadId = created.id
                        _uiState.update { state ->
                            val stillSameUnpersistedChat = state.currentThreadId == null &&
                                state.currentThreadTitle == initialThreadTitle
                            state.copy(
                                currentThreadId = if (stillSameUnpersistedChat) created.id else state.currentThreadId,
                                threads = listOf(created) + state.threads.filterNot { it.id == created.id },
                            )
                        }
                    }
                }
                if (threadId.isNotBlank()) {
                    app.spriteClient.addThreadMessage(
                        threadId = threadId,
                        role = "user",
                        content = userText,
                    )
                    app.spriteClient.addThreadMessage(
                        threadId = threadId,
                        role = "assistant",
                        content = result.text,
                        meta = mapOf(
                            "badge" to result.badge,
                            "route" to result.routeDecision.route.wireValue,
                        ),
                    )
                    refreshThreads()
                }
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors to keep Chat UI working.
            }
        }
    }

    fun refreshGoals() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingGoals = true) }
            try {
                val list = app.spriteClient.listGoals()
                _uiState.update {
                    it.copy(
                        goals = list,
                        isLoadingGoals = false,
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingGoals = false) }
            }
        }
    }

    fun addGoal(title: String, targetDate: String? = null) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val cleanTarget = targetDate?.trim()?.takeIf { it.isNotEmpty() }

        viewModelScope.launch {
            try {
                val saved = app.spriteClient.createGoal(
                    title = cleanTitle,
                    targetDate = cleanTarget,
                    progress = 0,
                )
                _uiState.update { state ->
                    state.copy(
                        goals = listOf(saved.goal) + state.goals.filterNot { it.id == saved.goal.id },
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Added goal \"${saved.goal.title}\"",
                            undoCheckpointId = saved.checkpointId,
                        ),
                    )
                }
                refreshGoals()
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently on 401/404/network errors
            }
        }
    }

    fun incrementGoalProgress(goal: Goal) {
        if (goal.id.isBlank()) return
        val nextProgress = (goal.progress + 10).coerceIn(0, 100)
        val nextDone = goal.done || nextProgress >= 100
        _uiState.update { state ->
            state.copy(
                goals = state.goals.map {
                    if (it.id == goal.id) it.copy(progress = nextProgress, done = nextDone) else it
                }
            )
        }
        viewModelScope.launch {
            try {
                val saved = app.spriteClient.updateGoal(
                    id = goal.id,
                    progress = nextProgress,
                    done = nextDone,
                )
                _uiState.update { state ->
                    state.copy(
                        goals = state.goals.map { if (it.id == goal.id) saved.goal else it }
                    )
                }
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun toggleGoalDone(goal: Goal) {
        if (goal.id.isBlank()) return
        val nextDone = !goal.done
        val nextProgress = if (nextDone) 100 else goal.progress.coerceAtMost(90)
        _uiState.update { state ->
            state.copy(
                goals = state.goals.map {
                    if (it.id == goal.id) it.copy(done = nextDone, progress = nextProgress) else it
                }
            )
        }
        viewModelScope.launch {
            try {
                val saved = app.spriteClient.updateGoal(
                    id = goal.id,
                    progress = nextProgress,
                    done = nextDone,
                )
                _uiState.update { state ->
                    state.copy(
                        goals = state.goals.map { if (it.id == goal.id) saved.goal else it }
                    )
                }
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun deleteGoal(id: String) {
        if (id.isBlank()) return
        _uiState.update { state ->
            state.copy(goals = state.goals.filterNot { it.id == id })
        }
        viewModelScope.launch {
            try {
                val res = app.spriteClient.deleteGoal(id)
                _uiState.update { state ->
                    state.copy(
                        snackbarMessage = HearthSnackbarMessage(
                            message = "Goal deleted",
                            undoCheckpointId = res.checkpointId,
                        )
                    )
                }
                refreshTimelineQuietly()
            } catch (_: Throwable) {
                // Fail silently
            }
        }
    }

    fun refreshFeed(topics: List<String> = _uiState.value.feedTopics) {
        val cleanTopics = topics.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
            .ifEmpty { HearthHelpers.DEFAULT_FEED_TOPICS }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true, feedTopics = cleanTopics) }
            try {
                val sections = app.spriteClient.feed(cleanTopics)
                _uiState.update {
                    it.copy(
                        feedSections = sections,
                        isLoadingFeed = false,
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingFeed = false) }
            }
        }
    }

    private fun defaultWelcomeMessages(): List<ChatMessage> = listOf(
        ChatMessage(
            isUser = false,
            text = "Hi, I'm Ember — your private household helper. Every message shows where it ran: private details stay on your phone, while complex requests are redacted on device before calling Gemini in the cloud.",
        )
    )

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

    private fun refreshToolsStatusQuietly() {
        viewModelScope.launch {
            try {
                val status = app.spriteClient.getToolsStatus(refresh = false)
                _uiState.update { it.copy(toolsStatus = status) }
            } catch (_: Throwable) {
                // Ignore background refresh failures
            }
        }
    }

    private fun refreshTimelineQuietly() {
        viewModelScope.launch {
            try {
                val timeline = app.spriteClient.listTimeline()
                _uiState.update { it.copy(timelineEvents = timeline) }
            } catch (_: Throwable) {
                // Ignore background refresh failures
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

    companion object {
        private const val SETTINGS_PREFS_NAME = "hearth_settings_v1"
        private const val KEY_KEEP_ON_DEVICE = "keep_on_device"
        private const val KEY_SHOW_EMAIL = "show_email"
        private const val KEY_WEATHER_MODE = "weather_mode"
        private const val KEY_WEATHER_CITY = "weather_city"
        private const val KEY_WEATHER_LAT = "weather_lat"
        private const val KEY_WEATHER_LON = "weather_lon"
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
