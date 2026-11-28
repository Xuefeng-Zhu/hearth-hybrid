import Foundation
import Observation

/// Central SwiftUI state container for Chat, Memory, Reminders, Timeline, and Routing Log.
@Observable
@MainActor
final class HearthViewModel {
    let networkMonitor: NetworkMonitor
    private let ai: any HybridAIProviding
    private let spriteClient: SpriteClient
    private let privateStore: PrivateMemoryStore
    private let coordinator: AssistantCoordinator

    // Chat state
    var messages: [ChatMessage] = [
        ChatMessage(
            sender: .ember,
            text: "Hi! I’m Ember, your private household helper. Every reply shows where it ran — private notes stay on your iPhone with Apple Intelligence, and complex private requests are redacted locally before reaching cloud Gemini.",
            badge: "On device",
            actualSide: .onDevice
        ),
    ]
    var draftPrompt: String = ""
    var keepOnDevice: Bool = false
    var isSending: Bool = false
    var selectedWhy: WhyDetails?

    // Availability & connectivity state
    var onDeviceAvailability: OnDeviceAvailabilityStatus = .unavailable("Checking…")
    var showAvailabilityHint: Bool = false
    var spriteOnline: Bool = false
    var spriteBaseURL: String = ""

    // Household data
    var privateNotes: [PrivateMemoryNote] = []
    var syncedNotes: [SyncedMemoryNote] = []
    var reminders: [SpriteReminder] = []
    var timeline: [TimelineEvent] = []
    var remoteStats: RouteLogStats?
    var localStats = LocalRoutingStats()

    // Reminder on-device prep sheet
    var prepTitle: String?
    var prepSummary: String?
    var isPreparingReminder: Bool = false

    // Transient alert message
    var alertMessage: String?

    init(
        ai: any HybridAIProviding,
        spriteClient: SpriteClient,
        privateStore: PrivateMemoryStore = PrivateMemoryStore(),
        networkMonitor: NetworkMonitor = NetworkMonitor()
    ) {
        self.ai = ai
        self.spriteClient = spriteClient
        self.privateStore = privateStore
        self.networkMonitor = networkMonitor
        self.coordinator = AssistantCoordinator(ai: ai, spriteClient: spriteClient)
    }

    var isFirebaseConfigured: Bool { ai.isConfigured }
    var isOnline: Bool { networkMonitor.isOnline }
    var cloudModelName: String { ai.cloudModelName }

    var routePreviewText: String {
        if keepOnDevice {
            return "Forcing on-device (Apple Intelligence only)"
        } else if !isOnline {
            return "Offline — will use on-device fallback"
        } else {
            return "Smart routing active"
        }
    }

    var allHouseholdNotes: [HouseholdNote] {
        let local = privateNotes.map {
            HouseholdNote(
                key: $0.key,
                value: $0.value,
                tags: $0.tags,
                isPrivate: true,
                updatedAt: $0.updatedAt
            )
        }
        let remote = syncedNotes.map {
            HouseholdNote(
                key: $0.key,
                value: $0.value,
                tags: $0.tags,
                isPrivate: false,
                updatedAt: $0.updatedAt
            )
        }
        return local + remote
    }

    private var allContextNotes: [ContextNote] {
        allHouseholdNotes.map {
            ContextNote(key: $0.key, value: $0.value, isPrivate: $0.isPrivate)
        }
    }

    // MARK: - Lifecycle

    func boot() async {
        spriteBaseURL = await spriteClient.baseURLString
        privateNotes = await privateStore.load()
        await refreshAvailability()
        await refreshSprite()
    }

    func refreshAvailability() async {
        let status = await ai.checkOnDeviceAvailability()
        onDeviceAvailability = status
        if !status.isAvailable {
            showAvailabilityHint = true
        }
    }

    func refreshSprite() async {
        guard isOnline else {
            spriteOnline = false
            return
        }
        do {
            try await spriteClient.healthz()
            spriteOnline = true
            await refreshAllSpriteData()
        } catch {
            spriteOnline = false
        }
    }

    func refreshAllSpriteData() async {
        guard spriteOnline else { return }
        if let notes = try? await spriteClient.listMemory() {
            syncedNotes = notes
        }
        if let list = try? await spriteClient.listReminders() {
            reminders = list
        }
        if let events = try? await spriteClient.listTimeline(limit: 30) {
            timeline = events
        }
        if let stats = try? await spriteClient.getRouteLog() {
            remoteStats = stats
        }
    }

    // MARK: - Chat

    func sendPrompt() async {
        let trimmed = draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isSending else { return }

        draftPrompt = ""
        isSending = true
        messages.append(ChatMessage(sender: .user, text: trimmed))

        defer { isSending = false }

        do {
            let response = try await coordinator.run(
                prompt: trimmed,
                keepOnDevice: keepOnDevice,
                online: isOnline,
                spriteConnected: spriteOnline,
                contextNotes: allContextNotes
            )
            localStats.record(response)
            messages.append(
                ChatMessage(
                    sender: .ember,
                    text: response.text,
                    badge: response.badge,
                    actualSide: response.actualSide,
                    whyDetails: WhyDetails(response: response)
                )
            )
            if spriteOnline, let stats = try? await spriteClient.getRouteLog() {
                remoteStats = stats
            }
        } catch {
            messages.append(
                ChatMessage(
                    sender: .error,
                    text: error.localizedDescription
                )
            )
        }
    }

    // MARK: - Memory

    func saveNote(key: String, value: String, tagsRaw: String, isPrivate: Bool) async -> Bool {
        let cleanKey = key.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanValue = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanKey.isEmpty, !cleanValue.isEmpty else { return false }

        let tags = tagsRaw
            .split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        if isPrivate {
            privateNotes = await privateStore.upsert(key: cleanKey, value: cleanValue, tags: tags)
            return true
        }

        do {
            try await spriteClient.putMemory(
                key: cleanKey,
                value: cleanValue,
                tags: tags,
                isPrivate: false
            )
            await refreshAllSpriteData()
            return true
        } catch {
            alertMessage = "Could not sync note to Sprite: \(error.localizedDescription)"
            return false
        }
    }

    func deletePrivateNote(key: String) async {
        privateNotes = await privateStore.delete(key: key)
    }

    // MARK: - Reminders

    func scheduleReminder(title: String, body: String, dueAt: Date) async -> Bool {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBody = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty else { return false }

        do {
            try await spriteClient.createReminder(title: cleanTitle, body: cleanBody, dueAt: dueAt)
            await refreshAllSpriteData()
            return true
        } catch {
            alertMessage = "Could not schedule reminder: \(error.localizedDescription)"
            return false
        }
    }

    /// Runs a quick strictly on-device prep summary when opening a reminder.
    func prepareReminderOnDevice(_ reminder: SpriteReminder) async {
        prepTitle = reminder.title
        prepSummary = nil
        isPreparingReminder = true
        defer { isPreparingReminder = false }

        let prompt = """
        Give a brief 3-bullet on-device prep checklist for this upcoming household reminder:
        Title: \(reminder.title)
        Details: \(reminder.body.isEmpty ? "None" : reminder.body)
        Due: \(reminder.dueAt)
        """
        do {
            let output = try await ai.generate(role: .local, prompt: prompt)
            prepSummary = output.text
        } catch {
            prepSummary = "On-device prep unavailable: \(error.localizedDescription)"
        }
    }

    // MARK: - Timeline Undo

    func undoCheckpoint(id: String) async {
        do {
            try await spriteClient.undoCheckpoint(id: id)
            await refreshAllSpriteData()
        } catch {
            alertMessage = "Undo failed: \(error.localizedDescription)"
        }
    }
}
