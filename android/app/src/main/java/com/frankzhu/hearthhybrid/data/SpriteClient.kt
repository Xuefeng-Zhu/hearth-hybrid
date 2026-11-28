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

/**
 * Lightweight HTTP client for the Hearth Hybrid Sprite backend per `shared/api.openapi.yaml`.
 *
 * Uses Android's built-in [HttpURLConnection] and `org.json` with zero third-party networking
 * dependencies. Base URL comes from `BuildConfig.SPRITE_URL`.
 *
 * Private memory notes are strictly rejected from ever leaving the device.
 */
class SpriteClient(
    context: Context,
    baseUrl: String,
    private val appCheckTokenProvider: suspend () -> String? = { null },
) {
    private val cleanBaseUrl = baseUrl.trimEnd('/')
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val authMutex = Mutex()

    @Volatile
    private var cachedCredentials: DeviceCredentials? = loadCredentials()

    val baseUrl: String
        get() = cleanBaseUrl

    val deviceId: String?
        get() = cachedCredentials?.deviceId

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

        val payload = JSONObject().apply {
            put("platform", "android")
            put("label", label)
            if (!pushToken.isNullOrBlank()) {
                put("push_token", pushToken)
            } else {
                put("push_token", JSONObject.NULL)
            }
        }
        val data = executeHttp(
            path = "/v1/devices",
            method = "POST",
            body = payload,
            bearerToken = null,
        )
        val creds = DeviceCredentials(
            deviceId = data.getString("device_id"),
            token = data.getString("token"),
            platform = data.optString("platform", "android"),
        )
        saveCredentials(creds)
        creds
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
    ): Reminder {
        val payload = JSONObject().apply {
            put("title", title)
            put("body", body)
            put("due_at", dueAtIso)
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
    ): JSONObject {
        val creds = if (authenticated) {
            cachedCredentials ?: registerDevice()
        } else {
            null
        }

        return try {
            executeHttp(
                path = path,
                method = method,
                body = body,
                bearerToken = creds?.token,
            )
        } catch (err: HttpStatusException) {
            if (err.statusCode == 401 && authenticated) {
                // Device token may have been reset on the Sprite; re-register once and retry.
                saveCredentials(null)
                val fresh = registerDevice()
                executeHttp(
                    path = path,
                    method = method,
                    body = body,
                    bearerToken = fresh.token,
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
                throw HttpStatusException(code, "Sprite $method $path failed ($code): $text")
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private class HttpStatusException(
        val statusCode: Int,
        message: String,
    ) : IOException(message)

    companion object {
        private const val PREFS_NAME = "hearth_sprite_device_v1"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN = "token"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 12_000
    }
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
    sentAt = if (isNull("sent_at")) null else optString("sent_at").ifBlank { null },
)
