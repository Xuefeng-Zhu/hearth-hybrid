import Foundation
import SwiftUI

/// Hearth Home dashboard screen matching `HomeScreen.kt`, `h1.png`, and `morning.png`:
/// nav title "Home", status chips top-right, large serif date heading, and cards for
/// "Today", "Memory", "Routing", and "Ask Ember" with tab-switching footer links.
struct HomeView: View {
    @Bindable var viewModel: HearthViewModel
    let onOpenChat: (String?) -> Void
    let onOpenReminders: () -> Void
    let onOpenMemory: () -> Void
    let onOpenTimeline: () -> Void

    private var todayHeading: String {
        let formatter = DateFormatter()
        formatter.locale = .autoupdatingCurrent
        formatter.dateFormat = "EEEE, MMMM d"
        return formatter.string(from: Date())
    }

    private var isNightQuietHours: Bool {
        let hour = Calendar.autoupdatingCurrent.component(.hour, from: Date())
        return hour >= 22 || hour < 7
    }

    // MARK: - Read-Only Derived Routing Counts (from route/activity log)

    private var useRemoteRouting: Bool {
        (viewModel.remoteStats?.totalRequests ?? 0) > 0
    }

    private var totalRoutedCount: Int {
        if useRemoteRouting, let remote = viewModel.remoteStats {
            return remote.totalRequests
        }
        return viewModel.localStats.totalRequests
    }

    private var onDeviceRoutedCount: Int {
        if useRemoteRouting, let remote = viewModel.remoteStats {
            return (remote.byActualSide["on_device"] ?? 0) + (remote.byActualSide["offline_fallback"] ?? 0)
        }
        return viewModel.localStats.onDevice + viewModel.localStats.offlineFallback
    }

    private var redactedRoutedCount: Int {
        if useRemoteRouting, let remote = viewModel.remoteStats {
            return remote.byActualSide["redacted_cloud"] ?? 0
        }
        return viewModel.localStats.redactedCloud
    }

    private var cloudDirectRoutedCount: Int {
        if useRemoteRouting, let remote = viewModel.remoteStats {
            return remote.byActualSide["cloud"] ?? 0
        }
        return viewModel.localStats.cloud
    }

    private var onDeviceStatusSummary: (label: String, dot: Color) {
        switch viewModel.onDeviceAvailability {
        case .available:
            return ("Ready on device", EmberTheme.badgeDeviceFG)
        case .modelNotReady:
            return ("Downloading…", EmberTheme.badgeCloudFG)
        case .appleIntelligenceNotEnabled:
            return ("Turned off", EmberTheme.badgeRedactedFG)
        case .deviceNotEligible:
            return ("Unsupported", EmberTheme.badgeRedactedFG)
        case .unavailable:
            return ("Unavailable", EmberTheme.badgeRedactedFG)
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HearthTopBar(title: "Home", viewModel: viewModel)

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        Text(todayHeading)
                            .font(.system(size: 34, weight: .medium, design: .serif))
                            .tracking(-1.0)
                            .foregroundStyle(EmberTheme.text)
                            .padding(.bottom, 4)

                        todayCard
                        memoryCard
                        routingCard
                        askEmberCard
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 20)
                }
                .refreshable {
                    await viewModel.refreshAvailability()
                    await viewModel.refreshSprite()
                }
            }
            .background(EmberTheme.canvas)
            .navigationTitle("Home")
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    // MARK: - 1. Today Card

    private var todayCard: some View {
        HearthHomeCard(
            systemImage: "bell",
            title: "Today",
            primaryFooterLabel: "Open Reminders",
            onPrimaryFooterClick: onOpenReminders,
            secondaryFooterLabel: "Ask about this",
            onSecondaryFooterClick: {
                onOpenChat("Summarize today's reminders and help me plan ahead.")
            },
            onRefreshClick: {
                Task { await viewModel.refreshSprite() }
            }
        ) {
            VStack(alignment: .leading, spacing: 10) {
                if viewModel.reminders.isEmpty || isNightQuietHours {
                    HStack(spacing: 8) {
                        Image(systemName: "moon")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(EmberTheme.accent)

                        Text(isNightQuietHours ? "Quiet hours active" : "Quiet hours · All clear")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.text)

                        Spacer(minLength: 6)

                        Text(isNightQuietHours ? "Until 7:00 AM" : "No alerts due")
                            .font(.caption2)
                            .foregroundStyle(EmberTheme.secondaryText)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 8))
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("Next reminders")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)

                    if viewModel.reminders.isEmpty {
                        Text("No upcoming reminders scheduled.")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                    } else {
                        VStack(alignment: .leading, spacing: 7) {
                            ForEach(Array(viewModel.reminders.prefix(4))) { reminder in
                                Button(action: onOpenReminders) {
                                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                                        Text(Self.formatReminderTime(reminder.dueAt))
                                            .font(.caption)
                                            .foregroundStyle(EmberTheme.muted)

                                        Text(reminder.title)
                                            .font(.subheadline)
                                            .foregroundStyle(EmberTheme.text)
                                            .lineLimit(2)
                                            .multilineTextAlignment(.leading)

                                        Spacer(minLength: 0)
                                    }
                                    .padding(.vertical, 2)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }
        }
    }

    // MARK: - 2. Memory Card

    private var memoryCard: some View {
        let allNotes = viewModel.allHouseholdNotes

        return HearthHomeCard(
            systemImage: "book",
            title: "Memory",
            primaryFooterLabel: "Open Memory",
            onPrimaryFooterClick: onOpenMemory,
            secondaryFooterLabel: "Ask about this",
            onSecondaryFooterClick: {
                onOpenChat("What household notes do you remember about us?")
            },
            onRefreshClick: {
                Task { await viewModel.refreshSprite() }
            }
        ) {
            VStack(alignment: .leading, spacing: 8) {
                HearthMetricRow(
                    value: "\(allNotes.count)",
                    unit: allNotes.count == 1 ? "saved note" : "saved notes"
                )

                VStack(spacing: 0) {
                    HomeDetailRow(
                        label: "Private · On device",
                        value: "\(viewModel.privateNotes.count)",
                        dotColor: EmberTheme.connectionDot
                    )

                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)

                    HomeDetailRow(
                        label: "Synced household",
                        value: !viewModel.spriteOnline && viewModel.syncedNotes.isEmpty
                            ? "Offline"
                            : "\(viewModel.syncedNotes.count)",
                        dotColor: viewModel.spriteOnline ? EmberTheme.accent : EmberTheme.muted
                    )
                }

                if !allNotes.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Latest notes")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(EmberTheme.text)
                            .padding(.top, 2)

                        ForEach(Array(allNotes.prefix(3))) { note in
                            HStack(alignment: .top, spacing: 8) {
                                Circle()
                                    .fill(note.isPrivate ? EmberTheme.accent : EmberTheme.muted)
                                    .frame(width: 5, height: 5)
                                    .padding(.top, 7)

                                Text("\(note.key): \(note.value)")
                                    .font(.subheadline)
                                    .foregroundStyle(EmberTheme.secondaryText)
                                    .lineLimit(2)

                                Spacer(minLength: 0)
                            }
                        }
                    }
                } else {
                    Text("No notes saved yet. Store private codes on device or sync shared family notes.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .padding(.top, 2)
                }
            }
        }
    }

    // MARK: - 3. Routing Card

    private var routingCard: some View {
        let status = onDeviceStatusSummary

        return HearthHomeCard(
            systemImage: "arrow.triangle.branch",
            title: "Routing",
            primaryFooterLabel: "Open Timeline",
            onPrimaryFooterClick: onOpenTimeline,
            secondaryFooterLabel: "Ask about this",
            onSecondaryFooterClick: {
                onOpenChat("Explain how my private notes and complex requests are routed.")
            },
            onRefreshClick: {
                Task {
                    await viewModel.refreshAvailability()
                    await viewModel.refreshSprite()
                }
            }
        ) {
            VStack(alignment: .leading, spacing: 8) {
                HearthMetricRow(
                    value: "\(totalRoutedCount)",
                    unit: totalRoutedCount == 1 ? "routed turn" : "routed turns"
                )

                VStack(spacing: 0) {
                    HomeDetailRow(
                        label: "On device",
                        value: "\(onDeviceRoutedCount)",
                        dotColor: EmberTheme.badgeDeviceFG
                    )

                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)

                    HomeDetailRow(
                        label: "Redacted → Cloud",
                        value: "\(redactedRoutedCount)",
                        dotColor: EmberTheme.badgeRedactedFG
                    )

                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)

                    HomeDetailRow(
                        label: "Cloud",
                        value: "\(cloudDirectRoutedCount)",
                        dotColor: EmberTheme.badgeCloudFG
                    )

                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)

                    Button {
                        Task { await viewModel.refreshAvailability() }
                    } label: {
                        HStack {
                            Text("Apple Intelligence")
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.secondaryText)

                            Spacer(minLength: 8)

                            HStack(spacing: 6) {
                                Circle()
                                    .fill(status.dot)
                                    .frame(width: 7, height: 7)
                                Text(status.label)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(status.dot)
                            }
                        }
                        .padding(.vertical, 6)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    // MARK: - 4. Ask Ember Shortcut Card

    private var askEmberCard: some View {
        HearthHomeCard(
            systemImage: "sparkles",
            title: "Ask Ember",
            primaryFooterLabel: "Open Chat",
            onPrimaryFooterClick: { onOpenChat(nil) },
            secondaryFooterLabel: "Ask about today",
            onSecondaryFooterClick: {
                onOpenChat("Give me a quick morning brief for our household today.")
            }
        ) {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 12) {
                    EmberMascotView(pose: .idle, showGlow: true)
                        .frame(width: 50, height: 50)

                    VStack(alignment: .leading, spacing: 3) {
                        Text("Start a conversation in Main")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(EmberTheme.text)
                        Text("Private notes stay on your iPhone; complex private plans are redacted locally before reaching cloud Gemini.")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                    }
                }

                HStack(spacing: 8) {
                    Button {
                        onOpenChat(nil)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "message")
                                .font(.caption.weight(.semibold))
                            Text("Open Chat")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)

                    Button {
                        onOpenChat("Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.")
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "shield")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.accent)
                            Text("Private note")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.actionText)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.secondaryButtonBorder, lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    // MARK: - Date Formatting

    nonisolated static func formatReminderTime(_ rawISO: String) -> String {
        let trimmed = rawISO.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "Soon" }

        let isoFraction = ISO8601DateFormatter()
        isoFraction.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let isoBasic = ISO8601DateFormatter()
        isoBasic.formatOptions = [.withInternetDateTime]

        guard let date = isoFraction.date(from: trimmed) ?? isoBasic.date(from: trimmed) else {
            return String(trimmed.prefix(16))
        }

        let calendar = Calendar.autoupdatingCurrent
        let formatter = DateFormatter()
        formatter.locale = .autoupdatingCurrent
        formatter.dateFormat = calendar.isDateInToday(date) ? "h:mm a" : "MMM d, h:mm a"
        return formatter.string(from: date)
    }
}

// MARK: - Card & Metric Subviews

private struct HearthHomeCard<Content: View>: View {
    let systemImage: String
    let title: String
    let primaryFooterLabel: String
    let onPrimaryFooterClick: () -> Void
    let secondaryFooterLabel: String
    let onSecondaryFooterClick: () -> Void
    var onRefreshClick: (() -> Void)? = nil
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Card header: tinted icon square + serif title + ellipsis menu
            HStack(spacing: 11) {
                ZStack {
                    RoundedRectangle(cornerRadius: 8)
                        .fill(EmberTheme.accentLight)
                        .frame(width: 36, height: 36)

                    Image(systemName: systemImage)
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                }

                Text(title)
                    .font(.system(size: 20, weight: .semibold, design: .serif))
                    .tracking(-0.4)
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 4)

                Menu {
                    Button(primaryFooterLabel, action: onPrimaryFooterClick)
                    Button(secondaryFooterLabel, action: onSecondaryFooterClick)
                    if let onRefreshClick {
                        Divider()
                        Button("Refresh", systemImage: "arrow.clockwise", action: onRefreshClick)
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(EmberTheme.muted)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("\(title) options")
            }
            .padding(.leading, 16)
            .padding(.trailing, 10)
            .padding(.top, 14)
            .padding(.bottom, 10)

            // Card body
            content()
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.bottom, 14)

            // Card footer
            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            HStack {
                Button(action: onPrimaryFooterClick) {
                    Text(primaryFooterLabel)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.accent)
                        .padding(.vertical, 3)
                }
                .buttonStyle(.plain)

                Spacer(minLength: 8)

                Button(action: onSecondaryFooterClick) {
                    HStack(spacing: 5) {
                        Image(systemName: "message")
                            .font(.system(size: 12, weight: .semibold))
                        Text(secondaryFooterLabel)
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.accent)
                    .padding(.vertical, 3)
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
}

private struct HearthMetricRow: View {
    let value: String
    let unit: String

    var body: some View {
        HStack(alignment: .lastTextBaseline, spacing: 8) {
            Text(value)
                .font(.system(size: 32, weight: .semibold, design: .serif).monospacedDigit())
                .tracking(-0.8)
                .foregroundStyle(EmberTheme.text)

            Text(unit)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.secondaryText)
        }
    }
}

private struct HomeDetailRow: View {
    let label: String
    let value: String
    let dotColor: Color

    var body: some View {
        HStack {
            Text(label)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.secondaryText)

            Spacer(minLength: 8)

            HStack(spacing: 6) {
                Circle()
                    .fill(dotColor)
                    .frame(width: 6, height: 6)
                Text(value)
                    .font(.caption.weight(.semibold).monospacedDigit())
                    .foregroundStyle(EmberTheme.text)
            }
        }
        .padding(.vertical, 6)
    }
}
