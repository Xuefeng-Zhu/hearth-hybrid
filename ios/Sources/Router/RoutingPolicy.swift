import Foundation

/// Execution route selected by the shared routing policy (`shared/routing-policy.json`).
public enum Route: String, Codable, Sendable, Equatable {
    case local
    case hybrid
    case cloud
    case redactThenCloud = "redact_then_cloud"
}

/// Complexity level produced by the on-device classifier or regex fallback.
public enum Complexity: String, Codable, Sendable, Equatable {
    case low
    case high
}

/// Output of the privacy/complexity classifier.
public struct ClassifierResult: Codable, Sendable, Equatable {
    public let sensitive: Bool
    public let complexity: Complexity
    public let needsWorldKnowledge: Bool

    enum CodingKeys: String, CodingKey {
        case sensitive
        case complexity
        case needsWorldKnowledge = "needs_world_knowledge"
    }

    public init(sensitive: Bool, complexity: Complexity, needsWorldKnowledge: Bool) {
        self.sensitive = sensitive
        self.complexity = complexity
        self.needsWorldKnowledge = needsWorldKnowledge
    }
}

/// Input evaluated by `SmartRouter.route(_:policy:)`.
public struct RoutingRequest: Codable, Sendable, Equatable {
    public let online: Bool
    public let keepOnDevice: Bool
    public let onDeviceAvailable: Bool
    public let classifier: ClassifierResult

    enum CodingKeys: String, CodingKey {
        case online
        case keepOnDevice
        case onDeviceAvailable
        case classifier
    }

    public init(
        online: Bool,
        keepOnDevice: Bool,
        onDeviceAvailable: Bool = true,
        classifier: ClassifierResult
    ) {
        self.online = online
        self.keepOnDevice = keepOnDevice
        self.onDeviceAvailable = onDeviceAvailable
        self.classifier = classifier
    }

    public init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.online = try container.decode(Bool.self, forKey: .online)
        self.keepOnDevice = try container.decode(Bool.self, forKey: .keepOnDevice)
        self.onDeviceAvailable = try container.decodeIfPresent(Bool.self, forKey: .onDeviceAvailable) ?? true
        self.classifier = try container.decode(ClassifierResult.self, forKey: .classifier)
    }
}

/// Output of evaluating a `RoutingRequest` against `RoutingPolicy`.
public struct RouteDecision: Codable, Sendable, Equatable {
    public let route: Route
    public let badge: String
    public let ruleID: String
    public let reason: String

    enum CodingKeys: String, CodingKey {
        case route
        case badge
        case ruleID = "rule_id"
        case reason
    }

    public init(route: Route, badge: String, ruleID: String, reason: String) {
        self.route = route
        self.badge = badge
        self.ruleID = ruleID
        self.reason = reason
    }
}

/// A scalar value matched in a routing rule's `when` dictionary.
public enum ConditionValue: Codable, Sendable, Equatable {
    case bool(Bool)
    case string(String)

    public init(from decoder: any Decoder) throws {
        let container = try decoder.singleValueContainer()
        if let boolValue = try? container.decode(Bool.self) {
            self = .bool(boolValue)
            return
        }
        if let stringValue = try? container.decode(String.self) {
            self = .string(stringValue)
            return
        }
        throw DecodingError.typeMismatch(
            ConditionValue.self,
            DecodingError.Context(
                codingPath: decoder.codingPath,
                debugDescription: "Expected Bool or String condition value"
            )
        )
    }

    public func encode(to encoder: any Encoder) throws {
        var container = encoder.singleValueContainer()
        switch self {
        case .bool(let value):
            try container.encode(value)
        case .string(let value):
            try container.encode(value)
        }
    }
}

/// One ordered rule in `shared/routing-policy.json`.
public struct RoutingRule: Codable, Sendable, Equatable {
    public let id: String
    public let description: String
    public let when: [String: ConditionValue]
    public let route: Route
    public let badge: String
    public let reason: String

    public init(
        id: String,
        description: String,
        when: [String: ConditionValue],
        route: Route,
        badge: String,
        reason: String
    ) {
        self.id = id
        self.description = description
        self.when = when
        self.route = route
        self.badge = badge
        self.reason = reason
    }
}

/// Metadata for a route entry in `shared/routing-policy.json`.
public struct RouteDefinition: Codable, Sendable, Equatable {
    public let inferenceMode: String
    public let defaultBadge: String

    enum CodingKeys: String, CodingKey {
        case inferenceMode = "inference_mode"
        case defaultBadge = "default_badge"
    }

    public init(inferenceMode: String, defaultBadge: String) {
        self.inferenceMode = inferenceMode
        self.defaultBadge = defaultBadge
    }
}

/// Shared smart-routing policy mirroring `shared/routing-policy.json`.
public struct RoutingPolicy: Codable, Sendable, Equatable {
    public let version: String
    public let description: String?
    public let routes: [String: RouteDefinition]
    public let badges: [String: String]
    public let rules: [RoutingRule]

    public init(
        version: String,
        description: String? = nil,
        routes: [String: RouteDefinition],
        badges: [String: String],
        rules: [RoutingRule]
    ) {
        self.version = version
        self.description = description
        self.routes = routes
        self.badges = badges
        self.rules = rules
    }

    /// Built-in default policy matching `shared/routing-policy.json` v1.0.0.
    public static let `default` = RoutingPolicy(
        version: "1.0.0",
        description: "Shared smart-routing policy for Hearth Hybrid (Web, Android, iOS). Evaluate rules top-to-bottom; first match wins.",
        routes: [
            "local": RouteDefinition(inferenceMode: "ONLY_ON_DEVICE", defaultBadge: "On device"),
            "hybrid": RouteDefinition(inferenceMode: "PREFER_ON_DEVICE", defaultBadge: "On device"),
            "cloud": RouteDefinition(inferenceMode: "PREFER_IN_CLOUD", defaultBadge: "Cloud"),
            "redact_then_cloud": RouteDefinition(
                inferenceMode: "LOCAL_REDACT_THEN_CLOUD",
                defaultBadge: "Redacted → Cloud"
            ),
        ],
        badges: [
            "on_device": "On device",
            "cloud": "Cloud",
            "redacted_cloud": "Redacted → Cloud",
            "offline_fallback": "Offline fallback",
        ],
        rules: [
            RoutingRule(
                id: "user_keep_on_device",
                description: "User toggled 'Keep on device' override; always stay on device.",
                when: ["keepOnDevice": .bool(true)],
                route: .local,
                badge: "On device",
                reason: "You selected Keep on device."
            ),
            RoutingRule(
                id: "offline_fallback",
                description: "Device is offline; run locally without network.",
                when: ["online": .bool(false)],
                route: .local,
                badge: "Offline fallback",
                reason: "Device is offline; running on device."
            ),
            RoutingRule(
                id: "ondevice_unavailable_sensitive",
                description: "No on-device model on this device; private request is redacted on device (regex) before falling back to cloud.",
                when: [
                    "onDeviceAvailable": .bool(false),
                    "classifier.sensitive": .bool(true),
                ],
                route: .redactThenCloud,
                badge: "Redacted → Cloud",
                reason: "No on-device model here; private details redacted before cloud."
            ),
            RoutingRule(
                id: "ondevice_unavailable_cloud",
                description: "No on-device model on this device; fall back to cloud by default.",
                when: ["onDeviceAvailable": .bool(false)],
                route: .cloud,
                badge: "Cloud",
                reason: "No on-device model on this device; using cloud."
            ),
            RoutingRule(
                id: "sensitive_low_local",
                description: "Private or sensitive request with low complexity stays strictly on device.",
                when: [
                    "classifier.sensitive": .bool(true),
                    "classifier.complexity": .string("low"),
                ],
                route: .local,
                badge: "On device",
                reason: "Contains private details and can be handled on device."
            ),
            RoutingRule(
                id: "sensitive_high_redact_cloud",
                description: "Private or sensitive request with high complexity is redacted on device before calling cloud, then placeholders are restored locally.",
                when: [
                    "classifier.sensitive": .bool(true),
                    "classifier.complexity": .string("high"),
                ],
                route: .redactThenCloud,
                badge: "Redacted → Cloud",
                reason: "Complex private request: redacted on device before cloud inference."
            ),
            RoutingRule(
                id: "low_complexity_hybrid",
                description: "Non-sensitive, low-complexity request that does not need fresh world knowledge prefers on-device via hybrid mode.",
                when: [
                    "classifier.complexity": .string("low"),
                    "classifier.needs_world_knowledge": .bool(false),
                ],
                route: .hybrid,
                badge: "On device",
                reason: "Simple non-private request; prefers on-device model."
            ),
            RoutingRule(
                id: "default_cloud",
                description: "All other non-sensitive requests (high complexity or needing world knowledge) run in cloud.",
                when: [:],
                route: .cloud,
                badge: "Cloud",
                reason: "Complex or world-knowledge request; running in cloud."
            ),
        ]
    )

    /// Decode a policy from JSON data (such as `shared/routing-policy.json`).
    public static func load(from data: Data) throws -> RoutingPolicy {
        try JSONDecoder().decode(RoutingPolicy.self, from: data)
    }
}

public enum RouterError: Error, LocalizedError, Sendable {
    case noMatchingRule

    public var errorDescription: String? {
        switch self {
        case .noMatchingRule:
            return "Routing policy has no matching default rule"
        }
    }
}

/// Pure-Swift smart router mirroring `shared/reference_router.py` and `web/src/router.js`.
public enum SmartRouter {
    /// Evaluate a routing request against the shared policy (first match wins).
    public static func route(
        _ request: RoutingRequest,
        policy: RoutingPolicy = .default
    ) throws -> RouteDecision {
        for rule in policy.rules {
            let matched = rule.when.allSatisfy { key, expected in
                lookup(request: request, dottedKey: key) == expected
            }
            if matched {
                return RouteDecision(
                    route: rule.route,
                    badge: rule.badge,
                    ruleID: rule.id,
                    reason: rule.reason
                )
            }
        }
        throw RouterError.noMatchingRule
    }

    private static func lookup(request: RoutingRequest, dottedKey: String) -> ConditionValue? {
        switch dottedKey {
        case "online":
            return .bool(request.online)
        case "keepOnDevice":
            return .bool(request.keepOnDevice)
        case "onDeviceAvailable":
            return .bool(request.onDeviceAvailable)
        case "classifier.sensitive":
            return .bool(request.classifier.sensitive)
        case "classifier.complexity":
            return .string(request.classifier.complexity.rawValue)
        case "classifier.needs_world_knowledge":
            return .bool(request.classifier.needsWorldKnowledge)
        default:
            return nil
        }
    }
}
