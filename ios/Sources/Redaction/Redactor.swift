import Foundation

/// Entity categories supported by the deterministic local redactor (`shared/redaction.md`).
public enum RedactionCategory: String, CaseIterable, Codable, Sendable {
    case email = "EMAIL"
    case code = "CODE"
    case phone = "PHONE"
    case address = "ADDRESS"
    case money = "MONEY"
    case health = "HEALTH"
    case person = "PERSON"
}

/// Output of `Redactor.redact(_:)`.
public struct RedactionResult: Equatable, Sendable {
    public let redacted: String
    public let mapping: [String: String]
    public let counts: [RedactionCategory: Int]

    public init(
        redacted: String,
        mapping: [String: String],
        counts: [RedactionCategory: Int]
    ) {
        self.redacted = redacted
        self.mapping = mapping
        self.counts = counts
    }
}

/// Deterministic local redaction & placeholder restoration per `shared/redaction.md`.
/// Mirrors `web/src/redact.js` and passes all vectors in `shared/redaction-test-vectors.json`.
public enum Redactor {
    private static let healthTerms: [String] = [
        "high blood pressure",
        "lactose intolerance",
        "gluten intolerance",
        "shellfish allergy",
        "peanut allergy",
        "prescription",
        "hypertension",
        "amoxicillin",
        "depression",
        "lisinopril",
        "albuterol",
        "ibuprofen",
        "metformin",
        "diabetes",
        "migraine",
        "adderall",
        "anxiety",
        "inhaler",
        "insulin",
        "ritalin",
        "therapy",
        "asthma",
        "biopsy",
        "eczema",
        "epipen",
        "zoloft",
        "adhd",
        "mri",
    ]

    private static let personStopwords: Set<String> = [
        // Days of week
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday",
        // Months
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
        // Common sentence starters / imperative verbs
        "Please", "Remind", "Plan", "Create", "Schedule", "Check", "Draft",
        "Help", "Give", "Make", "Write", "Send", "Email", "Call", "Drop",
        "Pack", "Ask", "The", "This", "That", "Our", "My", "Your", "We",
        "Keep", "Save", "Add", "Set", "Show", "List", "Find", "Tell",
    ]

    private static let placeholderPattern = #"\[[A-Z]+_\d+\]"#
    private static let emailPattern = #"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"#
    private static let accessCodePattern = #"\b((?:(?:garage(?:\s+door)?|door|alarm|gate|access|pin)\s+code|pin)(?:\s+is)?(?:\s*[:=#]\s*|\s+)["']?)([0-9]{3,12})(?![A-Za-z0-9_-])"#
    private static let phonePattern = #"(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b"#
    private static let addressPattern = #"\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b"#
    private static let moneyPattern = #"(?:(?:\$|USD\s*)\d{1,3}(?:,\d{3})*(?:\.\d{2})?|\b\d{1,3}(?:,\d{3})*(?:\.\d{2})?\s*(?:dollars|USD)\b)"#
    private static let personTitlePattern = #"\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+(?:\s+[A-Z][a-z]+)?\b"#
    private static let capitalizedRunPattern = #"\b(?:[A-Z][a-z]+\s+)+[A-Z][a-z]+\b"#

    public static func containsNumericAccessCode(_ text: String) -> Bool {
        text.range(of: accessCodePattern, options: [.regularExpression, .caseInsensitive]) != nil
    }

    /// Redact sensitive entities from `text` in deterministic pass order.
    public static func redact(_ text: String) -> RedactionResult {
        var result = text
        var mapping: [String: String] = [:]
        var counts: [RedactionCategory: Int] = [
            .email: 0,
            .code: 0,
            .phone: 0,
            .address: 0,
            .money: 0,
            .health: 0,
            .person: 0,
        ]
        var seen: [RedactionCategory: [String: String]] = [
            .email: [:],
            .code: [:],
            .phone: [:],
            .address: [:],
            .money: [:],
            .health: [:],
            .person: [:],
        ]

        func placeholder(
            for category: RedactionCategory,
            rawMatch: String,
            caseInsensitive: Bool = false
        ) -> String {
            let key = caseInsensitive ? rawMatch.lowercased() : rawMatch
            if let existing = seen[category]?[key] {
                return existing
            }
            let nextIndex = (counts[category] ?? 0) + 1
            counts[category] = nextIndex
            let token = "[\(category.rawValue)_\(nextIndex)]"
            seen[category, default: [:]][key] = token
            mapping[token] = rawMatch
            return token
        }

        func applyPass(
            pattern: String,
            category: RedactionCategory,
            caseInsensitive: Bool = false,
            captureGroup: Int = 0
        ) {
            let options: NSRegularExpression.Options = caseInsensitive ? [.caseInsensitive] : []
            guard let regex = try? NSRegularExpression(pattern: pattern, options: options) else {
                return
            }
            result = transformNonPlaceholderSegments(in: result) { segment in
                replaceMatches(in: segment, using: regex, captureGroup: captureGroup) { matchText in
                    placeholder(for: category, rawMatch: matchText, caseInsensitive: caseInsensitive)
                }
            }
        }

        // Pass 1: EMAIL
        applyPass(pattern: emailPattern, category: .email)
        // Match labeled access codes before phone numbers and street addresses.
        applyPass(pattern: accessCodePattern, category: .code, caseInsensitive: true, captureGroup: 2)
        if let codes = seen[.code], !codes.isEmpty {
            let values = codes.keys.sorted().joined(separator: "|")
            applyPass(
                pattern: #"(?<![A-Za-z0-9_-])(?:"# + values + #")(?![A-Za-z0-9_-])"#,
                category: .code
            )
        }
        // Pass 2: PHONE
        applyPass(pattern: phonePattern, category: .phone)
        // Pass 3: ADDRESS
        applyPass(pattern: addressPattern, category: .address)
        // Pass 4: MONEY
        applyPass(pattern: moneyPattern, category: .money)
        // Pass 5: HEALTH (longest terms first, case-insensitive)
        let sortedHealth = healthTerms
            .sorted { $0.count > $1.count }
            .map { NSRegularExpression.escapedPattern(for: $0) }
            .joined(separator: "|")
        applyPass(
            pattern: #"\b(?:"# + sortedHealth + #")\b"#,
            category: .health,
            caseInsensitive: true
        )
        // Pass 6a: PERSON (Title + Name)
        applyPass(pattern: personTitlePattern, category: .person)
        // Pass 6b: PERSON (Capitalized First Last pairs excluding stopwords)
        if let runRegex = try? NSRegularExpression(pattern: capitalizedRunPattern) {
            result = transformNonPlaceholderSegments(in: result) { segment in
                replaceMatches(in: segment, using: runRegex) { run in
                    let words = run.split(whereSeparator: { $0.isWhitespace }).map(String.init)
                    var out: [String] = []
                    var idx = 0
                    while idx < words.count {
                        if idx + 1 < words.count,
                           !personStopwords.contains(words[idx]),
                           !personStopwords.contains(words[idx + 1])
                        {
                            let pair = "\(words[idx]) \(words[idx + 1])"
                            out.append(placeholder(for: .person, rawMatch: pair))
                            idx += 2
                        } else {
                            out.append(words[idx])
                            idx += 1
                        }
                    }
                    return out.joined(separator: " ")
                }
            }
        }

        return RedactionResult(redacted: result, mapping: mapping, counts: counts)
    }

    /// Restore known placeholders in a response string using the local mapping.
    /// Unknown placeholders are left untouched.
    public static func reinsert(_ text: String, mapping: [String: String]) -> String {
        guard !mapping.isEmpty,
              let regex = try? NSRegularExpression(pattern: placeholderPattern)
        else {
            return text
        }
        return replaceMatches(in: text, using: regex) { token in
            mapping[token] ?? token
        }
    }

    // MARK: - Helpers

    /// Split `input` around existing `[CATEGORY_N]` placeholders and transform only non-placeholder slices.
    private static func transformNonPlaceholderSegments(
        in input: String,
        transform: (String) -> String
    ) -> String {
        guard let placeholderRegex = try? NSRegularExpression(pattern: placeholderPattern) else {
            return transform(input)
        }
        let nsInput = input as NSString
        let fullRange = NSRange(location: 0, length: nsInput.length)
        let matches = placeholderRegex.matches(in: input, range: fullRange)
        if matches.isEmpty {
            return transform(input)
        }

        var output = ""
        var cursor = 0
        for match in matches {
            if match.range.location > cursor {
                let plain = nsInput.substring(
                    with: NSRange(location: cursor, length: match.range.location - cursor)
                )
                output += transform(plain)
            }
            output += nsInput.substring(with: match.range)
            cursor = match.range.location + match.range.length
        }
        if cursor < nsInput.length {
            let tail = nsInput.substring(
                with: NSRange(location: cursor, length: nsInput.length - cursor)
            )
            output += transform(tail)
        }
        return output
    }

    /// Replace all regex matches in strict left-to-right order so sequential placeholder indices match JS/Python.
    private static func replaceMatches(
        in input: String,
        using regex: NSRegularExpression,
        captureGroup: Int = 0,
        replacement: (String) -> String
    ) -> String {
        let nsInput = input as NSString
        let fullRange = NSRange(location: 0, length: nsInput.length)
        let matches = regex.matches(in: input, range: fullRange)
        if matches.isEmpty {
            return input
        }

        var output = ""
        var cursor = 0
        for match in matches {
            let range = match.range(at: captureGroup)
            if range.location > cursor {
                output += nsInput.substring(
                    with: NSRange(location: cursor, length: range.location - cursor)
                )
            }
            let matchedText = nsInput.substring(with: range)
            output += replacement(matchedText)
            cursor = range.location + range.length
        }
        if cursor < nsInput.length {
            output += nsInput.substring(
                with: NSRange(location: cursor, length: nsInput.length - cursor)
            )
        }
        return output
    }
}
