import Helpers
import SwiftUI

/// Household Memory notes view matching Hearth's `web/index.html` and Android's `MemoryScreen.kt`:
/// private notes stay encrypted on device; non-private notes sync through the Sprite backend,
/// grouped into canonical sections (Profile, People, Places, Topics, Daily, Notes).
struct MemoryView: View {
    @Bindable var viewModel: HearthViewModel
    var onBack: (() -> Void)? = nil

    @State private var keyText: String = ""
    @State private var tagsText: String = ""
    @State private var valueText: String = ""
    @State private var selectedKind: MemoryKind = .note
    @State private var isPrivate: Bool = false
    @State private var isSaving: Bool = false

    private var canSave: Bool {
        !isSaving
            && !keyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !valueText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 0) {
            HearthTopBar(title: "Memory", viewModel: viewModel, onBack: onBack)

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    sectionIntro
                    addNoteCard
                    notesSection
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
            .refreshable {
                await viewModel.refreshSprite()
            }
        }
        .background(EmberTheme.canvas)
        .toolbar(.hidden, for: .navigationBar)
    }

    // MARK: - Header & Section Intro

    private var sectionIntro: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 6) {
                Text("What Hearth knows about you")
                    .font(.system(size: 26, weight: .medium, design: .serif))
                    .tracking(-0.5)
                    .foregroundStyle(EmberTheme.text)
                Text("Keep household facts synced across devices, or mark sensitive notes private so they never leave this device.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            }

            Spacer(minLength: 0)

            Button {
                Task { await viewModel.refreshSprite() }
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: "arrow.clockwise")
                        .font(.caption.weight(.semibold))
                    Text("Refresh")
                        .font(.caption.weight(.semibold))
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 6)
                .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                .overlay(
                    RoundedRectangle(cornerRadius: 8)
                        .stroke(EmberTheme.controlBorder, lineWidth: 1)
                )
                .foregroundStyle(EmberTheme.accent)
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - Add Note Paper Card

    private var addNoteCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 5) {
                Text("Key")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
                TextField("e.g. wifi_guest, pediatrician", text: $keyText)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.text)
                    .tint(EmberTheme.accent)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                    )
            }

            HStack {
                Text("Kind")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)

                Spacer()

                Picker("Kind", selection: $selectedKind) {
                    ForEach(MemoryKind.allCases) { kind in
                        Label(kind.sectionTitle, systemImage: kind.systemImage)
                            .tag(kind)
                    }
                }
                .pickerStyle(.menu)
                .tint(EmberTheme.accent)
            }

            VStack(alignment: .leading, spacing: 5) {
                Text("Tags")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
                TextField("comma-separated", text: $tagsText)
                    .textInputAutocapitalization(.never)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.text)
                    .tint(EmberTheme.accent)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                    )
            }

            VStack(alignment: .leading, spacing: 5) {
                Text("Note")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
                TextField("Household fact or note…", text: $valueText, axis: .vertical)
                    .lineLimit(2...5)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.text)
                    .tint(EmberTheme.accent)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                    )
            }

            HStack(spacing: 10) {
                Toggle(isOn: $isPrivate) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Private (device only — never synced)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.secondaryText)
                        Text("Encrypted locally; excluded from cloud prompts.")
                            .font(.caption2)
                            .foregroundStyle(EmberTheme.muted)
                    }
                }
                .tint(EmberTheme.accentFill)
            }

            HStack {
                Spacer()
                Button {
                    Task { await save() }
                } label: {
                    HStack(spacing: 6) {
                        if isSaving {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.onSolid)
                        }
                        Text(isPrivate ? "Save private note" : "Save note")
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.onSolid)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 9)
                    .background(
                        canSave ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.45),
                        in: RoundedRectangle(cornerRadius: 8)
                    )
                }
                .buttonStyle(.plain)
                .disabled(!canSave)
            }
        }
        .padding(16)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - Saved Notes Grouped by Kind

    private var notesSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Saved Memory (\(viewModel.allHouseholdNotes.count))")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer()
                if !viewModel.spriteOnline {
                    Text("Sprite offline · local notes shown")
                        .font(.caption2)
                        .foregroundStyle(EmberTheme.muted)
                }
            }

            if viewModel.allHouseholdNotes.isEmpty {
                VStack(spacing: 10) {
                    EmberMascotView(pose: .idle, showGlow: false)
                        .frame(width: 64)
                    Text("No household notes yet. Save a private or synced note above.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .multilineTextAlignment(.center)
                }
                .padding(24)
                .frame(maxWidth: .infinity)
                .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(EmberTheme.border, lineWidth: 1)
                )
            } else {
                ForEach(viewModel.groupedHouseholdNotes, id: \.kind.rawValue) { group in
                    Section {
                        VStack(alignment: .leading, spacing: 10) {
                            ForEach(group.items) { note in
                                noteCard(note)
                            }
                        }
                    } header: {
                        HStack(spacing: 7) {
                            Image(systemName: group.kind.systemImage)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(EmberTheme.accent)
                            Text(group.title)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(EmberTheme.text)
                            Text("\(group.items.count)")
                                .font(.caption2.weight(.semibold).monospacedDigit())
                                .foregroundStyle(EmberTheme.badgePrivateFG)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(EmberTheme.badgePrivateBG, in: Capsule())
                                .overlay(
                                    Capsule()
                                        .stroke(EmberTheme.badgePrivateBorder, lineWidth: 1)
                                )
                            Spacer(minLength: 0)
                        }
                        .padding(.top, 4)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func noteCard(_ note: HouseholdNote) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Text(note.key)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Spacer()

                RouteBadgeView(
                    label: note.isPrivate ? "Private · On device" : "Synced",
                    style: note.isPrivate ? .privateNote : .cloud
                )

                if note.isPrivate {
                    Button(role: .destructive) {
                        Task { await viewModel.deletePrivateNote(key: note.key) }
                    } label: {
                        Image(systemName: "trash")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .padding(6)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Delete private note \(note.key)")
                }
            }

            Text(note.value)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.secondaryText)
                .textSelection(.enabled)

            if !note.tags.isEmpty {
                Text(note.tags.map { "#\($0)" }.joined(separator: " · "))
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    private func save() async {
        isSaving = true
        defer { isSaving = false }
        let saved = await viewModel.saveNote(
            key: keyText,
            value: valueText,
            tagsRaw: tagsText,
            kind: selectedKind.rawValue,
            isPrivate: isPrivate
        )
        if saved {
            keyText = ""
            tagsText = ""
            valueText = ""
            selectedKind = .note
            isPrivate = false
        }
    }
}
