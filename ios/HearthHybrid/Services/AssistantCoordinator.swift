import Foundation
import Helpers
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
    let executionConfirmed: Bool
    let actualSide: ActualSide
    let badge: String
    let latencyMs: Int
    let classifier: ClassifierResult
    let usedFallbackClassifier: Bool
    let redactedPrompt: String?
    let redactionMapping: [String: String]?
    let tokensLocal: Int
    let tokensCloud: Int
    let webSearches: [WebSearchResponse]
    let emailDrafts: [EmailDraft]
    let reminderProposals: [ReminderApprovalProposal]
    let memoryProposals: [MemoryApprovalProposal]
    let toolRounds: Int

    var canSyncTranscript: Bool {
        executionConfirmed && actualSide == .cloud && !classifier.sensitive &&
            redactedPrompt == nil && redactionMapping?.isEmpty != false &&
            (routeDecision.route == .cloud || routeDecision.route == .hybrid)
    }

    var canBeSavedAsArtifact: Bool {
        HearthHelpers.canSaveReply(
            route: routeDecision.route,
            actualSideWire: actualSide.rawValue,
            sensitive: classifier.sensitive,
            keepOnDevice: routeDecision.ruleID == "user_keep_on_device",
            ruleID: routeDecision.ruleID,
            text: text
        )
    }
}

/// Orchestrates classification, shared routing policy evaluation, local redaction/reinsertion,
/// Firebase AI Logic execution (with cloud-only connector tools), and anonymous Sprite route-log reporting.
/// Mirrors `web/src/assistant.js` and Android's `AssistantOrchestrator.kt`.
struct AssistantCoordinator: Sendable {
    let ai: any HybridAIProviding
    let spriteClient: SpriteClient

    func run(
        prompt: String,
        keepOnDevice: Bool,
        online: Bool,
        spriteConnected: Bool,
        contextNotes: [ContextNote],
        initialRedactionMapping: [String: String] = [:],
        forceSensitive: Bool = false
    ) async throws -> AssistantResponse {
        let clock = ContinuousClock()
        let startedAt = clock.now

        let onDeviceAvailable = await ai.checkOnDeviceAvailability().isAvailable

        // 1. Classify strictly on-device, falling back to deterministic local regex (never cloud).
        let (rawClassifier, usedFallbackClassifier) = await classify(
            prompt: prompt,
            onDeviceAvailable: onDeviceAvailable
        )
        let hasPreRedacted = HearthHelpers.containsPreRedactedPlaceholder(prompt)
        let classifier: ClassifierResult
        if forceSensitive || hasPreRedacted || !initialRedactionMapping.isEmpty {
            classifier = ClassifierResult(
                sensitive: true,
                complexity: rawClassifier.complexity,
                needsWorldKnowledge: rawClassifier.needsWorldKnowledge
            )
        } else {
            classifier = rawClassifier
        }

        // 2. Evaluate shared routing policy (`shared/routing-policy.json`).
        let routeDecision = try SmartRouter.route(
            RoutingRequest(
                online: online,
                keepOnDevice: keepOnDevice,
                onDeviceAvailable: onDeviceAvailable,
                classifier: classifier
            )
        )

        var replyText = ""
        var ranOn: ExecutionSide = .device
        var executionConfirmed = false
        var redactedPrompt: String?
        var redactionMapping: [String: String]?
        var tokensLocal = 0
        var tokensCloud = 0
        var webSearches: [WebSearchResponse] = []
        var emailDrafts: [EmailDraft] = []
        var reminderProposals: [ReminderApprovalProposal] = []
        var memoryProposals: [MemoryApprovalProposal] = []
        var toolRounds = 0

        // 3. Execute on the chosen model role.
        // Connector tools (`web_search`, `draft_email`) run ONLY on the cloud (`PREFER_IN_CLOUD`) path
        // when online and not keepOnDevice — never on `.local`, `.hybrid`, `keepOnDevice`, or `offline`.
        switch routeDecision.route {
        case .local:
            let effectivePrompt = initialRedactionMapping.isEmpty
                ? prompt
                : Redactor.reinsert(prompt, mapping: initialRedactionMapping)
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: true) + effectivePrompt
            let output = try await ai.generate(role: .local, prompt: fullPrompt)
            replyText = initialRedactionMapping.isEmpty
                ? output.text
                : Redactor.reinsert(output.text, mapping: initialRedactionMapping)
            ranOn = output.ranOn
            executionConfirmed = output.executionConfirmed
            tokensLocal = estimateTokens(fullPrompt) + estimateTokens(replyText)

        case .hybrid:
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: false) + prompt
            let output = try await ai.generate(role: .hybrid, prompt: fullPrompt)
            replyText = output.text
            ranOn = output.ranOn
            executionConfirmed = output.executionConfirmed
            let totalTokens = estimateTokens(fullPrompt) + estimateTokens(replyText)
            if ranOn == .device {
                tokensLocal = totalTokens
            } else {
                tokensCloud = totalTokens
            }

        case .redactThenCloud:
            // Redact strictly on device before any cloud call.
            let redaction = Redactor.redact(prompt)
            let mergedMapping = initialRedactionMapping.merging(redaction.mapping) { _, new in new }
            redactedPrompt = redaction.redacted
            redactionMapping = mergedMapping
            tokensLocal += estimateTokens(prompt)

            let cloudInput = buildContextPrefix(contextNotes, includePrivate: false)
                + redaction.redacted
                + "\n\n(Important: keep any [CATEGORY_N] placeholders unchanged in your reply.)"

            let cloudResult = try await executeCloudTurn(
                prompt: cloudInput,
                online: online,
                keepOnDevice: keepOnDevice,
                spriteConnected: spriteConnected
            )
            ranOn = cloudResult.ranOn
            executionConfirmed = cloudResult.executionConfirmed
            webSearches = cloudResult.webSearches
            emailDrafts = cloudResult.emailDrafts.map { draft in
                EmailDraft(
                    id: draft.id,
                    to: Redactor.reinsert(draft.to, mapping: mergedMapping),
                    subject: Redactor.reinsert(draft.subject, mapping: mergedMapping),
                    body: Redactor.reinsert(draft.body, mapping: mergedMapping)
                )
            }
            reminderProposals = cloudResult.reminderProposals.map { proposal in
                ReminderApprovalProposal(
                    id: proposal.id,
                    title: Redactor.reinsert(proposal.title, mapping: mergedMapping),
                    dueAt: proposal.dueAt,
                    repeatRule: proposal.repeatRule
                )
            }
            memoryProposals = cloudResult.memoryProposals.map { proposal in
                MemoryApprovalProposal(
                    id: proposal.id,
                    key: Redactor.reinsert(proposal.key, mapping: mergedMapping),
                    value: Redactor.reinsert(proposal.value, mapping: mergedMapping),
                    kind: proposal.kind
                )
            }
            toolRounds = cloudResult.toolRounds

            // Restore placeholders locally on device.
            replyText = Redactor.reinsert(cloudResult.text, mapping: mergedMapping)

            let extraTokens = (cloudResult.extraTextChars + 3) / 4
            let callTokens = estimateTokens(cloudInput) + estimateTokens(cloudResult.text) + extraTokens
            if ranOn == .cloud {
                tokensCloud = callTokens
            } else {
                tokensLocal += callTokens
            }

        case .cloud:
            let fullPrompt = buildContextPrefix(contextNotes, includePrivate: false) + prompt
            let cloudResult = try await executeCloudTurn(
                prompt: fullPrompt,
                online: online,
                keepOnDevice: keepOnDevice,
                spriteConnected: spriteConnected
            )
            replyText = cloudResult.text
            ranOn = cloudResult.ranOn
            executionConfirmed = cloudResult.executionConfirmed
            webSearches = cloudResult.webSearches
            emailDrafts = cloudResult.emailDrafts
            reminderProposals = cloudResult.reminderProposals
            memoryProposals = cloudResult.memoryProposals
            toolRounds = cloudResult.toolRounds

            let extraTokens = (cloudResult.extraTextChars + 3) / 4
            let totalTokens = estimateTokens(fullPrompt) + estimateTokens(replyText) + extraTokens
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
            executionConfirmed: executionConfirmed,
            actualSide: actualSide,
            badge: badge,
            latencyMs: latencyMs,
            classifier: classifier,
            usedFallbackClassifier: usedFallbackClassifier,
            redactedPrompt: redactedPrompt,
            redactionMapping: redactionMapping,
            tokensLocal: tokensLocal,
            tokensCloud: tokensCloud,
            webSearches: webSearches,
            emailDrafts: emailDrafts,
            reminderProposals: reminderProposals,
            memoryProposals: memoryProposals,
            toolRounds: toolRounds
        )
    }

    private func executeCloudTurn(
        prompt: String,
        online: Bool,
        keepOnDevice: Bool,
        spriteConnected: Bool
    ) async throws -> CloudToolTurnResult {
        guard online, !keepOnDevice, spriteConnected, let toolAI = ai as? any CloudToolCapableAI else {
            let output = try await ai.generate(role: .cloud, prompt: prompt)
            return CloudToolTurnResult(
                text: output.text, ranOn: output.ranOn, executionConfirmed: output.executionConfirmed
            )
        }

        let status = await resolveToolsStatus()
        return try await toolAI.generateCloudWithTools(
            prompt: prompt,
            spriteClient: spriteClient,
            toolsStatus: status
        )
    }

    private func resolveToolsStatus() async -> ToolsStatus? {
        if let cached = await spriteClient.cachedToolsStatus() {
            return cached
        }
        return try? await spriteClient.toolsStatus(refresh: false)
    }

    private func classify(prompt: String, onDeviceAvailable: Bool = true) async -> (ClassifierResult, Bool) {
        if onDeviceAvailable, ai.isConfigured {
            do {
                let output = try await ai.generate(role: .classifier, prompt: prompt)
                if let parsed = FallbackClassifier.parseClassifierJSON(output.text) {
                    return (FallbackClassifier.classify(prompt, onDeviceResult: parsed), false)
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
