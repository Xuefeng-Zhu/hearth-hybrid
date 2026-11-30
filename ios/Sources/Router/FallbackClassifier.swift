import Foundation
import Redaction

/// Deterministic local keyword/regex classifier fallback used when the on-device
/// classifier model is unavailable. Never calls cloud to classify.
/// Mirrors `web/src/router.js:classifyPromptFallback` and `web/src/assistant.js:parseClassifierJson`.
public enum FallbackClassifier {
    private static let sensitivePatterns: [(pattern: String, caseInsensitive: Bool)] = [
        // Email
        (#"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"#, false),
        // Phone
        (#"(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b"#, false),
        // Money
        (#"(?:\$|USD\s*)\d[\d,]*(?:\.\d{2})?|\b\d[\d,]*(?:\.\d{2})?\s*(?:dollars|USD)\b"#, true),
        // Street address
        (#"\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b"#, false),
        // Health, financial, and household secret keywords
        (#"\b(?:asthma|diabetes|adhd|eczema|migraine|anxiety|depression|peanut allergy|shellfish allergy|gluten intolerance|lactose intolerance|high blood pressure|hypertension|albuterol|insulin|amoxicillin|ibuprofen|epipen|inhaler|zoloft|adderall|ritalin|metformin|lisinopril|prescription|biopsy|mri|therapy|doctor|pediatrician|medication|diagnosis|symptoms|ssn|social security|bank account|routing number|password|pin code|door code|alarm code|salary|mortgage|tuition|daycare bill|medical bill|privat(?:e|ely))\b"#, true),
        // Titled person name
        (#"\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+"#, false),
        // Pre-redacted privacy placeholders
        (#"\[(?:EMAIL|CODE|PHONE|ADDRESS|MONEY|HEALTH|PERSON)_\d+\]"#, false),
    ]

    private static let highComplexityPatterns: [(pattern: String, caseInsensitive: Bool)] = [
        (#"\b(?:plan|itinerary|budget|compare|comparison|analyze|analysis|strategy|schedule for the week|5-day|7-day|weekly|monthly|detailed|step-by-step|comprehensive|meal plan|travel plan|pros and cons|optimize|research)\b"#, true),
    ]

    private static let worldKnowledgePatterns: [(pattern: String, caseInsensitive: Bool)] = [
        (#"\b(?:weather|forecast|news|current|today's|latest|hours for|open now|directions to|flight|traffic|stock price|who won|what year|history of|capital of|best restaurants|near me|recipes? for|how far is|search the web|web search|look up online|(?:draft|send|write)\s+an?\s+(?:[\w,]+\s+){0,3}email)\b"#, true),
    ]

    /// Keep the on-device classification while enforcing sensitivity for recognized access codes.
    public static func classify(
        _ prompt: String,
        onDeviceResult: ClassifierResult? = nil
    ) -> ClassifierResult {
        let text = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        let containsCode = Redactor.containsNumericAccessCode(text)
        if let onDeviceResult {
            return ClassifierResult(
                sensitive: onDeviceResult.sensitive || containsCode,
                complexity: onDeviceResult.complexity,
                needsWorldKnowledge: onDeviceResult.needsWorldKnowledge
            )
        }

        let sensitive = containsCode || matchesAny(sensitivePatterns, in: text)

        let wordCount = text.isEmpty
            ? 0
            : text.split(whereSeparator: { $0.isWhitespace }).count
        let isHighComplexity = wordCount >= 24 || matchesAny(highComplexityPatterns, in: text)
        let needsWorldKnowledge = matchesAny(worldKnowledgePatterns, in: text)

        return ClassifierResult(
            sensitive: sensitive,
            complexity: isHighComplexity ? .high : .low,
            needsWorldKnowledge: needsWorldKnowledge
        )
    }

    /// Parse a compact JSON response returned by the on-device classifier model.
    public static func parseClassifierJSON(_ rawText: String) -> ClassifierResult? {
        let trimmed = rawText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let regex = try? NSRegularExpression(pattern: #"\{[\s\S]*\}"#),
              let match = regex.firstMatch(
                  in: trimmed,
                  range: NSRange(location: 0, length: (trimmed as NSString).length)
              )
        else {
            return nil
        }

        let jsonSlice = (trimmed as NSString).substring(with: match.range)
        guard let data = jsonSlice.data(using: .utf8) else {
            return nil
        }
        return try? JSONDecoder().decode(ClassifierResult.self, from: data)
    }

    private static func matchesAny(
        _ patterns: [(pattern: String, caseInsensitive: Bool)],
        in text: String
    ) -> Bool {
        guard !text.isEmpty else { return false }
        let range = NSRange(location: 0, length: (text as NSString).length)
        for item in patterns {
            let options: NSRegularExpression.Options = item.caseInsensitive ? [.caseInsensitive] : []
            guard let regex = try? NSRegularExpression(pattern: item.pattern, options: options) else {
                continue
            }
            if regex.firstMatch(in: text, range: range) != nil {
                return true
            }
        }
        return false
    }
}
