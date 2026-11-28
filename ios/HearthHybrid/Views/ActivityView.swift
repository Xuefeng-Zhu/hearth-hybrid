import SwiftUI

/// Routing telemetry dashboard and checkpointed Timeline + Undo feed.
struct ActivityView: View {
    @Bindable var viewModel: HearthViewModel

    private let columns = [
        GridItem(.flexible(), spacing: 10),
        GridItem(.flexible(), spacing: 10),
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    // Routing Log Stats
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("Hybrid Routing Log")
                                .font(.headline)
                                .foregroundStyle(EmberTheme.text)
                            Spacer()
                            Text(viewModel.remoteStats != nil ? "Sprite synced" : "This session")
                                .font(.caption)
                                .foregroundStyle(EmberTheme.textMuted)
                        }

                        LazyVGrid(columns: columns, spacing: 10) {
                            statCard("Total Requests", value: "\(totalRequests)")
                            statCard("On Device", value: "\(onDeviceCount)")
                            statCard("Cloud", value: "\(cloudCount)")
                            statCard("Redacted → Cloud", value: "\(redactedCount)")
                            statCard("Tokens Kept Local", value: "\(tokensKeptLocal)")
                            statCard("Avg Latency (ms)", value: "\(avgLatencyMs)")
                        }
                    }

                    // Timeline Checkpoints + Undo
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Timeline & Undo")
                            .font(.headline)
                            .foregroundStyle(EmberTheme.text)

                        if !viewModel.spriteOnline {
                            Text("Connect to Sprite (\(viewModel.spriteBaseURL)) to view and undo checkpoints.")
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.textMuted)
                                .padding(14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(EmberTheme.border, lineWidth: 1)
                                )
                        } else if viewModel.timeline.isEmpty {
                            Text("No timeline checkpoints yet.")
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.textMuted)
                                .padding(14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(EmberTheme.border, lineWidth: 1)
                                )
                        } else {
                            ForEach(viewModel.timeline) { event in
                                HStack(alignment: .top, spacing: 10) {
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(event.summary.isEmpty ? "\(event.action) \(event.entityType)" : event.summary)
                                            .font(.subheadline.weight(.semibold))
                                            .foregroundStyle(EmberTheme.text)
                                        Text("\(event.entityType) · \(event.createdAt)")
                                            .font(.caption)
                                            .foregroundStyle(EmberTheme.textMuted)
                                    }
                                    Spacer()
                                    if event.undone {
                                        RouteBadgeView(label: "Undone", style: .offlineFallback)
                                    } else {
                                        Button("Undo") {
                                            Task { await viewModel.undoCheckpoint(id: event.id) }
                                        }
                                        .font(.caption.weight(.semibold))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(EmberTheme.surfaceWarm, in: Capsule())
                                        .foregroundStyle(EmberTheme.ember)
                                        .buttonStyle(.plain)
                                    }
                                }
                                .padding(12)
                                .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(EmberTheme.border, lineWidth: 1)
                                )
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(EmberTheme.background)
            .navigationTitle("Activity")
            .refreshable {
                await viewModel.refreshSprite()
            }
        }
    }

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
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.textMuted)
            Text(value)
                .font(.title2.weight(.bold).monospacedDigit())
                .foregroundStyle(EmberTheme.text)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}
