package com.frankzhu.hearthhybrid.assistant

import android.os.SystemClock
import com.frankzhu.hearthhybrid.ai.AiRole
import com.frankzhu.hearthhybrid.ai.HybridAiClient
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.ClassifierResult
import com.frankzhu.hearthhybrid.core.FallbackClassifier
import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.core.Redactor
import com.frankzhu.hearthhybrid.core.RouteDecision
import com.frankzhu.hearthhybrid.core.RouteKind
import com.frankzhu.hearthhybrid.core.RouteRequest
import com.frankzhu.hearthhybrid.core.Router
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.RouteLogPayload
import com.frankzhu.hearthhybrid.data.SpriteClient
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
    val redactedPrompt: String? = null,
    val redactionMapping: Map<String, String> = emptyMap(),
    val tokensLocal: Int = 0,
    val tokensCloud: Int = 0,
)

/**
 * Ember assistant orchestration mirroring `web/src/assistant.js`:
 * 1. Classify strictly on-device (`ONLY_ON_DEVICE`), falling back to [FallbackClassifier] (never cloud).
 * 2. Route via [Router.route] using the shared routing policy.
 * 3. Execute on the chosen Firebase AI Logic role (`local`, `hybrid`, `redact_then_cloud`, `cloud`).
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
    ): AssistantResult {
        val startedAt = SystemClock.elapsedRealtime()

        // 1. Classify strictly on-device (or local regex fallback; never cloud)
        val (classifier, usedFallbackClassifier) = classifyPrompt(prompt)

        // 2. Evaluate shared routing policy
        val routeDecision = Router.route(
            RouteRequest(
                online = online,
                keepOnDevice = keepOnDevice,
                classifier = classifier,
            )
        )

        var text = ""
        var ranOn = RanOn.DEVICE
        var redactedPrompt: String? = null
        var redactionMapping: Map<String, String> = emptyMap()
        var tokensLocal = 0
        var tokensCloud = 0

        // 3. Execute on the chosen model role
        when (routeDecision.route) {
            RouteKind.LOCAL -> {
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = true) + prompt
                val res = aiClient.generate(AiRole.LOCAL, fullPrompt)
                text = res.text
                ranOn = res.ranOn
                tokensLocal = estimateTokens(fullPrompt) + estimateTokens(text)
            }

            RouteKind.HYBRID -> {
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = false) + prompt
                val res = aiClient.generate(AiRole.HYBRID, fullPrompt)
                text = res.text
                ranOn = res.ranOn
                val total = estimateTokens(fullPrompt) + estimateTokens(text)
                if (ranOn == RanOn.DEVICE) tokensLocal = total else tokensCloud = total
            }

            RouteKind.REDACT_THEN_CLOUD -> {
                // Redact strictly on device before any cloud call
                val redaction = Redactor.redact(prompt)
                redactedPrompt = redaction.redacted
                redactionMapping = redaction.mapping
                tokensLocal += estimateTokens(prompt)

                val cloudInput = buildContextPrefix(contextNotes, includePrivate = false) +
                    redaction.redacted +
                    "\n\n(Important: keep any [CATEGORY_N] placeholders unchanged in your reply.)"

                val res = aiClient.generate(AiRole.CLOUD, cloudInput)
                val rawReply = res.text
                ranOn = res.ranOn

                // Restore placeholders strictly on device
                text = Redactor.reinsert(rawReply, redaction.mapping)

                val total = estimateTokens(cloudInput) + estimateTokens(rawReply)
                if (ranOn == RanOn.CLOUD) {
                    tokensCloud = total
                } else {
                    tokensLocal += total
                }
            }

            RouteKind.CLOUD -> {
                val fullPrompt = buildContextPrefix(contextNotes, includePrivate = false) + prompt
                val res = aiClient.generate(AiRole.CLOUD, fullPrompt)
                text = res.text
                ranOn = res.ranOn
                val total = estimateTokens(fullPrompt) + estimateTokens(text)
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
            redactedPrompt = redactedPrompt,
            redactionMapping = redactionMapping,
            tokensLocal = tokensLocal,
            tokensCloud = tokensCloud,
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

    private suspend fun classifyPrompt(prompt: String): Pair<ClassifierResult, Boolean> {
        try {
            val res = aiClient.generate(AiRole.CLASSIFIER, prompt)
            val parsed = FallbackClassifier.parseClassifierJson(res.text)
            if (parsed != null) {
                return parsed to false
            }
        } catch (_: Throwable) {
            // On-device classifier unavailable; fall back to local keyword/regex classifier.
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
}
