import Foundation

// MARK: - Sprite API DTOs (`shared/api.openapi.yaml`)

struct DeviceCredentials: Codable, Sendable {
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
}

struct SyncedMemoryNote: Codable, Sendable, Identifiable, Equatable {
    var id: String { key }
    let key: String
    let value: String
    let tags: [String]
    let updatedAt: String

    enum CodingKeys: String, CodingKey {
        case key
        case value
        case tags
        case updatedAt = "updated_at"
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

    enum CodingKeys: String, CodingKey {
        case id
        case deviceID = "device_id"
        case title
        case body
        case dueAt = "due_at"
        case status
        case createdAt = "created_at"
        case sentAt = "sent_at"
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
}

enum SpriteClientError: Error, LocalizedError, Sendable {
    case invalidURL(String)
    case privateNoteRejected
    case httpError(statusCode: Int, message: String)

    var errorDescription: String? {
        switch self {
        case .invalidURL(let url):
            return "Invalid Sprite URL: \(url)"
        case .privateNoteRejected:
            return "Private memory notes must never be sent to the Sprite backend."
        case .httpError(let code, let message):
            return "Sprite error (\(code)): \(message)"
        }
    }
}

// MARK: - Wrapper responses

private struct HealthResponse: Decodable { let status: String }
private struct MemoryListResponse: Decodable { let notes: [SyncedMemoryNote] }
private struct ReminderListResponse: Decodable { let reminders: [SpriteReminder] }
private struct TimelineListResponse: Decodable { let events: [TimelineEvent] }
private struct EmptyJSONResponse: Decodable {}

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
    let isPrivate: Bool

    enum CodingKeys: String, CodingKey {
        case key
        case value
        case tags
        case isPrivate = "private"
    }
}

private struct CreateReminderRequest: Encodable {
    let title: String
    let body: String
    let dueAt: String

    enum CodingKeys: String, CodingKey {
        case title
        case body
        case dueAt = "due_at"
    }
}

// MARK: - Sprite HTTP Client

/// URLSession client for the shared Hearth Sprite backend (`shared/api.openapi.yaml`).
/// Base URL is read from Info.plist key `SPRITE_URL` (default `http://localhost:8080`).
actor SpriteClient {
    private static let credentialsDefaultsKey = "hearth_hybrid_sprite_device_v1"

    let baseURLString: String
    private let session: URLSession
    private let appCheckTokenProvider: @Sendable () async -> String?
    private var credentials: DeviceCredentials?

    init(
        baseURL: String? = nil,
        session: URLSession = .shared,
        appCheckTokenProvider: @escaping @Sendable () async -> String? = { nil }
    ) {
        let configured = baseURL
            ?? (Bundle.main.object(forInfoDictionaryKey: "SPRITE_URL") as? String)
            ?? "http://localhost:8080"
        let trimmed = configured.trimmingCharacters(in: .whitespacesAndNewlines)
        self.baseURLString = trimmed.hasSuffix("/") ? String(trimmed.dropLast()) : trimmed
        self.session = session
        self.appCheckTokenProvider = appCheckTokenProvider
        self.credentials = Self.loadStoredCredentials()
    }

    // MARK: - Endpoints

    func healthz() async throws {
        let _: HealthResponse = try await request(
            path: "/healthz",
            method: "GET",
            authenticated: false
        )
    }

    @discardableResult
    func registerDevice(label: String = "iOS Hearth", pushToken: String? = nil) async throws -> DeviceCredentials {
        let creds: DeviceCredentials = try await request(
            path: "/v1/devices",
            method: "POST",
            body: RegisterDeviceRequest(platform: "ios", label: label, pushToken: pushToken),
            authenticated: false
        )
        credentials = creds
        Self.saveStoredCredentials(creds)
        return creds
    }

    func listMemory() async throws -> [SyncedMemoryNote] {
        let res: MemoryListResponse = try await request(path: "/v1/memory", method: "GET")
        return res.notes
    }

    func putMemory(key: String, value: String, tags: [String], isPrivate: Bool) async throws {
        if isPrivate {
            throw SpriteClientError.privateNoteRejected
        }
        let _: EmptyJSONResponse = try await request(
            path: "/v1/memory",
            method: "PUT",
            body: PutMemoryRequest(key: key, value: value, tags: tags, isPrivate: false)
        )
    }

    func listReminders(status: String? = nil) async throws -> [SpriteReminder] {
        let path = status.map { "/v1/reminders?status=\($0)" } ?? "/v1/reminders"
        let res: ReminderListResponse = try await request(path: path, method: "GET")
        return res.reminders
    }

    func createReminder(title: String, body: String, dueAt: Date) async throws {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        let dueISO = formatter.string(from: dueAt)

        let _: EmptyJSONResponse = try await request(
            path: "/v1/reminders",
            method: "POST",
            body: CreateReminderRequest(title: title, body: body, dueAt: dueISO)
        )
    }

    func listTimeline(limit: Int = 30) async throws -> [TimelineEvent] {
        let res: TimelineListResponse = try await request(
            path: "/v1/timeline?limit=\(limit)",
            method: "GET"
        )
        return res.events
    }

    func undoCheckpoint(id: String) async throws {
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? id
        let _: EmptyJSONResponse = try await request(
            path: "/v1/timeline/\(encoded)/undo",
            method: "POST"
        )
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

    // MARK: - HTTP Plumbing

    private func request<Response: Decodable>(
        path: String,
        method: String,
        authenticated: Bool = true
    ) async throws -> Response {
        try await performRequest(path: path, method: method, bodyData: nil, authenticated: authenticated)
    }

    private func request<Body: Encodable, Response: Decodable>(
        path: String,
        method: String,
        body: Body,
        authenticated: Bool = true
    ) async throws -> Response {
        let bodyData = try JSONEncoder().encode(body)
        return try await performRequest(path: path, method: method, bodyData: bodyData, authenticated: authenticated)
    }

    private func performRequest<Response: Decodable>(
        path: String,
        method: String,
        bodyData: Data?,
        authenticated: Bool,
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
        urlRequest.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if authenticated, let token = credentials?.token {
            urlRequest.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let appCheckToken = await appCheckTokenProvider() {
            urlRequest.setValue(appCheckToken, forHTTPHeaderField: "X-Firebase-AppCheck")
        }
        urlRequest.httpBody = bodyData

        let (data, response) = try await session.data(for: urlRequest)
        guard let http = response as? HTTPURLResponse else {
            throw SpriteClientError.httpError(statusCode: -1, message: "Non-HTTP response")
        }

        if http.statusCode == 401 && authenticated && !isRetry {
            // Re-register once if the Sprite server was restarted/reset.
            credentials = nil
            try await registerDevice()
            return try await performRequest(
                path: path,
                method: method,
                bodyData: bodyData,
                authenticated: authenticated,
                isRetry: true
            )
        }

        guard (200..<300).contains(http.statusCode) else {
            let message = String(data: data, encoding: .utf8) ?? HTTPURLResponse.localizedString(forStatusCode: http.statusCode)
            throw SpriteClientError.httpError(statusCode: http.statusCode, message: message)
        }

        return try JSONDecoder().decode(Response.self, from: data)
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
}
