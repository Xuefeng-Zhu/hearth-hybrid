package com.frankzhu.hearthhybrid.ai

import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.core.ToolApprovalProposal
import com.frankzhu.hearthhybrid.data.EmailDraft
import com.frankzhu.hearthhybrid.data.SpriteClient
import com.frankzhu.hearthhybrid.data.ToolsStatus
import com.frankzhu.hearthhybrid.data.WebSearchItem
import com.frankzhu.hearthhybrid.data.WebSearchResponse
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionCallPart // VERIFY: com.google.firebase.ai.type in firebase-ai:18.2.0
import com.google.firebase.ai.type.FunctionDeclaration // VERIFY: com.google.firebase.ai.type in firebase-ai:18.2.0
import com.google.firebase.ai.type.FunctionResponsePart // VERIFY: com.google.firebase.ai.type in firebase-ai:18.2.0
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.Schema // VERIFY: com.google.firebase.ai.type in firebase-ai:18.2.0
import com.google.firebase.ai.type.Tool // VERIFY: com.google.firebase.ai.type in firebase-ai:18.2.0
import com.google.firebase.ai.type.content
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

data class CloudToolTurnResult(
    val text: String,
    val ranOn: RanOn,
    val webSearches: List<WebSearchResponse> = emptyList(),
    val emailDrafts: List<EmailDraft> = emptyList(),
    val approvals: List<ToolApprovalProposal> = emptyList(),
    val toolRounds: Int = 0,
    val extraTextChars: Int = 0,
    val cloudVerified: Boolean = false,
)

/**
 * Isolated Firebase AI Logic function-calling helper for the `PREFER_IN_CLOUD` model ONLY.
 *
 * Security & privacy invariants:
 * - Never used for `CLASSIFIER`, `LOCAL` (`ONLY_ON_DEVICE`), `HYBRID` (`PREFER_ON_DEVICE`),
 *   `keepOnDevice`, or `offline` turns.
 * - `web_search(query)` executes via [SpriteClient.webSearch] and returns sanitized results to the model.
 * - `draft_email(to, subject, body)` NEVER sends email; it returns `awaiting_user_confirmation`
 *   and surfaces an [EmailDraft] card in the UI for explicit user confirmation.
 */
object CloudFunctionCalling {
    const val MAX_TOOL_ROUNDS = 3

    @Volatile
    var showEmailEnabled: Boolean = true

    private val WEB_SEARCH_DECLARATION: FunctionDeclaration by lazy {
        FunctionDeclaration(
            name = "web_search",
            description = "Search the web for current information, local places, hours, weather, news, or links.",
            parameters = mapOf(
                "query" to Schema.string(
                    description = "Concise search query string.",
                ),
            ),
        )
    }

    private val DRAFT_EMAIL_DECLARATION: FunctionDeclaration by lazy {
        FunctionDeclaration(
            name = "draft_email",
            description = "Draft a plain-text email for the user to review and confirm in the app before sending. Does not send immediately.",
            parameters = mapOf(
                "to" to Schema.string(
                    description = "Single recipient email address.",
                ),
                "subject" to Schema.string(
                    description = "Email subject line.",
                ),
                "body" to Schema.string(
                    description = "Plain-text email body.",
                ),
            ),
        )
    }

    private val CREATE_REMINDER_DECLARATION: FunctionDeclaration by lazy {
        FunctionDeclaration(
            name = "create_reminder",
            description = "Propose scheduling a household reminder for explicit user approval in the app. Does not schedule immediately.",
            parameters = mapOf(
                "title" to Schema.string(
                    description = "Short reminder title.",
                ),
                "due_at" to Schema.string(
                    description = "Due timestamp in ISO-8601 format (e.g. 2026-11-30T17:00:00Z).",
                ),
                "repeat" to Schema.string(
                    description = "Optional repeat schedule: none, daily, weekdays, weekly, or monthly.",
                ),
            ),
        )
    }

    private val SAVE_MEMORY_DECLARATION: FunctionDeclaration by lazy {
        FunctionDeclaration(
            name = "save_memory",
            description = "Propose saving a household memory note for explicit user approval in the app. Does not save immediately.",
            parameters = mapOf(
                "key" to Schema.string(
                    description = "Short key or identifier for the household note.",
                ),
                "value" to Schema.string(
                    description = "The note text or household detail to save.",
                ),
                "kind" to Schema.string(
                    description = "Memory kind: note, profile, person, place, topic, or daily.",
                ),
            ),
        )
    }

    fun buildToolsForStatus(
        toolsStatus: ToolsStatus?,
        showEmail: Boolean = showEmailEnabled,
    ): List<Tool> {
        val declarations = buildList {
            if (toolsStatus?.webSearchAvailable == true) add(WEB_SEARCH_DECLARATION)
            if (showEmail && toolsStatus?.sendEmailAvailable == true) add(DRAFT_EMAIL_DECLARATION)
            add(CREATE_REMINDER_DECLARATION)
            add(SAVE_MEMORY_DECLARATION)
        }
        return if (declarations.isEmpty()) {
            emptyList()
        } else {
            listOf(Tool.functionDeclarations(declarations))
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun createCloudModelWithTools(
        cloudModelName: String,
        systemPrompt: String,
        tools: List<Tool>,
    ): GenerativeModel {
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = cloudModelName,
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_IN_CLOUD),
            systemInstruction = content { text(systemPrompt) },
            tools = tools.ifEmpty { null },
        )
    }

    suspend fun runCloudChatWithTools(
        model: GenerativeModel,
        prompt: String,
        spriteClient: SpriteClient?,
        maxRounds: Int = MAX_TOOL_ROUNDS,
    ): CloudToolTurnResult {
        val chat = model.startChat()
        var response = chat.sendMessage(prompt)
        var rounds = 0
        var extraChars = 0
        val webSearches = mutableListOf<WebSearchResponse>()
        val emailDrafts = mutableListOf<EmailDraft>()
        val approvals = mutableListOf<ToolApprovalProposal>()

        while (rounds < maxRounds) {
            val calls = response.functionCalls
            if (calls.isEmpty()) break

            rounds += 1
            val responseParts = mutableListOf<FunctionResponsePart>()

            for (call in calls) {
                extraChars += call.args.toString().length
                val dispatched = dispatchCall(call, spriteClient)
                dispatched.webSearch?.let { webSearches.add(it) }
                dispatched.emailDraft?.let { emailDrafts.add(it) }
                dispatched.approval?.let { approvals.add(it) }
                extraChars += dispatched.responseJson.toString().length
                responseParts.add(
                    FunctionResponsePart(
                        name = dispatched.name,
                        response = dispatched.responseJson,
                    )
                )
            }

            response = chat.sendMessage(
                content("function") {
                    for (part in responseParts) {
                        part(part)
                    }
                }
            )
        }

        var finalText = response.text?.trim().orEmpty()
        if (finalText.isBlank() && emailDrafts.isNotEmpty()) {
            finalText = "I prepared an email draft below. Review the details and tap Send to deliver it."
        } else if (finalText.isBlank() && approvals.isNotEmpty()) {
            finalText = "I prepared an action below. Review the details and tap Approve to save it."
        }
        val ranOn = checkNotNull(response.reportedSide) {
            "Firebase AI Logic did not report where this response ran."
        }

        return CloudToolTurnResult(
            text = finalText,
            ranOn = ranOn,
            cloudVerified = ranOn == RanOn.CLOUD,
            webSearches = webSearches,
            emailDrafts = emailDrafts,
            approvals = approvals,
            toolRounds = rounds,
            extraTextChars = extraChars,
        )
    }

    private data class DispatchedCall(
        val name: String,
        val responseJson: JsonObject,
        val webSearch: WebSearchResponse? = null,
        val emailDraft: EmailDraft? = null,
        val approval: ToolApprovalProposal? = null,
    )

    private suspend fun dispatchCall(
        call: FunctionCallPart,
        spriteClient: SpriteClient?,
    ): DispatchedCall {
        return when (call.name) {
            "web_search" -> {
                val query = call.args.optArgString("query").trim()
                if (query.isEmpty()) {
                    return DispatchedCall(
                        name = "web_search",
                        responseJson = JsonObject(mapOf("error" to JsonPrimitive("query is required."))),
                    )
                }
                if (spriteClient == null) {
                    return DispatchedCall(
                        name = "web_search",
                        responseJson = JsonObject(mapOf("error" to JsonPrimitive("Web search connector is unavailable."))),
                    )
                }
                try {
                    val data = spriteClient.webSearch(query = query, maxResults = 5)
                    val safeItems: List<WebSearchItem> = data.results.filter { item ->
                        HearthHelpers.isSafeHttpsUrl(item.url)
                    }
                    val sanitizedSearch = data.copy(results = safeItems)
                    val jsonResults = JsonArray(
                        safeItems.map { item ->
                            JsonObject(
                                buildMap {
                                    put("title", JsonPrimitive(item.title))
                                    put("url", JsonPrimitive(item.url))
                                    put("snippet", JsonPrimitive(item.snippet))
                                    if (item.published != null) {
                                        put("published", JsonPrimitive(item.published))
                                    }
                                }
                            )
                        }
                    )
                    DispatchedCall(
                        name = "web_search",
                        responseJson = JsonObject(
                            buildMap {
                                put("provider", JsonPrimitive(sanitizedSearch.provider ?: "exa"))
                                put("query", JsonPrimitive(sanitizedSearch.query))
                                put("results", jsonResults)
                            }
                        ),
                        webSearch = sanitizedSearch,
                    )
                } catch (err: Throwable) {
                    DispatchedCall(
                        name = "web_search",
                        responseJson = JsonObject(
                            mapOf("error" to JsonPrimitive(err.message ?: "Web search failed."))
                        ),
                    )
                }
            }

            "draft_email" -> {
                val to = call.args.optArgString("to").trim()
                val subject = call.args.optArgString("subject").trim()
                val body = call.args.optArgString("body")
                    .ifBlank { call.args.optArgString("text") }
                    .trim()
                DispatchedCall(
                    name = "draft_email",
                    responseJson = JsonObject(
                        mapOf("status" to JsonPrimitive("awaiting_user_confirmation"))
                    ),
                    emailDraft = EmailDraft(
                        to = to,
                        subject = subject,
                        body = body,
                    ),
                )
            }

            "create_reminder" -> {
                val proposal = HearthHelpers.validateCreateReminderArgs(
                    title = call.args.optArgString("title"),
                    dueAt = call.args.optArgString("due_at"),
                    repeat = call.args.optArgString("repeat"),
                )
                if (proposal == null) {
                    DispatchedCall(
                        name = "create_reminder",
                        responseJson = JsonObject(
                            mapOf("error" to JsonPrimitive("title and valid ISO-8601 due_at are required."))
                        ),
                    )
                } else {
                    DispatchedCall(
                        name = "create_reminder",
                        responseJson = JsonObject(
                            mapOf("status" to JsonPrimitive("awaiting_user_approval"))
                        ),
                        approval = proposal,
                    )
                }
            }

            "save_memory" -> {
                val proposal = HearthHelpers.validateSaveMemoryArgs(
                    key = call.args.optArgString("key"),
                    value = call.args.optArgString("value"),
                    kind = call.args.optArgString("kind"),
                )
                if (proposal == null) {
                    DispatchedCall(
                        name = "save_memory",
                        responseJson = JsonObject(
                            mapOf("error" to JsonPrimitive("key, value, and valid kind are required."))
                        ),
                    )
                } else {
                    DispatchedCall(
                        name = "save_memory",
                        responseJson = JsonObject(
                            mapOf("status" to JsonPrimitive("awaiting_user_approval"))
                        ),
                        approval = proposal,
                    )
                }
            }

            else -> DispatchedCall(
                name = call.name.ifBlank { "unknown" },
                responseJson = JsonObject(
                    mapOf("error" to JsonPrimitive("Unknown tool: ${call.name}"))
                ),
            )
        }
    }

    private fun Map<String, JsonElement?>.optArgString(key: String): String {
        val elem = this[key] ?: return ""
        return try {
            elem.jsonPrimitive.content
        } catch (_: Throwable) {
            elem.toString().trim('"')
        }
    }
}
