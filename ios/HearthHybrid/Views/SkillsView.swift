import Helpers
import SwiftUI

/// Reusable household playbooks ("Skills") matching `SkillsScreen.kt` and `shared/skills.json`,
/// with custom skill CRUD (`builtin == false`), `.searchable` filtering, and "Try it" thread launch.
struct SkillsView: View {
    @Bindable var viewModel: HearthViewModel
    var onRunSkill: (String) -> Void
    var onBack: (() -> Void)? = nil

    @State private var searchQuery: String = ""
    @State private var showingSkillSheet: Bool = false
    @State private var editingSkill: HearthSkill? = nil
    @State private var draftTitle: String = ""
    @State private var draftDescription: String = ""
    @State private var draftPrompt: String = ""
    @State private var isSavingSkill: Bool = false

    private var filteredSkills: [HearthSkill] {
        HearthHelpers.filterItems(viewModel.skills, query: searchQuery) { skill in
            [
                skill.title,
                skill.description,
                skill.prompt,
                skill.sensitivity,
                skill.builtin ? "built-in builtin" : "custom",
            ] + skill.tools
        }
    }

    private var canSaveDraftSkill: Bool {
        !isSavingSkill
            && !draftTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 0) {
            HearthTopBar(title: "Skills", viewModel: viewModel, onBack: onBack)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    introSection
                    searchFilterField

                    if viewModel.isLoadingSkills && viewModel.skills.isEmpty {
                        HStack(spacing: 12) {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.accent)
                            Text("Loading household playbooks…")
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.muted)
                            Spacer(minLength: 0)
                        }
                        .padding(20)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke(EmberTheme.border, lineWidth: 1)
                        )
                    } else if let error = viewModel.skillsError, viewModel.skills.isEmpty {
                        Text(error)
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.errorFG)
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(EmberTheme.errorBG, in: RoundedRectangle(cornerRadius: 16))
                            .overlay(
                                RoundedRectangle(cornerRadius: 16)
                                    .stroke(EmberTheme.errorBorder, lineWidth: 1)
                            )
                    } else if viewModel.skills.isEmpty {
                        VStack(spacing: 10) {
                            EmberMascotView(pose: .idle, showGlow: false)
                                .frame(width: 64)
                            Text(
                                viewModel.isOnline
                                    ? "No household playbooks yet. Tap New skill to create a custom playbook."
                                    : "Connect Sprite backend to browse built-ins, or tap New skill to create one locally."
                            )
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                            .multilineTextAlignment(.center)
                        }
                        .padding(24)
                        .frame(maxWidth: .infinity)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke(EmberTheme.border, lineWidth: 1)
                        )
                    } else if filteredSkills.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 20, weight: .medium))
                                .foregroundStyle(EmberTheme.muted)
                            Text("No skills match \"\(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines))\".")
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.muted)
                                .multilineTextAlignment(.center)
                        }
                        .padding(24)
                        .frame(maxWidth: .infinity)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke(EmberTheme.border, lineWidth: 1)
                        )
                    } else {
                        LazyVStack(spacing: 12) {
                            ForEach(filteredSkills) { skill in
                                skillCard(skill)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 18)
            }
            .scrollDismissesKeyboard(.interactively)
            .refreshable {
                await viewModel.refreshSkills()
            }
        }
        .background(EmberTheme.canvas)
        .searchable(text: $searchQuery, prompt: "Filter skills")
        .toolbar(.hidden, for: .navigationBar)
        .sheet(isPresented: $showingSkillSheet) {
            skillEditorSheet
                .presentationDetents([.medium, .large])
        }
        .task {
            if viewModel.skills.isEmpty && viewModel.isOnline {
                await viewModel.refreshSkills()
            }
        }
    }

    // MARK: - Header & Search

    private var introSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Reusable playbooks")
                        .font(.system(size: 28, weight: .medium, design: .serif))
                        .tracking(-0.6)
                        .foregroundStyle(EmberTheme.text)
                    Text("Start a household routine in a fresh Chat thread, or author custom playbooks for your family.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.secondaryText)
                }

                Spacer(minLength: 0)
            }

            HStack(spacing: 8) {
                Button {
                    openNewSkillSheet()
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "plus")
                            .font(.caption.weight(.bold))
                        Text("New skill")
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.onSolid)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)

                Button {
                    Task { await viewModel.refreshSkills() }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "arrow.clockwise")
                            .font(.caption.weight(.semibold))
                        Text("Refresh")
                            .font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 7)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.controlBorder, lineWidth: 1)
                    )
                    .foregroundStyle(EmberTheme.accent)
                }
                .buttonStyle(.plain)

                Spacer(minLength: 0)
            }
        }
    }

    private var searchFilterField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(EmberTheme.muted)

            TextField("Filter skills…", text: $searchQuery)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.text)
                .tint(EmberTheme.accent)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 14))
                        .foregroundStyle(EmberTheme.muted)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Clear skill filter")
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 10))
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(EmberTheme.fieldBorder, lineWidth: 1)
        )
    }

    // MARK: - Skill Card

    @ViewBuilder
    private func skillCard(_ skill: HearthSkill) -> some View {
        let isHighSensitivity = skill.sensitivity.lowercased() == "high"
        let sensLabel = isHighSensitivity ? "Private / Redacted" : "Smart hybrid"
        let sensBG = isHighSensitivity ? EmberTheme.badgePrivateBG : EmberTheme.badgeCloudBG
        let sensFG = isHighSensitivity ? EmberTheme.badgePrivateFG : EmberTheme.badgeCloudFG
        let sensBorder = isHighSensitivity ? EmberTheme.badgePrivateBorder : EmberTheme.badgeCloudBorder
        let resolvedPrompt = !skill.prompt.isEmpty ? skill.prompt : (skill.markdown ?? skill.title)

        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .top, spacing: 10) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 8)
                            .fill(EmberTheme.accentLight)
                            .frame(width: 36, height: 36)

                        Image(systemName: symbolName(for: skill.icon))
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundStyle(EmberTheme.accent)
                    }

                    Spacer(minLength: 4)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            if !skill.builtin {
                                HStack(spacing: 4) {
                                    Image(systemName: "person.fill")
                                        .font(.system(size: 10, weight: .semibold))
                                    Text("Custom")
                                        .font(.system(size: 11, weight: .semibold))
                                }
                                .padding(.horizontal, 9)
                                .padding(.vertical, 3)
                                .background(EmberTheme.badgeDeviceBG, in: Capsule())
                                .overlay(Capsule().stroke(EmberTheme.badgeDeviceBorder, lineWidth: 1))
                                .foregroundStyle(EmberTheme.badgeDeviceFG)
                            }

                            HStack(spacing: 4) {
                                Image(systemName: isHighSensitivity ? "shield.lefthalf.filled" : "arrow.triangle.branch")
                                    .font(.system(size: 10, weight: .semibold))
                                Text(sensLabel)
                                    .font(.system(size: 11, weight: .semibold))
                            }
                            .padding(.horizontal, 9)
                            .padding(.vertical, 3)
                            .background(sensBG, in: Capsule())
                            .overlay(Capsule().stroke(sensBorder, lineWidth: 1))
                            .foregroundStyle(sensFG)

                            ForEach(skill.tools, id: \.self) { toolName in
                                let meta = toolBadgeMeta(for: toolName)
                                HStack(spacing: 4) {
                                    Image(systemName: meta.symbol)
                                        .font(.system(size: 10, weight: .semibold))
                                    Text(meta.label)
                                        .font(.system(size: 11, weight: .semibold))
                                }
                                .padding(.horizontal, 9)
                                .padding(.vertical, 3)
                                .background(EmberTheme.badgeOfflineBG, in: Capsule())
                                .overlay(Capsule().stroke(EmberTheme.badgeOfflineBorder, lineWidth: 1))
                                .foregroundStyle(EmberTheme.badgeOfflineFG)
                            }
                        }
                    }
                }

                Text(skill.title.isEmpty ? "Playbook" : skill.title)
                    .font(.system(size: 19, weight: .semibold, design: .serif))
                    .foregroundStyle(EmberTheme.text)

                if !skill.description.isEmpty {
                    Text(skill.description)
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.secondaryText)
                }
            }
            .padding(16)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            HStack(spacing: 8) {
                if skill.builtin == false {
                    Button {
                        openEditSkillSheet(skill)
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "pencil")
                                .font(.caption.weight(.semibold))
                            Text("Edit")
                                .font(.caption.weight(.semibold))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.controlBorder, lineWidth: 1)
                        )
                        .foregroundStyle(EmberTheme.accent)
                    }
                    .buttonStyle(.plain)

                    Button(role: .destructive) {
                        Task { await viewModel.deleteCustomSkill(skill) }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "trash")
                                .font(.caption.weight(.semibold))
                            Text("Delete")
                                .font(.caption.weight(.semibold))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(EmberTheme.errorBG, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.errorBorder, lineWidth: 1)
                        )
                        .foregroundStyle(EmberTheme.errorFG)
                    }
                    .buttonStyle(.plain)
                } else {
                    Text("Sensitivity: \(skill.sensitivity)")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.muted)
                }

                Spacer(minLength: 8)

                Button {
                    onRunSkill(resolvedPrompt)
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "play.fill")
                            .font(.system(size: 11, weight: .semibold))
                        Text("Try it")
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.onSolid)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 9)
        }
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - New / Edit Skill Sheet

    private var skillEditorSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 12) {
                        VStack(alignment: .leading, spacing: 5) {
                            Text("Title")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.secondaryText)
                            TextField("e.g. Weekend reset", text: $draftTitle)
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
                            Text("Description")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.secondaryText)
                            TextField("Short summary (optional)", text: $draftDescription, axis: .vertical)
                                .lineLimit(2...4)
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
                            Text("Prompt")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.secondaryText)

                            ZStack(alignment: .topLeading) {
                                if draftPrompt.isEmpty {
                                    Text("Instructions or template prompt for Ember…")
                                        .font(.subheadline)
                                        .foregroundStyle(EmberTheme.muted)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 13)
                                        .allowsHitTesting(false)
                                }

                                TextEditor(text: $draftPrompt)
                                    .scrollContentBackground(.hidden)
                                    .font(.subheadline)
                                    .foregroundStyle(EmberTheme.text)
                                    .tint(EmberTheme.accent)
                                    .frame(minHeight: 130)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 6)
                            }
                            .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                            )
                        }
                    }
                    .padding(16)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(EmberTheme.border, lineWidth: 1)
                    )
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(EmberTheme.canvas)
            .navigationTitle(editingSkill == nil ? "New Skill" : "Edit Skill")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        showingSkillSheet = false
                        editingSkill = nil
                    }
                    .foregroundStyle(EmberTheme.secondaryText)
                }

                ToolbarItem(placement: .confirmationAction) {
                    Button {
                        Task { await saveSkillDraft() }
                    } label: {
                        if isSavingSkill {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.accent)
                        } else {
                            Text("Save")
                                .fontWeight(.semibold)
                        }
                    }
                    .disabled(!canSaveDraftSkill)
                    .foregroundStyle(canSaveDraftSkill ? EmberTheme.accent : EmberTheme.muted)
                }
            }
        }
    }

    // MARK: - Actions & Helpers

    private func openNewSkillSheet() {
        editingSkill = nil
        draftTitle = ""
        draftDescription = ""
        draftPrompt = ""
        showingSkillSheet = true
    }

    private func openEditSkillSheet(_ skill: HearthSkill) {
        editingSkill = skill
        draftTitle = skill.title
        draftDescription = skill.description
        draftPrompt = !skill.prompt.isEmpty ? skill.prompt : (skill.markdown ?? "")
        showingSkillSheet = true
    }

    private func saveSkillDraft() async {
        guard canSaveDraftSkill else { return }
        isSavingSkill = true
        defer { isSavingSkill = false }

        let saved = await viewModel.saveCustomSkill(
            editingID: editingSkill?.id,
            title: draftTitle,
            description: draftDescription,
            prompt: draftPrompt
        )
        if saved {
            showingSkillSheet = false
            editingSkill = nil
        }
    }

    private func symbolName(for icon: String) -> String {
        switch icon.lowercased() {
        case "sun": return "sun.max"
        case "map": return "map"
        case "utensils": return "fork.knife"
        case "mail": return "envelope"
        case "shield": return "shield"
        case "heart": return "heart"
        default: return "sparkles"
        }
    }

    private func toolBadgeMeta(for toolName: String) -> (label: String, symbol: String) {
        switch toolName {
        case "web_search":
            return ("Web search", "globe")
        case "draft_email":
            return ("Email draft", "envelope")
        default:
            return (toolName, "sparkles")
        }
    }
}
