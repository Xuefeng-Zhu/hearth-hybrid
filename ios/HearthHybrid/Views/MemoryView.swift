import SwiftUI

/// Household Memory notes view: private notes stay encrypted on device,
/// non-private notes sync through the Sprite backend.
struct MemoryView: View {
    @Bindable var viewModel: HearthViewModel

    @State private var keyText: String = ""
    @State private var tagsText: String = ""
    @State private var valueText: String = ""
    @State private var isPrivate: Bool = false
    @State private var isSaving: Bool = false

    var body: some View {
        NavigationStack {
            List {
                Section("Add Household Note") {
                    TextField("Key (e.g. wifi_guest, pediatrician)", text: $keyText)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    TextField("Tags (comma-separated)", text: $tagsText)
                        .textInputAutocapitalization(.never)
                    TextField("Household fact or note…", text: $valueText, axis: .vertical)
                        .lineLimit(2...4)

                    Toggle(isOn: $isPrivate) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Private (on device only)")
                                .font(.subheadline.weight(.medium))
                            Text("Encrypted locally; never synced to Sprite or cloud.")
                                .font(.caption2)
                                .foregroundStyle(EmberTheme.textMuted)
                        }
                    }
                    .tint(EmberTheme.badgePrivateFG)

                    Button {
                        Task { await save() }
                    } label: {
                        HStack {
                            Spacer()
                            if isSaving {
                                ProgressView()
                            } else {
                                Text(isPrivate ? "Save Private Note" : "Sync Note to Sprite")
                                    .font(.subheadline.weight(.semibold))
                            }
                            Spacer()
                        }
                    }
                    .disabled(
                        isSaving
                            || keyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            || valueText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    )
                    .foregroundStyle(EmberTheme.ember)
                }

                Section {
                    if viewModel.allHouseholdNotes.isEmpty {
                        Text("No household notes yet. Add a private or synced note above.")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.textMuted)
                            .padding(.vertical, 8)
                    } else {
                        ForEach(viewModel.allHouseholdNotes) { note in
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(note.key)
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(EmberTheme.text)
                                    Spacer()
                                    RouteBadgeView(
                                        label: note.isPrivate ? "Private · On device" : "Synced",
                                        style: note.isPrivate ? .privateNote : .cloud
                                    )
                                }
                                Text(note.value)
                                    .font(.subheadline)
                                    .foregroundStyle(EmberTheme.text)
                                if !note.tags.isEmpty {
                                    Text("Tags: \(note.tags.joined(separator: ", "))")
                                        .font(.caption)
                                        .foregroundStyle(EmberTheme.textMuted)
                                }
                            }
                            .padding(.vertical, 4)
                            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                if note.isPrivate {
                                    Button(role: .destructive) {
                                        Task { await viewModel.deletePrivateNote(key: note.key) }
                                    } label: {
                                        Label("Delete", systemImage: "trash")
                                    }
                                }
                            }
                        }
                    }
                } header: {
                    HStack {
                        Text("Saved Notes")
                        Spacer()
                        if !viewModel.spriteOnline {
                            Text("Sprite offline · local notes shown")
                                .font(.caption2)
                                .foregroundStyle(EmberTheme.textMuted)
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(EmberTheme.background)
            .navigationTitle("Memory")
            .refreshable {
                await viewModel.refreshSprite()
            }
        }
    }

    private func save() async {
        isSaving = true
        defer { isSaving = false }
        let saved = await viewModel.saveNote(
            key: keyText,
            value: valueText,
            tagsRaw: tagsText,
            isPrivate: isPrivate
        )
        if saved {
            keyText = ""
            tagsText = ""
            valueText = ""
            isPrivate = false
        }
    }
}
