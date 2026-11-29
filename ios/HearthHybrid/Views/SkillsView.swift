import SwiftUI

/// Reusable household playbooks ("Skills") matching `SkillsScreen.kt` and `shared/skills.json`.
/// Tapping Run prefills the Chat composer and switches to the Chat tab.
struct SkillsView: View {
    @Bindable var viewModel: HearthViewModel
    var onRunSkill: (String) -> Void
    var onBack: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 0) {
            HearthTopBar(title: "Skills", viewModel: viewModel, onBack: onBack)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    introSection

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
                                    ? "No household playbooks available right now."
                                    : "Connect Sprite backend to browse reusable household playbooks."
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
                    } else {
                        LazyVStack(spacing: 12) {
                            ForEach(viewModel.skills) { skill in
                                skillCard(skill)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 18)
            }
            .refreshable {
                await viewModel.refreshSkills()
            }
        }
        .background(EmberTheme.canvas)
        .toolbar(.hidden, for: .navigationBar)
        .task {
            if viewModel.skills.isEmpty && viewModel.isOnline {
                await viewModel.refreshSkills()
            }
        }
    }

    private var introSection: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text("Reusable playbooks")
                    .font(.system(size: 28, weight: .medium, design: .serif))
                    .tracking(-0.6)
                    .foregroundStyle(EmberTheme.text)
                Text("Start a household routine in Chat. High-sensitivity playbooks stay on device or redact personal details before cloud calls.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.secondaryText)
            }

            Spacer(minLength: 0)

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

    @ViewBuilder
    private func skillCard(_ skill: HearthSkill) -> some View {
        let isHighSensitivity = skill.sensitivity.lowercased() == "high"
        let sensLabel = isHighSensitivity ? "Private / Redacted" : "Smart hybrid"
        let sensBG = isHighSensitivity ? EmberTheme.badgePrivateBG : EmberTheme.badgeCloudBG
        let sensFG = isHighSensitivity ? EmberTheme.badgePrivateFG : EmberTheme.badgeCloudFG
        let sensBorder = isHighSensitivity ? EmberTheme.badgePrivateBorder : EmberTheme.badgeCloudBorder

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

            HStack {
                Text("Sensitivity: \(skill.sensitivity)")
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)

                Spacer(minLength: 8)

                Button {
                    onRunSkill(skill.prompt)
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "play.fill")
                            .font(.system(size: 11, weight: .semibold))
                        Text("Run")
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
