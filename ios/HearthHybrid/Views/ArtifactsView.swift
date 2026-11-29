import Helpers
import SwiftUI
import UIKit

/// Saved non-private household artifacts screen matching `ArtifactsScreen.kt`.
/// Renders artifact Markdown bodies via `MarkdownText`.
struct ArtifactsView: View {
    @Bindable var viewModel: HearthViewModel
    var onBack: (() -> Void)? = nil

    @State private var expandedArtifactKey: String?
    @State private var copiedArtifactKey: String?

    var body: some View {
        VStack(spacing: 0) {
            HearthTopBar(title: "Artifacts", viewModel: viewModel, onBack: onBack)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    introSection

                    if viewModel.isLoadingArtifacts && viewModel.artifacts.isEmpty {
                        HStack(spacing: 12) {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.accent)
                            Text("Loading saved artifacts…")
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
                    } else if let error = viewModel.artifactsError, viewModel.artifacts.isEmpty {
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
                    } else if viewModel.artifacts.isEmpty {
                        VStack(spacing: 10) {
                            EmberMascotView(pose: .idle, showGlow: false)
                                .frame(width: 64)
                            Text(
                                viewModel.isOnline
                                    ? "No saved work yet. Tap Save under a non-private Chat reply to keep it here."
                                    : "Connect Sprite backend to view saved plans and notes."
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
                            ForEach(viewModel.artifacts, id: \.stableKey) { artifact in
                                artifactCard(artifact)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 18)
            }
            .refreshable {
                await viewModel.refreshArtifacts()
            }
        }
        .background(EmberTheme.canvas)
        .toolbar(.hidden, for: .navigationBar)
        .task {
            if viewModel.artifacts.isEmpty && viewModel.isOnline {
                await viewModel.refreshArtifacts()
            }
            if expandedArtifactKey == nil, let first = viewModel.artifacts.first {
                expandedArtifactKey = first.stableKey
            }
        }
        .onChange(of: viewModel.artifacts) { _, updated in
            if expandedArtifactKey == nil, let first = updated.first {
                expandedArtifactKey = first.stableKey
            }
        }
    }

    private var introSection: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text("Saved work")
                    .font(.system(size: 28, weight: .medium, design: .serif))
                    .tracking(-0.6)
                    .foregroundStyle(EmberTheme.text)
                Text("Plans, lists, and notes saved from your non-private conversations with Ember.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.secondaryText)
            }

            Spacer(minLength: 0)

            Button {
                Task { await viewModel.refreshArtifacts() }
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
    private func artifactCard(_ artifact: HearthArtifact) -> some View {
        let key = artifact.stableKey
        let isExpanded = expandedArtifactKey == key
        let isCopied = copiedArtifactKey == key
        let relTime = HearthHelpers.formatRelativeTime(artifact.createdAt)
        let previewLine = artifact.content
            .split(separator: "\n", omittingEmptySubsequences: true)
            .first
            .map(String.init) ?? ""

        VStack(alignment: .leading, spacing: 0) {
            Button {
                withAnimation(.easeOut(duration: 0.16)) {
                    expandedArtifactKey = isExpanded ? nil : key
                }
            } label: {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        HStack(spacing: 8) {
                            Text(artifact.kind.isEmpty ? "note" : artifact.kind)
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(EmberTheme.badgePrivateFG)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 2)
                                .background(EmberTheme.badgePrivateBG, in: Capsule())
                                .overlay(
                                    Capsule()
                                        .stroke(EmberTheme.badgePrivateBorder, lineWidth: 1)
                                )

                            if !relTime.isEmpty {
                                Text(relTime)
                                    .font(.caption2)
                                    .foregroundStyle(EmberTheme.muted)
                            }
                        }

                        Spacer(minLength: 8)

                        Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(EmberTheme.accent)
                    }

                    Text(artifact.title.isEmpty ? "Saved note" : artifact.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)
                        .lineLimit(isExpanded ? 4 : 2)
                        .multilineTextAlignment(.leading)

                    if !isExpanded && !previewLine.isEmpty {
                        Text(previewLine)
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                            .lineLimit(1)
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if isExpanded {
                Rectangle()
                    .fill(EmberTheme.border)
                    .frame(height: 1)

                VStack(alignment: .leading, spacing: 12) {
                    MarkdownText(text: artifact.content)
                        .font(.body)
                        .lineSpacing(4)
                        .foregroundStyle(EmberTheme.text)
                        .textSelection(.enabled)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    HStack {
                        Spacer(minLength: 0)
                        Button {
                            UIPasteboard.general.string = artifact.content
                            copiedArtifactKey = key
                            Task {
                                try? await Task.sleep(for: .milliseconds(1600))
                                if copiedArtifactKey == key {
                                    copiedArtifactKey = nil
                                }
                            }
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: isCopied ? "checkmark" : "doc.on.doc")
                                    .font(.caption.weight(.semibold))
                                Text(isCopied ? "Copied" : "Copy")
                                    .font(.caption.weight(.semibold))
                            }
                            .padding(.horizontal, 12)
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
                .padding(16)
            }
        }
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(isExpanded ? EmberTheme.focus : EmberTheme.border, lineWidth: 1)
        )
    }
}

private extension HearthArtifact {
    var stableKey: String {
        id.isEmpty ? "\(title):\(createdAt)" : id
    }
}
