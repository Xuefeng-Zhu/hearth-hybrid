import Foundation

/// A private household memory note stored exclusively on device.
struct PrivateMemoryNote: Codable, Sendable, Identifiable, Equatable {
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
        case updatedAt
    }

    init(
        key: String,
        value: String,
        tags: [String] = [],
        kind: String = "note",
        updatedAt: String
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
        let rawKind = try c.decodeIfPresent(String.self, forKey: .kind)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.kind = rawKind.isEmpty ? "note" : rawKind.lowercased()
        self.updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
    }
}

/// On-device encrypted storage for private memory notes (`.completeFileProtection`).
/// Private notes never leave the phone and are never sent to the Sprite backend.
actor PrivateMemoryStore {
    private let fileURL: URL

    init() {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        let folder = base.appendingPathComponent("HearthHybrid", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        self.fileURL = folder.appendingPathComponent("private-memory.json")
    }

    func load() -> [PrivateMemoryNote] {
        guard let data = try? Data(contentsOf: fileURL),
              let notes = try? JSONDecoder().decode([PrivateMemoryNote].self, from: data)
        else {
            return []
        }
        return notes
    }

    func upsert(key: String, value: String, tags: [String], kind: String = "note") -> [PrivateMemoryNote] {
        var notes = load().filter { $0.key != key }
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        let normalizedKind = kind.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let note = PrivateMemoryNote(
            key: key,
            value: value,
            tags: tags,
            kind: normalizedKind.isEmpty ? "note" : normalizedKind,
            updatedAt: formatter.string(from: Date())
        )
        notes.insert(note, at: 0)
        save(notes)
        return notes
    }

    func delete(key: String) -> [PrivateMemoryNote] {
        let notes = load().filter { $0.key != key }
        save(notes)
        return notes
    }

    private func save(_ notes: [PrivateMemoryNote]) {
        guard let data = try? JSONEncoder().encode(notes) else { return }
        try? data.write(to: fileURL, options: [.atomic, .completeFileProtection])
    }
}
