package com.frankzhu.hearthhybrid.data

/**
 * Client-side DTOs mirroring `shared/api.openapi.yaml`.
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
