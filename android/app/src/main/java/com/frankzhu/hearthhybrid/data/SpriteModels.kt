package com.frankzhu.hearthhybrid.data

import java.util.UUID

/**
 * Client-side DTOs mirroring `shared/api.openapi.yaml` and Sprite Hearth-parity endpoints.
 */
data class DeviceCredentials(
    val deviceId: String,
    val token: String,
    val platform: String = "android",
)

data class MemoryNote(
    val key: String,
    val value: String,
    val tags: List<String> = emptyList(),
    val isPrivate: Boolean = false,
    val updatedAt: String = "",
    val kind: String = "note",
    val checkpointId: String? = null,
)

data class Reminder(
    val id: String,
    val deviceId: String,
    val title: String,
    val body: String,
    val dueAt: String,
    val status: String,
    val createdAt: String,
    val sentAt: String? = null,
    val repeat: String = "none",
    val checkpointId: String? = null,
)

data class ReminderRun(
    val id: String,
    val reminderId: String,
    val title: String,
    val firedAt: String,
    val delivered: Boolean,
    val channel: String = "push",
)

data class CancelledReminderResult(
    val cancelled: Boolean,
    val checkpointId: String? = null,
)

data class TimelineEvent(
    val id: String,
    val deviceId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val undone: Boolean,
    val createdAt: String,
)

data class RouteLogPayload(
    val platform: String = "android",
    val intendedRoute: String,
    val actualSide: String,
    val tokensLocal: Int,
    val tokensCloud: Int,
    val latencyMs: Int,
)

data class RouteLogStats(
    val totalRequests: Int = 0,
    val byActualSide: Map<String, Int> = emptyMap(),
    val byIntendedRoute: Map<String, Int> = emptyMap(),
    val byPlatform: Map<String, Int> = emptyMap(),
    val tokensKeptLocal: Int = 0,
    val tokensSentCloud: Int = 0,
    val avgLatencyMs: Double = 0.0,
)

data class WeatherCurrent(
    val temperature: Double?,
    val weatherCode: Int?,
    val windSpeed: Double?,
)

data class WeatherForecastDay(
    val date: String,
    val tempMax: Double?,
    val tempMin: Double?,
    val weatherCode: Int?,
    val precipProbMax: Int? = null,
)

data class WeatherResponse(
    val current: WeatherCurrent?,
    val daily: List<WeatherForecastDay> = emptyList(),
    val tempUnit: String = "°F",
    val windUnit: String = "mph",
    val timezone: String = "",
    val source: String = "open-meteo.com",
)

data class InboxMessageSummary(
    val id: String,
    val threadId: String = "",
    val from: String = "",
    val subject: String = "",
    val preview: String = "",
    val timestamp: String = "",
)

data class InboxResponse(
    val address: String? = null,
    val messages: List<InboxMessageSummary> = emptyList(),
)

data class InboxMessageDetail(
    val id: String,
    val from: String = "",
    val subject: String = "",
    val text: String = "",
    val timestamp: String = "",
)

data class Skill(
    val id: String,
    val title: String,
    val icon: String = "skill",
    val description: String = "",
    val sensitivity: String = "low",
    val tools: List<String> = emptyList(),
    val prompt: String = "",
    val builtin: Boolean = true,
    val name: String = "",
    val markdown: String = "",
    val updatedAt: String = "",
)

data class SavedSkill(
    val skill: Skill,
    val checkpointId: String? = null,
)

data class Artifact(
    val id: String,
    val deviceId: String = "",
    val title: String,
    val kind: String = "note",
    val content: String,
    val createdAt: String = "",
)

data class CreatedArtifact(
    val artifact: Artifact,
    val checkpointId: String? = null,
)

data class ToolsStatus(
    val webSearchAvailable: Boolean = false,
    val webSearchProvider: String? = null,
    val sendEmailAvailable: Boolean = false,
    val sendEmailRequiresConfirmation: Boolean = true,
)

data class WebSearchItem(
    val title: String,
    val url: String,
    val snippet: String = "",
    val published: String? = null,
)

data class WebSearchResponse(
    val provider: String? = null,
    val query: String,
    val results: List<WebSearchItem> = emptyList(),
)

data class SendEmailResponse(
    val sent: Boolean,
    val from: String = "",
    val to: String = "",
    val messageId: String? = null,
)

data class InboxReplyResponse(
    val sent: Boolean,
    val from: String = "",
    val inReplyTo: String = "",
    val messageId: String? = null,
)

data class EmailDraft(
    val id: String = UUID.randomUUID().toString(),
    val to: String,
    val subject: String,
    val body: String,
)

data class ChatThread(
    val id: String,
    val title: String,
    val summary: String = "",
    val pinned: Boolean = false,
    val messageCount: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = "",
)

data class ThreadMessage(
    val id: String,
    val threadId: String = "",
    val role: String,
    val content: String,
    val badge: String? = null,
    val route: String? = null,
    val createdAt: String = "",
)

data class ThreadMessagesResponse(
    val thread: ChatThread? = null,
    val messages: List<ThreadMessage> = emptyList(),
)

data class ThreadSearchResult(
    val messageId: String,
    val threadId: String,
    val threadTitle: String = "",
    val role: String = "",
    val snippet: String = "",
    val createdAt: String = "",
)

data class Goal(
    val id: String,
    val title: String,
    val targetDate: String? = null,
    val progress: Int = 0,
    val notes: String = "",
    val done: Boolean = false,
    val createdAt: String = "",
    val updatedAt: String = "",
)

data class SavedGoal(
    val goal: Goal,
    val checkpointId: String? = null,
)

data class FeedSection(
    val topic: String,
    val results: List<WebSearchItem> = emptyList(),
    val provider: String? = null,
    val error: String? = null,
)

data class DeletedResult(
    val deleted: Boolean,
    val checkpointId: String? = null,
)
