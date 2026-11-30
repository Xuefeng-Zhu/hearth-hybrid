import Foundation

// MARK: - Sprite API DTOs (`shared/api.openapi.yaml` + Hearth-parity endpoints)

struct DeviceCredentials: Codable, Sendable, Equatable {
    let deviceID: String
    let token: String
    let platform: String
    let createdAt: String

    enum CodingKeys: String, CodingKey {
        case deviceID = "device_id"
        case token
        case platform
        case createdAt = "created_at"
    }

    init(deviceID: String, token: String, platform: String = "ios", createdAt: String = "") {
        self.deviceID = deviceID
        self.token = token
        self.platform = platform
        self.createdAt = createdAt
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.deviceID = try c.decode(String.self, forKey: .deviceID)
        self.token = try c.decode(String.self, forKey: .token)
        self.platform = try c.decodeIfPresent(String.self, forKey: .platform) ?? "ios"
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    }
}

struct SyncedMemoryNote: Codable, Sendable, Identifiable, Equatable {
    var id: String { key }
    let key: String
    let value: String
    let tags: [String]
    let kind: String
    let updatedAt: String

    enum CodingKeys: String, CodingKey {
        case key
        case value
        case tags
        case kind
        case updatedAt = "updated_at"
    }

    init(
        key: String,
        value: String,
        tags: [String] = [],
        kind: String = "note",
        updatedAt: String = ""
    ) {
        self.key = key
        self.value = value
        self.tags = tags
        self.kind = kind
        self.updatedAt = updatedAt
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.key = try c.decode(String.self, forKey: .key)
        self.value = try c.decodeIfPresent(String.self, forKey: .value) ?? ""
        self.tags = try c.decodeIfPresent([String].self, forKey: .tags) ?? []
        let rawKind = try c.decodeIfPresent(String.self, forKey: .kind)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased() ?? ""
        self.kind = rawKind.isEmpty ? "note" : rawKind
        self.updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
    }
}

struct SpriteReminder: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let deviceID: String
    let title: String
    let body: String
    let dueAt: String
    let status: String
    let createdAt: String
    let sentAt: String?
    let repeatRule: String

    enum CodingKeys: String, CodingKey {
        case id
        case deviceID = "device_id"
        case title
        case body
        case dueAt = "due_at"
        case status
        case createdAt = "created_at"
        case sentAt = "sent_at"
        case repeatRule = "repeat"
    }

    init(
        id: String,
        deviceID: String = "",
        title: String,
        body: String = "",
        dueAt: String,
        status: String = "scheduled",
        createdAt: String = "",
        sentAt: String? = nil,
        repeatRule: String = "none"
    ) {
        self.id = id
        self.deviceID = deviceID
        self.title = title
        self.body = body
        self.dueAt = dueAt
        self.status = status
        self.createdAt = createdAt
        self.sentAt = sentAt
        self.repeatRule = repeatRule
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.deviceID = try c.decodeIfPresent(String.self, forKey: .deviceID) ?? ""
        self.title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        self.body = try c.decodeIfPresent(String.self, forKey: .body) ?? ""
        self.dueAt = try c.decodeIfPresent(String.self, forKey: .dueAt) ?? ""
        self.status = try c.decodeIfPresent(String.self, forKey: .status) ?? "scheduled"
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
        self.sentAt = try c.decodeIfPresent(String.self, forKey: .sentAt)
        let rawRepeat = try c.decodeIfPresent(String.self, forKey: .repeatRule)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
        self.repeatRule = (rawRepeat?.isEmpty == false) ? rawRepeat! : "none"
    }
}

struct TimelineEvent: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let deviceID: String
    let action: String
    let entityType: String
    let entityID: String
    let summary: String
    let undone: Bool
    let createdAt: String

    enum CodingKeys: String, CodingKey {
        case id
        case deviceID = "device_id"
        case action
        case entityType = "entity_type"
        case entityID = "entity_id"
        case summary
        case undone
        case createdAt = "created_at"
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.deviceID = try c.decodeIfPresent(String.self, forKey: .deviceID) ?? ""
        self.action = try c.decodeIfPresent(String.self, forKey: .action) ?? ""
        self.entityType = try c.decodeIfPresent(String.self, forKey: .entityType) ?? ""
        self.entityID = try c.decodeIfPresent(String.self, forKey: .entityID) ?? ""
        self.summary = try c.decodeIfPresent(String.self, forKey: .summary) ?? ""
        self.undone = try c.decodeIfPresent(Bool.self, forKey: .undone) ?? false
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    }
}

struct RouteLogPayload: Codable, Sendable {
    let platform: String
    let intendedRoute: String
    let actualSide: String
    let tokensLocal: Int
    let tokensCloud: Int
    let latencyMs: Int

    enum CodingKeys: String, CodingKey {
        case platform
        case intendedRoute = "intended_route"
        case actualSide = "actual_side"
        case tokensLocal = "tokens_local"
        case tokensCloud = "tokens_cloud"
        case latencyMs = "latency_ms"
    }
}

struct RouteLogStats: Codable, Sendable, Equatable {
    let totalRequests: Int
    let byActualSide: [String: Int]
    let byIntendedRoute: [String: Int]
    let byPlatform: [String: Int]
    let tokensKeptLocal: Int
    let tokensSentCloud: Int
    let avgLatencyMs: Double

    enum CodingKeys: String, CodingKey {
        case totalRequests = "total_requests"
        case byActualSide = "by_actual_side"
        case byIntendedRoute = "by_intended_route"
        case byPlatform = "by_platform"
        case tokensKeptLocal = "tokens_kept_local"
        case tokensSentCloud = "tokens_sent_cloud"
        case avgLatencyMs = "avg_latency_ms"
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.totalRequests = try c.decodeIfPresent(Int.self, forKey: .totalRequests) ?? 0
        self.byActualSide = try c.decodeIfPresent([String: Int].self, forKey: .byActualSide) ?? [:]
        self.byIntendedRoute = try c.decodeIfPresent([String: Int].self, forKey: .byIntendedRoute) ?? [:]
        self.byPlatform = try c.decodeIfPresent([String: Int].self, forKey: .byPlatform) ?? [:]
        self.tokensKeptLocal = try c.decodeIfPresent(Int.self, forKey: .tokensKeptLocal) ?? 0
        self.tokensSentCloud = try c.decodeIfPresent(Int.self, forKey: .tokensSentCloud) ?? 0
        self.avgLatencyMs = try c.decodeIfPresent(Double.self, forKey: .avgLatencyMs) ?? 0.0
    }
}

// MARK: - Weather DTOs (`GET /v1/weather`)

struct WeatherCurrent: Codable, Sendable, Equatable {
    let temperature: Double?
    let weatherCode: Int?
    let windSpeed: Double?

    enum CodingKeys: String, CodingKey {
        case temperature = "temperature_2m"
        case weatherCode = "weather_code"
        case windSpeed = "wind_speed_10m"
    }
}

struct WeatherForecastDay: Codable, Sendable, Identifiable, Equatable {
    var id: String { date }
    let date: String
    let tempMax: Double?
    let tempMin: Double?
    let weatherCode: Int?
    let precipProbMax: Int?
}

struct WeatherResponse: Codable, Sendable, Equatable {
    let current: WeatherCurrent?
    let daily: [WeatherForecastDay]
    let tempUnit: String
    let windUnit: String
    let timezone: String
    let source: String

    private struct RawUnits: Decodable {
        let temperature2m: String?
        let windSpeed10m: String?

        enum CodingKeys: String, CodingKey {
            case temperature2m = "temperature_2m"
            case windSpeed10m = "wind_speed_10m"
        }
    }

    private struct RawDaily: Decodable {
        let time: [String]?
        let temperatureMax: [Double?]?
        let temperatureMin: [Double?]?
        let weatherCode: [Int?]?
        let precipProbMax: [Int?]?

        enum CodingKeys: String, CodingKey {
            case time
            case temperatureMax = "temperature_2m_max"
            case temperatureMin = "temperature_2m_min"
            case weatherCode = "weather_code"
            case precipProbMax = "precipitation_probability_max"
        }
    }

    private enum CodingKeys: String, CodingKey {
        case units
        case current
        case daily
        case timezone
        case source
    }

    init(
        current: WeatherCurrent?,
        daily: [WeatherForecastDay] = [],
        tempUnit: String = "°F",
        windUnit: String = "mph",
        timezone: String = "",
        source: String = "open-meteo.com"
    ) {
        self.current = current
        self.daily = daily
        self.tempUnit = tempUnit
        self.windUnit = windUnit
        self.timezone = timezone
        self.source = source
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let units = try c.decodeIfPresent(RawUnits.self, forKey: .units)
        let rawTempUnit = units?.temperature2m?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let rawWindUnit = units?.windSpeed10m?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.tempUnit = rawTempUnit.isEmpty ? "°F" : rawTempUnit
        self.windUnit = rawWindUnit.isEmpty ? "mph" : rawWindUnit
        self.current = try c.decodeIfPresent(WeatherCurrent.self, forKey: .current)
        self.timezone = try c.decodeIfPresent(String.self, forKey: .timezone) ?? ""
        self.source = try c.decodeIfPresent(String.self, forKey: .source) ?? "open-meteo.com"

        if let rawDaily = try c.decodeIfPresent(RawDaily.self, forKey: .daily),
           let times = rawDaily.time
        {
            var days: [WeatherForecastDay] = []
            days.reserveCapacity(times.count)
            for (idx, dateStr) in times.enumerated() {
                let maxVal = (rawDaily.temperatureMax?.indices.contains(idx) == true) ? rawDaily.temperatureMax?[idx] : nil
                let minVal = (rawDaily.temperatureMin?.indices.contains(idx) == true) ? rawDaily.temperatureMin?[idx] : nil
                let codeVal = (rawDaily.weatherCode?.indices.contains(idx) == true) ? rawDaily.weatherCode?[idx] : nil
                let precipVal = (rawDaily.precipProbMax?.indices.contains(idx) == true) ? rawDaily.precipProbMax?[idx] : nil
                days.append(
                    WeatherForecastDay(
                        date: dateStr,
                        tempMax: maxVal,
                        tempMin: minVal,
                        weatherCode: codeVal,
                        precipProbMax: precipVal
                    )
                )
            }
            self.daily = days
        } else {
            self.daily = []
        }
    }

    func encode(to encoder: any Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encodeIfPresent(current, forKey: .current)
        try c.encode(timezone, forKey: .timezone)
        try c.encode(source, forKey: .source)
    }
}

// MARK: - Inbox DTOs (`GET /v1/inbox`, `GET /v1/inbox/{id}`)

struct InboxMessageSummary: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let threadID: String
    let from: String
    let subject: String
    let preview: String
    let timestamp: String

    enum CodingKeys: String, CodingKey {
        case id
        case threadID = "thread_id"
        case from
        case subject
        case preview
        case timestamp
    }

    init(
        id: String,
        threadID: String = "",
        from: String = "",
        subject: String = "",
        preview: String = "",
        timestamp: String = ""
    ) {
        self.id = id
        self.threadID = threadID
        self.from = from
        self.subject = subject
        self.preview = preview
        self.timestamp = timestamp
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.threadID = try c.decodeIfPresent(String.self, forKey: .threadID) ?? ""
        self.from = try c.decodeIfPresent(String.self, forKey: .from) ?? ""
        self.subject = try c.decodeIfPresent(String.self, forKey: .subject) ?? ""
        self.preview = try c.decodeIfPresent(String.self, forKey: .preview) ?? ""
        self.timestamp = try c.decodeIfPresent(String.self, forKey: .timestamp) ?? ""
    }
}

struct InboxResponse: Codable, Sendable, Equatable {
    let address: String?
    let messages: [InboxMessageSummary]

    init(address: String? = nil, messages: [InboxMessageSummary] = []) {
        self.address = address
        self.messages = messages
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.address = try c.decodeIfPresent(String.self, forKey: .address)
        self.messages = try c.decodeIfPresent([InboxMessageSummary].self, forKey: .messages) ?? []
    }
}

struct InboxMessageDetail: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let from: String
    let subject: String
    let text: String
    let timestamp: String

    init(
        id: String,
        from: String = "",
        subject: String = "",
        text: String = "",
        timestamp: String = ""
    ) {
        self.id = id
        self.from = from
        self.subject = subject
        self.text = text
        self.timestamp = timestamp
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.from = try c.decodeIfPresent(String.self, forKey: .from) ?? ""
        self.subject = try c.decodeIfPresent(String.self, forKey: .subject) ?? ""
        self.text = try c.decodeIfPresent(String.self, forKey: .text) ?? ""
        self.timestamp = try c.decodeIfPresent(String.self, forKey: .timestamp) ?? ""
    }
}

// MARK: - Skills & Artifacts DTOs (`GET /v1/skills`, `GET/POST /v1/artifacts`)

struct HearthSkill: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let title: String
    let icon: String
    let description: String
    let sensitivity: String
    let tools: [String]
    let prompt: String
    let builtin: Bool
    let name: String?
    let markdown: String?

    enum CodingKeys: String, CodingKey {
        case id
        case title
        case icon
        case description
        case sensitivity
        case tools
        case prompt
        case builtin
        case name
        case markdown
    }

    init(
        id: String,
        title: String,
        icon: String = "sparkles",
        description: String = "",
        sensitivity: String = "low",
        tools: [String] = [],
        prompt: String = "",
        builtin: Bool = true,
        name: String? = nil,
        markdown: String? = nil
    ) {
        self.id = id
        self.title = title
        self.icon = icon
        self.description = description
        self.sensitivity = sensitivity
        self.tools = tools
        self.prompt = prompt
        self.builtin = builtin
        self.name = name
        self.markdown = markdown
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let decodedID = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.id = decodedID.isEmpty ? UUID().uuidString : decodedID
        let decodedName = try c.decodeIfPresent(String.self, forKey: .name)
        self.name = decodedName
        let decodedTitle = try c.decodeIfPresent(String.self, forKey: .title)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let fallbackName = decodedName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.title = !decodedTitle.isEmpty ? decodedTitle : (!fallbackName.isEmpty ? fallbackName : self.id)
        let rawIcon = try c.decodeIfPresent(String.self, forKey: .icon) ?? "skill"
        self.icon = rawIcon.isEmpty ? "skill" : rawIcon
        self.description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        let rawSens = try c.decodeIfPresent(String.self, forKey: .sensitivity) ?? "low"
        self.sensitivity = rawSens.isEmpty ? "low" : rawSens
        self.tools = try c.decodeIfPresent([String].self, forKey: .tools) ?? []
        let decodedMarkdown = try c.decodeIfPresent(String.self, forKey: .markdown)
        self.markdown = decodedMarkdown
        let decodedPrompt = try c.decodeIfPresent(String.self, forKey: .prompt)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let fallbackMarkdown = decodedMarkdown?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.prompt = !decodedPrompt.isEmpty ? decodedPrompt : fallbackMarkdown
        if let boolVal = try? c.decodeIfPresent(Bool.self, forKey: .builtin) {
            self.builtin = boolVal
        } else if let intVal = try? c.decodeIfPresent(Int.self, forKey: .builtin) {
            self.builtin = intVal != 0
        } else {
            self.builtin = true
        }
    }
}

struct HearthArtifact: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let deviceID: String
    let title: String
    let kind: String
    let content: String
    let createdAt: String

    enum CodingKeys: String, CodingKey {
        case id
        case deviceID = "device_id"
        case title
        case kind
        case content
        case createdAt = "created_at"
    }

    init(
        id: String,
        deviceID: String = "",
        title: String,
        kind: String = "note",
        content: String,
        createdAt: String = ""
    ) {
        self.id = id
        self.deviceID = deviceID
        self.title = title
        self.kind = kind
        self.content = content
        self.createdAt = createdAt
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.deviceID = try c.decodeIfPresent(String.self, forKey: .deviceID) ?? ""
        let rawTitle = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        self.title = rawTitle.isEmpty ? "Saved note" : rawTitle
        let rawKind = try c.decodeIfPresent(String.self, forKey: .kind) ?? "note"
        self.kind = rawKind.isEmpty ? "note" : rawKind
        self.content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    }
}

struct CreatedArtifactResponse: Codable, Sendable, Equatable {
    let artifact: HearthArtifact
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case artifact
        case checkpointID = "checkpoint_id"
    }
}

// MARK: - Connector Tools DTOs (`GET /v1/tools`, `POST /v1/tools/web_search`, `POST /v1/tools/send_email`)

struct ToolsStatus: Codable, Sendable, Equatable {
    let webSearchAvailable: Bool
    let webSearchProvider: String?
    let sendEmailAvailable: Bool
    let sendEmailRequiresConfirmation: Bool

    private struct WebSearchDescriptor: Codable {
        let available: Bool?
        let provider: String?
    }

    private struct SendEmailDescriptor: Codable {
        let available: Bool?
        let requiresConfirmation: Bool?

        enum CodingKeys: String, CodingKey {
            case available
            case requiresConfirmation = "requires_confirmation"
        }
    }

    private enum CodingKeys: String, CodingKey {
        case webSearch = "web_search"
        case sendEmail = "send_email"
    }

    init(
        webSearchAvailable: Bool = false,
        webSearchProvider: String? = nil,
        sendEmailAvailable: Bool = false,
        sendEmailRequiresConfirmation: Bool = true
    ) {
        self.webSearchAvailable = webSearchAvailable
        self.webSearchProvider = webSearchProvider
        self.sendEmailAvailable = sendEmailAvailable
        self.sendEmailRequiresConfirmation = sendEmailRequiresConfirmation
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let web = try c.decodeIfPresent(WebSearchDescriptor.self, forKey: .webSearch)
        let mail = try c.decodeIfPresent(SendEmailDescriptor.self, forKey: .sendEmail)
        self.webSearchAvailable = web?.available ?? false
        self.webSearchProvider = web?.provider
        self.sendEmailAvailable = mail?.available ?? false
        self.sendEmailRequiresConfirmation = mail?.requiresConfirmation ?? true
    }

    func encode(to encoder: any Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(
            WebSearchDescriptor(available: webSearchAvailable, provider: webSearchProvider),
            forKey: .webSearch
        )
        try c.encode(
            SendEmailDescriptor(available: sendEmailAvailable, requiresConfirmation: sendEmailRequiresConfirmation),
            forKey: .sendEmail
        )
    }
}

struct WebSearchItem: Codable, Sendable, Identifiable, Equatable {
    var id: String { url }
    let title: String
    let url: String
    let snippet: String
    let published: String?

    init(title: String, url: String, snippet: String = "", published: String? = nil) {
        self.title = title
        self.url = url
        self.snippet = snippet
        self.published = published
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let decodedURL = try c.decodeIfPresent(String.self, forKey: .url) ?? ""
        self.url = decodedURL
        let decodedTitle = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        self.title = decodedTitle.isEmpty ? decodedURL : decodedTitle
        self.snippet = try c.decodeIfPresent(String.self, forKey: .snippet) ?? ""
        self.published = try c.decodeIfPresent(String.self, forKey: .published)
    }
}

struct WebSearchResponse: Codable, Sendable, Equatable {
    let provider: String?
    let query: String
    let results: [WebSearchItem]

    init(provider: String? = "exa", query: String, results: [WebSearchItem] = []) {
        self.provider = provider
        self.query = query
        self.results = results
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.provider = try c.decodeIfPresent(String.self, forKey: .provider)
        self.query = try c.decodeIfPresent(String.self, forKey: .query) ?? ""
        let rawResults = try c.decodeIfPresent([WebSearchItem].self, forKey: .results) ?? []
        self.results = rawResults.filter { !$0.url.isEmpty }
    }
}

struct SendEmailResponse: Codable, Sendable, Equatable {
    let sent: Bool
    let from: String
    let to: String
    let messageID: String?

    enum CodingKeys: String, CodingKey {
        case sent
        case from
        case to
        case messageID = "message_id"
    }

    init(sent: Bool, from: String = "", to: String = "", messageID: String? = nil) {
        self.sent = sent
        self.from = from
        self.to = to
        self.messageID = messageID
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.sent = try c.decodeIfPresent(Bool.self, forKey: .sent) ?? true
        self.from = try c.decodeIfPresent(String.self, forKey: .from) ?? ""
        self.to = try c.decodeIfPresent(String.self, forKey: .to) ?? ""
        self.messageID = try c.decodeIfPresent(String.self, forKey: .messageID)
    }
}

struct EmailDraft: Codable, Sendable, Identifiable, Equatable {
    let id: UUID
    let to: String
    let subject: String
    let body: String

    init(id: UUID = UUID(), to: String, subject: String, body: String) {
        self.id = id
        self.to = to
        self.subject = subject
        self.body = body
    }
}

struct ReminderApprovalProposal: Codable, Sendable, Identifiable, Equatable {
    let id: UUID
    let title: String
    let dueAt: String
    let repeatRule: String

    init(id: UUID = UUID(), title: String, dueAt: String, repeatRule: String = "none") {
        self.id = id
        self.title = title
        self.dueAt = dueAt
        self.repeatRule = repeatRule
    }
}

struct MemoryApprovalProposal: Codable, Sendable, Identifiable, Equatable {
    let id: UUID
    let key: String
    let value: String
    let kind: String

    init(id: UUID = UUID(), key: String, value: String, kind: String = "note") {
        self.id = id
        self.key = key
        self.value = value
        self.kind = kind
    }
}

// MARK: - Parity Extras DTOs (`docs/API-EXTRAS.md`)

struct SpriteThread: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let title: String
    let summary: String
    let pinned: Bool
    let messageCount: Int
    let createdAt: String
    let updatedAt: String

    enum CodingKeys: String, CodingKey {
        case id
        case title
        case summary
        case pinned
        case messageCount = "message_count"
        case createdAt = "created_at"
        case updatedAt = "updated_at"
    }

    init(
        id: String,
        title: String,
        summary: String = "",
        pinned: Bool = false,
        messageCount: Int = 0,
        createdAt: String = "",
        updatedAt: String = ""
    ) {
        self.id = id
        self.title = title
        self.summary = summary
        self.pinned = pinned
        self.messageCount = messageCount
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let rawID = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.id = rawID.isEmpty ? UUID().uuidString : rawID
        let rawTitle = try c.decodeIfPresent(String.self, forKey: .title)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.title = rawTitle.isEmpty ? "New chat" : rawTitle
        self.summary = try c.decodeIfPresent(String.self, forKey: .summary) ?? ""
        if let boolVal = try? c.decodeIfPresent(Bool.self, forKey: .pinned) {
            self.pinned = boolVal
        } else if let intVal = try? c.decodeIfPresent(Int.self, forKey: .pinned) {
            self.pinned = intVal != 0
        } else {
            self.pinned = false
        }
        self.messageCount = try c.decodeIfPresent(Int.self, forKey: .messageCount) ?? 0
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
        self.updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
    }
}

struct SpriteThreadMessageMeta: Codable, Sendable, Equatable {
    let badge: String?
    let route: String?

    enum CodingKeys: String, CodingKey {
        case badge
        case route
    }

    init(badge: String? = nil, route: String? = nil) {
        self.badge = badge
        self.route = route
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.badge = try? c.decodeIfPresent(String.self, forKey: .badge)
        self.route = try? c.decodeIfPresent(String.self, forKey: .route)
    }
}

struct SpriteThreadMessage: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let role: String
    let content: String
    let meta: SpriteThreadMessageMeta?
    let createdAt: String

    enum CodingKeys: String, CodingKey {
        case id
        case role
        case content
        case meta
        case createdAt = "created_at"
    }

    init(
        id: String = UUID().uuidString,
        role: String,
        content: String,
        meta: SpriteThreadMessageMeta? = nil,
        createdAt: String = ""
    ) {
        self.id = id
        self.role = role
        self.content = content
        self.meta = meta
        self.createdAt = createdAt
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let rawID = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.id = rawID.isEmpty ? UUID().uuidString : rawID
        self.role = try c.decodeIfPresent(String.self, forKey: .role) ?? "assistant"
        self.content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        self.meta = try? c.decodeIfPresent(SpriteThreadMessageMeta.self, forKey: .meta)
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    }
}

struct ThreadMessagesResponse: Codable, Sendable, Equatable {
    let thread: SpriteThread?
    let messages: [SpriteThreadMessage]

    init(thread: SpriteThread? = nil, messages: [SpriteThreadMessage] = []) {
        self.thread = thread
        self.messages = messages
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.thread = try c.decodeIfPresent(SpriteThread.self, forKey: .thread)
        self.messages = try c.decodeIfPresent([SpriteThreadMessage].self, forKey: .messages) ?? []
    }
}

struct ThreadSearchResult: Codable, Sendable, Identifiable, Equatable {
    var id: String {
        messageID.isEmpty ? "\(threadID):\(createdAt):\(snippet.prefix(24))" : messageID
    }
    let messageID: String
    let threadID: String
    let threadTitle: String
    let role: String
    let snippet: String
    let createdAt: String

    enum CodingKeys: String, CodingKey {
        case messageID = "message_id"
        case threadID = "thread_id"
        case threadTitle = "thread_title"
        case role
        case snippet
        case createdAt = "created_at"
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.messageID = try c.decodeIfPresent(String.self, forKey: .messageID) ?? ""
        self.threadID = try c.decodeIfPresent(String.self, forKey: .threadID) ?? ""
        let rawTitle = try c.decodeIfPresent(String.self, forKey: .threadTitle)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.threadTitle = rawTitle.isEmpty ? "Chat" : rawTitle
        self.role = try c.decodeIfPresent(String.self, forKey: .role) ?? "assistant"
        self.snippet = try c.decodeIfPresent(String.self, forKey: .snippet) ?? ""
        self.createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    }
}

struct DeleteThreadResponse: Codable, Sendable, Equatable {
    let deleted: Bool
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case deleted
        case checkpointID = "checkpoint_id"
    }

    init(deleted: Bool = true, checkpointID: String? = nil) {
        self.deleted = deleted
        self.checkpointID = checkpointID
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        if let boolVal = try? c.decodeIfPresent(Bool.self, forKey: .deleted) {
            self.deleted = boolVal
        } else if let intVal = try? c.decodeIfPresent(Int.self, forKey: .deleted) {
            self.deleted = intVal != 0
        } else {
            self.deleted = true
        }
        self.checkpointID = try c.decodeIfPresent(String.self, forKey: .checkpointID)
    }
}

struct SavedSkillResponse: Codable, Sendable, Equatable {
    let skill: HearthSkill?
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case skill
        case checkpointID = "checkpoint_id"
    }
}

struct HearthGoal: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let title: String
    let targetDate: String?
    let progress: Int
    let notes: String
    let done: Bool

    enum CodingKeys: String, CodingKey {
        case id
        case title
        case targetDate = "target_date"
        case progress
        case notes
        case done
    }

    init(
        id: String,
        title: String,
        targetDate: String? = nil,
        progress: Int = 0,
        notes: String = "",
        done: Bool = false
    ) {
        self.id = id
        self.title = title
        self.targetDate = targetDate
        self.progress = min(max(progress, 0), 100)
        self.notes = notes
        self.done = done
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let rawID = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.id = rawID.isEmpty ? UUID().uuidString : rawID
        self.title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        let rawTarget = try c.decodeIfPresent(String.self, forKey: .targetDate)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
        self.targetDate = (rawTarget?.isEmpty == false) ? rawTarget : nil
        if let intProg = try? c.decodeIfPresent(Int.self, forKey: .progress) {
            self.progress = min(max(intProg, 0), 100)
        } else if let dblProg = try? c.decodeIfPresent(Double.self, forKey: .progress) {
            self.progress = min(max(Int(dblProg.rounded()), 0), 100)
        } else {
            self.progress = 0
        }
        self.notes = try c.decodeIfPresent(String.self, forKey: .notes) ?? ""
        if let boolDone = try? c.decodeIfPresent(Bool.self, forKey: .done) {
            self.done = boolDone
        } else if let intDone = try? c.decodeIfPresent(Int.self, forKey: .done) {
            self.done = intDone != 0
        } else {
            self.done = false
        }
    }
}

struct SavedGoalResponse: Codable, Sendable, Equatable {
    let goal: HearthGoal?
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case goal
        case checkpointID = "checkpoint_id"
    }
}

struct MutationCheckpointResponse: Codable, Sendable, Equatable {
    let deleted: Bool?
    let cancelled: Bool?
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case deleted
        case cancelled
        case checkpointID = "checkpoint_id"
    }

    init(deleted: Bool? = nil, cancelled: Bool? = nil, checkpointID: String? = nil) {
        self.deleted = deleted
        self.cancelled = cancelled
        self.checkpointID = checkpointID
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.deleted = try? c.decodeIfPresent(Bool.self, forKey: .deleted)
        self.cancelled = try? c.decodeIfPresent(Bool.self, forKey: .cancelled)
        self.checkpointID = try c.decodeIfPresent(String.self, forKey: .checkpointID)
    }
}

struct SavedMemoryResponse: Codable, Sendable, Equatable {
    let note: SyncedMemoryNote?
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case note
        case checkpointID = "checkpoint_id"
    }
}

struct CreatedReminderResponse: Codable, Sendable, Equatable {
    let reminder: SpriteReminder?
    let checkpointID: String?

    enum CodingKeys: String, CodingKey {
        case reminder
        case checkpointID = "checkpoint_id"
    }
}

struct ReminderRun: Codable, Sendable, Identifiable, Equatable {
    let id: String
    let reminderID: String
    let title: String
    let firedAt: String
    let delivered: Bool
    let channel: String

    enum CodingKeys: String, CodingKey {
        case id
        case reminderID = "reminder_id"
        case title
        case firedAt = "fired_at"
        case delivered
        case channel
    }

    init(
        id: String,
        reminderID: String = "",
        title: String,
        firedAt: String,
        delivered: Bool = true,
        channel: String = ""
    ) {
        self.id = id
        self.reminderID = reminderID
        self.title = title
        self.firedAt = firedAt
        self.delivered = delivered
        self.channel = channel
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let rawID = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        self.id = rawID.isEmpty ? UUID().uuidString : rawID
        self.reminderID = try c.decodeIfPresent(String.self, forKey: .reminderID) ?? ""
        self.title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        self.firedAt = try c.decodeIfPresent(String.self, forKey: .firedAt) ?? ""
        if let boolVal = try? c.decodeIfPresent(Bool.self, forKey: .delivered) {
            self.delivered = boolVal
        } else if let intVal = try? c.decodeIfPresent(Int.self, forKey: .delivered) {
            self.delivered = intVal != 0
        } else {
            self.delivered = false
        }
        self.channel = try c.decodeIfPresent(String.self, forKey: .channel) ?? ""
    }
}

struct FeedSection: Codable, Sendable, Identifiable, Equatable {
    var id: String { topic }
    let topic: String
    let results: [WebSearchItem]

    init(topic: String, results: [WebSearchItem] = []) {
        self.topic = topic
        self.results = results
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.topic = try c.decodeIfPresent(String.self, forKey: .topic) ?? ""
        let rawResults = try c.decodeIfPresent([WebSearchItem].self, forKey: .results) ?? []
        self.results = rawResults.filter { !$0.url.isEmpty }
    }
}

struct InboxReplyResponse: Codable, Sendable, Equatable {
    let sent: Bool

    init(sent: Bool = true) {
        self.sent = sent
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        if let boolVal = try? c.decodeIfPresent(Bool.self, forKey: .sent) {
            self.sent = boolVal
        } else {
            self.sent = true
        }
    }
}

// MARK: - Client Errors

enum SpriteClientError: Error, LocalizedError, Sendable {
    case invalidURL(String)
    case privateNoteRejected
    case httpError(statusCode: Int, message: String)

    var statusCode: Int? {
        if case .httpError(let code, _) = self {
            return code
        }
        return nil
    }

    var errorDescription: String? {
        switch self {
        case .invalidURL(let url):
            return "Invalid Sprite URL: \(url)"
        case .privateNoteRejected:
            return "Private memory notes must never be sent to the Sprite backend."
        case .httpError(let code, let message):
            return message.isEmpty ? "Sprite error (\(code))" : message
        }
    }
}

// MARK: - Wrapper responses & request bodies

private struct HealthResponse: Decodable { let status: String }
private struct MemoryListResponse: Decodable { let notes: [SyncedMemoryNote]? }
private struct ReminderListResponse: Decodable { let reminders: [SpriteReminder]? }
private struct ReminderRunsListResponse: Decodable { let runs: [ReminderRun]? }
private struct TimelineListResponse: Decodable { let events: [TimelineEvent]? }
private struct SkillsListResponse: Decodable { let skills: [HearthSkill]? }
private struct ArtifactsListResponse: Decodable { let artifacts: [HearthArtifact]? }
private struct ThreadsListResponse: Decodable { let threads: [SpriteThread]? }
private struct SingleThreadResponse: Decodable { let thread: SpriteThread? }
private struct SingleThreadMessageResponse: Decodable { let message: SpriteThreadMessage? }
private struct ThreadSearchResponse: Decodable { let results: [ThreadSearchResult]? }
private struct GoalsListResponse: Decodable { let goals: [HearthGoal]? }
private struct FeedResponse: Decodable { let sections: [FeedSection]? }
private struct EmptyJSONResponse: Decodable {}
private struct ErrorEnvelope: Decodable { let error: String? }

private struct RegisterDeviceRequest: Encodable {
    let platform: String
    let label: String?
    let pushToken: String?

    enum CodingKeys: String, CodingKey {
        case platform
        case label
        case pushToken = "push_token"
    }
}

private struct PutMemoryRequest: Encodable {
    let key: String
    let value: String
    let tags: [String]
    let kind: String
    let isPrivate: Bool

    enum CodingKeys: String, CodingKey {
        case key
        case value
        case tags
        case kind
        case isPrivate = "private"
    }
}

private struct CreateThreadRequest: Encodable {
    let title: String?
}

private struct UpdateThreadRequest: Encodable {
    let title: String?
    let summary: String?
    let pinned: Bool?
}

private struct AddThreadMessageRequest: Encodable {
    let role: String
    let content: String
    let meta: SpriteThreadMessageMeta?
}

private struct UpsertSkillRequest: Encodable {
    let title: String
    let name: String
    let description: String
    let prompt: String
    let markdown: String
}

private struct UpsertGoalRequest: Encodable {
    let title: String?
    let targetDate: String?
    let progress: Int?
    let notes: String?
    let done: Bool?

    enum CodingKeys: String, CodingKey {
        case title
        case targetDate = "target_date"
        case progress
        case notes
        case done
    }
}

private struct FeedRequest: Encodable {
    let topics: [String]
}

private struct InboxReplyRequest: Encodable {
    let text: String
    let confirmed: Bool
}

private struct CreateReminderRequest: Encodable {
    let title: String
    let body: String
    let dueAt: String
    let repeatRule: String

    enum CodingKeys: String, CodingKey {
        case title
        case body
        case dueAt = "due_at"
        case repeatRule = "repeat"
    }
}

private struct CreateArtifactRequest: Encodable {
    let title: String
    let kind: String
    let content: String
}

private struct WebSearchRequest: Encodable {
    let query: String
    let maxResults: Int

    enum CodingKeys: String, CodingKey {
        case query
        case maxResults = "max_results"
    }
}

private struct SendEmailRequest: Encodable {
    let to: String
    let subject: String
    let text: String
    let confirmed: Bool
}

// MARK: - Sprite HTTP Client

/// URLSession client for the shared Hearth Sprite backend (`shared/api.openapi.yaml`).
/// Base URL is read from Info.plist key `SPRITE_URL` (default `https://hearth-hybrid-b6wgc.sprites.app`).
/// Device registration sends `X-Hearth-Key` from Info.plist key `HEARTH_KEY` when non-empty.
actor SpriteClient {
    static let defaultBaseURL = "https://hearth-hybrid-b6wgc.sprites.app"
    private static let credentialsDefaultsKey = "hearth_hybrid_sprite_device_v1"

    let baseURLString: String
    private let hearthKey: String
    private let session: URLSession
    private let appCheckTokenProvider: @Sendable () async -> String?
    private var credentials: DeviceCredentials?
    private var lastToolsStatus: ToolsStatus?

    init(
        baseURL: String? = nil,
        hearthKey: String? = nil,
        session: URLSession = .shared,
        appCheckTokenProvider: @escaping @Sendable () async -> String? = { nil }
    ) {
        let configuredURL = baseURL
            ?? (Bundle.main.object(forInfoDictionaryKey: "SPRITE_URL") as? String)
            ?? Self.defaultBaseURL
        let trimmedURL = configuredURL.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedURL = trimmedURL.isEmpty ? Self.defaultBaseURL : trimmedURL
        self.baseURLString = resolvedURL.hasSuffix("/") ? String(resolvedURL.dropLast()) : resolvedURL

        let rawKey = hearthKey
            ?? (Bundle.main.object(forInfoDictionaryKey: "HEARTH_KEY") as? String)
            ?? ""
        let trimmedKey = rawKey.trimmingCharacters(in: .whitespacesAndNewlines)
        self.hearthKey = (trimmedKey == "$(HEARTH_KEY)") ? "" : trimmedKey

        self.session = session
        self.appCheckTokenProvider = appCheckTokenProvider
        self.credentials = Self.loadStoredCredentials()
    }

    // MARK: - Core Endpoints

    func healthz() async throws {
        let _: HealthResponse = try await request(
            path: "/healthz",
            method: "GET",
            authenticated: false
        )
    }

    @discardableResult
    func registerDevice(label: String = "iOS Hearth", pushToken: String? = nil) async throws -> DeviceCredentials {
        let extraHeaders = hearthKey.isEmpty ? [:] : ["X-Hearth-Key": hearthKey]
        let creds: DeviceCredentials = try await request(
            path: "/v1/devices",
            method: "POST",
            body: RegisterDeviceRequest(platform: "ios", label: label, pushToken: pushToken),
            authenticated: false,
            extraHeaders: extraHeaders
        )
        credentials = creds
        Self.saveStoredCredentials(creds)
        return creds
    }

    func listMemory() async throws -> [SyncedMemoryNote] {
        let res: MemoryListResponse = try await request(path: "/v1/memory", method: "GET")
        return res.notes ?? []
    }

    @discardableResult
    func putMemory(
        key: String,
        value: String,
        tags: [String] = [],
        kind: String = "note",
        isPrivate: Bool = false
    ) async throws -> MutationCheckpointResponse {
        if isPrivate {
            throw SpriteClientError.privateNoteRejected
        }
        let cleanKind = kind.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return try await request(
            path: "/v1/memory",
            method: "PUT",
            body: PutMemoryRequest(
                key: key,
                value: value,
                tags: tags,
                kind: cleanKind.isEmpty ? "note" : cleanKind,
                isPrivate: false
            )
        )
    }

    func listReminders(status: String? = nil) async throws -> [SpriteReminder] {
        let path: String
        if let status, !status.isEmpty {
            let encoded = Self.encodeQueryValue(status)
            path = "/v1/reminders?status=\(encoded)"
        } else {
            path = "/v1/reminders"
        }
        let res: ReminderListResponse = try await request(path: path, method: "GET")
        return res.reminders ?? []
    }

    @discardableResult
    func createReminder(
        title: String,
        body: String = "",
        dueAt: Date,
        repeatRule: String = "none"
    ) async throws -> CreatedReminderResponse {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        let dueISO = formatter.string(from: dueAt)
        let normalizedRepeat = repeatRule.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()

        return try await request(
            path: "/v1/reminders",
            method: "POST",
            body: CreateReminderRequest(
                title: title,
                body: body,
                dueAt: dueISO,
                repeatRule: normalizedRepeat.isEmpty ? "none" : normalizedRepeat
            )
        )
    }

    func listReminderRuns(limit: Int = 30) async throws -> [ReminderRun] {
        let clamped = max(1, min(limit, 100))
        let res: ReminderRunsListResponse = try await request(
            path: "/v1/reminders/runs?limit=\(clamped)",
            method: "GET"
        )
        return res.runs ?? []
    }

    func listReminderRuns(reminderID: String) async throws -> [ReminderRun] {
        let encoded = Self.encodePathSegment(reminderID)
        let res: ReminderRunsListResponse = try await request(
            path: "/v1/reminders/\(encoded)/runs",
            method: "GET"
        )
        return res.runs ?? []
    }

    @discardableResult
    func cancelReminder(id: String) async throws -> MutationCheckpointResponse {
        let encoded = Self.encodePathSegment(id)
        return try await request(
            path: "/v1/reminders/\(encoded)/cancel",
            method: "POST"
        )
    }

    func listTimeline(limit: Int = 30) async throws -> [TimelineEvent] {
        let res: TimelineListResponse = try await request(
            path: "/v1/timeline?limit=\(limit)",
            method: "GET"
        )
        return res.events ?? []
    }

    func undoCheckpoint(id: String) async throws {
        let encoded = Self.encodePathSegment(id)
        let _: EmptyJSONResponse = try await request(
            path: "/v1/timeline/\(encoded)/undo",
            method: "POST"
        )
    }

    func undo(checkpoint: String) async throws {
        try await undoCheckpoint(id: checkpoint)
    }

    func postRouteLog(_ payload: RouteLogPayload) async throws {
        let _: EmptyJSONResponse = try await request(
            path: "/v1/route-log",
            method: "POST",
            body: payload
        )
    }

    func getRouteLog() async throws -> RouteLogStats {
        try await request(path: "/v1/route-log", method: "GET")
    }

    // MARK: - Hearth-Parity Endpoints

    func weather(lat: Double, lon: Double) async throws -> WeatherResponse {
        let latStr = String(format: "%.4f", locale: Locale(identifier: "en_US_POSIX"), lat)
        let lonStr = String(format: "%.4f", locale: Locale(identifier: "en_US_POSIX"), lon)
        return try await request(
            path: "/v1/weather?lat=\(latStr)&lon=\(lonStr)",
            method: "GET"
        )
    }

    func inbox() async throws -> InboxResponse {
        try await request(path: "/v1/inbox", method: "GET")
    }

    func inboxMessage(id: String) async throws -> InboxMessageDetail {
        let encoded = Self.encodePathSegment(id)
        let detail: InboxMessageDetail = try await request(
            path: "/v1/inbox/\(encoded)",
            method: "GET"
        )
        if detail.id.isEmpty {
            return InboxMessageDetail(
                id: id,
                from: detail.from,
                subject: detail.subject,
                text: detail.text,
                timestamp: detail.timestamp
            )
        }
        return detail
    }

    func skills() async throws -> [HearthSkill] {
        let res: SkillsListResponse = try await request(path: "/v1/skills", method: "GET")
        return res.skills ?? []
    }

    func artifacts() async throws -> [HearthArtifact] {
        let res: ArtifactsListResponse = try await request(path: "/v1/artifacts", method: "GET")
        return res.artifacts ?? []
    }

    func createArtifact(
        title: String,
        kind: String = "note",
        content: String
    ) async throws -> CreatedArtifactResponse {
        let cleanTitle = String(title.trimmingCharacters(in: .whitespacesAndNewlines).prefix(200))
        let cleanKind = kind.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/artifacts",
            method: "POST",
            body: CreateArtifactRequest(
                title: cleanTitle.isEmpty ? "Saved note" : cleanTitle,
                kind: cleanKind.isEmpty ? "note" : cleanKind,
                content: content
            )
        )
    }

    func cachedToolsStatus() -> ToolsStatus? {
        lastToolsStatus
    }

    func toolsStatus(refresh: Bool = false) async throws -> ToolsStatus {
        if !refresh, let cached = lastToolsStatus {
            return cached
        }
        let status: ToolsStatus = try await request(path: "/v1/tools", method: "GET")
        lastToolsStatus = status
        return status
    }

    func webSearch(query: String, maxResults: Int = 5) async throws -> WebSearchResponse {
        let clamped = min(max(maxResults, 1), 8)
        let cleanQuery = query.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/tools/web_search",
            method: "POST",
            body: WebSearchRequest(query: cleanQuery, maxResults: clamped)
        )
    }

    /// Sends an email via `POST /v1/tools/send_email` with `confirmed = true`.
    /// Must ONLY be called when the user explicitly taps Send on an `EmailDraftCard`.
    func sendEmail(to: String, subject: String, text: String) async throws -> SendEmailResponse {
        try await request(
            path: "/v1/tools/send_email",
            method: "POST",
            body: SendEmailRequest(
                to: to.trimmingCharacters(in: .whitespacesAndNewlines),
                subject: subject.trimmingCharacters(in: .whitespacesAndNewlines),
                text: text.trimmingCharacters(in: .whitespacesAndNewlines),
                confirmed: true
            )
        )
    }

    // MARK: - Hearth Parity Extras (`docs/API-EXTRAS.md`)

    func listThreads() async throws -> [SpriteThread] {
        let res: ThreadsListResponse = try await request(path: "/v1/threads", method: "GET")
        return res.threads ?? []
    }

    func createThread(title: String? = nil) async throws -> SpriteThread {
        let cleanTitle = title?.trimmingCharacters(in: .whitespacesAndNewlines)
        let res: SingleThreadResponse = try await request(
            path: "/v1/threads",
            method: "POST",
            body: CreateThreadRequest(title: (cleanTitle?.isEmpty == false) ? cleanTitle : nil)
        )
        if let thread = res.thread {
            return thread
        }
        return SpriteThread(id: UUID().uuidString, title: cleanTitle ?? "New chat")
    }

    func updateThread(
        id: String,
        title: String? = nil,
        summary: String? = nil,
        pinned: Bool? = nil
    ) async throws -> SpriteThread {
        let encoded = Self.encodePathSegment(id)
        let cleanTitle = title?.trimmingCharacters(in: .whitespacesAndNewlines)
        let res: SingleThreadResponse = try await request(
            path: "/v1/threads/\(encoded)",
            method: "PUT",
            body: UpdateThreadRequest(
                title: (cleanTitle?.isEmpty == false) ? cleanTitle : nil,
                summary: summary,
                pinned: pinned
            )
        )
        if let thread = res.thread {
            return thread
        }
        return SpriteThread(
            id: id,
            title: cleanTitle ?? "Chat",
            summary: summary ?? "",
            pinned: pinned ?? false
        )
    }

    func deleteThread(id: String) async throws -> DeleteThreadResponse {
        let encoded = Self.encodePathSegment(id)
        return try await request(
            path: "/v1/threads/\(encoded)",
            method: "DELETE"
        )
    }

    func listThreadMessages(threadID: String, limit: Int = 200) async throws -> ThreadMessagesResponse {
        let encoded = Self.encodePathSegment(threadID)
        let clampedLimit = min(max(limit, 1), 500)
        return try await request(
            path: "/v1/threads/\(encoded)/messages?limit=\(clampedLimit)",
            method: "GET"
        )
    }

    @discardableResult
    func addThreadMessage(
        threadID: String,
        role: String,
        content: String,
        meta: SpriteThreadMessageMeta? = nil
    ) async throws -> SpriteThreadMessage {
        let encoded = Self.encodePathSegment(threadID)
        let res: SingleThreadMessageResponse = try await request(
            path: "/v1/threads/\(encoded)/messages",
            method: "POST",
            body: AddThreadMessageRequest(role: role, content: content, meta: meta)
        )
        return res.message ?? SpriteThreadMessage(role: role, content: content, meta: meta)
    }

    func searchThreads(query: String, limit: Int = 30) async throws -> [ThreadSearchResult] {
        let cleanQuery = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanQuery.isEmpty else { return [] }
        let clampedLimit = min(max(limit, 1), 100)
        let encodedQ = Self.encodeQueryValue(cleanQuery)
        let res: ThreadSearchResponse = try await request(
            path: "/v1/threads/search?q=\(encodedQ)&limit=\(clampedLimit)",
            method: "GET"
        )
        return res.results ?? []
    }

    @discardableResult
    func createSkill(
        title: String,
        description: String = "",
        prompt: String
    ) async throws -> SavedSkillResponse {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDesc = description.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPrompt = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/skills",
            method: "POST",
            body: UpsertSkillRequest(
                title: cleanTitle,
                name: cleanTitle,
                description: cleanDesc,
                prompt: cleanPrompt,
                markdown: cleanPrompt
            )
        )
    }

    @discardableResult
    func updateSkill(
        id: String,
        title: String,
        description: String = "",
        prompt: String
    ) async throws -> SavedSkillResponse {
        let encoded = Self.encodePathSegment(id)
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDesc = description.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPrompt = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/skills/\(encoded)",
            method: "PUT",
            body: UpsertSkillRequest(
                title: cleanTitle,
                name: cleanTitle,
                description: cleanDesc,
                prompt: cleanPrompt,
                markdown: cleanPrompt
            )
        )
    }

    @discardableResult
    func deleteSkill(id: String) async throws -> MutationCheckpointResponse {
        let encoded = Self.encodePathSegment(id)
        return try await request(
            path: "/v1/skills/\(encoded)",
            method: "DELETE"
        )
    }

    func listGoals() async throws -> [HearthGoal] {
        let res: GoalsListResponse = try await request(path: "/v1/goals", method: "GET")
        return res.goals ?? []
    }

    @discardableResult
    func createGoal(
        title: String,
        targetDate: String? = nil,
        progress: Int = 0,
        notes: String = ""
    ) async throws -> SavedGoalResponse {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanTarget = targetDate?.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanNotes = notes.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/goals",
            method: "POST",
            body: UpsertGoalRequest(
                title: cleanTitle,
                targetDate: (cleanTarget?.isEmpty == false) ? cleanTarget : nil,
                progress: min(max(progress, 0), 100),
                notes: cleanNotes,
                done: nil
            )
        )
    }

    @discardableResult
    func updateGoal(
        id: String,
        title: String? = nil,
        targetDate: String? = nil,
        progress: Int? = nil,
        notes: String? = nil,
        done: Bool? = nil
    ) async throws -> SavedGoalResponse {
        let encoded = Self.encodePathSegment(id)
        let cleanTitle = title?.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanTarget = targetDate?.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/goals/\(encoded)",
            method: "PUT",
            body: UpsertGoalRequest(
                title: (cleanTitle?.isEmpty == false) ? cleanTitle : nil,
                targetDate: (cleanTarget?.isEmpty == false) ? cleanTarget : nil,
                progress: progress.map { min(max($0, 0), 100) },
                notes: notes,
                done: done
            )
        )
    }

    @discardableResult
    func deleteGoal(id: String) async throws -> MutationCheckpointResponse {
        let encoded = Self.encodePathSegment(id)
        return try await request(
            path: "/v1/goals/\(encoded)",
            method: "DELETE"
        )
    }

    func feed(topics: [String]) async throws -> [FeedSection] {
        let normalizedTopics = Array(
            topics
                .map { String($0.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120)) }
                .filter { !$0.isEmpty }
                .prefix(4)
        )
        guard !normalizedTopics.isEmpty else { return [] }
        let res: FeedResponse = try await request(
            path: "/v1/feed",
            method: "POST",
            body: FeedRequest(topics: normalizedTopics)
        )
        return res.sections ?? []
    }

    /// Sends a reply to an Inbox message via `POST /v1/inbox/{message_id}/reply`.
    /// Only an explicit user tap on Send may pass `confirmed: true`.
    func replyInboxMessage(id: String, text: String, confirmed: Bool) async throws -> InboxReplyResponse {
        let encoded = Self.encodePathSegment(id)
        let cleanText = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return try await request(
            path: "/v1/inbox/\(encoded)/reply",
            method: "POST",
            body: InboxReplyRequest(text: cleanText, confirmed: confirmed)
        )
    }

    // MARK: - HTTP Plumbing

    private func request<Response: Decodable>(
        path: String,
        method: String,
        authenticated: Bool = true,
        extraHeaders: [String: String] = [:]
    ) async throws -> Response {
        let fallbackBody: Data? = (method == "POST" || method == "PUT") ? Data("{}".utf8) : nil
        return try await performRequest(
            path: path,
            method: method,
            bodyData: fallbackBody,
            authenticated: authenticated,
            extraHeaders: extraHeaders
        )
    }

    private func request<Body: Encodable, Response: Decodable>(
        path: String,
        method: String,
        body: Body,
        authenticated: Bool = true,
        extraHeaders: [String: String] = [:]
    ) async throws -> Response {
        let bodyData = try JSONEncoder().encode(body)
        return try await performRequest(
            path: path,
            method: method,
            bodyData: bodyData,
            authenticated: authenticated,
            extraHeaders: extraHeaders
        )
    }

    private func performRequest<Response: Decodable>(
        path: String,
        method: String,
        bodyData: Data?,
        authenticated: Bool,
        extraHeaders: [String: String],
        isRetry: Bool = false
    ) async throws -> Response {
        if authenticated && credentials == nil {
            try await registerDevice()
        }

        guard let url = URL(string: "\(baseURLString)\(path)") else {
            throw SpriteClientError.invalidURL("\(baseURLString)\(path)")
        }

        var urlRequest = URLRequest(url: url)
        urlRequest.httpMethod = method
        urlRequest.timeoutInterval = 15
        urlRequest.setValue("application/json", forHTTPHeaderField: "Accept")
        urlRequest.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if authenticated, let token = credentials?.token {
            urlRequest.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let appCheckToken = await appCheckTokenProvider(), !appCheckToken.isEmpty {
            urlRequest.setValue(appCheckToken, forHTTPHeaderField: "X-Firebase-AppCheck")
        }
        for (header, value) in extraHeaders where !value.isEmpty {
            urlRequest.setValue(value, forHTTPHeaderField: header)
        }
        urlRequest.httpBody = bodyData

        let (data, response) = try await session.data(for: urlRequest)
        guard let http = response as? HTTPURLResponse else {
            throw SpriteClientError.httpError(statusCode: -1, message: "Non-HTTP response")
        }

        if http.statusCode == 401 && authenticated && !isRetry {
            // Clear revoked/expired token, re-register once, and retry.
            credentials = nil
            Self.clearStoredCredentials()
            try await registerDevice()
            return try await performRequest(
                path: path,
                method: method,
                bodyData: bodyData,
                authenticated: authenticated,
                extraHeaders: extraHeaders,
                isRetry: true
            )
        }

        guard (200..<300).contains(http.statusCode) else {
            let detail = Self.extractErrorMessage(from: data, statusCode: http.statusCode)
            throw SpriteClientError.httpError(statusCode: http.statusCode, message: detail)
        }

        let payloadData = data.isEmpty ? Data("{}".utf8) : data
        return try JSONDecoder().decode(Response.self, from: payloadData)
    }

    private static func encodePathSegment(_ raw: String) -> String {
        var allowed = CharacterSet.urlPathAllowed
        allowed.remove(charactersIn: "/")
        return raw.addingPercentEncoding(withAllowedCharacters: allowed) ?? raw
    }

    private static func encodeQueryValue(_ raw: String) -> String {
        var allowed = CharacterSet.urlQueryAllowed
        allowed.remove(charactersIn: "&+=?#/ ")
        return raw.addingPercentEncoding(withAllowedCharacters: allowed) ?? raw
    }

    private static func extractErrorMessage(from data: Data, statusCode: Int) -> String {
        if let envelope = try? JSONDecoder().decode(ErrorEnvelope.self, from: data),
           let err = envelope.error?.trimmingCharacters(in: .whitespacesAndNewlines),
           !err.isEmpty
        {
            return err
        }
        if let raw = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !raw.isEmpty
        {
            return raw
        }
        return HTTPURLResponse.localizedString(forStatusCode: statusCode)
    }

    private static func loadStoredCredentials() -> DeviceCredentials? {
        guard let data = UserDefaults.standard.data(forKey: credentialsDefaultsKey) else {
            return nil
        }
        return try? JSONDecoder().decode(DeviceCredentials.self, from: data)
    }

    private static func saveStoredCredentials(_ creds: DeviceCredentials) {
        if let data = try? JSONEncoder().encode(creds) {
            UserDefaults.standard.set(data, forKey: credentialsDefaultsKey)
        }
    }

    private static func clearStoredCredentials() {
        UserDefaults.standard.removeObject(forKey: credentialsDefaultsKey)
    }
}
