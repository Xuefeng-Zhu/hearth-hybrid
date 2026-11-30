import Foundation
import Redaction
import Router

/// Output of `HearthHelpers.buildRedactedEmailPrompt(...)`.
public struct RedactedEmailPrompt: Sendable, Equatable {
    public let prompt: String
    public let mapping: [String: String]

    public init(prompt: String, mapping: [String: String]) {
        self.prompt = prompt
        self.mapping = mapping
    }
}

/// Resolved city returned by Open-Meteo geocoding (`HearthHelpers.parseGeocodeResponse`).
public struct GeocodedCity: Codable, Sendable, Equatable {
    public let name: String
    public let admin1: String
    public let country: String
    public let label: String
    public let lat: Double
    public let lon: Double

    public init(
        name: String,
        admin1: String = "",
        country: String = "",
        label: String,
        lat: Double,
        lon: Double
    ) {
        self.name = name
        self.admin1 = admin1
        self.country = country
        self.label = label
        self.lat = lat
        self.lon = lon
    }
}

private struct OpenMeteoGeocodeResponse: Codable, Sendable {
    let results: [OpenMeteoGeocodeItem]?
}

private struct OpenMeteoGeocodeItem: Codable, Sendable {
    let name: String?
    let latitude: Double?
    let longitude: Double?
    let admin1: String?
    let country: String?
}

/// Pure, Foundation-only helpers shared across Hearth Hybrid iOS UI and unit tests,
/// mirroring `web/src/hearth-helpers.js` and Android's `HearthHelpers.kt`.
public enum HearthHelpers {
    public static let defaultWeatherLat: Double = 47.68
    public static let defaultWeatherLon: Double = -122.15
    public static let defaultWeatherLabel: String = "Redmond, WA"

    private static let wmoTextByCode: [Int: String] = [
        0: "Clear sky",
        1: "Mostly clear",
        2: "Partly cloudy",
        3: "Overcast",
        45: "Foggy",
        48: "Depositing rime fog",
        51: "Light drizzle",
        53: "Drizzle",
        55: "Dense drizzle",
        56: "Light freezing drizzle",
        57: "Freezing drizzle",
        61: "Light rain",
        63: "Rain",
        65: "Heavy rain",
        66: "Light freezing rain",
        67: "Freezing rain",
        71: "Light snow",
        73: "Snow",
        75: "Heavy snow",
        77: "Snow grains",
        80: "Light rain showers",
        81: "Rain showers",
        82: "Heavy rain showers",
        85: "Light snow showers",
        86: "Snow showers",
        95: "Thunderstorm",
        96: "Thunderstorm with hail",
        99: "Heavy thunderstorm with hail",
    ]

    private static let repeatLabels: [String: String] = [
        "none": "",
        "daily": "Daily",
        "weekdays": "Weekdays",
        "weekly": "Weekly",
        "monthly": "Monthly",
    ]

    private static let disallowedSaveRules: Set<String> = [
        "user_keep_on_device",
        "offline_fallback",
        "sensitive_low_local",
        "sensitive_high_redact_cloud",
    ]

    public static func wmoCodeToText(_ code: Int?) -> String {
        guard let code else { return "Unknown" }
        if let known = wmoTextByCode[code] {
            return known
        }
        switch code {
        case 51...67: return "Rain"
        case 71...77: return "Snow"
        case 80...82: return "Rain showers"
        case 85...86: return "Snow showers"
        case 95...99: return "Thunderstorm"
        default: return "Unknown"
        }
    }

    public static func wmoCodeToIconName(_ code: Int?) -> String {
        guard let code else { return "cloud" }
        if code == 0 || code == 1 { return "sun" }
        if code >= 95 { return "zap" }
        if (71...77).contains(code) || code == 85 || code == 86 { return "snowflake" }
        if (51...67).contains(code) || (80...82).contains(code) { return "cloud-rain" }
        return "cloud"
    }

    public static func wmoCodeToSymbolName(_ code: Int?) -> String {
        switch wmoCodeToIconName(code) {
        case "sun": return "sun.max"
        case "zap": return "cloud.bolt.rain"
        case "snowflake": return "snowflake"
        case "cloud-rain": return "cloud.rain"
        default: return "cloud"
        }
    }

    public static func formatRepeatLabel(_ repeatRule: String?) -> String {
        guard let repeatRule else { return "" }
        let key = repeatRule.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if key.isEmpty || key == "none" { return "" }
        if let mapped = repeatLabels[key] {
            return mapped
        }
        guard let first = key.first else { return "" }
        return String(first).uppercased() + key.dropFirst()
    }

    public static func inferArtifactKind(_ content: String?) -> String {
        let normalized = (content ?? "")
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
        guard let regex = try? NSRegularExpression(
            pattern: #"^[ \t]*(?:[*-]|\d+[.)])\s+\S"#,
            options: [.anchorsMatchLines]
        ) else {
            return "note"
        }
        let range = NSRange(normalized.startIndex..<normalized.endIndex, in: normalized)
        return regex.firstMatch(in: normalized, range: range) != nil ? "plan" : "note"
    }

    public static func inferArtifactTitle(_ content: String?) -> String {
        let normalized = (content ?? "")
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
        let lines = normalized.split(separator: "\n", omittingEmptySubsequences: false)
        for raw in lines {
            var cleaned = String(raw)
            cleaned = replacingRegex(#"^\s*#{1,6}\s+"#, in: cleaned, with: "")
            cleaned = replacingRegex(#"^\s*(?:[*-]|\d+[.)])\s+"#, in: cleaned, with: "")
            cleaned = replacingRegex(#"\*\*\*(.+?)\*\*\*"#, in: cleaned, with: "$1")
            cleaned = replacingRegex(#"\*\*(.+?)\*\*"#, in: cleaned, with: "$1")
            cleaned = replacingRegex(#"(?<!\*)\*([^*\n]+)\*(?!\*)"#, in: cleaned, with: "$1")
            cleaned = replacingRegex(#"`([^`\n]+)`"#, in: cleaned, with: "$1")
            cleaned = cleaned.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleaned.isEmpty {
                return String(cleaned.prefix(200))
            }
        }
        return "Saved note"
    }

    /// Enforce the never-save-private rule:
    /// Only non-private `cloud` and `hybrid` replies may be saved to Sprite artifacts.
    /// Replies from `local`, `redact_then_cloud`, `offline_fallback`, `redacted_cloud`,
    /// keep-on-device, or sensitive prompts must never be saved.
    public static func canSaveReply(routeWire: String?) -> Bool {
        guard let routeWire else { return false }
        switch routeWire.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "cloud", "hybrid":
            return true
        default:
            return false
        }
    }

    public static func canSaveReply(
        route: Route?,
        actualSideWire: String? = nil,
        sensitive: Bool = false,
        keepOnDevice: Bool = false,
        ruleID: String? = nil,
        text: String = "ok"
    ) -> Bool {
        guard let route else { return false }
        guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return false }
        if sensitive || keepOnDevice { return false }
        guard route == .cloud || route == .hybrid else { return false }
        let side = actualSideWire?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        if side == "offline_fallback" || side == "redacted_cloud" {
            return false
        }
        let rule = ruleID?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        if disallowedSaveRules.contains(rule) {
            return false
        }
        return true
    }

    /// Strictly allow `https://` URLs with a non-empty host before rendering a clickable web search link.
    public static func isSafeHttpsURL(_ rawURL: String?) -> Bool {
        guard let trimmed = rawURL?.trimmingCharacters(in: .whitespacesAndNewlines),
              !trimmed.isEmpty,
              let components = URLComponents(string: trimmed),
              components.scheme?.lowercased() == "https",
              let host = components.host,
              !host.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        else {
            return false
        }
        return true
    }

    public static func extractHostLabel(_ rawURL: String?) -> String {
        guard let trimmed = rawURL?.trimmingCharacters(in: .whitespacesAndNewlines),
              !trimmed.isEmpty,
              let components = URLComponents(string: trimmed),
              let host = components.host
        else {
            return ""
        }
        if host.lowercased().hasPrefix("www.") {
            return String(host.dropFirst(4))
        }
        return host
    }

    /// Build a redacted summary prompt for an inbox email so email PII is treated as sensitive
    /// and redacted on device before any cloud model call.
    public static func buildRedactedEmailPrompt(
        from: String?,
        subject: String?,
        bodyOrPreview: String?
    ) -> RedactedEmailPrompt {
        let trimmedFrom = from?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let trimmedSubject = subject?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let trimmedBody = String((bodyOrPreview ?? "").trimmingCharacters(in: .whitespacesAndNewlines).prefix(1600))

        var sections: [String] = []
        if !trimmedFrom.isEmpty {
            sections.append("From: \(trimmedFrom)")
        }
        sections.append(trimmedSubject.isEmpty ? "Subject: (No subject)" : "Subject: \(trimmedSubject)")
        if !trimmedBody.isEmpty {
            sections.append("\n\(trimmedBody)")
        }

        let combined = sections.joined(separator: "\n")
        let redaction = Redactor.redact(combined)
        let prompt = "Summarize and plan any next steps for this private email:\n\(redaction.redacted)"
        return RedactedEmailPrompt(prompt: prompt, mapping: redaction.mapping)
    }

    public static func formatSenderName(_ rawFrom: String) -> String {
        let beforeAngle = rawFrom.split(separator: "<", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? rawFrom
        let cleaned = beforeAngle
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .trimmingCharacters(in: CharacterSet(charactersIn: "\""))
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleaned.isEmpty {
            return cleaned
        }
        let fallback = rawFrom.trimmingCharacters(in: .whitespacesAndNewlines)
        return fallback.isEmpty ? "Mail" : fallback
    }

    public static func formatRelativeTime(_ isoString: String?, now: Date = Date()) -> String {
        guard let raw = isoString?.trimmingCharacters(in: .whitespacesAndNewlines),
              !raw.isEmpty
        else {
            return ""
        }

        guard let date = parseISODate(raw) else {
            return String(raw.prefix(16))
        }

        let diffSec = Int((now.timeIntervalSince(date)).rounded())
        if diffSec < 45 { return "Just now" }
        let diffMin = Int((Double(diffSec) / 60.0).rounded())
        if diffMin < 60 { return "\(diffMin)m ago" }
        let diffHr = Int((Double(diffMin) / 60.0).rounded())
        if diffHr < 24 { return "\(diffHr)h ago" }
        let diffDays = Int((Double(diffHr) / 24.0).rounded())
        if diffDays == 1 { return "Yesterday" }
        if diffDays < 7 { return "\(diffDays)d ago" }

        let formatter = DateFormatter()
        formatter.locale = .autoupdatingCurrent
        formatter.dateFormat = "MMM d"
        return formatter.string(from: date)
    }

    public static func parseISODate(_ raw: String) -> Date? {
        let isoFraction = ISO8601DateFormatter()
        isoFraction.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = isoFraction.date(from: raw) {
            return date
        }
        let isoBasic = ISO8601DateFormatter()
        isoBasic.formatOptions = [.withInternetDateTime]
        return isoBasic.date(from: raw)
    }

    public static func containsPreRedactedPlaceholder(_ text: String) -> Bool {
        guard let regex = try? NSRegularExpression(
            pattern: #"\[(?:EMAIL|PHONE|ADDRESS|MONEY|HEALTH|PERSON)_\d+\]"#
        ) else {
            return false
        }
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        return regex.firstMatch(in: text, range: range) != nil
    }

    /// Build the Open-Meteo keyless geocoding URL for a city search query.
    public static func buildGeocodeURL(for city: String?) -> URL? {
        guard let trimmed = city?.trimmingCharacters(in: .whitespacesAndNewlines),
              !trimmed.isEmpty,
              var components = URLComponents(string: "https://geocoding-api.open-meteo.com/v1/search")
        else {
            return nil
        }
        components.queryItems = [
            URLQueryItem(name: "count", value: "1"),
            URLQueryItem(name: "name", value: trimmed),
        ]
        return components.url
    }

    /// Parse an Open-Meteo geocoding JSON payload (`{ "results": [...] }`) via `Codable`
    /// into a resolved `"Name, admin1, country"` `GeocodedCity`, or `nil` if no valid match.
    public static func parseGeocodeResponse(_ data: Data) -> GeocodedCity? {
        guard !data.isEmpty,
              let decoded = try? JSONDecoder().decode(OpenMeteoGeocodeResponse.self, from: data),
              let first = decoded.results?.first,
              let lat = first.latitude,
              let lon = first.longitude,
              lat.isFinite,
              lon.isFinite,
              (-90.0...90.0).contains(lat),
              (-180.0...180.0).contains(lon)
        else {
            return nil
        }

        let name = first.name?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !name.isEmpty else { return nil }
        let admin1 = first.admin1?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let country = first.country?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""

        let label = [name, admin1, country]
            .filter { !$0.isEmpty }
            .joined(separator: ", ")

        return GeocodedCity(
            name: name,
            admin1: admin1,
            country: country,
            label: label,
            lat: lat,
            lon: lon
        )
    }

    public static func parseGeocodeResponse(_ jsonString: String) -> GeocodedCity? {
        guard let data = jsonString.data(using: .utf8) else { return nil }
        return parseGeocodeResponse(data)
    }

    private static func replacingRegex(_ pattern: String, in input: String, with template: String) -> String {
        guard let regex = try? NSRegularExpression(pattern: pattern) else {
            return input
        }
        let range = NSRange(input.startIndex..<input.endIndex, in: input)
        return regex.stringByReplacingMatches(in: input, range: range, withTemplate: template)
    }
}
