import Foundation
import Redaction
import Router

/// Context note passed into prompt construction (private notes are excluded from cloud routes).
struct ContextNote: Sendable, Equatable {
    let key: String
    let value: String
    let isPrivate: Bool
}

/// Telemetry side values matching `shared/api.openapi.yaml` (`/v1/route-log`).
enum ActualSide: String, Sendable, Equatable {
    case onDevice = "on_device"
    case cloud = "cloud"
    case redactedCloud = "redacted_cloud"
    case offlineFallback = "offline_fallback"
}

/// Complete result of running a single user turn through Hearth's smart router.
struct AssistantResponse: Sendable, Equatable {
    let text: String
    let routeDecision: RouteDecision
    let ranOn: ExecutionSide
    let actualSide: ActualSide
    let badge: String
    let latencyMs: Int
    let classifier: ClassifierResult
    let usedFallbackClassifier: Bool
    let redactedPrompt: String?
    let redactionMapping: [String: String]?
    let tokensLocal: Int
    let tokensCloud: Int
}

/// Orchestrates classification, shared routing policy evaluation, local redaction/reinsertion,
/// Firebase AI Logic execution, and anonymous Sprite route-log reporting.
/// Mirrors `web/src/assistant.js`.
struct AssistantCoordinator: Sendable {
    let ai: any HybridAIProviding
    let spriteClient: SpriteClient

    func run(
        prompt: String,
        keepOnDevice: Bool,
        online: Bool,
        spriteConnected: Bool,
        contextNotes: [ContextNote]
    ) async throws -> AssistantResponse {
        let clock = ContinuousClock()
        let startedAt = clock.now

        // 1. Classify strictly on-device, falling back to deterministic local regex (never cloud).
        let (classifier, usedFallbackClassifier) = await classify(prompt: prompt)

        // 2. Evaluate shared routing policy (`shared/routing-policy.json`).
        let routeDecision = try SmartRouter.route(
            RoutingRequest(
                online: online,
                keepOnDevice: keepOnDevice,
                classifier: classifier
            )
        )

        var replyText = ""
        var ranOn: ExecutionSide = .device
        var redactedPrompt: String?
        var redactionMapping: [String: String]?
        var tokensLocal = 0
        var tokensCloud = 0

        // 3. Execute on the chosen model role.
        switch routeDecision.route {
        case .local:
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: true) + prompt
            let output = try await ai.generate(role: .local, prompt: fullPrompt)
            replyText = output.text
            ranOn = output.ranOn
            tokensLocal = estimateTokens(fullPrompt) + estimateTokens(replyText)

        case .hybrid:
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: false) + prompt
            let output = try await ai.generate(role: .hybrid, prompt: fullPrompt)
            replyText = output.text
            ranOn = output.ranOn
            let totalTokens = estimateTokens(fullPrompt) + estimateTokens(replyText)
            if ranOn == .device {
                tokensLocal = totalTokens
            } else {
                tokensCloud = totalTokens
            }

        case .redactThenCloud:
            // Redact strictly on device before any cloud call.
            let redaction = Redactor.redact(prompt)
            redactedPrompt = redaction.redacted
            redactionMapping = redaction.mapping
            tokensLocal += estimateTokens(prompt)

            let cloudInput = buildContextPrefix(contextNotes, includePrivate: false)
                + redaction.redacted
                + "\n\n(Important: keep any [CATEGORY_N] placeholders unchanged in your reply.)"

            let output = try await ai.generate(role: .cloud, prompt: cloudInput)
            ranOn = output.ranOn

            // Restore placeholders locally on device.
            replyText = Redactor.reinsert(output.text, mapping: redaction.mapping)

            let callTokens = estimateTokens(cloudInput) + estimateTokens(output.text)
            if ranOn == .cloud {
                tokensCloud = callTokens
            } else {
                tokensLocal += callTokens
            }

        case .cloud:
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: false) + prompt
            let output = try await ai.generate(role: .cloud, prompt: fullPrompt)
            replyText = output.text
            ranOn = output.ranOn
            let totalTokens = estimateTokens(fullPrompt) + estimateTokens(replyText)
            if ranOn == .cloud {
                tokensCloud = totalTokens
            } else {
                tokensLocal = totalTokens
            }
        }

        // 4. Compute real badge & telemetry side from actual execution.
        let actualSide: ActualSide
        let badge: String
        if routeDecision.ruleID == "offline_fallback" {
            actualSide = .offlineFallback
            badge = "Offline fallback"
        } else if routeDecision.route == .redactThenCloud {
            if ranOn == .cloud {
                actualSide = .redactedCloud
                badge = "Redacted → Cloud"
            } else {
                actualSide = .onDevice
                badge = "On device"
            }
        } else if ranOn == .device {
            actualSide = .onDevice
            badge = "On device"
        } else {
            actualSide = .cloud
            badge = "Cloud"
        }

        let elapsed = startedAt.duration(to: clock.now)
        let latencyMs = max(
            1,
            Int(elapsed.components.seconds * 1_000 + elapsed.components.attoseconds / 1_000_000_000_000_000)
        )

        // 5. Fire-and-forget anonymous route telemetry to Sprite.
        if online && spriteConnected {
            let payload = RouteLogPayload(
                platform: "ios",
                intendedRoute: routeDecision.route.rawValue,
                actualSide: actualSide.rawValue,
                tokensLocal: tokensLocal,
                tokensCloud: tokensCloud,
                latencyMs: latencyMs
            )
            let client = spriteClient
            Task {
                try? await client.postRouteLog(payload)
            }
        }

        return AssistantResponse(
            text: replyText,
            routeDecision: routeDecision,
            ranOn: ranOn,
            actualSide: actualSide,
            badge: badge,
            latencyMs: latencyMs,
            classifier: classifier,
            usedFallbackClassifier: usedFallbackClassifier,
            redactedPrompt: redactedPrompt,
            redactionMapping: redactionMapping,
            tokensLocal: tokensLocal,
            tokensCloud: tokensCloud
        )
    }

    private func classify(prompt: String) async -> (ClassifierResult, Bool) {
        if ai.isConfigured {
            do {
                let output = try await ai.generate(role: .classifier, prompt: prompt)
                if let parsed = FallbackClassifier.parseClassifierJSON(output.text) {
                    return (parsed, false)
                }
            } catch {
                // On-device classifier unavailable; fall back to local regex/keywords.
            }
        }
        return (FallbackClassifier.classify(prompt), true)
    }

    private func buildContextPrefix(_ notes: [ContextNote], includePrivate: Bool) -> String {
        let allowed = notes.filter { includePrivate || !$0.isPrivate }
        guard !allowed.isEmpty else { return "" }
        let lines = allowed.prefix(8).map { "- \($0.key): \($0.value)" }
        return "Household notes for context:\n\(lines.joined(separator: "\n"))\n\nUser request:\n"
    }

    private func estimateTokens(_ text: String) -> Int {
        guard !text.isEmpty else { return 0 }
        return max(1, (text.count + 3) / 4)
    }
}
