package com.frankzhu.hearthhybrid.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

class SpriteHttpException(
    val statusCode: Int,
    val detail: String,
    message: String,
) : IOException(message)

/**
 * Lightweight HTTP client for the Hearth Hybrid Sprite backend per `shared/api.openapi.yaml`.
 *
 * Uses Android's built-in [HttpURLConnection] and `org.json` with zero third-party networking
 * dependencies. Base URL comes from `BuildConfig.SPRITE_URL`, registration key from `BuildConfig.HEARTH_KEY`.
 *
 * Private memory notes are strictly rejected from ever leaving the device.
 */
class SpriteClient(
    context: Context,
    baseUrl: String,
    hearthKey: String = "",
    private val appCheckTokenProvider: suspend () -> String? = { null },
) {
    private val cleanBaseUrl = baseUrl.trimEnd('/')
    private val cleanHearthKey = hearthKey.trim()
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val authMutex = Mutex()

    @Volatile
    private var cachedCredentials: DeviceCredentials? = loadCredentials()

    @Volatile
    private var cachedToolsStatus: ToolsStatus? = null

    val baseUrl: String
        get() = cleanBaseUrl

    val deviceId: String?
        get() = cachedCredentials?.deviceId

    val toolsStatus: ToolsStatus?
        get() = cachedToolsStatus

    private fun loadCredentials(): DeviceCredentials? {
        val id = prefs.getString(KEY_DEVICE_ID, null)
        val token = prefs.getString(KEY_TOKEN, null)
        if (id.isNullOrBlank() || token.isNullOrBlank()) return null
        return DeviceCredentials(deviceId = id, token = token, platform = "android")
    }

    private fun saveCredentials(creds: DeviceCredentials?) {
        cachedCredentials = creds
        prefs.edit().apply {
            if (creds == null) {
                remove(KEY_DEVICE_ID)
                remove(KEY_TOKEN)
            } else {
                putString(KEY_DEVICE_ID, creds.deviceId)
                putString(KEY_TOKEN, creds.token)
            }
        }.apply()
    }

    suspend fun healthz(): Boolean = try {
        val json = request(path = "/healthz", method = "GET", authenticated = false)
        json.optString("status") == "ok"
    } catch (_: Throwable) {
        false
    }

    suspend fun registerDevice(
        label: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" },
        pushToken: String? = null,
    ): DeviceCredentials = authMutex.withLock {
        cachedCredentials?.let { return@withLock it }
        registerDeviceLocked(label = label, pushToken = pushToken)
    }

    private suspend fun reRegisterAfterUnauthorized(usedToken: String?): DeviceCredentials = authMutex.withLock {
        val current = cachedCredentials
        if (current != null && current.token != usedToken) {
            return@withLock current
        }
        saveCredentials(null)
        registerDeviceLocked(
            label = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" },
            pushToken = null,
        )
    }

    private suspend fun registerDeviceLocked(
        label: String,
        pushToken: String?,
    ): DeviceCredentials {
        val payload = JSONObject().apply {
            put("platform", "android")
            put("label", label)
            if (!pushToken.isNullOrBlank()) {
                put("push_token", pushToken)
            } else {
                put("push_token", JSONObject.NULL)
            }
        }
        val extraHeaders = if (cleanHearthKey.isNotEmpty()) {
            mapOf("X-Hearth-Key" to cleanHearthKey)
        } else {
            emptyMap()
        }
        val data = executeHttp(
            path = "/v1/devices",
            method = "POST",
            body = payload,
            bearerToken = null,
            extraHeaders = extraHeaders,
        )
        val creds = DeviceCredentials(
            deviceId = data.getString("device_id"),
            token = data.getString("token"),
            platform = data.optString("platform", "android"),
        )
        saveCredentials(creds)
        return creds
    }

    suspend fun listMemory(): List<MemoryNote> {
        val data = request(path = "/v1/memory", method = "GET")
        val arr = data.optJSONArray("notes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    MemoryNote(
                        key = obj.getString("key"),
                        value = obj.getString("value"),
                        tags = obj.optJSONArray("tags").toStringList(),
                        isPrivate = false,
                        updatedAt = obj.optString("updated_at", ""),
                    )
                )
            }
        }
    }

    suspend fun putMemory(note: MemoryNote): MemoryNote {
        require(!note.isPrivate) {
            "Private memory notes must never be sent to the Sprite backend."
        }
        val payload = JSONObject().apply {
            put("key", note.key)
            put("value", note.value)
            put("tags", JSONArray(note.tags))
            put("private", false)
        }
        val data = request(path = "/v1/memory", method = "PUT", body = payload)
        val saved = data.optJSONObject("note") ?: return note
        return MemoryNote(
            key = saved.getString("key"),
            value = saved.getString("value"),
            tags = saved.optJSONArray("tags").toStringList(),
            isPrivate = false,
            updatedAt = saved.optString("updated_at", ""),
        )
    }

    suspend fun listReminders(status: String? = null): List<Reminder> {
        val path = if (status.isNullOrBlank()) {
            "/v1/reminders"
        } else {
            "/v1/reminders?status=${URLEncoder.encode(status, "UTF-8")}"
        }
        val data = request(path = path, method = "GET")
        val arr = data.optJSONArray("reminders") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                add(arr.getJSONObject(i).toReminder())
            }
        }
    }

    suspend fun createReminder(
        title: String,
        body: String = "",
        dueAtIso: String,
        repeat: String = "none",
    ): Reminder {
        val normalizedRepeat = repeat.trim().lowercase(Locale.ROOT).ifBlank { "none" }
        val payload = JSONObject().apply {
            put("title", title)
            put("body", body)
            put("due_at", dueAtIso)
            put("repeat", normalizedRepeat)
        }
        val data = request(path = "/v1/reminders", method = "POST", body = payload)
        return data.getJSONObject("reminder").toReminder()
    }

    suspend fun listTimeline(limit: Int = 50): List<TimelineEvent> {
        val data = request(path = "/v1/timeline?limit=$limit", method = "GET")
        val arr = data.optJSONArray("events") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    TimelineEvent(
                        id = obj.getString("id"),
                        deviceId = obj.optString("device_id", ""),
                        action = obj.optString("action", ""),
                        entityType = obj.optString("entity_type", ""),
                        entityId = obj.optString("entity_id", ""),
                        summary = obj.optString("summary", ""),
                        undone = obj.optBoolean("undone", false),
                        createdAt = obj.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun undoCheckpoint(checkpointId: String) {
        val encoded = URLEncoder.encode(checkpointId, "UTF-8")
        request(path = "/v1/timeline/$encoded/undo", method = "POST")
    }

    suspend fun undo(checkpointId: String) {
        undoCheckpoint(checkpointId)
    }

    suspend fun weather(lat: Double, lon: Double): WeatherResponse {
        val latStr = String.format(Locale.US, "%.4f", lat)
        val lonStr = String.format(Locale.US, "%.4f", lon)
        val data = request(path = "/v1/weather?lat=$latStr&lon=$lonStr", method = "GET")

        val unitsObj = data.optJSONObject("units")
        val tempUnit = unitsObj?.optString("temperature_2m", "°F").orEmpty().ifBlank { "°F" }
        val windUnit = unitsObj?.optString("wind_speed_10m", "mph").orEmpty().ifBlank { "mph" }

        val currentObj = data.optJSONObject("current")
        val current = currentObj?.let { obj ->
            WeatherCurrent(
                temperature = obj.optNullableDouble("temperature_2m"),
                weatherCode = obj.optNullableInt("weather_code"),
                windSpeed = obj.optNullableDouble("wind_speed_10m"),
            )
        }

        val dailyObj = data.optJSONObject("daily")
        val times = dailyObj?.optJSONArray("time")
        val maxTemps = dailyObj?.optJSONArray("temperature_2m_max")
        val minTemps = dailyObj?.optJSONArray("temperature_2m_min")
        val codes = dailyObj?.optJSONArray("weather_code")
        val precips = dailyObj?.optJSONArray("precipitation_probability_max")

        val dailyList = if (times != null) {
            buildList {
                for (i in 0 until times.length()) {
                    add(
                        WeatherForecastDay(
                            date = times.optString(i, ""),
                            tempMax = maxTemps.optNullableDouble(i),
                            tempMin = minTemps.optNullableDouble(i),
                            weatherCode = codes.optNullableInt(i),
                            precipProbMax = precips.optNullableInt(i),
                        )
                    )
                }
            }
        } else {
            emptyList()
        }

        return WeatherResponse(
            current = current,
            daily = dailyList,
            tempUnit = tempUnit,
            windUnit = windUnit,
            timezone = data.optString("timezone", ""),
            source = data.optString("source", "open-meteo.com"),
        )
    }

    suspend fun inbox(): InboxResponse {
        val data = request(path = "/v1/inbox", method = "GET")
        val address = data.optNullableString("address")
        val arr = data.optJSONArray("messages")
        val messages = if (arr != null) {
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optNullableString("id") ?: continue
                    add(
                        InboxMessageSummary(
                            id = id,
                            threadId = obj.optNullableString("thread_id").orEmpty(),
                            from = obj.optNullableString("from").orEmpty(),
                            subject = obj.optNullableString("subject").orEmpty(),
                            preview = obj.optNullableString("preview").orEmpty(),
                            timestamp = obj.optNullableString("timestamp").orEmpty(),
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        return InboxResponse(address = address, messages = messages)
    }

    suspend fun inboxMessage(id: String): InboxMessageDetail {
        val encoded = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
        val data = request(path = "/v1/inbox/$encoded", method = "GET")
        return InboxMessageDetail(
            id = data.optNullableString("id") ?: id,
            from = data.optNullableString("from").orEmpty(),
            subject = data.optNullableString("subject").orEmpty(),
            text = data.optNullableString("text").orEmpty(),
            timestamp = data.optNullableString("timestamp").orEmpty(),
        )
    }

    suspend fun skills(): List<Skill> {
        val data = request(path = "/v1/skills", method = "GET")
        val arr = data.optJSONArray("skills") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { "skill_$i" }
                add(
                    Skill(
                        id = id,
                        title = obj.optString("title", id),
                        icon = obj.optString("icon", "skill").ifBlank { "skill" },
                        description = obj.optString("description", ""),
                        sensitivity = obj.optString("sensitivity", "low").ifBlank { "low" },
                        tools = obj.optJSONArray("tools").toStringList(),
                        prompt = obj.optString("prompt", ""),
                    )
                )
            }
        }
    }

    suspend fun artifacts(): List<Artifact> {
        val data = request(path = "/v1/artifacts", method = "GET")
        val arr = data.optJSONArray("artifacts") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(obj.toArtifact())
            }
        }
    }

    suspend fun createArtifact(
        title: String,
        kind: String = "note",
        content: String,
    ): CreatedArtifact {
        val payload = JSONObject().apply {
            put("title", title.trim().take(200))
            put("kind", kind.ifBlank { "note" })
            put("content", content)
        }
        val data = request(path = "/v1/artifacts", method = "POST", body = payload)
        val artifactObj = data.optJSONObject("artifact") ?: JSONObject().apply {
            put("id", "")
            put("title", title)
            put("kind", kind)
            put("content", content)
        }
        return CreatedArtifact(
            artifact = artifactObj.toArtifact(),
            checkpointId = data.optNullableString("checkpoint_id"),
        )
    }

    suspend fun getToolsStatus(refresh: Boolean = false): ToolsStatus {
        if (!refresh) {
            cachedToolsStatus?.let { return it }
        }
        val data = request(path = "/v1/tools", method = "GET")
        val webObj = data.optJSONObject("web_search")
        val mailObj = data.optJSONObject("send_email")
        val parsed = ToolsStatus(
            webSearchAvailable = webObj?.optBoolean("available", false) ?: false,
            webSearchProvider = webObj?.optNullableString("provider"),
            sendEmailAvailable = mailObj?.optBoolean("available", false) ?: false,
            sendEmailRequiresConfirmation = mailObj?.optBoolean("requires_confirmation", true) ?: true,
        )
        cachedToolsStatus = parsed
        return parsed
    }

    suspend fun webSearch(
        query: String,
        maxResults: Int = 5,
    ): WebSearchResponse {
        val payload = JSONObject().apply {
            put("query", query.trim())
            put("max_results", maxResults.coerceIn(1, 8))
        }
        val data = request(path = "/v1/tools/web_search", method = "POST", body = payload)
        val arr = data.optJSONArray("results")
        val results = if (arr != null) {
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optNullableString("url") ?: continue
                    add(
                        WebSearchItem(
                            title = obj.optNullableString("title").orEmpty().ifBlank { url },
                            url = url,
                            snippet = obj.optNullableString("snippet").orEmpty(),
                            published = obj.optNullableString("published"),
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        return WebSearchResponse(
            provider = data.optNullableString("provider"),
            query = data.optNullableString("query") ?: query.trim(),
            results = results,
        )
    }

    /**
     * Sends an email via `POST /v1/tools/send_email` with `confirmed = true`.
     * Must ONLY be called from the explicit Send button on an EmailDraftCard.
     */
    suspend fun sendEmail(
        to: String,
        subject: String,
        text: String,
    ): SendEmailResponse {
        val payload = JSONObject().apply {
            put("to", to.trim())
            put("subject", subject.trim())
            put("text", text.trim())
            put("confirmed", true)
        }
        val data = request(path = "/v1/tools/send_email", method = "POST", body = payload)
        return SendEmailResponse(
            sent = data.optBoolean("sent", true),
            from = data.optNullableString("from").orEmpty(),
            to = data.optNullableString("to") ?: to.trim(),
            messageId = data.optNullableString("message_id"),
        )
    }

    suspend fun postRouteLog(payload: RouteLogPayload) {
        val body = JSONObject().apply {
            put("platform", payload.platform)
            put("intended_route", payload.intendedRoute)
            put("actual_side", payload.actualSide)
            put("tokens_local", payload.tokensLocal)
            put("tokens_cloud", payload.tokensCloud)
            put("latency_ms", payload.latencyMs)
        }
        request(path = "/v1/route-log", method = "POST", body = body)
    }

    suspend fun getRouteLog(): RouteLogStats {
        val data = request(path = "/v1/route-log", method = "GET")
        return RouteLogStats(
            totalRequests = data.optInt("total_requests", 0),
            byActualSide = data.optJSONObject("by_actual_side").toIntMap(),
            byIntendedRoute = data.optJSONObject("by_intended_route").toIntMap(),
            byPlatform = data.optJSONObject("by_platform").toIntMap(),
            tokensKeptLocal = data.optInt("tokens_kept_local", 0),
            tokensSentCloud = data.optInt("tokens_sent_cloud", 0),
            avgLatencyMs = data.optDouble("avg_latency_ms", 0.0),
        )
    }

    private suspend fun request(
        path: String,
        method: String,
        body: JSONObject? = null,
        authenticated: Boolean = true,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JSONObject {
        val creds = if (authenticated) {
            cachedCredentials ?: registerDevice()
        } else {
            null
        }
        val usedToken = creds?.token

        return try {
            executeHttp(
                path = path,
                method = method,
                body = body,
                bearerToken = usedToken,
                extraHeaders = extraHeaders,
            )
        } catch (err: SpriteHttpException) {
            if (err.statusCode == 401 && authenticated) {
                // Device token may have been reset on the Sprite; clear token, re-register once, and retry.
                val fresh = reRegisterAfterUnauthorized(usedToken)
                executeHttp(
                    path = path,
                    method = method,
                    body = body,
                    bearerToken = fresh.token,
                    extraHeaders = extraHeaders,
                )
            } else {
                throw err
            }
        }
    }

    private suspend fun executeHttp(
        path: String,
        method: String,
        body: JSONObject?,
        bearerToken: String?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val appCheckToken = try {
            appCheckTokenProvider()
        } catch (_: Throwable) {
            null
        }

        val url = URL("$cleanBaseUrl$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (!appCheckToken.isNullOrBlank()) {
                setRequestProperty("X-Firebase-AppCheck", appCheckToken)
            }
            for ((k, v) in extraHeaders) {
                if (v.isNotBlank()) {
                    setRequestProperty(k, v)
                }
            }
            if (body != null || method == "POST" || method == "PUT") {
                doOutput = true
            }
        }

        try {
            if (body != null) {
                conn.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            } else if (method == "POST" || method == "PUT") {
                conn.outputStream.use { os ->
                    os.write("{}".toByteArray(Charsets.UTF_8))
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val detail = parseErrorDetail(text)
                val msg = if (detail.isNotBlank()) {
                    "Sprite $method $path failed ($code): $detail"
                } else {
                    "Sprite $method $path failed ($code)"
                }
                throw SpriteHttpException(statusCode = code, detail = detail, message = msg)
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val PREFS_NAME = "hearth_sprite_device_v1"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN = "token"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 15_000
    }
}

private fun parseErrorDetail(rawText: String): String {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return ""
    return try {
        val obj = JSONObject(trimmed)
        obj.optNullableString("error") ?: trimmed
    } catch (_: Throwable) {
        trimmed
    }
}

private fun JSONObject.optNullableString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").ifBlank { null }
}

private fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val d = optDouble(key, Double.NaN)
    return if (d.isNaN()) null else d
}

private fun JSONObject.optNullableInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val d = optDouble(key, Double.NaN)
    return if (d.isNaN()) null else d.toInt()
}

private fun JSONArray?.optNullableDouble(index: Int): Double? {
    if (this == null || index < 0 || index >= length() || isNull(index)) return null
    val d = optDouble(index, Double.NaN)
    return if (d.isNaN()) null else d
}

private fun JSONArray?.optNullableInt(index: Int): Int? {
    if (this == null || index < 0 || index >= length() || isNull(index)) return null
    val d = optDouble(index, Double.NaN)
    return if (d.isNaN()) null else d.toInt()
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (i in 0 until length()) {
            add(optString(i, ""))
        }
    }.filter { it.isNotBlank() }
}

private fun JSONObject?.toIntMap(): Map<String, Int> {
    if (this == null) return emptyMap()
    val map = linkedMapOf<String, Int>()
    val keys = keys()
    while (keys.hasNext()) {
        val key = keys.next()
        map[key] = optInt(key, 0)
    }
    return map
}

private fun JSONObject.toReminder(): Reminder = Reminder(
    id = getString("id"),
    deviceId = optString("device_id", ""),
    title = getString("title"),
    body = optString("body", ""),
    dueAt = optString("due_at", ""),
    status = optString("status", "scheduled"),
    createdAt = optString("created_at", ""),
    sentAt = optNullableString("sent_at"),
    repeat = optNullableString("repeat") ?: "none",
)

private fun JSONObject.toArtifact(): Artifact = Artifact(
    id = optString("id", ""),
    deviceId = optString("device_id", ""),
    title = optString("title", "Saved note"),
    kind = optString("kind", "note").ifBlank { "note" },
    content = optString("content", ""),
    createdAt = optString("created_at", ""),
)
