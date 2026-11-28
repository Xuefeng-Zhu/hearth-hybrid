import Foundation

/// A private household memory note stored exclusively on device.
struct PrivateMemoryNote: Codable, Sendable, Identifiable, Equatable {
    var id: String { key }
    let key: String
    let value: String
    let tags: [String]
    let updatedAt: String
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

    func upsert(key: String, value: String, tags: [String]) -> [PrivateMemoryNote] {
        var notes = load().filter { $0.key != key }
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        let note = PrivateMemoryNote(
            key: key,
            value: value,
            tags: tags,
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
