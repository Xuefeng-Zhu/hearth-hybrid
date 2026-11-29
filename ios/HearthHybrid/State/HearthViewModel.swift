import Foundation
import Helpers
import Observation

/// Central SwiftUI state container for Home, Chat, Inbox, Reminders, Memory, Activity, Skills, and Artifacts.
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
    var toolsStatus: ToolsStatus?

    // Household core data
    var privateNotes: [PrivateMemoryNote] = []
    var syncedNotes: [SyncedMemoryNote] = []
    var reminders: [SpriteReminder] = []
    var timeline: [TimelineEvent] = []
    var remoteStats: RouteLogStats?
    var localStats = LocalRoutingStats()

    // Weather state (default Redmond, WA 47.68, -122.15)
    var weather: WeatherResponse?
    var weatherLocationLabel: String = HearthHelpers.defaultWeatherLabel
    var isLoadingWeather: Bool = false
    var weatherError: String?

    // Inbox state
    var inboxAddress: String?
    var inboxMessages: [InboxMessageSummary] = []
    var inboxDetails: [String: InboxMessageDetail] = [:]
    var selectedInboxMessageID: String?
    var isLoadingInbox: Bool = false
    var isLoadingInboxDetail: Bool = false
    var inboxDisabled: Bool = false
    var inboxError: String?

    // Skills state
    var skills: [HearthSkill] = []
    var isLoadingSkills: Bool = false
    var skillsError: String?

    // Artifacts & Save/Undo state
    var artifacts: [HearthArtifact] = []
    var isLoadingArtifacts: Bool = false
    var artifactsError: String?
    var savingReplyIDs: Set<UUID> = []
    var savedReplyIDs: Set<UUID> = []
    var toastBanner: UndoToastBanner?

    // Email draft confirmation state (keyed by EmailDraft.id)
    var emailDraftStates: [UUID: EmailDraftUIState] = [:]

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
        await refreshToolsStatusQuietly(force: false)
        await refreshWeather()
        await refreshInbox()
        await refreshSkills()
        await refreshArtifacts()
    }

    func refreshToolsStatusQuietly(force: Bool = false) async {
        guard isOnline else { return }
        if let status = try? await spriteClient.toolsStatus(refresh: force) {
            toolsStatus = status
        }
    }

    // MARK: - Weather

    func refreshWeather() async {
        guard isOnline else { return }
        isLoadingWeather = true
        weatherError = nil
        defer { isLoadingWeather = false }

        do {
            let data = try await spriteClient.weather(
                lat: HearthHelpers.defaultWeatherLat,
                lon: HearthHelpers.defaultWeatherLon
            )
            weather = data
            weatherLocationLabel = HearthHelpers.defaultWeatherLabel
            weatherError = nil
        } catch {
            weatherError = error.localizedDescription
        }
    }

    // MARK: - Inbox

    func refreshInbox() async {
        guard isOnline else { return }
        isLoadingInbox = true
        inboxError = nil
        defer { isLoadingInbox = false }

        do {
            let data = try await spriteClient.inbox()
            inboxAddress = data.address
            inboxMessages = data.messages
            inboxDisabled = false
            inboxError = nil

            if let selected = selectedInboxMessageID {
                if !data.messages.contains(where: { $0.id == selected }) {
                    selectedInboxMessageID = nil
                } else if inboxDetails[selected] == nil {
                    _ = await fetchInboxDetail(id: selected)
                }
            }
        } catch let err as SpriteClientError {
            if err.statusCode == 403 {
                inboxDisabled = true
                inboxError = "Email is turned off on this server"
            } else {
                inboxDisabled = false
                inboxError = err.localizedDescription
            }
        } catch {
            inboxDisabled = false
            inboxError = error.localizedDescription
        }
    }

    func selectInboxMessage(_ id: String?) {
        selectedInboxMessageID = id
        if let id, inboxDetails[id] == nil {
            Task {
                _ = await fetchInboxDetail(id: id)
            }
        }
    }

    func fetchInboxDetail(id: String) async -> InboxMessageDetail? {
        guard isOnline else { return nil }
        isLoadingInboxDetail = true
        defer { isLoadingInboxDetail = false }

        do {
            let detail = try await spriteClient.inboxMessage(id: id)
            inboxDetails[id] = detail
            return detail
        } catch {
            return nil
        }
    }

    /// Builds a locally-redacted prompt for an inbox message and sends it via the normal send path.
    func askAboutInboxMessage(_ summary: InboxMessageSummary) async {
        guard !isSending else { return }
        let cached = inboxDetails[summary.id]
        let detail: InboxMessageDetail?
        if cached == nil, !summary.id.isEmpty, isOnline {
            detail = await fetchInboxDetail(id: summary.id)
        } else {
            detail = cached
        }

        let resolvedFrom = (detail?.from.isEmpty == false ? detail?.from : summary.from) ?? summary.from
        let resolvedSubject = (detail?.subject.isEmpty == false ? detail?.subject : summary.subject) ?? summary.subject
        let resolvedBody = (detail?.text.isEmpty == false ? detail?.text : summary.preview) ?? summary.preview

        let redacted = HearthHelpers.buildRedactedEmailPrompt(
            from: resolvedFrom,
            subject: resolvedSubject,
            bodyOrPreview: resolvedBody
        )
        await sendPromptText(
            redacted.prompt,
            initialRedactionMapping: redacted.mapping,
            forceSensitive: true
        )
    }

    // MARK: - Skills & Artifacts

    func refreshSkills() async {
        guard isOnline else { return }
        isLoadingSkills = true
        skillsError = nil
        defer { isLoadingSkills = false }

        do {
            skills = try await spriteClient.skills()
            skillsError = nil
        } catch {
            skillsError = error.localizedDescription
        }
    }

    func refreshArtifacts() async {
        guard isOnline else { return }
        isLoadingArtifacts = true
        artifactsError = nil
        defer { isLoadingArtifacts = false }

        do {
            artifacts = try await spriteClient.artifacts()
            artifactsError = nil
        } catch {
            artifactsError = error.localizedDescription
        }
    }

    func saveReplyAsArtifact(_ message: ChatMessage) async {
        guard message.canSaveAsArtifact else { return }
        guard !savingReplyIDs.contains(message.id), !savedReplyIDs.contains(message.id) else { return }

        savingReplyIDs.insert(message.id)
        defer { savingReplyIDs.remove(message.id) }

        do {
            let title = HearthHelpers.inferArtifactTitle(message.text)
            let kind = HearthHelpers.inferArtifactKind(message.text)
            let created = try await spriteClient.createArtifact(
                title: title,
                kind: kind,
                content: message.text
            )
            if let latestArtifacts = try? await spriteClient.artifacts() {
                artifacts = latestArtifacts
            } else {
                artifacts.insert(created.artifact, at: 0)
            }
            if let latestTimeline = try? await spriteClient.listTimeline(limit: 30) {
                timeline = latestTimeline
            }
            let resolvedCheckpointID = created.checkpointID
                ?? timeline.first(where: {
                    !$0.undone && !created.artifact.id.isEmpty && $0.entityID == created.artifact.id
                })?.id

            let truncated = title.count > 38 ? "\(title.prefix(38))…" : title
            savedReplyIDs.insert(message.id)
            showToast(
                UndoToastBanner(
                    message: "Saved \"\(truncated)\" to Artifacts",
                    undoCheckpointID: resolvedCheckpointID,
                    relatedMessageID: message.id
                )
            )
        } catch {
            showToast(
                UndoToastBanner(
                    message: "Could not save artifact: \(error.localizedDescription)"
                )
            )
        }
    }

    func undoToastAction(_ banner: UndoToastBanner) async {
        guard let checkpointID = banner.undoCheckpointID else {
            dismissToast(id: banner.id)
            return
        }
        dismissToast(id: banner.id)
        do {
            try await spriteClient.undo(checkpoint: checkpointID)
            if let messageID = banner.relatedMessageID {
                savedReplyIDs.remove(messageID)
            }
            showToast(UndoToastBanner(message: "Change undone"))
            await refreshAllSpriteData()
        } catch {
            showToast(UndoToastBanner(message: "Could not undo: \(error.localizedDescription)"))
        }
    }

    func dismissToast(id: UUID) {
        if toastBanner?.id == id {
            toastBanner = nil
        }
    }

    private func showToast(_ banner: UndoToastBanner) {
        toastBanner = banner
        let targetID = banner.id
        Task {
            try? await Task.sleep(for: .seconds(5))
            if toastBanner?.id == targetID {
                toastBanner = nil
            }
        }
    }

    // MARK: - Email Draft Confirmation (Explicit Send Only)

    func sendEmailDraft(draftID: UUID, to: String, subject: String, body: String) async {
        let cleanTo = to.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanSubject = subject.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBody = body.trimmingCharacters(in: .whitespacesAndNewlines)

        guard !cleanTo.isEmpty, !cleanSubject.isEmpty, !cleanBody.isEmpty else {
            emailDraftStates[draftID] = EmailDraftUIState(
                stage: .failed,
                statusMessage: "Recipient, subject, and message body are required.",
                isError: true
            )
            return
        }

        let currentStage = emailDraftStates[draftID]?.stage
        if currentStage == .sending || currentStage == .sent {
            return
        }

        emailDraftStates[draftID] = EmailDraftUIState(
            stage: .sending,
            statusMessage: "Sending email…",
            isError: false
        )

        do {
            let res = try await spriteClient.sendEmail(
                to: cleanTo,
                subject: cleanSubject,
                text: cleanBody
            )
            if res.sent {
                let recipient = res.to.isEmpty ? cleanTo : res.to
                emailDraftStates[draftID] = EmailDraftUIState(
                    stage: .sent,
                    statusMessage: "Sent to \(recipient).",
                    isError: false
                )
                if spriteOnline, let events = try? await spriteClient.listTimeline(limit: 30) {
                    timeline = events
                }
            } else {
                emailDraftStates[draftID] = EmailDraftUIState(
                    stage: .failed,
                    statusMessage: "Failed to send email.",
                    isError: true
                )
            }
        } catch let err as SpriteClientError {
            let friendly = err.statusCode == 403
                ? "Email is turned off on this server"
                : err.localizedDescription
            emailDraftStates[draftID] = EmailDraftUIState(
                stage: .failed,
                statusMessage: friendly,
                isError: true
            )
        } catch {
            emailDraftStates[draftID] = EmailDraftUIState(
                stage: .failed,
                statusMessage: error.localizedDescription,
                isError: true
            )
        }
    }

    func cancelEmailDraft(draftID: UUID) {
        emailDraftStates[draftID] = EmailDraftUIState(
            stage: .cancelled,
            statusMessage: "Draft cancelled — nothing was sent.",
            isError: false
        )
    }

    // MARK: - Chat

    func sendPrompt() async {
        let trimmed = draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isSending else { return }
        draftPrompt = ""
        await sendPromptText(trimmed)
    }

    func sendPromptText(
        _ rawPrompt: String,
        initialRedactionMapping: [String: String] = [:],
        forceSensitive: Bool = false
    ) async {
        let trimmed = rawPrompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isSending else { return }

        isSending = true
        messages.append(ChatMessage(sender: .user, text: trimmed))

        defer { isSending = false }

        do {
            let response = try await coordinator.run(
                prompt: trimmed,
                keepOnDevice: keepOnDevice,
                online: isOnline,
                spriteConnected: spriteOnline,
                contextNotes: allContextNotes,
                initialRedactionMapping: initialRedactionMapping,
                forceSensitive: forceSensitive
            )
            localStats.record(response)
            if let latestTools = await spriteClient.cachedToolsStatus() {
                toolsStatus = latestTools
            }
            messages.append(
                ChatMessage(
                    sender: .ember,
                    text: response.text,
                    badge: response.badge,
                    actualSide: response.actualSide,
                    whyDetails: WhyDetails(response: response),
                    webSearches: response.webSearches,
                    emailDrafts: response.emailDrafts,
                    canSaveAsArtifact: response.canBeSavedAsArtifact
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

    func scheduleReminder(
        title: String,
        body: String,
        dueAt: Date,
        repeatRule: String = "none"
    ) async -> Bool {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBody = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty else { return false }

        do {
            try await spriteClient.createReminder(
                title: cleanTitle,
                body: cleanBody,
                dueAt: dueAt,
                repeatRule: repeatRule
            )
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
            try await spriteClient.undo(checkpoint: id)
            await refreshAllSpriteData()
        } catch {
            alertMessage = "Undo failed: \(error.localizedDescription)"
        }
    }
}
