package com.frankzhu.hearthhybrid.assistant

import android.os.SystemClock
import com.frankzhu.hearthhybrid.ai.AiRole
import com.frankzhu.hearthhybrid.ai.HybridAiClient
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.ClassifierResult
import com.frankzhu.hearthhybrid.core.FallbackClassifier
import com.frankzhu.hearthhybrid.core.HearthHelpers
import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.core.Redactor
import com.frankzhu.hearthhybrid.core.RouteDecision
import com.frankzhu.hearthhybrid.core.RouteKind
import com.frankzhu.hearthhybrid.core.RouteRequest
import com.frankzhu.hearthhybrid.core.Router
import com.frankzhu.hearthhybrid.core.ToolApprovalProposal
import com.frankzhu.hearthhybrid.data.EmailDraft
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.RouteLogPayload
import com.frankzhu.hearthhybrid.data.SpriteClient
import com.frankzhu.hearthhybrid.data.ToolsStatus
import com.frankzhu.hearthhybrid.data.WebSearchResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max

data class AssistantResult(
    val text: String,
    val routeDecision: RouteDecision,
    val ranOn: RanOn,
    val actualSide: ActualSide,
    val badge: String,
    val latencyMs: Int,
    val classifier: ClassifierResult,
    val usedFallbackClassifier: Boolean,
    val cloudVerified: Boolean = false,
    val redactedPrompt: String? = null,
    val redactionMapping: Map<String, String> = emptyMap(),
    val tokensLocal: Int = 0,
    val tokensCloud: Int = 0,
    val webSearches: List<WebSearchResponse> = emptyList(),
    val emailDrafts: List<EmailDraft> = emptyList(),
    val approvals: List<ToolApprovalProposal> = emptyList(),
    val toolRounds: Int = 0,
) {
    fun canSyncThreadTurn(): Boolean =
        cloudVerified && actualSide == ActualSide.CLOUD && !classifier.sensitive &&
            (routeDecision.route == RouteKind.CLOUD || routeDecision.route == RouteKind.HYBRID)

    fun canBeSavedAsArtifact(): Boolean = HearthHelpers.canSaveReply(
        route = routeDecision.route,
        actualSide = actualSide,
        sensitive = classifier.sensitive,
        keepOnDevice = routeDecision.ruleId == "user_keep_on_device",
        ruleId = routeDecision.ruleId,
        text = text,
    )
}

/**
 * Ember assistant orchestration mirroring `web/src/assistant.js`:
 * 1. Classify strictly on-device (`ONLY_ON_DEVICE`), falling back to [FallbackClassifier] (never cloud).
 * 2. Route via [Router.route] using the shared routing policy.
 * 3. Execute on the chosen Firebase AI Logic role (`local`, `hybrid`, `redact_then_cloud`, `cloud`).
 *    Tools (`web_search`, `draft_email`) are ONLY exposed on the cloud path when online and not keep-on-device.
 * 4. Report real execution side (`RanOn`) and post anonymous telemetry to Sprite when online.
 */
class AssistantOrchestrator(
    private val aiClient: HybridAiClient,
    private val spriteClient: SpriteClient? = null,
) {
    private val telemetryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun run(
        prompt: String,
        keepOnDevice: Boolean,
        online: Boolean,
        contextNotes: List<MemoryNote> = emptyList(),
        initialRedactionMapping: Map<String, String> = emptyMap(),
        forceSensitive: Boolean = false,
    ): AssistantResult {
        val startedAt = SystemClock.elapsedRealtime()

        val onDeviceStatus = try {
            aiClient.checkOnDeviceStatus()
        } catch (_: Throwable) {
            OnDeviceStatus.UNKNOWN
        }
        val onDeviceAvailable = when (onDeviceStatus) {
            OnDeviceStatus.AVAILABLE, OnDeviceStatus.UNKNOWN -> true
            OnDeviceStatus.DOWNLOADABLE, OnDeviceStatus.DOWNLOADING, OnDeviceStatus.UNAVAILABLE -> false
        }

        // 1. Classify strictly on-device (or local regex fallback; never cloud)
        val (rawClassifier, usedFallbackClassifier) = classifyPrompt(prompt, onDeviceAvailable)
        val hasPreRedactedTokens = PRE_REDACTED_REGEX.containsMatchIn(prompt)
        val classifier = if (forceSensitive || hasPreRedactedTokens || initialRedactionMapping.isNotEmpty()) {
            rawClassifier.copy(sensitive = true)
        } else {
            rawClassifier
        }

        // 2. Evaluate shared routing policy
        val routeDecision = Router.route(
            RouteRequest(
                online = online,
                keepOnDevice = keepOnDevice,
                onDeviceAvailable = onDeviceAvailable,
                classifier = classifier,
            )
        )

        var text = ""
        var ranOn = RanOn.DEVICE
        var cloudVerified = false
        var redactedPrompt: String? = null
        var redactionMapping: Map<String, String> = emptyMap()
        var tokensLocal = 0
        var tokensCloud = 0
        var webSearches: List<WebSearchResponse> = emptyList()
        var emailDrafts: List<EmailDraft> = emptyList()
        var approvals: List<ToolApprovalProposal> = emptyList()
        var toolRounds = 0

        // 3. Execute on the chosen model role
        when (routeDecision.route) {
            RouteKind.LOCAL -> {
                val effectiveUserPrompt = if (initialRedactionMapping.isNotEmpty()) {
                    // On-device model never leaves the phone, so restore pre-redacted placeholders locally if needed
                    Redactor.reinsert(prompt, initialRedactionMapping)
                } else {
                    prompt
                }
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = true) + effectiveUserPrompt
                val res = aiClient.generate(AiRole.LOCAL, fullPrompt)
                text = Redactor.reinsert(res.text, initialRedactionMapping)
                ranOn = res.ranOn
                tokensLocal = estimateTokens(fullPrompt) + estimateTokens(text)
            }

            RouteKind.HYBRID -> {
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = false) + prompt
                val res = aiClient.generate(AiRole.HYBRID, fullPrompt)
                text = res.text
                ranOn = res.ranOn
                cloudVerified = res.cloudVerified
                val total = estimateTokens(fullPrompt) + estimateTokens(text)
                if (ranOn == RanOn.DEVICE) tokensLocal = total else tokensCloud = total
            }

            RouteKind.REDACT_THEN_CLOUD -> {
                // Redact strictly on device before any cloud call
                val redaction = Redactor.redact(prompt)
                redactedPrompt = redaction.redacted
                redactionMapping = initialRedactionMapping + redaction.mapping
                tokensLocal += estimateTokens(prompt)

                val cloudInput = buildContextPrefix(contextNotes, includePrivate = false) +
                    redaction.redacted +
                    "\n\n(Important: keep any [CATEGORY_N] placeholders unchanged in your reply.)"

                val toolsStatus = resolveCloudToolsStatus(online = online, keepOnDevice = keepOnDevice)
                val cloudRes = aiClient.generateCloudWithTools(
                    prompt = cloudInput,
                    spriteClient = if (online && !keepOnDevice) spriteClient else null,
                    toolsStatus = toolsStatus,
                )
                val rawReply = cloudRes.text
                ranOn = cloudRes.ranOn
                webSearches = cloudRes.webSearches
                emailDrafts = cloudRes.emailDrafts.map { draft ->
                    draft.copy(
                        to = Redactor.reinsert(draft.to, redactionMapping),
                        subject = Redactor.reinsert(draft.subject, redactionMapping),
                        body = Redactor.reinsert(draft.body, redactionMapping),
                    )
                }
                approvals = cloudRes.approvals.map { proposal ->
                    when (proposal) {
                        is ToolApprovalProposal.CreateReminderProposal -> proposal.copy(
                            title = Redactor.reinsert(proposal.title, redactionMapping),
                        )
                        is ToolApprovalProposal.SaveMemoryProposal -> proposal.copy(
                            key = Redactor.reinsert(proposal.key, redactionMapping),
                            value = Redactor.reinsert(proposal.value, redactionMapping),
                        )
                    }
                }
                toolRounds = cloudRes.toolRounds

                // Restore placeholders strictly on device
                text = Redactor.reinsert(rawReply, redactionMapping)

                val extraTokens = ceil(cloudRes.extraTextChars / 4.0).toInt()
                val total = estimateTokens(cloudInput) + estimateTokens(rawReply) + extraTokens
                if (ranOn == RanOn.CLOUD) {
                    tokensCloud = total
                } else {
                    tokensLocal += total
                }
            }

            RouteKind.CLOUD -> {
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = false) + prompt
                val toolsStatus = resolveCloudToolsStatus(online = online, keepOnDevice = keepOnDevice)
                val cloudRes = aiClient.generateCloudWithTools(
                    prompt = fullPrompt,
                    spriteClient = if (online && !keepOnDevice) spriteClient else null,
                    toolsStatus = toolsStatus,
                )
                text = cloudRes.text
                ranOn = cloudRes.ranOn
                cloudVerified = cloudRes.cloudVerified
                webSearches = cloudRes.webSearches
                emailDrafts = cloudRes.emailDrafts
                approvals = cloudRes.approvals
                toolRounds = cloudRes.toolRounds

                val extraTokens = ceil(cloudRes.extraTextChars / 4.0).toInt()
                val total = estimateTokens(fullPrompt) + estimateTokens(text) + extraTokens
                if (ranOn == RanOn.CLOUD) tokensCloud = total else tokensLocal = total
            }
        }

        // 4. Compute real badge & telemetry side based on actual execution
        val (actualSide, badge) = Router.resolveActualOutcome(routeDecision, ranOn)
        val latencyMs = max(1, (SystemClock.elapsedRealtime() - startedAt).toInt())

        // 5. Best-effort anonymous route telemetry to Sprite (non-blocking)
        if (spriteClient != null && online) {
            telemetryScope.launch {
                try {
                    spriteClient.postRouteLog(
                        RouteLogPayload(
                            platform = "android",
                            intendedRoute = routeDecision.route.wireValue,
                            actualSide = actualSide.wireValue,
                            tokensLocal = tokensLocal,
                            tokensCloud = tokensCloud,
                            latencyMs = latencyMs,
                        )
                    )
                } catch (_: Throwable) {
                    // Best-effort telemetry; never block chat on Sprite outage.
                }
            }
        }

        return AssistantResult(
            text = text.ifBlank { "(Empty response from model)" },
            routeDecision = routeDecision,
            ranOn = ranOn,
            actualSide = actualSide,
            badge = badge,
            latencyMs = latencyMs,
            classifier = classifier,
            usedFallbackClassifier = usedFallbackClassifier,
            cloudVerified = cloudVerified,
            redactedPrompt = redactedPrompt,
            redactionMapping = redactionMapping,
            tokensLocal = tokensLocal,
            tokensCloud = tokensCloud,
            webSearches = webSearches,
            emailDrafts = emailDrafts,
            approvals = approvals,
            toolRounds = toolRounds,
        )
    }

    /**
     * Run a strictly on-device prep summary when opening a scheduled reminder.
     */
    suspend fun runReminderPrep(
        reminder: Reminder,
        online: Boolean,
        contextNotes: List<MemoryNote>,
    ): AssistantResult {
        val prompt = buildString {
            append("Give a brief, practical 3-bullet prep checklist for this reminder:\n")
            append("Title: ${reminder.title}\n")
            if (reminder.body.isNotBlank()) append("Details: ${reminder.body}\n")
            if (reminder.dueAt.isNotBlank()) append("Due: ${reminder.dueAt}")
        }
        return run(
            prompt = prompt,
            keepOnDevice = true,
            online = online,
            contextNotes = contextNotes,
        )
    }

    private suspend fun resolveCloudToolsStatus(
        online: Boolean,
        keepOnDevice: Boolean,
    ): ToolsStatus? {
        if (!online || keepOnDevice || spriteClient == null) return null
        spriteClient.toolsStatus?.let { return it }
        return try {
            spriteClient.getToolsStatus(refresh = false)
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun classifyPrompt(
        prompt: String,
        onDeviceAvailable: Boolean = true,
    ): Pair<ClassifierResult, Boolean> {
        if (onDeviceAvailable) {
            try {
                val res = aiClient.generate(AiRole.CLASSIFIER, prompt)
                val parsed = FallbackClassifier.parseClassifierJson(res.text)
                if (parsed != null) {
                    return FallbackClassifier.classify(prompt, onDeviceResult = parsed) to false
                }
            } catch (_: Throwable) {
                // On-device classifier unavailable; fall back to local keyword/regex classifier.
            }
        }
        return FallbackClassifier.classify(prompt) to true
    }

    private fun buildContextPrefix(
        contextNotes: List<MemoryNote>,
        includePrivate: Boolean,
    ): String {
        val allowed = contextNotes.filter { includePrivate || !it.isPrivate }
        if (allowed.isEmpty()) return ""
        val lines = allowed.take(8).joinToString("\n") { "- ${it.key}: ${it.value}" }
        return "Household notes for context:\n$lines\n\nUser request:\n"
    }

    private fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        return max(1, ceil(text.length / 4.0).toInt())
    }

    companion object {
        private val PRE_REDACTED_REGEX = Regex("""\[(?:EMAIL|PHONE|ADDRESS|MONEY|HEALTH|PERSON|CODE)_\d+]""")
    }
}
