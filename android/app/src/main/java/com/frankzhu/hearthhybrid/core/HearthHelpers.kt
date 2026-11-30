package com.frankzhu.hearthhybrid.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

data class RedactedEmailPrompt(
    val prompt: String,
    val mapping: Map<String, String>,
)

data class GeocodedCity(
    val name: String,
    val admin1: String,
    val country: String,
    val label: String,
    val lat: Double,
    val lon: Double,
)

data class MemoryKindGroup<T>(
    val kind: String,
    val label: String,
    val items: List<T>,
)

sealed interface ToolApprovalProposal {
    val id: String

    data class CreateReminderProposal(
        override val id: String = UUID.randomUUID().toString(),
        val title: String,
        val dueAt: String,
        val repeat: String = "none",
    ) : ToolApprovalProposal

    data class SaveMemoryProposal(
        override val id: String = UUID.randomUUID().toString(),
        val key: String,
        val value: String,
        val kind: String = "note",
    ) : ToolApprovalProposal
}

/**
 * Pure, dependency-free helpers mirroring `web/src/hearth-helpers.js`:
 * - WMO weather code -> human condition text & icon name
 * - Repeat schedule labels
 * - Artifact title & kind inference
 * - Never-save-private rule for assistant replies (`canSaveReply`)
 * - Strict `https://` web search URL validation
 * - Relative time formatting & redacted Inbox prompt builder
 */
object HearthHelpers {
    const val DEFAULT_WEATHER_LAT = 47.68
    const val DEFAULT_WEATHER_LON = -122.15
    const val DEFAULT_WEATHER_LABEL = "Redmond, WA"

    val DEFAULT_FEED_TOPICS: List<String> = listOf(
        "family activities Seattle",
        "AI news",
    )

    val MEMORY_KIND_ORDER: List<String> = listOf(
        "profile",
        "person",
        "place",
        "topic",
        "daily",
        "note",
    )

    val MEMORY_KIND_LABELS: Map<String, String> = linkedMapOf(
        "profile" to "Profile",
        "person" to "People",
        "place" to "Places",
        "topic" to "Topics",
        "daily" to "Daily",
        "note" to "Notes",
    )

    val VALID_MEMORY_KINDS: Set<String> = MEMORY_KIND_ORDER.toSet()

    val VALID_REMINDER_REPEATS: Set<String> = setOf(
        "none",
        "daily",
        "weekdays",
        "weekly",
        "monthly",
    )

    private val WHITESPACE_SPLIT_REGEX = Regex("""\s+""")

    private val WMO_TEXT_BY_CODE = mapOf(
        0 to "Clear sky",
        1 to "Mostly clear",
        2 to "Partly cloudy",
        3 to "Overcast",
        45 to "Foggy",
        48 to "Depositing rime fog",
        51 to "Light drizzle",
        53 to "Drizzle",
        55 to "Dense drizzle",
        56 to "Light freezing drizzle",
        57 to "Freezing drizzle",
        61 to "Light rain",
        63 to "Rain",
        65 to "Heavy rain",
        66 to "Light freezing rain",
        67 to "Freezing rain",
        71 to "Light snow",
        73 to "Snow",
        75 to "Heavy snow",
        77 to "Snow grains",
        80 to "Light rain showers",
        81 to "Rain showers",
        82 to "Heavy rain showers",
        85 to "Light snow showers",
        86 to "Snow showers",
        95 to "Thunderstorm",
        96 to "Thunderstorm with hail",
        99 to "Heavy thunderstorm with hail",
    )

    private val REPEAT_LABELS = mapOf(
        "none" to "",
        "daily" to "Daily",
        "weekdays" to "Weekdays",
        "weekly" to "Weekly",
        "monthly" to "Monthly",
    )

    private val LIST_LINE_REGEX = Regex("""^[ \t]*(?:[*-]|\d+[.)])\s+\S""", RegexOption.MULTILINE)
    private val HEADING_PREFIX_REGEX = Regex("""^\s*#{1,6}\s+""")
    private val LIST_PREFIX_REGEX = Regex("""^\s*(?:[*-]|\d+[.)])\s+""")
    private val TRIPLE_STAR_REGEX = Regex("""\*\*\*(.+?)\*\*\*""")
    private val DOUBLE_STAR_REGEX = Regex("""\*\*(.+?)\*\*""")
    private val SINGLE_STAR_REGEX = Regex("""(?<!\*)\*([^*\n]+)\*(?!\*)""")
    private val INLINE_CODE_REGEX = Regex("""`([^`\n]+)`""")

    fun wmoCodeToText(code: Int?): String {
        if (code == null) return "Unknown"
        WMO_TEXT_BY_CODE[code]?.let { return it }
        return when (code) {
            in 51..67 -> "Rain"
            in 71..77 -> "Snow"
            in 80..82 -> "Rain showers"
            in 85..86 -> "Snow showers"
            in 95..99 -> "Thunderstorm"
            else -> "Unknown"
        }
    }

    fun wmoCodeToIconName(code: Int?): String {
        if (code == null) return "cloud"
        return when {
            code == 0 || code == 1 -> "sun"
            code >= 95 -> "zap"
            code in 71..77 || code == 85 || code == 86 -> "snowflake"
            code in 51..67 || code in 80..82 -> "cloud-rain"
            else -> "cloud"
        }
    }

    fun formatRepeatLabel(repeat: String?): String {
        if (repeat == null) return ""
        val key = repeat.trim().lowercase(Locale.ROOT)
        if (key.isEmpty() || key == "none") return ""
        REPEAT_LABELS[key]?.let { return it }
        return key.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
        }
    }

    fun inferArtifactKind(content: String?): String {
        val normalized = content.orEmpty().replace("\r\n", "\n").replace('\r', '\n')
        return if (LIST_LINE_REGEX.containsMatchIn(normalized)) "plan" else "note"
    }

    fun inferArtifactTitle(content: String?): String {
        val lines = content.orEmpty()
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
        for (raw in lines) {
            val cleaned = raw
                .replace(HEADING_PREFIX_REGEX, "")
                .replace(LIST_PREFIX_REGEX, "")
                .replace(TRIPLE_STAR_REGEX, "$1")
                .replace(DOUBLE_STAR_REGEX, "$1")
                .replace(SINGLE_STAR_REGEX, "$1")
                .replace(INLINE_CODE_REGEX, "$1")
                .trim()
            if (cleaned.isNotEmpty()) {
                return cleaned.take(200)
            }
        }
        return "Saved note"
    }

    /**
     * Enforce the never-save-private rule:
     * Only non-private `cloud` and `hybrid` replies may be saved to Sprite artifacts.
     * Replies from `local`, `redact_then_cloud`, `offline_fallback`, `redacted_cloud`,
     * keep-on-device, or sensitive prompts must never be saved.
     */
    fun canSaveReply(routeWire: String?): Boolean {
        if (routeWire.isNullOrBlank()) return false
        return when (routeWire.trim().lowercase(Locale.ROOT)) {
            "cloud", "hybrid" -> true
            else -> false
        }
    }

    fun canSaveReply(
        route: RouteKind?,
        actualSide: ActualSide? = null,
        sensitive: Boolean = false,
        keepOnDevice: Boolean = false,
        ruleId: String? = null,
        text: String = "ok",
    ): Boolean {
        if (route == null) return false
        if (text.isBlank()) return false
        if (sensitive || keepOnDevice) return false
        if (route != RouteKind.CLOUD && route != RouteKind.HYBRID) return false
        if (actualSide == ActualSide.OFFLINE_FALLBACK || actualSide == ActualSide.REDACTED_CLOUD) {
            return false
        }
        val normalizedRule = ruleId?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalizedRule in DISALLOWED_SAVE_RULES) {
            return false
        }
        return true
    }

    private val DISALLOWED_SAVE_RULES = setOf(
        "user_keep_on_device",
        "offline_fallback",
        "sensitive_low_local",
        "sensitive_high_redact_cloud",
    )

    /**
     * Strictly allow `https://` URLs with a non-blank host before opening in an external browser.
     */
    fun isSafeHttpsUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme?.lowercase(Locale.ROOT) == "https" && !uri.host.isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
    }

    fun extractHostLabel(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return try {
            URI(trimmed).host.orEmpty().removePrefix("www.")
        } catch (_: Throwable) {
            ""
        }
    }

    fun buildRedactedEmailPrompt(
        from: String?,
        subject: String?,
        bodyOrPreview: String?,
    ): RedactedEmailPrompt {
        val fromLine = from?.trim()?.takeIf { it.isNotEmpty() }?.let { "From: $it" }
        val subjectLine = subject?.trim()?.takeIf { it.isNotEmpty() }?.let { "Subject: $it" }
            ?: "Subject: (No subject)"
        val trimmedBody = bodyOrPreview?.trim().orEmpty().take(1600)

        val combined = buildList {
            if (fromLine != null) add(fromLine)
            add(subjectLine)
            if (trimmedBody.isNotEmpty()) add("\n$trimmedBody")
        }.joinToString("\n")

        val redaction = Redactor.redact(combined)
        val prompt = "Summarize and plan any next steps for this private email:\n${redaction.redacted}"
        return RedactedEmailPrompt(prompt = prompt, mapping = redaction.mapping)
    }

    fun formatRelativeTime(
        isoString: String?,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): String {
        val raw = isoString?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return try {
            val instant = Instant.parse(raw)
            val diffSec = ((nowEpochMillis - instant.toEpochMilli()) / 1000.0).roundToLong()
            when {
                diffSec < 45L -> "Just now"
                diffSec < 3600L -> "${(diffSec / 60.0).roundToLong()}m ago"
                diffSec < 86_400L -> "${(diffSec / 3600.0).roundToLong()}h ago"
                else -> {
                    val days = (diffSec / 86_400.0).roundToLong()
                    when {
                        days == 1L -> "Yesterday"
                        days < 7L -> "${days}d ago"
                        else -> instant.atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
                    }
                }
            }
        } catch (_: Throwable) {
            raw.take(16)
        }
    }

    /**
     * Build the Open-Meteo keyless geocoding URL for a city search query.
     */
    fun buildGeocodeUrl(city: String?): String {
        val trimmed = city?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name()).replace("+", "%20")
        return "https://geocoding-api.open-meteo.com/v1/search?count=1&name=$encoded"
    }

    /**
     * Parse an Open-Meteo geocoding JSON payload (`{ "results": [...] }`) using
     * `kotlinx.serialization.json` into a resolved `"Name, admin1, country"` [GeocodedCity],
     * or `null` when there is no valid match.
     */
    fun parseGeocodeResponse(rawJson: String?): GeocodedCity? {
        val text = rawJson?.trim().orEmpty()
        if (text.isEmpty()) return null

        val root = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: Throwable) {
            null
        } ?: return null

        val results = root["results"] as? JsonArray ?: return null
        val first = results.firstOrNull() as? JsonObject ?: return null

        val lat = (first["latitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (first["longitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!lat.isFinite() || !lon.isFinite() || lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
            return null
        }

        val name = first.optGeocodeString("name")
        if (name.isEmpty()) return null
        val admin1 = first.optGeocodeString("admin1")
        val country = first.optGeocodeString("country")

        val label = listOf(name, admin1, country)
            .filter { it.isNotEmpty() }
            .joinToString(", ")

        return GeocodedCity(
            name = name,
            admin1 = admin1,
            country = country,
            label = label,
            lat = lat,
            lon = lon,
        )
    }

    private fun JsonObject.optGeocodeString(key: String): String {
        val prim = this[key] as? JsonPrimitive ?: return ""
        if (!prim.isString) return ""
        return prim.content.trim()
    }

    fun normalizeMemoryKind(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (cleaned in VALID_MEMORY_KINDS) cleaned else "note"
    }

    fun memoryKindLabel(kind: String?): String =
        MEMORY_KIND_LABELS[normalizeMemoryKind(kind)] ?: "Notes"

    /**
     * Groups memory notes by canonical kind in display order:
     * Profile, People, Places, Topics, Daily, Notes.
     */
    fun <T> groupMemoryByKind(
        items: List<T>,
        kindSelector: (T) -> String?,
    ): List<MemoryKindGroup<T>> {
        if (items.isEmpty()) return emptyList()
        val buckets = linkedMapOf<String, MutableList<T>>()
        for (kind in MEMORY_KIND_ORDER) {
            buckets[kind] = mutableListOf()
        }
        for (item in items) {
            val normalized = normalizeMemoryKind(kindSelector(item))
            buckets.getValue(normalized).add(item)
        }
        return MEMORY_KIND_ORDER.mapNotNull { kind ->
            val bucket = buckets[kind].orEmpty()
            if (bucket.isEmpty()) {
                null
            } else {
                MemoryKindGroup(
                    kind = kind,
                    label = MEMORY_KIND_LABELS.getValue(kind),
                    items = bucket,
                )
            }
        }
    }

    /**
     * Client-side case-insensitive search filter matching all whitespace-separated query tokens
     * across an item's searchable fields.
     */
    fun <T> filterByQuery(
        items: List<T>,
        query: String?,
        fieldsSelector: (T) -> List<String?>,
    ): List<T> {
        val trimmed = query?.trim().orEmpty()
        if (trimmed.isEmpty()) return items
        val tokens = trimmed
            .lowercase(Locale.ROOT)
            .split(WHITESPACE_SPLIT_REGEX)
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val haystack = fieldsSelector(item)
                .filterNotNull()
                .joinToString("\n")
                .lowercase(Locale.ROOT)
            tokens.all { token -> haystack.contains(token) }
        }
    }

    /**
     * Validates an ISO-8601 date-time string and normalizes it to UTC `YYYY-MM-DDTHH:MM:SSZ`.
     */
    fun parseAndNormalizeIsoTimestamp(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || (!trimmed.contains('T') && !trimmed.contains('t'))) {
            return null
        }
        val instant = runCatching { Instant.parse(trimmed) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(trimmed).atZone(ZoneOffset.UTC).toInstant() }.getOrNull()
            ?: return null
        return instant.truncatedTo(ChronoUnit.SECONDS).toString()
    }

    /**
     * Pure validation for `create_reminder {title, due_at, repeat?}` tool arguments.
     */
    fun validateCreateReminderArgs(
        title: String?,
        dueAt: String?,
        repeat: String? = null,
    ): ToolApprovalProposal.CreateReminderProposal? {
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty() || cleanTitle.length > 200) return null
        val normalizedDueAt = parseAndNormalizeIsoTimestamp(dueAt) ?: return null
        val cleanRepeat = repeat?.trim()?.lowercase(Locale.ROOT).orEmpty().ifEmpty { "none" }
        if (cleanRepeat !in VALID_REMINDER_REPEATS) return null
        return ToolApprovalProposal.CreateReminderProposal(
            title = cleanTitle,
            dueAt = normalizedDueAt,
            repeat = cleanRepeat,
        )
    }

    /**
     * Pure validation for `save_memory {key, value, kind}` tool arguments.
     */
    fun validateSaveMemoryArgs(
        key: String?,
        value: String?,
        kind: String? = null,
    ): ToolApprovalProposal.SaveMemoryProposal? {
        val cleanKey = key?.trim().orEmpty()
        if (cleanKey.isEmpty() || cleanKey.length > 120) return null
        val cleanValue = value?.trim().orEmpty()
        if (cleanValue.isEmpty() || cleanValue.length > 4000) return null
        val cleanKind = kind?.trim()?.lowercase(Locale.ROOT).orEmpty().ifEmpty { "note" }
        if (cleanKind !in VALID_MEMORY_KINDS) return null
        return ToolApprovalProposal.SaveMemoryProposal(
            key = cleanKey,
            value = cleanValue,
            kind = cleanKind,
        )
    }
}
