package com.frankzhu.hearthhybrid.ai

import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.data.SpriteClient
import com.frankzhu.hearthhybrid.data.ToolsStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.ai
import com.google.firebase.ai.ondevice.DownloadStatus // VERIFY: package in firebase-ai-ondevice:16.0.0-beta08
import com.google.firebase.ai.ondevice.FirebaseAIOnDevice // VERIFY: package in firebase-ai-ondevice:16.0.0-beta08
import com.google.firebase.ai.ondevice.OnDeviceModelStatus // VERIFY: package in firebase-ai-ondevice:16.0.0-beta08
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow

/**
 * Four model roles matching `docs/PLAN.md` and `shared/routing-policy.json`:
 * - [CLASSIFIER]: ONLY_ON_DEVICE (strict JSON classification, never cloud)
 * - [LOCAL]: ONLY_ON_DEVICE (private or offline work)
 * - [HYBRID]: PREFER_ON_DEVICE (simple, non-private work)
 * - [CLOUD]: PREFER_IN_CLOUD (complex or world-knowledge work; falls back on-device offline)
 */
enum class AiRole {
    CLASSIFIER,
    LOCAL,
    HYBRID,
    CLOUD,
}

enum class OnDeviceStatus {
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE,
    UNKNOWN,
}

sealed interface OnDeviceDownloadEvent {
    data object Started : OnDeviceDownloadEvent
    data class InProgress(val bytesDownloaded: Long? = null) : OnDeviceDownloadEvent
    data object Completed : OnDeviceDownloadEvent
    data class Failed(val message: String) : OnDeviceDownloadEvent
}

data class AiGenerationResult(
    val text: String,
    val ranOn: RanOn,
)

/**
 * Abstraction over Firebase AI Logic so all Firebase AI SDK calls stay isolated
 * and can be mocked cleanly in tests.
 */
interface HybridAiClient {
    val cloudModelName: String
    suspend fun checkOnDeviceStatus(): OnDeviceStatus
    fun downloadOnDeviceModel(): Flow<OnDeviceDownloadEvent>
    suspend fun generate(role: AiRole, prompt: String): AiGenerationResult

    suspend fun generateCloudWithTools(
        prompt: String,
        spriteClient: SpriteClient?,
        toolsStatus: ToolsStatus?,
    ): CloudToolTurnResult {
        val fallback = generate(AiRole.CLOUD, prompt)
        return CloudToolTurnResult(text = fallback.text, ranOn = fallback.ranOn)
    }
}

/**
 * Firebase AI Logic implementation using `firebase-ai:18.2.0` + `firebase-ai-ondevice:16.0.0-beta08`.
 */
class FirebaseHybridAiClient(
    override val cloudModelName: String = DEFAULT_CLOUD_MODEL,
) : HybridAiClient {

    @OptIn(PublicPreviewAPI::class)
    private val classifierModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = cloudModelName,
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE),
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private val localModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = cloudModelName,
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE),
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private val hybridModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = cloudModelName,
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE),
            systemInstruction = content { text(EMBER_SYSTEM_PROMPT) },
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private val cloudModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = cloudModelName,
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_IN_CLOUD),
            systemInstruction = content { text(EMBER_SYSTEM_PROMPT) },
        )
    }

    private val cloudToolModelCache = mutableMapOf<Pair<Boolean, Boolean>, GenerativeModel>()

    @OptIn(PublicPreviewAPI::class)
    override suspend fun checkOnDeviceStatus(): OnDeviceStatus {
        return try {
            // VERIFY: FirebaseAIOnDevice.checkStatus() signature and OnDeviceModelStatus enum/constants
            when (FirebaseAIOnDevice.checkStatus()) {
                OnDeviceModelStatus.AVAILABLE -> OnDeviceStatus.AVAILABLE
                OnDeviceModelStatus.DOWNLOADABLE -> OnDeviceStatus.DOWNLOADABLE
                OnDeviceModelStatus.DOWNLOADING -> OnDeviceStatus.DOWNLOADING
                OnDeviceModelStatus.UNAVAILABLE -> OnDeviceStatus.UNAVAILABLE
                else -> OnDeviceStatus.UNKNOWN
            }
        } catch (_: Throwable) {
            OnDeviceStatus.UNAVAILABLE
        }
    }

    @OptIn(PublicPreviewAPI::class)
    override fun downloadOnDeviceModel(): Flow<OnDeviceDownloadEvent> = flow {
        // VERIFY: FirebaseAIOnDevice.download() returns Flow<DownloadStatus>
        FirebaseAIOnDevice.download().collect { status ->
            when (status) {
                is DownloadStatus.DownloadStarted -> {
                    emit(OnDeviceDownloadEvent.Started)
                }
                is DownloadStatus.DownloadInProgress -> {
                    emit(OnDeviceDownloadEvent.InProgress(extractBytesDownloaded(status)))
                }
                is DownloadStatus.DownloadCompleted -> {
                    emit(OnDeviceDownloadEvent.Completed)
                }
                is DownloadStatus.DownloadFailed -> {
                    emit(OnDeviceDownloadEvent.Failed(extractFailureMessage(status)))
                }
            }
        }
    }.catch { err ->
        emit(OnDeviceDownloadEvent.Failed(err.message ?: "On-device model download failed"))
    }

    override suspend fun generate(role: AiRole, prompt: String): AiGenerationResult {
        val (model, effectivePrompt, defaultSide) = when (role) {
            AiRole.CLASSIFIER -> Triple(
                classifierModel,
                "$CLASSIFIER_SYSTEM_PROMPT\n\nUser message:\n$prompt",
                RanOn.DEVICE,
            )
            AiRole.LOCAL -> Triple(
                localModel,
                "$EMBER_SYSTEM_PROMPT\n\n$prompt",
                RanOn.DEVICE,
            )
            AiRole.HYBRID -> Triple(hybridModel, prompt, RanOn.DEVICE)
            AiRole.CLOUD -> Triple(cloudModel, prompt, RanOn.CLOUD)
        }

        val response = model.generateContent(effectivePrompt)
        val text = response.text?.trim().orEmpty()
        val ranOn = detectRanOn(response, defaultSide)
        return AiGenerationResult(text = text, ranOn = ranOn)
    }

    /**
     * Execute a `PREFER_IN_CLOUD` turn with Sprite connector tools (`web_search`, `draft_email`).
     * Never used for `CLASSIFIER`, `LOCAL`, `HYBRID`, `keepOnDevice`, or `offline` turns.
     */
    override suspend fun generateCloudWithTools(
        prompt: String,
        spriteClient: SpriteClient?,
        toolsStatus: ToolsStatus?,
    ): CloudToolTurnResult {
        val showEmail = CloudFunctionCalling.showEmailEnabled
        val tools = CloudFunctionCalling.buildToolsForStatus(toolsStatus, showEmail = showEmail)
        if (tools.isEmpty() || spriteClient == null) {
            val plain = generate(AiRole.CLOUD, prompt)
            return CloudToolTurnResult(text = plain.text, ranOn = plain.ranOn)
        }

        val cacheKey = (toolsStatus?.webSearchAvailable == true) to ((toolsStatus?.sendEmailAvailable == true) && showEmail)
        val toolModel = synchronized(cloudToolModelCache) {
            cloudToolModelCache.getOrPut(cacheKey) {
                CloudFunctionCalling.createCloudModelWithTools(
                    cloudModelName = cloudModelName,
                    systemPrompt = CLOUD_SYSTEM_PROMPT,
                    tools = tools,
                )
            }
        }

        return CloudFunctionCalling.runCloudChatWithTools(
            model = toolModel,
            prompt = prompt,
            spriteClient = spriteClient,
            detectRanOn = ::detectRanOn,
        )
    }

    private fun detectRanOn(
        response: GenerateContentResponse,
        defaultSide: RanOn,
    ): RanOn {
        return try {
            val getter = response.javaClass.methods.firstOrNull { method ->
                method.parameterCount == 0 &&
                    (method.name == "getInferenceSource" || method.name == "inferenceSource")
            }
            val value = getter?.invoke(response)?.toString()?.uppercase() ?: return defaultSide
            when {
                "ON_DEVICE" in value || "DEVICE" in value -> RanOn.DEVICE
                "IN_CLOUD" in value || "CLOUD" in value -> RanOn.CLOUD
                else -> defaultSide
            }
        } catch (_: Throwable) {
            defaultSide
        }
    }

    private fun extractBytesDownloaded(status: Any): Long? {
        return try {
            val method = status.javaClass.methods.firstOrNull { m ->
                m.parameterCount == 0 && (
                    m.name == "getTotalBytesDownloaded" ||
                        m.name == "getBytesDownloaded" ||
                        m.name == "totalBytesDownloaded" ||
                        m.name == "bytesDownloaded"
                    )
            }
            (method?.invoke(status) as? Number)?.toLong()
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractFailureMessage(status: Any): String {
        return try {
            val method = status.javaClass.methods.firstOrNull { m ->
                m.parameterCount == 0 && (
                    m.name == "getE" ||
                        m.name == "getException" ||
                        m.name == "getCause" ||
                        m.name == "getMessage"
                    )
            }
            when (val value = method?.invoke(status)) {
                is Throwable -> value.message ?: value.javaClass.simpleName
                is String -> value
                else -> "On-device model download failed"
            }
        } catch (_: Throwable) {
            "On-device model download failed"
        }
    }

    companion object {
        const val DEFAULT_CLOUD_MODEL = "gemini-3.8-flash"

        const val CLASSIFIER_SYSTEM_PROMPT =
            "You are a strict JSON privacy and complexity classifier for a household assistant. " +
                "Classify the user message and reply ONLY with compact JSON matching: " +
                "{\"sensitive\": boolean, \"complexity\": \"low\"|\"high\", \"needs_world_knowledge\": boolean} " +
                "Mark sensitive=true for personal names, health/medical info, money/bills, addresses, phones, emails, or codes. " +
                "Mark complexity=\"high\" for multi-day planning, budgets, comparisons, or detailed itineraries. " +
                "Mark needs_world_knowledge=true for current facts, weather, hours, news, web search, drafting/sending email, or external lookup."

        const val EMBER_SYSTEM_PROMPT =
            "You are Ember, a warm, concise, practical household helper for a busy parent. " +
                "Give clear, actionable answers for notes, reminders, family schedules, and household planning. " +
                "If the prompt contains privacy placeholders like [PERSON_1], [HEALTH_1], [MONEY_1], [ADDRESS_1], [PHONE_1], or [EMAIL_1], " +
                "keep those exact placeholder tokens intact in your response so the device can restore them locally."

        const val CLOUD_SYSTEM_PROMPT =
            "$EMBER_SYSTEM_PROMPT " +
                "When web_search is available, use it for live facts, local places, hours, weather, news, or links. " +
                "When draft_email is available and the user asks to write or send an email to a recipient, call draft_email so the user can review and confirm sending in the app. " +
                "When the user asks to schedule a reminder with a time, call create_reminder so they can approve it in the app. " +
                "When the user asks to remember or save a non-private household note, call save_memory so they can approve it in the app."
    }
}
