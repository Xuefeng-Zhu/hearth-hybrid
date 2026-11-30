import Foundation
import FirebaseAILogic
import FirebaseCore
#if canImport(FoundationModels)
import FoundationModels
#endif

/// The four AI model roles shared across Hearth clients (Web, Android, iOS).
public enum AIModelRole: String, Sendable {
    /// ONLY_ON_DEVICE JSON privacy & complexity classifier (never calls cloud).
    case classifier
    /// ONLY_ON_DEVICE for private / offline / "Keep on device" requests.
    case local
    /// PREFER_ON_DEVICE (Apple Intelligence primary, Gemini cloud secondary).
    case hybrid
    /// PREFER_IN_CLOUD (Gemini cloud primary, Apple Intelligence secondary).
    case cloud
}

/// Which execution environment produced a model response.
public enum ExecutionSide: String, Sendable, Equatable {
    case device
    case cloud
}

/// Result returned by `HybridAIProviding.generate(role:prompt:)`.
public struct AIGenerationOutput: Sendable, Equatable {
    public let text: String
    public let ranOn: ExecutionSide

    public init(text: String, ranOn: ExecutionSide) {
        self.text = text
        self.ranOn = ranOn
    }
}

/// Apple Intelligence / on-device Foundation Model availability state.
public enum OnDeviceAvailabilityStatus: Equatable, Sendable {
    case available
    case appleIntelligenceNotEnabled
    case modelNotReady
    case deviceNotEligible
    case unavailable(String)

    public var isAvailable: Bool {
        if case .available = self { return true }
        return false
    }

    public var chipLabel: String {
        switch self {
        case .available:
            return "Apple Intelligence ready"
        case .appleIntelligenceNotEnabled:
            return "Apple Intelligence off"
        case .modelNotReady:
            return "Apple Intelligence downloading"
        case .deviceNotEligible:
            return "On-device AI unsupported"
        case .unavailable:
            return "On-device AI unavailable"
        }
    }

    public var hintMessage: String {
        switch self {
        case .available:
            return "Apple Intelligence is enabled on this iPhone. Private requests stay on device via Firebase AI Logic."
        case .appleIntelligenceNotEnabled:
            return "Turn on Apple Intelligence in Settings → Apple Intelligence & Siri to run private requests on device."
        case .modelNotReady:
            return "Apple Intelligence models are still downloading. Connect to Wi-Fi and power; Hearth will use cloud fallback where allowed."
        case .deviceNotEligible:
            return "This device does not support Apple Intelligence (requires iPhone 15 Pro or later on iOS 26+). Non-private requests will run in cloud."
        case .unavailable(let detail):
            return "Apple Intelligence is unavailable (\(detail)). Enable it in Settings → Apple Intelligence & Siri."
        }
    }
}

public enum HybridAIError: Error, LocalizedError, Sendable {
    case firebaseNotConfigured
    case emptyResponse

    public var errorDescription: String? {
        switch self {
        case .firebaseNotConfigured:
            return "Firebase is not configured. Drop GoogleService-Info.plist into ios/HearthHybrid/ and rebuild in Xcode."
        case .emptyResponse:
            return "The model returned an empty response."
        }
    }
}

/// Protocol isolating ALL Firebase AI Logic SDK calls to this single file (`HybridAI.swift`).
/// Any SDK API changes in Firebase iOS 12.13.0+ are a one-file fix here.
public protocol HybridAIProviding: Sendable {
    var isConfigured: Bool { get }
    var cloudModelName: String { get }
    func checkOnDeviceAvailability() async -> OnDeviceAvailabilityStatus
    func generate(role: AIModelRole, prompt: String) async throws -> AIGenerationOutput
}

/// Internal extension protocol for cloud-only (`PREFER_IN_CLOUD`) function calling.
/// Never used for `.classifier`, `.local` (`ONLY_ON_DEVICE`), `.hybrid`, `keepOnDevice`, or `offline`.
protocol CloudToolCapableAI: HybridAIProviding {
    func generateCloudWithTools(
        prompt: String,
        spriteClient: SpriteClient?,
        toolsStatus: ToolsStatus?
    ) async throws -> CloudToolTurnResult
}

/// Production implementation backed by Firebase AI Logic SDK (v12.13.0+) + Apple Foundation Models.
public final class FirebaseHybridAI: HybridAIProviding, CloudToolCapableAI {
    /// Cloud model matching `web/src/firebase.js` (billing-not-required tier).
    /// Can be overridden via Info.plist key `CLOUD_MODEL`.
    public static let defaultCloudModelName = "gemini-3.8-flash"

    public let cloudModelName: String

    private static let classifierSystemPrompt = """
    You are a strict JSON privacy and complexity classifier for a household assistant. \
    Classify the user message and reply ONLY with compact JSON matching: \
    {"sensitive": boolean, "complexity": "low"|"high", "needs_world_knowledge": boolean}. \
    Mark sensitive=true for personal names, health/medical info, money/bills, addresses, phones, emails, or codes. \
    Mark complexity="high" for multi-day planning, budgets, comparisons, or detailed itineraries. \
    Mark needs_world_knowledge=true for current facts, weather, hours, news, web search, drafting/sending email, or external lookup.
    """

    private static let emberSystemPrompt = """
    You are Ember, a warm, concise, practical household helper for a busy parent. \
    Give clear, actionable answers for notes, reminders, family schedules, and household planning. \
    If the prompt contains privacy placeholders like [PERSON_1], [HEALTH_1], [MONEY_1], [ADDRESS_1], [PHONE_1], or [EMAIL_1], \
    keep those exact placeholder tokens intact in your response so the device can restore them locally.
    """

    private static let cloudSystemPrompt = """
    \(emberSystemPrompt) \
    When web_search is available, use it for live facts, local places, hours, weather, news, or links. \
    When draft_email is available and the user asks to write or send an email to a recipient, call draft_email so the user can review and confirm sending in the app. \
    When create_reminder is available and the user asks to schedule a reminder, call create_reminder with an ISO-8601 due_at timestamp so the user can approve it. \
    When save_memory is available and the user asks to save a non-private household note, call save_memory with an appropriate kind (note, profile, person, place, topic, or daily) so the user can approve it.
    """

    public init(cloudModelName: String? = nil) {
        if let provided = cloudModelName, !provided.isEmpty {
            self.cloudModelName = provided
        } else if let plistModel = Bundle.main.object(forInfoDictionaryKey: "CLOUD_MODEL") as? String,
                  !plistModel.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        {
            self.cloudModelName = plistModel.trimmingCharacters(in: .whitespacesAndNewlines)
        } else {
            self.cloudModelName = Self.defaultCloudModelName
        }
    }

    public var isConfigured: Bool {
        FirebaseApp.app() != nil
    }

    public func checkOnDeviceAvailability() async -> OnDeviceAvailabilityStatus {
        // VERIFY: Confirm whether FirebaseAI.SystemLanguageModel.default exposes `.availability`
        // directly in Firebase iOS SDK 12.13.0+, or rely on Apple's FoundationModels.SystemLanguageModel.
        #if canImport(FoundationModels)
        switch FoundationModels.SystemLanguageModel.default.availability {
        case .available:
            return .available
        case .unavailable(let reason):
            switch reason {
            case .appleIntelligenceNotEnabled:
                return .appleIntelligenceNotEnabled
            case .modelNotReady:
                return .modelNotReady
            case .deviceNotEligible:
                return .deviceNotEligible
            @unknown default:
                return .unavailable(String(describing: reason))
            }
        @unknown default:
            return .unavailable("unknown status")
        }
        #else
        return .unavailable("FoundationModels framework not linked")
        #endif
    }

    public func generate(role: AIModelRole, prompt: String) async throws -> AIGenerationOutput {
        guard isConfigured else {
            throw HybridAIError.firebaseNotConfigured
        }

        let ai = FirebaseAI.firebaseAI(backend: .googleAI())
        let cloudModel = ai.geminiModel(name: cloudModelName)
        let systemModel = FirebaseAI.SystemLanguageModel.default

        let fullPrompt: String
        switch role {
        case .classifier:
            fullPrompt = "\(Self.classifierSystemPrompt)\n\nUser message:\n\(prompt)"
        case .local, .hybrid, .cloud:
            fullPrompt = "\(Self.emberSystemPrompt)\n\n\(prompt)"
        }

        // VERIFY: If Firebase AI Logic 12.13.0+ supports `instructions:` directly on
        // `ai.generativeModelSession(model:instructions:)`, system prompts can be passed there.
        let onDeviceReady = await checkOnDeviceAvailability().isAvailable
        let text: String
        let inferredSide: ExecutionSide

        switch role {
        case .classifier, .local:
            // ONLY_ON_DEVICE: strictly runs on Apple Intelligence system model.
            let session = ai.generativeModelSession(model: systemModel)
            let response = try await session.respond(to: fullPrompt)
            text = response.content
            // VERIFY: Check if `response` exposes an inference-source property (e.g. `response.inferenceSource`)
            // in FirebaseAILogic 12.13.0+. Degrading gracefully by reporting `.device` for systemModel.
            inferredSide = .device

        case .hybrid:
            // PREFER_ON_DEVICE: Apple Intelligence primary, Gemini cloud secondary.
            let hybrid = HybridModel(primary: systemModel, secondary: cloudModel)
            let session = ai.generativeModelSession(model: hybrid)
            let response = try await session.respond(to: fullPrompt)
            text = response.content
            // VERIFY: Read actual inference source from `response` when exposed by SDK.
            // Fallback: report `.device` when Apple Intelligence is available, else `.cloud`.
            inferredSide = onDeviceReady ? .device : .cloud

        case .cloud:
            // PREFER_IN_CLOUD: Gemini cloud primary, Apple Intelligence secondary.
            let cloudFirst = HybridModel(primary: cloudModel, secondary: systemModel)
            let session = ai.generativeModelSession(model: cloudFirst)
            let response = try await session.respond(to: fullPrompt)
            text = response.content
            // VERIFY: Read actual inference source from `response` when exposed by SDK.
            // Fallback: report `.cloud` for cloudFirst model when request succeeds.
            inferredSide = .cloud
        }

        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            throw HybridAIError.emptyResponse
        }

        return AIGenerationOutput(text: trimmed, ranOn: inferredSide)
    }

    func generateCloudWithTools(
        prompt: String,
        spriteClient: SpriteClient?,
        toolsStatus: ToolsStatus?
    ) async throws -> CloudToolTurnResult {
        guard isConfigured else {
            throw HybridAIError.firebaseNotConfigured
        }

        let tools = CloudFunctionCalling.buildTools(for: toolsStatus)
        guard !tools.isEmpty, let spriteClient else {
            let plain = try await generate(role: .cloud, prompt: prompt)
            return CloudToolTurnResult(text: plain.text, ranOn: plain.ranOn)
        }

        return try await CloudFunctionCalling.runCloudChatWithTools(
            cloudModelName: cloudModelName,
            systemPrompt: Self.cloudSystemPrompt,
            prompt: prompt,
            spriteClient: spriteClient,
            toolsStatus: toolsStatus
        )
    }
}
