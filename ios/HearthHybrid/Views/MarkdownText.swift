import Foundation
import SwiftUI

/// Renders assistant Markdown replies via inline `AttributedString` while preserving whitespace,
/// converting leading `* ` / `- ` list markers (including indented bullets) to `•  `, and turning
/// leading `#` heading markers into bold lines (`**...**`). Falls back to plain `Text` on failure.
struct MarkdownText: View {
    let text: String

    var body: some View {
        if let attributed = Self.makeAttributedString(from: text) {
            Text(attributed)
        } else {
            Text(text)
        }
    }

    nonisolated static func makeAttributedString(from raw: String) -> AttributedString? {
        let prepared = preprocess(raw)
        return try? AttributedString(
            markdown: prepared,
            options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace)
        )
    }

    nonisolated static func preprocess(_ raw: String) -> String {
        let normalized = raw
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")

        return normalized
            .split(separator: "\n", omittingEmptySubsequences: false)
            .map { transformLine($0) }
            .joined(separator: "\n")
    }

    nonisolated private static func transformLine(_ rawLine: Substring) -> String {
        var index = rawLine.startIndex
        var indent = ""
        while index < rawLine.endIndex {
            let ch = rawLine[index]
            if ch == " " {
                indent.append(" ")
                index = rawLine.index(after: index)
            } else if ch == "\t" {
                indent.append("  ")
                index = rawLine.index(after: index)
            } else {
                break
            }
        }

        let trimmedLeading = rawLine[index...]

        if trimmedLeading.first == "#" {
            var hashEnd = trimmedLeading.startIndex
            var hashCount = 0
            while hashEnd < trimmedLeading.endIndex, trimmedLeading[hashEnd] == "#", hashCount < 7 {
                hashCount += 1
                hashEnd = trimmedLeading.index(after: hashEnd)
            }
            if (1...6).contains(hashCount),
               hashEnd < trimmedLeading.endIndex,
               trimmedLeading[hashEnd] == " " || trimmedLeading[hashEnd] == "\t"
            {
                let headingBody = trimmedLeading[hashEnd...]
                    .trimmingCharacters(in: .whitespaces)
                    .replacingOccurrences(of: "**", with: "")
                if !headingBody.isEmpty {
                    return "**\(headingBody)**"
                }
            }
        }

        if trimmedLeading.hasPrefix("* ") || trimmedLeading.hasPrefix("- ")
            || trimmedLeading.hasPrefix("*\t") || trimmedLeading.hasPrefix("-\t")
        {
            let content = trimmedLeading.dropFirst(2)
            return "\(indent)•  \(content)"
        }

        return String(rawLine)
    }
}
