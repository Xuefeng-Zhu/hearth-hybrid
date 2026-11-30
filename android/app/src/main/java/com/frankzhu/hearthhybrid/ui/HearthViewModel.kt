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
import com.frankzhu.hearthhybrid.data.Artifact
import com.frankzhu.hearthhybrid.data.InboxMessageDetail
import com.frankzhu.hearthhybrid.data.InboxMessageSummary
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.RouteLogStats
import com.frankzhu.hearthhybrid.data.Skill
import com.frankzhu.hearthhybrid.data.SpriteHttpException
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
                    state.copy(
                        savedReplyIds = if (relatedMessageId != null) {
                            state.savedReplyIds - relatedMessageId
                        } else {
                            state.savedReplyIds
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
        repeat: String = "none",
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
                    repeat = repeat,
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
