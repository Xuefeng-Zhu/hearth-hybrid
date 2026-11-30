import Foundation
import Helpers
import Observation

enum HearthSettingsKeys {
    static let keepOnDevice = "hearth.settings.keepOnDevice"
    static let showEmail = "hearth.settings.showEmail"
    static let weatherMode = "hearth.settings.weatherMode"
    static let weatherCity = "hearth.settings.weatherCity"
    static let weatherLat = "hearth.settings.weatherLat"
    static let weatherLon = "hearth.settings.weatherLon"
    static let feedTopics = "hearth.settings.feedTopics"
    static let spriteCredentials = "hearth_hybrid_sprite_device_v1"
}

enum WeatherLocationMode: String, Sendable, Equatable {
    case location
    case city
}

struct InboxReplyStatus: Sendable, Equatable {
    let message: String
    let isError: Bool
}

/// Central SwiftUI state container for Home, Chat, Inbox, Reminders, Memory, Activity, Skills, and Artifacts.
@Observable
@MainActor
final class HearthViewModel {
    static let pendingSideChatPrefix = "pending-side-chat:"

    static var welcomePlaceholderMessage: ChatMessage {
        ChatMessage(
            sender: .ember,
            text: "Hi! I’m Ember, your private household helper. Every reply shows where it ran — private notes stay on your iPhone with Apple Intelligence, and complex private requests are redacted locally before reaching cloud Gemini.",
            badge: "On device",
            actualSide: .onDevice,
            isWelcomePlaceholder: true
        )
    }

    let networkMonitor: NetworkMonitor
    private let ai: any HybridAIProviding
    private let spriteClient: SpriteClient
    private let privateStore: PrivateMemoryStore
    private let coordinator: AssistantCoordinator

    // Chat & Threads state
    var messages: [ChatMessage] = [HearthViewModel.welcomePlaceholderMessage]
    var threads: [SpriteThread] = []
    var activeThreadID: String = ChatThreadItem.virtualMainID
    var localPendingThreads: [ChatThreadItem] = []
    var isLoadingThreadMessages: Bool = false
    var threadSearchResults: [ThreadSearchResult] = []
    var isSearchingThreads: Bool = false

    var draftPrompt: String = ""
    var keepOnDevice: Bool = false {
        didSet {
            if UserDefaults.standard.bool(forKey: HearthSettingsKeys.keepOnDevice) != keepOnDevice {
                UserDefaults.standard.set(keepOnDevice, forKey: HearthSettingsKeys.keepOnDevice)
            }
        }
    }
    var isSending: Bool = false
    var selectedWhy: WhyDetails?

    // Persisted workspace settings
    var showEmail: Bool = true {
        didSet {
            let stored = Self.readShowEmail(from: .standard)
            if stored != showEmail {
                UserDefaults.standard.set(showEmail, forKey: HearthSettingsKeys.showEmail)
            }
        }
    }
    var weatherMode: WeatherLocationMode = .location
    var weatherCityLabel: String = ""
    var weatherCityLat: Double?
    var weatherCityLon: Double?
    var isGeocodingCity: Bool = false
    var weatherGeocodeError: String?
    var registeredDeviceLabel: String?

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
    var reminderRuns: [ReminderRun] = []
    var isLoadingReminderRuns: Bool = false
    var cancellingReminderIDs: Set<String> = []
    var timeline: [TimelineEvent] = []
    var remoteStats: RouteLogStats?
    var localStats = LocalRoutingStats()

    // Home Goals & Feed state
    var goals: [HearthGoal] = []
    var isLoadingGoals: Bool = false
    var feedTopics: [String] = HearthHelpers.defaultFeedTopics
    var feedSections: [FeedSection] = []
    var isLoadingFeed: Bool = false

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
    var isSendingInboxReply: Bool = false
    var inboxReplyStatuses: [String: InboxReplyStatus] = [:]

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

    // Email draft & tool approval confirmation state
    var emailDraftStates: [UUID: EmailDraftUIState] = [:]
    var approvalStates: [UUID: ApprovalCardUIState] = [:]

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

        let defaults = UserDefaults.standard
        let savedKeepOnDevice = defaults.bool(forKey: HearthSettingsKeys.keepOnDevice)
        let savedShowEmail = Self.readShowEmail(from: defaults)
        let rawMode = defaults.string(forKey: HearthSettingsKeys.weatherMode) ?? "location"
        let savedMode: WeatherLocationMode = (rawMode == "city") ? .city : .location
        let savedCity = (defaults.string(forKey: HearthSettingsKeys.weatherCity) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let rawLat = defaults.string(forKey: HearthSettingsKeys.weatherLat).flatMap(Double.init)
        let rawLon = defaults.string(forKey: HearthSettingsKeys.weatherLon).flatMap(Double.init)
        let validCoords: Bool
        if let lat = rawLat, let lon = rawLon,
           lat.isFinite, lon.isFinite,
           (-90.0...90.0).contains(lat), (-180.0...180.0).contains(lon)
        {
            validCoords = true
        } else {
            validCoords = false
        }
        let cityLat = validCoords ? rawLat : nil
        let cityLon = validCoords ? rawLon : nil

        self.keepOnDevice = savedKeepOnDevice
        self.showEmail = savedShowEmail
        self.weatherMode = savedMode
        self.weatherCityLabel = savedCity
        self.weatherCityLat = cityLat
        self.weatherCityLon = cityLon
        if savedMode == .city, cityLat != nil, cityLon != nil, !savedCity.isEmpty {
            self.weatherLocationLabel = savedCity
        }
        if let storedTopics = defaults.stringArray(forKey: HearthSettingsKeys.feedTopics) {
            let clean = Array(
                storedTopics
                    .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                    .filter { !$0.isEmpty }
                    .prefix(4)
            )
            if !clean.isEmpty {
                self.feedTopics = clean
            }
        }
        self.registeredDeviceLabel = Self.loadRegisteredDeviceLabel(from: defaults)
    }

    private static func readShowEmail(from defaults: UserDefaults) -> Bool {
        if defaults.object(forKey: HearthSettingsKeys.showEmail) == nil {
            return true
        }
        return defaults.bool(forKey: HearthSettingsKeys.showEmail)
    }

    private static func loadRegisteredDeviceLabel(from defaults: UserDefaults = .standard) -> String? {
        guard let data = defaults.data(forKey: HearthSettingsKeys.spriteCredentials),
              let creds = try? JSONDecoder().decode(DeviceCredentials.self, from: data)
        else {
            return nil
        }
        let id = creds.deviceID.trimmingCharacters(in: .whitespacesAndNewlines)
        return id.isEmpty ? nil : id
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

    // MARK: - Derived Thread Items

    private var resolvedMainSpriteThread: SpriteThread? {
        threads.first {
            $0.title.trimmingCharacters(in: .whitespacesAndNewlines)
                .caseInsensitiveCompare("Main") == .orderedSame
        }
    }

    /// Ordered list of drawer chat threads: "Main" first, then pinned side chats, then unpinned side chats.
    var drawerThreads: [ChatThreadItem] {
        let realMain = resolvedMainSpriteThread
        let mainItem: ChatThreadItem
        if let realMain {
            mainItem = ChatThreadItem(
                id: realMain.id,
                title: "Main",
                summary: realMain.summary,
                pinned: true,
                isMain: true,
                isVirtual: false,
                updatedAt: realMain.updatedAt
            )
        } else {
            mainItem = .virtualMain
        }

        let remoteSides = threads
            .filter { $0.id != realMain?.id }
            .map {
                ChatThreadItem(
                    id: $0.id,
                    title: $0.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "New chat" : $0.title,
                    summary: $0.summary,
                    pinned: $0.pinned,
                    isMain: false,
                    isVirtual: false,
                    updatedAt: $0.updatedAt
                )
            }

        let remoteIDs = Set(remoteSides.map(\.id))
        let pendingSides = localPendingThreads.filter { !remoteIDs.contains($0.id) }
        let combinedSides = pendingSides + remoteSides
        let pinnedSides = combinedSides.filter(\.pinned)
        let regularSides = combinedSides.filter { !$0.pinned }
        return [mainItem] + pinnedSides + regularSides
    }

    func isThreadSelected(_ item: ChatThreadItem) -> Bool {
        if item.isMain && activeThreadID == ChatThreadItem.virtualMainID {
            return true
        }
        return activeThreadID == item.id
    }

    var currentThreadTitle: String {
        if let match = drawerThreads.first(where: { isThreadSelected($0) }) {
            return match.title
        }
        return "Main"
    }

    // MARK: - Derived Household Notes

    var allHouseholdNotes: [HouseholdNote] {
        let local = privateNotes.map {
            HouseholdNote(
                key: $0.key,
                value: $0.value,
                tags: $0.tags,
                kind: $0.kind,
                isPrivate: true,
                updatedAt: $0.updatedAt
            )
        }
        let remote = syncedNotes.map {
            HouseholdNote(
                key: $0.key,
                value: $0.value,
                tags: $0.tags,
                kind: $0.kind,
                isPrivate: false,
                updatedAt: $0.updatedAt
            )
        }
        return local + remote
    }

    var groupedHouseholdNotes: [MemoryKindGroup<HouseholdNote>] {
        HearthHelpers.groupNotesByKind(allHouseholdNotes, kindOf: \.kind)
    }

    private var allContextNotes: [ContextNote] {
        allHouseholdNotes.map {
            ContextNote(key: $0.key, value: $0.value, isPrivate: $0.isPrivate)
        }
    }

    // MARK: - Lifecycle

    func boot() async {
        spriteBaseURL = await spriteClient.baseURLString
        registeredDeviceLabel = Self.loadRegisteredDeviceLabel()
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
        registeredDeviceLabel = Self.loadRegisteredDeviceLabel()
        await refreshToolsStatusQuietly(force: false)
        await refreshThreadsQuietly(loadInitialMainIfIdle: true)
        await refreshReminderRunsQuietly()
        await refreshGoalsQuietly()
        await refreshFeedQuietly()
        await refreshWeather()
        if showEmail {
            await refreshInbox()
        }
        await refreshSkills()
        await refreshArtifacts()
    }

    func refreshToolsStatusQuietly(force: Bool = false) async {
        guard isOnline else { return }
        if let status = try? await spriteClient.toolsStatus(refresh: force) {
            toolsStatus = status
        }
    }

    // MARK: - Threads (`GET/POST/PUT/DELETE /v1/threads`)

    func refreshThreadsQuietly(loadInitialMainIfIdle: Bool = false) async {
        guard isOnline else { return }
        guard let fetched = try? await spriteClient.listThreads() else { return }
        threads = fetched

        if activeThreadID == ChatThreadItem.virtualMainID, let realMain = resolvedMainSpriteThread {
            activeThreadID = realMain.id
            let hasLocalTurn = messages.contains { !$0.isWelcomePlaceholder }
            if loadInitialMainIfIdle && !hasLocalTurn && !isSending {
                await loadThreadMessagesQuietly(threadID: realMain.id)
            }
        }
    }

    func selectThread(_ item: ChatThreadItem) async {
        if item.isMain && item.isVirtual {
            activeThreadID = ChatThreadItem.virtualMainID
            messages = [Self.welcomePlaceholderMessage]
            return
        }

        activeThreadID = item.id
        if item.isVirtual || item.id.hasPrefix(Self.pendingSideChatPrefix) {
            messages = [Self.welcomePlaceholderMessage]
            return
        }

        await loadThreadMessagesQuietly(threadID: item.id)
    }

    private func loadThreadMessagesQuietly(threadID: String) async {
        guard isOnline else { return }
        isLoadingThreadMessages = true
        defer { isLoadingThreadMessages = false }

        guard let response = try? await spriteClient.listThreadMessages(threadID: threadID, limit: 200) else {
            return
        }

        if let updatedThread = response.thread {
            upsertSpriteThreadLocally(updatedThread)
        }

        if response.messages.isEmpty {
            messages = [Self.welcomePlaceholderMessage]
        } else {
            messages = response.messages.map { Self.mapThreadMessage($0) }
        }
    }

    private static func mapThreadMessage(_ raw: SpriteThreadMessage) -> ChatMessage {
        let cleanRole = raw.role.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let createdDate = HearthHelpers.parseISODate(raw.createdAt)
        if cleanRole == "user" {
            return ChatMessage(
                sender: .user,
                text: raw.content,
                createdAt: createdDate,
                isWelcomePlaceholder: false
            )
        }

        let badge = raw.meta?.badge?.trimmingCharacters(in: .whitespacesAndNewlines)
        let nonEmptyBadge = (badge?.isEmpty == false) ? badge : nil
        let routeWire = raw.meta?.route?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let inferredSide: ActualSide? = {
            if let b = nonEmptyBadge {
                if b == "Offline fallback" { return .offlineFallback }
                if b == "Redacted → Cloud" { return .redactedCloud }
                if b == "Cloud" { return .cloud }
                if b == "On device" { return .onDevice }
            }
            switch routeWire {
            case "cloud": return .cloud
            case "redact_then_cloud": return .redactedCloud
            case "local", "hybrid": return .onDevice
            default: return nil
            }
        }()

        let canSave = HearthHelpers.canSaveReply(routeWire: routeWire)
            && !raw.content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty

        return ChatMessage(
            sender: .ember,
            text: raw.content,
            badge: nonEmptyBadge,
            actualSide: inferredSide,
            canSaveAsArtifact: canSave,
            createdAt: createdDate,
            isWelcomePlaceholder: false
        )
    }

    /// Starts a fresh side chat thread ("New chat" or Skill "Try it") and optionally prefills the composer.
    /// Creates lazily if offline or if the Sprite endpoint fails silently.
    func startNewChatThread(prefill: String? = nil) async {
        let pendingID = "\(Self.pendingSideChatPrefix)\(UUID().uuidString)"
        let pendingItem = ChatThreadItem(
            id: pendingID,
            title: "New chat",
            summary: "",
            pinned: false,
            isMain: false,
            isVirtual: true,
            updatedAt: ""
        )
        localPendingThreads.insert(pendingItem, at: 0)
        activeThreadID = pendingID
        messages = [Self.welcomePlaceholderMessage]
        if let prefill {
            draftPrompt = prefill
        }

        guard isOnline && spriteOnline else { return }
        if let created = try? await spriteClient.createThread(title: nil) {
            localPendingThreads.removeAll { $0.id == pendingID }
            upsertSpriteThreadLocally(created, insertAtFront: true)
            if activeThreadID == pendingID {
                activeThreadID = created.id
            }
        }
    }

    func renameThread(_ item: ChatThreadItem, newTitle: String) async {
        let cleanTitle = newTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty, !item.isMain else { return }

        if item.id.hasPrefix(Self.pendingSideChatPrefix) {
            if let idx = localPendingThreads.firstIndex(where: { $0.id == item.id }) {
                localPendingThreads[idx].title = cleanTitle
            }
            return
        }

        if let idx = threads.firstIndex(where: { $0.id == item.id }) {
            let existing = threads[idx]
            threads[idx] = SpriteThread(
                id: existing.id,
                title: cleanTitle,
                summary: existing.summary,
                pinned: existing.pinned,
                messageCount: existing.messageCount,
                createdAt: existing.createdAt,
                updatedAt: existing.updatedAt
            )
        }

        guard isOnline else { return }
        if let updated = try? await spriteClient.updateThread(id: item.id, title: cleanTitle) {
            upsertSpriteThreadLocally(updated)
        }
    }

    func togglePinThread(_ item: ChatThreadItem) async {
        guard !item.isMain else { return }
        let nextPinned = !item.pinned

        if item.id.hasPrefix(Self.pendingSideChatPrefix) {
            if let idx = localPendingThreads.firstIndex(where: { $0.id == item.id }) {
                localPendingThreads[idx].pinned = nextPinned
            }
            return
        }

        if let idx = threads.firstIndex(where: { $0.id == item.id }) {
            let existing = threads[idx]
            threads[idx] = SpriteThread(
                id: existing.id,
                title: existing.title,
                summary: existing.summary,
                pinned: nextPinned,
                messageCount: existing.messageCount,
                createdAt: existing.createdAt,
                updatedAt: existing.updatedAt
            )
        }

        guard isOnline else { return }
        if let updated = try? await spriteClient.updateThread(id: item.id, pinned: nextPinned) {
            upsertSpriteThreadLocally(updated)
        }
    }

    func deleteThread(_ item: ChatThreadItem) async {
        guard !item.isMain else { return }
        let wasSelected = isThreadSelected(item)

        localPendingThreads.removeAll { $0.id == item.id }
        threads.removeAll { $0.id == item.id }

        if wasSelected {
            if let mainItem = drawerThreads.first {
                await selectThread(mainItem)
            } else {
                activeThreadID = ChatThreadItem.virtualMainID
                messages = [Self.welcomePlaceholderMessage]
            }
        }

        guard !item.id.hasPrefix(Self.pendingSideChatPrefix), isOnline else { return }
        if let res = try? await spriteClient.deleteThread(id: item.id) {
            let truncated = item.title.count > 32 ? "\(item.title.prefix(32))…" : item.title
            showToast(
                UndoToastBanner(
                    message: "Deleted chat \"\(truncated)\"",
                    undoCheckpointID: res.checkpointID
                )
            )
            if let events = try? await spriteClient.listTimeline(limit: 30) {
                timeline = events
            }
        }
    }

    func searchAllThreads(query: String) async {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, isOnline else {
            threadSearchResults = []
            return
        }
        isSearchingThreads = true
        defer { isSearchingThreads = false }
        if let results = try? await spriteClient.searchThreads(query: trimmed, limit: 20) {
            threadSearchResults = results
        } else {
            threadSearchResults = []
        }
    }

    func openThreadSearchResult(_ result: ThreadSearchResult) async {
        guard !result.threadID.isEmpty else { return }
        if let existing = drawerThreads.first(where: { $0.id == result.threadID }) {
            await selectThread(existing)
        } else {
            activeThreadID = result.threadID
            await loadThreadMessagesQuietly(threadID: result.threadID)
        }
    }

    private func persistTurnToCurrentThread(userPrompt: String, response: AssistantResponse) async {
        guard isOnline, spriteOnline, response.canSyncTranscript else { return }

        do {
            let targetThreadID: String
            if activeThreadID == ChatThreadItem.virtualMainID {
                if let existingMain = resolvedMainSpriteThread {
                    targetThreadID = existingMain.id
                    activeThreadID = existingMain.id
                } else {
                    let createdMain = try await spriteClient.createThread(title: "Main")
                    upsertSpriteThreadLocally(createdMain, insertAtFront: true)
                    targetThreadID = createdMain.id
                    activeThreadID = createdMain.id
                }
            } else if activeThreadID.hasPrefix(Self.pendingSideChatPrefix) || activeThreadID.isEmpty {
                let pendingID = activeThreadID
                let pendingTitle = localPendingThreads.first(where: { $0.id == pendingID })?.title
                let initialTitle = (pendingTitle == nil || pendingTitle == "New chat") ? nil : pendingTitle
                let createdSide = try await spriteClient.createThread(title: initialTitle)
                localPendingThreads.removeAll { $0.id == pendingID }
                upsertSpriteThreadLocally(createdSide, insertAtFront: true)
                targetThreadID = createdSide.id
                if activeThreadID == pendingID {
                    activeThreadID = createdSide.id
                }
            } else {
                targetThreadID = activeThreadID
            }

            _ = try await spriteClient.addThreadMessage(
                threadID: targetThreadID,
                role: "user",
                content: userPrompt,
                meta: nil
            )
            _ = try await spriteClient.addThreadMessage(
                threadID: targetThreadID,
                role: "assistant",
                content: response.text,
                meta: SpriteThreadMessageMeta(
                    badge: response.badge,
                    route: response.routeDecision.route.rawValue
                )
            )

            if let latestThreads = try? await spriteClient.listThreads() {
                threads = latestThreads
            }
        } catch {
            // Silent failure on 401/404/network errors per API-EXTRAS spec.
        }
    }

    private func upsertSpriteThreadLocally(_ thread: SpriteThread, insertAtFront: Bool = false) {
        if let idx = threads.firstIndex(where: { $0.id == thread.id }) {
            threads[idx] = thread
        } else if insertAtFront {
            threads.insert(thread, at: 0)
        } else {
            threads.append(thread)
        }
    }

    // MARK: - Weather & Settings

    func setKeepOnDevice(_ enabled: Bool) {
        keepOnDevice = enabled
    }

    func setShowEmail(_ enabled: Bool) {
        showEmail = enabled
        if enabled && isOnline && spriteOnline {
            Task { await refreshInbox() }
        }
    }

    func setWeatherMode(_ mode: WeatherLocationMode) {
        switch mode {
        case .location:
            UserDefaults.standard.set(WeatherLocationMode.location.rawValue, forKey: HearthSettingsKeys.weatherMode)
            weatherMode = .location
            weatherGeocodeError = nil
            Task { await refreshWeather() }

        case .city:
            weatherMode = .city
            weatherGeocodeError = nil
            if weatherCityLat != nil && weatherCityLon != nil {
                UserDefaults.standard.set(WeatherLocationMode.city.rawValue, forKey: HearthSettingsKeys.weatherMode)
                Task { await refreshWeather() }
            }
        }
    }

    func saveWeatherCity(_ rawQuery: String) async {
        let trimmed = rawQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            weatherMode = .city
            weatherGeocodeError = "Enter a city name to look up."
            return
        }
        guard !isGeocodingCity else { return }

        weatherMode = .city
        isGeocodingCity = true
        weatherGeocodeError = nil
        defer { isGeocodingCity = false }

        guard let url = HearthHelpers.buildGeocodeURL(for: trimmed) else {
            weatherGeocodeError = "Invalid city query."
            return
        }

        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = 10
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
                weatherGeocodeError = "Geocoding failed (\(http.statusCode))"
                return
            }
            guard let resolved = HearthHelpers.parseGeocodeResponse(data) else {
                weatherGeocodeError = "No matching city found. Try another city name."
                return
            }

            let defaults = UserDefaults.standard
            defaults.set(WeatherLocationMode.city.rawValue, forKey: HearthSettingsKeys.weatherMode)
            defaults.set(resolved.label, forKey: HearthSettingsKeys.weatherCity)
            defaults.set(String(resolved.lat), forKey: HearthSettingsKeys.weatherLat)
            defaults.set(String(resolved.lon), forKey: HearthSettingsKeys.weatherLon)

            weatherMode = .city
            weatherCityLabel = resolved.label
            weatherCityLat = resolved.lat
            weatherCityLon = resolved.lon
            weatherLocationLabel = resolved.label
            weatherGeocodeError = nil

            await refreshWeather()
        } catch {
            weatherGeocodeError = error.localizedDescription
        }
    }

    func refreshWeather() async {
        guard isOnline else { return }
        isLoadingWeather = true
        weatherError = nil
        defer { isLoadingWeather = false }

        let useCity = weatherMode == .city && weatherCityLat != nil && weatherCityLon != nil
        let targetLat = useCity ? (weatherCityLat ?? HearthHelpers.defaultWeatherLat) : HearthHelpers.defaultWeatherLat
        let targetLon = useCity ? (weatherCityLon ?? HearthHelpers.defaultWeatherLon) : HearthHelpers.defaultWeatherLon
        let cleanCity = weatherCityLabel.trimmingCharacters(in: .whitespacesAndNewlines)
        let targetLabel = (useCity && !cleanCity.isEmpty) ? cleanCity : HearthHelpers.defaultWeatherLabel

        do {
            let data = try await spriteClient.weather(
                lat: targetLat,
                lon: targetLon
            )
            weather = data
            weatherLocationLabel = targetLabel
            weatherError = nil
        } catch {
            weatherError = error.localizedDescription
        }
    }

    // MARK: - Inbox & Explicit Reply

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

    /// Sends an inbox reply via `POST /v1/inbox/{message_id}/reply`.
    /// Must ONLY be invoked from an explicit user tap on the Send button (`confirmed: true`).
    func sendInboxReplyFromUserTap(
        messageID: String,
        text: String,
        confirmed: Bool
    ) async -> Bool {
        guard showEmail, !inboxDisabled, confirmed else { return false }
        let cleanText = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanText.isEmpty, !isSendingInboxReply else { return false }

        isSendingInboxReply = true
        inboxReplyStatuses[messageID] = nil
        defer { isSendingInboxReply = false }

        do {
            let res = try await spriteClient.replyInboxMessage(
                id: messageID,
                text: cleanText,
                confirmed: confirmed
            )
            if res.sent {
                inboxReplyStatuses[messageID] = InboxReplyStatus(
                    message: "Reply sent.",
                    isError: false
                )
                if let events = try? await spriteClient.listTimeline(limit: 30) {
                    timeline = events
                }
                return true
            } else {
                inboxReplyStatuses[messageID] = InboxReplyStatus(
                    message: "Reply could not be sent right now.",
                    isError: true
                )
                return false
            }
        } catch let err as SpriteClientError {
            if err.statusCode == 403 {
                inboxReplyStatuses[messageID] = InboxReplyStatus(
                    message: "Email is turned off on this server.",
                    isError: true
                )
            } else if err.statusCode == 401 || err.statusCode == 404 {
                // Fail silently on 401/404 per API-EXTRAS spec.
                inboxReplyStatuses[messageID] = nil
            } else {
                inboxReplyStatuses[messageID] = InboxReplyStatus(
                    message: "Reply unavailable right now.",
                    isError: true
                )
            }
            return false
        } catch {
            // Network error: fail silently without blocking UI.
            inboxReplyStatuses[messageID] = nil
            return false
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

    // MARK: - Skills (Built-ins + Custom CRUD) & Artifacts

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

    func saveCustomSkill(
        editingID: String?,
        title: String,
        description: String,
        prompt: String
    ) async -> Bool {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDesc = description.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPrompt = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty, !cleanPrompt.isEmpty else { return false }

        if let editingID, !editingID.isEmpty {
            let optimistic = HearthSkill(
                id: editingID,
                title: cleanTitle,
                icon: "sparkles",
                description: cleanDesc,
                sensitivity: "low",
                tools: [],
                prompt: cleanPrompt,
                builtin: false,
                name: cleanTitle,
                markdown: cleanPrompt
            )
            if let idx = skills.firstIndex(where: { $0.id == editingID }) {
                skills[idx] = optimistic
            }

            guard isOnline else { return true }
            if let saved = try? await spriteClient.updateSkill(
                id: editingID,
                title: cleanTitle,
                description: cleanDesc,
                prompt: cleanPrompt
            ) {
                if let remoteSkill = saved.skill,
                   let idx = skills.firstIndex(where: { $0.id == editingID })
                {
                    skills[idx] = remoteSkill
                } else if let refreshed = try? await spriteClient.skills() {
                    skills = refreshed
                }
            }
            return true
        } else {
            let localID = "custom-\(UUID().uuidString)"
            let optimistic = HearthSkill(
                id: localID,
                title: cleanTitle,
                icon: "sparkles",
                description: cleanDesc,
                sensitivity: "low",
                tools: [],
                prompt: cleanPrompt,
                builtin: false,
                name: cleanTitle,
                markdown: cleanPrompt
            )

            if isOnline, let saved = try? await spriteClient.createSkill(
                title: cleanTitle,
                description: cleanDesc,
                prompt: cleanPrompt
            ) {
                if let refreshed = try? await spriteClient.skills() {
                    skills = refreshed
                } else if let created = saved.skill {
                    skills.insert(created, at: 0)
                } else {
                    skills.insert(optimistic, at: 0)
                }
                return true
            } else {
                // Offline / 401 / 404 fallback: keep UI working silently.
                skills.insert(optimistic, at: 0)
                return true
            }
        }
    }

    func deleteCustomSkill(_ skill: HearthSkill) async {
        guard !skill.builtin else { return }
        skills.removeAll { $0.id == skill.id }

        guard isOnline, !skill.id.hasPrefix("custom-") else { return }
        if let res = try? await spriteClient.deleteSkill(id: skill.id) {
            showToast(
                UndoToastBanner(
                    message: "Deleted skill \"\(skill.title)\"",
                    undoCheckpointID: res.checkpointID
                )
            )
            if let refreshed = try? await spriteClient.skills() {
                skills = refreshed
            }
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
            if let approvalID = banner.relatedApprovalID {
                approvalStates[approvalID] = ApprovalCardUIState(
                    stage: .undone,
                    statusMessage: "Undone.",
                    isError: false,
                    undoCheckpointID: nil
                )
            }
            showToast(UndoToastBanner(message: "Change undone"))
            await refreshAllSpriteData()
        } catch {
            // Keep UI working quietly if undo fails.
            showToast(UndoToastBanner(message: "Could not undo right now"))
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

    // MARK: - Approval Cards (`create_reminder`, `save_memory` — Explicit Approve Only)

    func approveReminderProposal(_ proposal: ReminderApprovalProposal) async {
        let currentStage = approvalStates[proposal.id]?.stage
        if currentStage == .approving || currentStage == .approved {
            return
        }

        let validated = HearthHelpers.validateCreateReminderArgs(
            title: proposal.title,
            dueAt: proposal.dueAt,
            repeatRule: proposal.repeatRule
        )
        let resolvedTitle = validated?.title ?? proposal.title.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedDue = validated?.dueDate ?? HearthHelpers.parseFlexibleISODate(proposal.dueAt) ?? Date().addingTimeInterval(3600)
        let resolvedRepeat = validated?.repeatRule ?? proposal.repeatRule

        guard !resolvedTitle.isEmpty else {
            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .failed,
                statusMessage: "Reminder title is required.",
                isError: true
            )
            return
        }

        approvalStates[proposal.id] = ApprovalCardUIState(
            stage: .approving,
            statusMessage: "Scheduling reminder…",
            isError: false
        )

        do {
            let created = try await spriteClient.createReminder(
                title: resolvedTitle,
                body: "",
                dueAt: resolvedDue,
                repeatRule: resolvedRepeat
            )
            if let list = try? await spriteClient.listReminders() {
                reminders = list
            }
            if let events = try? await spriteClient.listTimeline(limit: 30) {
                timeline = events
            }
            let createdID = created.reminder?.id ?? ""
            let checkpointID = created.checkpointID
                ?? timeline.first(where: {
                    !$0.undone && ((!createdID.isEmpty && $0.entityID == createdID) || $0.entityType == "reminder")
                })?.id

            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .approved,
                statusMessage: "Reminder scheduled.",
                isError: false,
                undoCheckpointID: checkpointID
            )
            let truncated = resolvedTitle.count > 34 ? "\(resolvedTitle.prefix(34))…" : resolvedTitle
            showToast(
                UndoToastBanner(
                    message: "Scheduled \"\(truncated)\"",
                    undoCheckpointID: checkpointID,
                    relatedApprovalID: proposal.id
                )
            )
        } catch {
            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .failed,
                statusMessage: "Could not schedule right now.",
                isError: true
            )
        }
    }

    func approveMemoryProposal(_ proposal: MemoryApprovalProposal) async {
        let currentStage = approvalStates[proposal.id]?.stage
        if currentStage == .approving || currentStage == .approved {
            return
        }

        let validated = HearthHelpers.validateSaveMemoryArgs(
            key: proposal.key,
            value: proposal.value,
            kind: proposal.kind
        )
        let resolvedKey = validated?.key ?? proposal.key.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedValue = validated?.value ?? proposal.value.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedKind = validated?.kind ?? HearthHelpers.normalizeMemoryKind(proposal.kind)

        guard !resolvedKey.isEmpty, !resolvedValue.isEmpty else {
            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .failed,
                statusMessage: "Key and value are required.",
                isError: true
            )
            return
        }

        approvalStates[proposal.id] = ApprovalCardUIState(
            stage: .approving,
            statusMessage: "Saving to Memory…",
            isError: false
        )

        do {
            let saved = try await spriteClient.putMemory(
                key: resolvedKey,
                value: resolvedValue,
                tags: [],
                kind: resolvedKind.rawValue,
                isPrivate: false
            )
            if let notes = try? await spriteClient.listMemory() {
                syncedNotes = notes
            }
            if let events = try? await spriteClient.listTimeline(limit: 30) {
                timeline = events
            }
            let checkpointID = saved.checkpointID
                ?? timeline.first(where: {
                    !$0.undone && ($0.entityID == resolvedKey || $0.entityType == "memory")
                })?.id

            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .approved,
                statusMessage: "Saved to \(resolvedKind.sectionTitle).",
                isError: false,
                undoCheckpointID: checkpointID
            )
            showToast(
                UndoToastBanner(
                    message: "Saved \"\(resolvedKey)\" to \(resolvedKind.sectionTitle)",
                    undoCheckpointID: checkpointID,
                    relatedApprovalID: proposal.id
                )
            )
        } catch {
            approvalStates[proposal.id] = ApprovalCardUIState(
                stage: .failed,
                statusMessage: "Could not save memory right now.",
                isError: true
            )
        }
    }

    func declineApproval(id: UUID) {
        approvalStates[id] = ApprovalCardUIState(
            stage: .declined,
            statusMessage: "Declined — nothing was saved.",
            isError: false
        )
    }

    func undoApproval(id: UUID) async {
        guard let checkpointID = approvalStates[id]?.undoCheckpointID else { return }
        do {
            try await spriteClient.undo(checkpoint: checkpointID)
            approvalStates[id] = ApprovalCardUIState(
                stage: .undone,
                statusMessage: "Undone.",
                isError: false,
                undoCheckpointID: nil
            )
            await refreshAllSpriteData()
        } catch {
            // Silent failure on network/404/401.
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
        messages.append(ChatMessage(sender: .user, text: trimmed, createdAt: Date()))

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
                    reminderProposals: response.reminderProposals,
                    memoryProposals: response.memoryProposals,
                    canSaveAsArtifact: response.canBeSavedAsArtifact,
                    createdAt: Date(),
                    isWelcomePlaceholder: false
                )
            )
            await persistTurnToCurrentThread(userPrompt: trimmed, response: response)
            if spriteOnline, let stats = try? await spriteClient.getRouteLog() {
                remoteStats = stats
            }
        } catch {
            messages.append(
                ChatMessage(
                    sender: .error,
                    text: error.localizedDescription,
                    createdAt: Date()
                )
            )
        }
    }

    // MARK: - Memory (Grouped by Kind + Kind Picker)

    func saveNote(
        key: String,
        value: String,
        tagsRaw: String,
        kind: String = "note",
        isPrivate: Bool
    ) async -> Bool {
        let cleanKey = key.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanValue = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanKey.isEmpty, !cleanValue.isEmpty else { return false }

        let normalizedKind = HearthHelpers.normalizeMemoryKind(kind).rawValue
        let tags = tagsRaw
            .split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        if isPrivate {
            privateNotes = await privateStore.upsert(
                key: cleanKey,
                value: cleanValue,
                tags: tags,
                kind: normalizedKind
            )
            return true
        }

        do {
            try await spriteClient.putMemory(
                key: cleanKey,
                value: cleanValue,
                tags: tags,
                kind: normalizedKind,
                isPrivate: false
            )
            await refreshAllSpriteData()
            return true
        } catch {
            // Keep UI working silently if Sprite memory put fails on 401/404/network.
            syncedNotes.removeAll { $0.key == cleanKey }
            syncedNotes.insert(
                SyncedMemoryNote(
                    key: cleanKey,
                    value: cleanValue,
                    tags: tags,
                    kind: normalizedKind,
                    updatedAt: ""
                ),
                at: 0
            )
            return true
        }
    }

    func deletePrivateNote(key: String) async {
        privateNotes = await privateStore.delete(key: key)
    }

    // MARK: - Reminders (Schedule, Cancel, Runs History, On-Device Prep)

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

    func cancelReminder(_ reminder: SpriteReminder) async {
        guard !cancellingReminderIDs.contains(reminder.id) else { return }
        cancellingReminderIDs.insert(reminder.id)
        defer { cancellingReminderIDs.remove(reminder.id) }

        if let idx = reminders.firstIndex(where: { $0.id == reminder.id }) {
            let existing = reminders[idx]
            reminders[idx] = SpriteReminder(
                id: existing.id,
                deviceID: existing.deviceID,
                title: existing.title,
                body: existing.body,
                dueAt: existing.dueAt,
                status: "cancelled",
                createdAt: existing.createdAt,
                sentAt: existing.sentAt,
                repeatRule: existing.repeatRule
            )
        }

        guard isOnline else { return }
        if let res = try? await spriteClient.cancelReminder(id: reminder.id) {
            if let list = try? await spriteClient.listReminders() {
                reminders = list
            }
            if let events = try? await spriteClient.listTimeline(limit: 30) {
                timeline = events
            }
            showToast(
                UndoToastBanner(
                    message: "Cancelled \"\(reminder.title)\"",
                    undoCheckpointID: res.checkpointID
                )
            )
        }
    }

    func refreshReminderRunsQuietly() async {
        guard isOnline else { return }
        isLoadingReminderRuns = true
        defer { isLoadingReminderRuns = false }
        if let runs = try? await spriteClient.listReminderRuns(limit: 30) {
            reminderRuns = runs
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

    // MARK: - Home Goals & Feed

    func refreshGoalsQuietly() async {
        guard isOnline else { return }
        isLoadingGoals = true
        defer { isLoadingGoals = false }
        if let fetched = try? await spriteClient.listGoals() {
            goals = fetched
        }
    }

    func addGoal(title: String, targetDate: String? = nil) async {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty else { return }
        let cleanTarget = targetDate?.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedTarget = (cleanTarget?.isEmpty == false) ? cleanTarget : nil

        let localGoal = HearthGoal(
            id: "local-\(UUID().uuidString)",
            title: cleanTitle,
            targetDate: resolvedTarget,
            progress: 0,
            notes: "",
            done: false
        )

        if isOnline, let saved = try? await spriteClient.createGoal(
            title: cleanTitle,
            targetDate: resolvedTarget,
            progress: 0
        ) {
            if let fetched = try? await spriteClient.listGoals() {
                goals = fetched
            } else if let created = saved.goal {
                goals.insert(created, at: 0)
            } else {
                goals.insert(localGoal, at: 0)
            }
        } else {
            goals.insert(localGoal, at: 0)
        }
    }

    func incrementGoalProgress(_ goal: HearthGoal) async {
        let nextProgress = HearthHelpers.clampGoalProgress(goal.progress + 10)
        let nextDone = nextProgress >= 100 ? true : goal.done
        if let idx = goals.firstIndex(where: { $0.id == goal.id }) {
            goals[idx] = HearthGoal(
                id: goal.id,
                title: goal.title,
                targetDate: goal.targetDate,
                progress: nextProgress,
                notes: goal.notes,
                done: nextDone
            )
        }

        guard isOnline, !goal.id.hasPrefix("local-") else { return }
        if let saved = try? await spriteClient.updateGoal(
            id: goal.id,
            progress: nextProgress,
            done: nextDone
        ), let updated = saved.goal, let idx = goals.firstIndex(where: { $0.id == goal.id }) {
            goals[idx] = updated
        }
    }

    func markGoalDone(_ goal: HearthGoal) async {
        let nextDone = !goal.done
        let nextProgress = nextDone ? 100 : goal.progress
        if let idx = goals.firstIndex(where: { $0.id == goal.id }) {
            goals[idx] = HearthGoal(
                id: goal.id,
                title: goal.title,
                targetDate: goal.targetDate,
                progress: nextProgress,
                notes: goal.notes,
                done: nextDone
            )
        }

        guard isOnline, !goal.id.hasPrefix("local-") else { return }
        if let saved = try? await spriteClient.updateGoal(
            id: goal.id,
            progress: nextProgress,
            done: nextDone
        ), let updated = saved.goal, let idx = goals.firstIndex(where: { $0.id == goal.id }) {
            goals[idx] = updated
        }
    }

    func deleteGoal(_ goal: HearthGoal) async {
        goals.removeAll { $0.id == goal.id }
        guard isOnline, !goal.id.hasPrefix("local-") else { return }
        if let res = try? await spriteClient.deleteGoal(id: goal.id) {
            showToast(
                UndoToastBanner(
                    message: "Deleted goal \"\(goal.title)\"",
                    undoCheckpointID: res.checkpointID
                )
            )
        }
    }

    func refreshFeedQuietly(topics: [String]? = nil) async {
        if let topics {
            let cleaned = Array(
                topics
                    .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                    .filter { !$0.isEmpty }
                    .prefix(4)
            )
            feedTopics = cleaned.isEmpty ? HearthHelpers.defaultFeedTopics : cleaned
            UserDefaults.standard.set(feedTopics, forKey: HearthSettingsKeys.feedTopics)
        }

        guard isOnline else { return }
        isLoadingFeed = true
        defer { isLoadingFeed = false }
        if let sections = try? await spriteClient.feed(topics: feedTopics) {
            feedSections = sections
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
