import Foundation
import Router

enum ChatSender: Sendable, Equatable {
    case user
    case ember
    case error
}

enum EmailDraftStage: String, Sendable, Equatable {
    case pending
    case sending
    case sent
    case failed
    case cancelled
}

struct EmailDraftUIState: Sendable, Equatable {
    var stage: EmailDraftStage = .pending
    var statusMessage: String? = nil
    var isError: Bool = false
}

enum ApprovalCardStage: String, Sendable, Equatable {
    case pending
    case approving
    case approved
    case undone
    case failed
    case declined
}

struct ApprovalCardUIState: Sendable, Equatable {
    var stage: ApprovalCardStage = .pending
    var statusMessage: String? = nil
    var isError: Bool = false
    var undoCheckpointID: String? = nil
}

/// Drawer / Chat item representing "Main" or a side chat thread.
struct ChatThreadItem: Identifiable, Sendable, Equatable {
    let id: String
    var title: String
    var summary: String
    var pinned: Bool
    var isMain: Bool
    var isVirtual: Bool
    var updatedAt: String

    static let virtualMainID = "main"

    static var virtualMain: ChatThreadItem {
        ChatThreadItem(
            id: virtualMainID,
            title: "Main",
            summary: "",
            pinned: true,
            isMain: true,
            isVirtual: true,
            updatedAt: ""
        )
    }
}

struct UndoToastBanner: Identifiable, Sendable, Equatable {
    let id: UUID
    let message: String
    let undoCheckpointID: String?
    let relatedMessageID: UUID?
    let relatedApprovalID: UUID?

    init(
        id: UUID = UUID(),
        message: String,
        undoCheckpointID: String? = nil,
        relatedMessageID: UUID? = nil,
        relatedApprovalID: UUID? = nil
    ) {
        self.id = id
        self.message = message
        self.undoCheckpointID = undoCheckpointID
        self.relatedMessageID = relatedMessageID
        self.relatedApprovalID = relatedApprovalID
    }
}

/// Inspection payload shown in the "Why?" sheet for an Ember reply.
struct WhyDetails: Identifiable, Sendable, Equatable {
    let id: UUID
    let ruleID: String
    let reason: String
    let intendedRoute: Route
    let ranOn: ExecutionSide
    let actualSide: ActualSide
    let badge: String
    let latencyMs: Int
    let usedFallbackClassifier: Bool
    let classifier: ClassifierResult
    let redactedPrompt: String?
    let redactionMapping: [String: String]?
    let tokensLocal: Int
    let tokensCloud: Int

    init(id: UUID = UUID(), response: AssistantResponse) {
        self.id = id
        self.ruleID = response.routeDecision.ruleID
        self.reason = response.routeDecision.reason
        self.intendedRoute = response.routeDecision.route
        self.ranOn = response.ranOn
        self.actualSide = response.actualSide
        self.badge = response.badge
        self.latencyMs = response.latencyMs
        self.usedFallbackClassifier = response.usedFallbackClassifier
        self.classifier = response.classifier
        self.redactedPrompt = response.redactedPrompt
        self.redactionMapping = response.redactionMapping
        self.tokensLocal = response.tokensLocal
        self.tokensCloud = response.tokensCloud
    }
}

struct ChatMessage: Identifiable, Sendable, Equatable {
    let id: UUID
    let sender: ChatSender
    let text: String
    let badge: String?
    let actualSide: ActualSide?
    let whyDetails: WhyDetails?
    let webSearches: [WebSearchResponse]
    let emailDrafts: [EmailDraft]
    let reminderProposals: [ReminderApprovalProposal]
    let memoryProposals: [MemoryApprovalProposal]
    let canSaveAsArtifact: Bool
    let createdAt: Date?
    let isWelcomePlaceholder: Bool

    init(
        id: UUID = UUID(),
        sender: ChatSender,
        text: String,
        badge: String? = nil,
        actualSide: ActualSide? = nil,
        whyDetails: WhyDetails? = nil,
        webSearches: [WebSearchResponse] = [],
        emailDrafts: [EmailDraft] = [],
        reminderProposals: [ReminderApprovalProposal] = [],
        memoryProposals: [MemoryApprovalProposal] = [],
        canSaveAsArtifact: Bool = false,
        createdAt: Date? = nil,
        isWelcomePlaceholder: Bool = false
    ) {
        self.id = id
        self.sender = sender
        self.text = text
        self.badge = badge
        self.actualSide = actualSide
        self.whyDetails = whyDetails
        self.webSearches = webSearches
        self.emailDrafts = emailDrafts
        self.reminderProposals = reminderProposals
        self.memoryProposals = memoryProposals
        self.canSaveAsArtifact = canSaveAsArtifact
        self.createdAt = createdAt
        self.isWelcomePlaceholder = isWelcomePlaceholder
    }
}

/// Unified view item for Private (on-device) and Synced (Sprite) memory notes.
struct HouseholdNote: Identifiable, Sendable, Equatable {
    var id: String { "\(isPrivate ? "private" : "synced"):\(key)" }
    let key: String
    let value: String
    let tags: [String]
    let kind: String
    let isPrivate: Bool
    let updatedAt: String

    init(
        key: String,
        value: String,
        tags: [String],
        kind: String = "note",
        isPrivate: Bool,
        updatedAt: String
    ) {
        self.key = key
        self.value = value
        self.tags = tags
        self.kind = kind
        self.isPrivate = isPrivate
        self.updatedAt = updatedAt
    }
}

/// Session-local fallback telemetry when the Sprite backend is offline/unreachable.
struct LocalRoutingStats: Sendable, Equatable {
    var totalRequests: Int = 0
    var onDevice: Int = 0
    var cloud: Int = 0
    var redactedCloud: Int = 0
    var offlineFallback: Int = 0
    var tokensKeptLocal: Int = 0
    var tokensSentCloud: Int = 0
    var totalLatencyMs: Int = 0

    var avgLatencyMs: Int {
        totalRequests > 0 ? totalLatencyMs / totalRequests : 0
    }

    mutating func record(_ response: AssistantResponse) {
        totalRequests += 1
        switch response.actualSide {
        case .onDevice: onDevice += 1
        case .cloud: cloud += 1
        case .redactedCloud: redactedCloud += 1
        case .offlineFallback: offlineFallback += 1
        }
        tokensKeptLocal += response.tokensLocal
        tokensSentCloud += response.tokensCloud
        totalLatencyMs += response.latencyMs
    }
}

struct SamplePrompt: Identifiable, Sendable {
    let id: String
    let label: String
    let prompt: String

    static let defaults: [SamplePrompt] = [
        SamplePrompt(
            id: "private",
            label: "Private note → On device",
            prompt: "Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin."
        ),
        SamplePrompt(
            id: "redacted",
            label: "Health budget → Redacted→Cloud",
            prompt: "Plan a budget for Dr. Sarah Lin's visit at 1205 Oak Ave (415-555-0123) costing $320 for asthma therapy."
        ),
        SamplePrompt(
            id: "cloud",
            label: "Meal plan → Cloud",
            prompt: "Give me a 5-day vegetarian dinner plan with quick prep times."
        ),
        SamplePrompt(
            id: "hybrid",
            label: "Simple chore → Hybrid",
            prompt: "Remind me to pack soccer cleats tonight."
        ),
    ]
}
