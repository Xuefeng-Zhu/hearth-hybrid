import SwiftUI

/// Routing telemetry dashboard and checkpointed Timeline + Undo feed,
/// matching Hearth's `web/src/style.css` and Android's `ActivityScreen.kt`.
struct ActivityView: View {
    @Bindable var viewModel: HearthViewModel

    private let columns = [
        GridItem(.flexible(), spacing: 10),
        GridItem(.flexible(), spacing: 10),
    ]

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                topBar

                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        sectionIntro
                        routingLogSection
                        timelineSection
                    }
                    .padding(16)
                }
                .refreshable {
                    await viewModel.refreshSprite()
                }
            }
            .background(EmberTheme.canvas)
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    // MARK: - Header & Section Intro

    private var topBar: some View {
        VStack(spacing: 0) {
            HStack {
                Text("Activity")
                    .font(.headline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer()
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
                    .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.secondaryButtonBorder, lineWidth: 1)
                    )
                    .foregroundStyle(EmberTheme.actionText)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(EmberTheme.paper)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)
        }
    }

    private var sectionIntro: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Timeline & Routing Log")
                .font(.system(size: 28, weight: .medium, design: .serif))
                .tracking(-0.6)
                .foregroundStyle(EmberTheme.text)
            Text(
                viewModel.remoteStats != nil
                    ? "Checkpointed writes on Sprite and visible hybrid routing telemetry."
                    : "Local session routing telemetry — connect Sprite to sync checkpoints."
            )
            .font(.subheadline)
            .foregroundStyle(EmberTheme.muted)
        }
    }

    // MARK: - Routing Stats Grid

    private var routingLogSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Routing Log")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer()
                Text(viewModel.remoteStats != nil ? "Sprite synced" : "This session")
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)
            }

            LazyVGrid(columns: columns, spacing: 10) {
                statCard("Total routed", value: "\(totalRequests)")
                statCard("On device", value: "\(onDeviceCount)")
                statCard("Cloud", value: "\(cloudCount)")
                statCard("Redacted → Cloud", value: "\(redactedCount)")
                statCard("Tokens kept local", value: "\(tokensKeptLocal)")
                statCard("Avg latency", value: "\(avgLatencyMs)ms")
            }
        }
    }

    // MARK: - Timeline Checkpoints + Undo

    private var timelineSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Timeline Checkpoints (\(viewModel.timeline.count))")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(EmberTheme.text)

            if !viewModel.spriteOnline {
                VStack(spacing: 10) {
                    EmberMascotView(pose: .idle, showGlow: false)
                        .frame(width: 64)
                    Text("Connect to Sprite (\(viewModel.spriteBaseURL)) to view and undo checkpoints.")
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
            } else if viewModel.timeline.isEmpty {
                VStack(spacing: 10) {
                    EmberMascotView(pose: .idle, showGlow: false)
                        .frame(width: 64)
                    Text("No timeline checkpoints yet. Synced notes and reminders saved to Sprite appear here with one-tap Undo.")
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
                ForEach(viewModel.timeline) { event in
                    HStack(alignment: .center, spacing: 10) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(event.summary.isEmpty ? "\(event.action) \(event.entityType)" : event.summary)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(EmberTheme.text)
                            Text("\(event.entityType) · \(event.createdAt)")
                                .font(.caption)
                                .foregroundStyle(EmberTheme.muted)
                        }

                        Spacer()

                        if event.undone {
                            RouteBadgeView(label: "Undone", style: .offlineFallback)
                        } else {
                            Button {
                                Task { await viewModel.undoCheckpoint(id: event.id) }
                            } label: {
                                HStack(spacing: 4) {
                                    Image(systemName: "arrow.uturn.backward")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(EmberTheme.accent)
                                    Text("Undo")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(EmberTheme.actionText)
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 8))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(EmberTheme.secondaryButtonBorder, lineWidth: 1)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(14)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12)
                            .stroke(EmberTheme.border, lineWidth: 1)
                    )
                }
            }
        }
    }

    // MARK: - Computed Metrics

    private var totalRequests: Int {
        viewModel.remoteStats?.totalRequests ?? viewModel.localStats.totalRequests
    }

    private var onDeviceCount: Int {
        if let remote = viewModel.remoteStats {
            return (remote.byActualSide["on_device"] ?? 0) + (remote.byActualSide["offline_fallback"] ?? 0)
        }
        return viewModel.localStats.onDevice + viewModel.localStats.offlineFallback
    }

    private var cloudCount: Int {
        if let remote = viewModel.remoteStats {
            return remote.byActualSide["cloud"] ?? 0
        }
        return viewModel.localStats.cloud
    }

    private var redactedCount: Int {
        if let remote = viewModel.remoteStats {
            return remote.byActualSide["redacted_cloud"] ?? 0
        }
        return viewModel.localStats.redactedCloud
    }

    private var tokensKeptLocal: Int {
        viewModel.remoteStats?.tokensKeptLocal ?? viewModel.localStats.tokensKeptLocal
    }

    private var avgLatencyMs: Int {
        if let remote = viewModel.remoteStats {
            return Int(remote.avgLatencyMs.rounded())
        }
        return viewModel.localStats.avgLatencyMs
    }

    @ViewBuilder
    private func statCard(_ title: String, value: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.muted)
            Text(value)
                .font(.system(size: 28, weight: .medium, design: .serif).monospacedDigit())
                .tracking(-0.5)
                .foregroundStyle(EmberTheme.timelineNumber)
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}
