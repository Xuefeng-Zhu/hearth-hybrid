import Foundation
import Helpers
import SwiftUI

/// Hearth Home dashboard screen matching `HomeScreen.kt`, `h1.png`, and `morning.png`:
/// nav title "Home", status chips top-right, large serif date heading, and cards for
/// "Today", "Goals", "Weather", "Feed", "Inbox", "Memory", "Routing", and "Ask Ember".
struct HomeView: View {
    @Bindable var viewModel: HearthViewModel
    let onOpenChat: (String?) -> Void
    var onOpenInbox: (String?) -> Void = { _ in }
    var onAskAboutInboxMessage: (InboxMessageSummary) -> Void = { _ in }
    let onOpenReminders: () -> Void
    let onOpenMemory: () -> Void
    let onOpenSettings: () -> Void

    @State private var newGoalTitle: String = ""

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
                        goalsCard
                        weatherCard
                        feedCard
                        if viewModel.showEmail {
                            inboxCard
                        }
                        memoryCard
                        routingCard
                        askEmberCard
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 20)
                }
                .scrollDismissesKeyboard(.interactively)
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
        let now = Date()
        let upcomingReminders = viewModel.reminders.filter { reminder in
            guard reminder.status == "scheduled",
                  let due = HearthHelpers.parseISODate(reminder.dueAt)
            else { return false }
            return due > now
        }

        return HearthHomeCard(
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
                if upcomingReminders.isEmpty || isNightQuietHours {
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

                    if upcomingReminders.isEmpty {
                        Text("No upcoming reminders scheduled.")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                    } else {
                        VStack(alignment: .leading, spacing: 7) {
                            ForEach(upcomingReminders.prefix(4)) { reminder in
                                let repeatLabel = HearthHelpers.formatRepeatLabel(reminder.repeatRule)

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

                                        if !repeatLabel.isEmpty {
                                            Text(repeatLabel)
                                                .font(.caption2.weight(.medium))
                                                .foregroundStyle(EmberTheme.accent)
                                        }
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

    // MARK: - 2. Goals Card (Progress Bars, Add, +10% Progress, Done)

    private var goalsCard: some View {
        let canAdd = !newGoalTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty

        return HearthHomeCard(
            systemImage: "target",
            title: "Goals",
            primaryFooterLabel: "Refresh goals",
            onPrimaryFooterClick: {
                Task { await viewModel.refreshGoalsQuietly() }
            },
            secondaryFooterLabel: "Ask about goals",
            onSecondaryFooterClick: {
                onOpenChat("Help us break down our current household goals into next steps.")
            },
            onRefreshClick: {
                Task { await viewModel.refreshGoalsQuietly() }
            }
        ) {
            VStack(alignment: .leading, spacing: 12) {
                // Quick Add Goal row
                HStack(spacing: 8) {
                    TextField("Add a household goal…", text: $newGoalTitle)
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.text)
                        .tint(EmberTheme.accent)
                        .submitLabel(.done)
                        .onSubmit {
                            submitNewGoal()
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                        )

                    Button {
                        submitNewGoal()
                    } label: {
                        Text("Add")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.onSolid)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(
                                canAdd ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.45),
                                in: RoundedRectangle(cornerRadius: 8)
                            )
                    }
                    .buttonStyle(.plain)
                    .disabled(!canAdd)
                }

                if viewModel.isLoadingGoals && viewModel.goals.isEmpty {
                    HStack(spacing: 8) {
                        ProgressView()
                            .controlSize(.small)
                            .tint(EmberTheme.accent)
                        Text("Loading goals…")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                    }
                } else if viewModel.goals.isEmpty {
                    Text("No household goals yet. Add one above to track progress together.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                } else {
                    VStack(alignment: .leading, spacing: 10) {
                        ForEach(viewModel.goals) { goal in
                            let clamped = HearthHelpers.clampGoalProgress(goal.progress)

                            VStack(alignment: .leading, spacing: 6) {
                                HStack(alignment: .firstTextBaseline, spacing: 6) {
                                    Text(goal.title)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(goal.done ? EmberTheme.muted : EmberTheme.text)
                                        .strikethrough(goal.done)
                                        .lineLimit(2)

                                    Spacer(minLength: 4)

                                    Text("\(clamped)%")
                                        .font(.caption.weight(.semibold).monospacedDigit())
                                        .foregroundStyle(goal.done ? EmberTheme.badgeDeviceFG : EmberTheme.secondaryText)
                                }

                                ProgressView(value: Double(clamped), total: 100.0)
                                    .tint(goal.done ? EmberTheme.badgeDeviceFG : EmberTheme.accentFill)

                                HStack(spacing: 8) {
                                    if let target = goal.targetDate, !target.isEmpty {
                                        Text("Target: \(target)")
                                            .font(.caption2)
                                            .foregroundStyle(EmberTheme.muted)
                                    }

                                    Spacer(minLength: 4)

                                    Button {
                                        Task { await viewModel.incrementGoalProgress(goal) }
                                    } label: {
                                        Text("+10%")
                                            .font(.caption2.weight(.semibold))
                                            .foregroundStyle(EmberTheme.actionText)
                                            .padding(.horizontal, 9)
                                            .padding(.vertical, 5)
                                            .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 6))
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 6)
                                                    .stroke(EmberTheme.secondaryButtonBorder, lineWidth: 1)
                                            )
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(goal.done || clamped >= 100)
                                    .opacity(goal.done || clamped >= 100 ? 0.5 : 1.0)

                                    Button {
                                        Task { await viewModel.markGoalDone(goal) }
                                    } label: {
                                        HStack(spacing: 4) {
                                            Image(systemName: goal.done ? "checkmark.circle.fill" : "checkmark")
                                                .font(.system(size: 10, weight: .semibold))
                                            Text("Done")
                                                .font(.caption2.weight(.semibold))
                                        }
                                        .foregroundStyle(goal.done ? EmberTheme.badgeDeviceFG : EmberTheme.onSolid)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(
                                            goal.done ? EmberTheme.badgeDeviceBG : EmberTheme.accentFill,
                                            in: RoundedRectangle(cornerRadius: 6)
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 6)
                                                .stroke(goal.done ? EmberTheme.badgeDeviceBorder : .clear, lineWidth: 1)
                                        )
                                    }
                                    .buttonStyle(.plain)

                                    Button {
                                        Task { await viewModel.deleteGoal(goal) }
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(.system(size: 11, weight: .medium))
                                            .foregroundStyle(EmberTheme.muted)
                                            .frame(width: 24, height: 24)
                                            .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("Delete goal \(goal.title)")
                                }
                            }
                            .padding(10)
                            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 10))
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(EmberTheme.border, lineWidth: 1)
                            )
                        }
                    }
                }
            }
        }
    }

    private func submitNewGoal() {
        let title = newGoalTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !title.isEmpty else { return }
        newGoalTitle = ""
        Task {
            await viewModel.addGoal(title: title)
        }
    }

    // MARK: - 3. Weather Card (default Redmond 47.68, -122.15)

    private var weatherCard: some View {
        let currentCode = viewModel.weather?.current?.weatherCode
        let weatherSymbol = HearthHelpers.wmoCodeToSymbolName(currentCode)
        let rawLocation = viewModel.weatherLocationLabel.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedLocation = rawLocation.isEmpty ? HearthHelpers.defaultWeatherLabel : rawLocation

        return HearthHomeCard(
            systemImage: weatherSymbol,
            title: "Weather",
            primaryFooterLabel: "Refresh forecast",
            onPrimaryFooterClick: {
                Task { await viewModel.refreshWeather() }
            },
            secondaryFooterLabel: "Ask about this",
            onSecondaryFooterClick: {
                onOpenChat("What should we wear and plan around today's weather?")
            },
            onRefreshClick: {
                Task { await viewModel.refreshWeather() }
            }
        ) {
            if !viewModel.isOnline && viewModel.weather == nil {
                Text("Connect Sprite backend to load local weather.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            } else if viewModel.isLoadingWeather && viewModel.weather == nil {
                HStack(spacing: 10) {
                    ProgressView()
                        .controlSize(.small)
                        .tint(EmberTheme.accent)
                    Text("Checking local forecast…")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                }
            } else if let error = viewModel.weatherError, viewModel.weather == nil {
                Text(error)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            } else if let weather = viewModel.weather, let current = weather.current {
                let tempText = current.temperature.map { "\(Int($0.rounded()))\(weather.tempUnit)" } ?? "—"
                let condText = HearthHelpers.wmoCodeToText(current.weatherCode)
                let windText = current.windSpeed.map { "Wind \(Int($0.rounded())) \(weather.windUnit)" }
                let forecastDays = Array(weather.daily.prefix(3))

                VStack(alignment: .leading, spacing: 10) {
                    Text(resolvedLocation)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(EmberTheme.muted)

                    HStack(alignment: .center, spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(tempText)
                                .font(.system(size: 32, weight: .semibold, design: .serif).monospacedDigit())
                                .tracking(-0.8)
                                .foregroundStyle(EmberTheme.text)

                            Text(condText)
                                .font(.subheadline)
                                .foregroundStyle(EmberTheme.secondaryText)
                        }

                        Spacer(minLength: 8)

                        VStack(alignment: .trailing, spacing: 3) {
                            HStack(spacing: 5) {
                                Image(systemName: weatherSymbol)
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(EmberTheme.accent)
                                Text(condText)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(EmberTheme.text)
                            }

                            if let windText, !windText.isEmpty {
                                Text(windText)
                                    .font(.caption2)
                                    .foregroundStyle(EmberTheme.muted)
                            }
                        }
                    }

                    if !forecastDays.isEmpty {
                        VStack(spacing: 0) {
                            ForEach(Array(forecastDays.enumerated()), id: \.element.id) { idx, day in
                                if idx > 0 {
                                    Rectangle()
                                        .fill(EmberTheme.border)
                                        .frame(height: 1)
                                }

                                let dayLabel = Self.formatForecastDayLabel(day.date, index: idx)
                                let dayCondition = HearthHelpers.wmoCodeToText(day.weatherCode)
                                let hiLo: String = {
                                    guard let hi = day.tempMax, let lo = day.tempMin else { return "" }
                                    return "\(Int(hi.rounded()))° / \(Int(lo.rounded()))°"
                                }()

                                HStack(spacing: 8) {
                                    Text(dayLabel)
                                        .font(.caption.weight(.medium))
                                        .foregroundStyle(EmberTheme.muted)
                                        .frame(width: 56, alignment: .leading)

                                    Text(dayCondition)
                                        .font(.subheadline)
                                        .foregroundStyle(EmberTheme.secondaryText)
                                        .lineLimit(1)

                                    Spacer(minLength: 4)

                                    if !hiLo.isEmpty {
                                        Text(hiLo)
                                            .font(.caption.weight(.semibold).monospacedDigit())
                                            .foregroundStyle(EmberTheme.text)
                                    }
                                }
                                .padding(.vertical, 6)
                            }
                        }
                    }
                }
            } else {
                Text("Weather forecast unavailable right now.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            }
        }
    }

    // MARK: - 4. Feed Card (Default Topics: "family activities Seattle", "AI news")

    private var feedCard: some View {
        HearthHomeCard(
            systemImage: "newspaper",
            title: "Feed",
            primaryFooterLabel: "Refresh feed",
            onPrimaryFooterClick: {
                Task { await viewModel.refreshFeedQuietly() }
            },
            secondaryFooterLabel: "Ask about feed",
            onSecondaryFooterClick: {
                let joined = viewModel.feedTopics.joined(separator: " and ")
                onOpenChat("Summarize highlights for \(joined).")
            },
            onRefreshClick: {
                Task { await viewModel.refreshFeedQuietly() }
            }
        ) {
            VStack(alignment: .leading, spacing: 10) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(viewModel.feedTopics, id: \.self) { topic in
                            Text(topic)
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(EmberTheme.accent)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 4)
                                .background(EmberTheme.accentLight, in: Capsule())
                        }
                    }
                }

                if viewModel.isLoadingFeed && viewModel.feedSections.isEmpty {
                    HStack(spacing: 8) {
                        ProgressView()
                            .controlSize(.small)
                            .tint(EmberTheme.accent)
                        Text("Loading topic feed…")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                    }
                } else if viewModel.feedSections.isEmpty {
                    Text(
                        viewModel.isOnline
                            ? "No feed items right now. Tap Refresh feed to check again."
                            : "Connect Sprite backend to load household topic feeds."
                    )
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
                } else {
                    VStack(alignment: .leading, spacing: 12) {
                        ForEach(viewModel.feedSections) { section in
                            let safeLinks = section.results.compactMap { item -> (WebSearchItem, URL)? in
                                let trimmed = item.url.trimmingCharacters(in: .whitespacesAndNewlines)
                                guard HearthHelpers.isSafeWebURL(trimmed), let url = URL(string: trimmed) else {
                                    return nil
                                }
                                return (item, url)
                            }

                            if !safeLinks.isEmpty {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text(section.topic)
                                        .font(.footnote.weight(.semibold))
                                        .foregroundStyle(EmberTheme.text)

                                    ForEach(Array(safeLinks.prefix(3).enumerated()), id: \.offset) { _, pair in
                                        let item = pair.0
                                        let url = pair.1
                                        let host = HearthHelpers.extractHostLabel(url.absoluteString)
                                        let displayTitle = item.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                            ? (host.isEmpty ? url.absoluteString : host)
                                            : item.title

                                        Link(destination: url) {
                                            HStack(alignment: .top, spacing: 8) {
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(displayTitle)
                                                        .font(.subheadline.weight(.medium))
                                                        .foregroundStyle(EmberTheme.text)
                                                        .lineLimit(2)
                                                        .multilineTextAlignment(.leading)

                                                    if !host.isEmpty {
                                                        Text(host)
                                                            .font(.caption2)
                                                            .foregroundStyle(EmberTheme.muted)
                                                    }
                                                }

                                                Spacer(minLength: 4)

                                                Image(systemName: "arrow.up.right")
                                                    .font(.system(size: 11, weight: .semibold))
                                                    .foregroundStyle(EmberTheme.accent)
                                                    .padding(.top, 3)
                                            }
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 8)
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 9))
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 9)
                                                    .stroke(EmberTheme.border, lineWidth: 1)
                                            )
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // MARK: - 5. Inbox Card (latest 3, tap -> Inbox tab)

    private var inboxCard: some View {
        HearthHomeCard(
            systemImage: "tray",
            title: "Inbox",
            primaryFooterLabel: "Open Inbox",
            onPrimaryFooterClick: { onOpenInbox(nil) },
            secondaryFooterLabel: "Ask about this",
            onSecondaryFooterClick: {
                if let latest = viewModel.inboxMessages.first {
                    onAskAboutInboxMessage(latest)
                } else {
                    onOpenInbox(nil)
                }
            },
            onRefreshClick: {
                Task { await viewModel.refreshInbox() }
            }
        ) {
            if !viewModel.isOnline && viewModel.inboxMessages.isEmpty {
                Button {
                    onOpenInbox(nil)
                } label: {
                    Text("Connect Sprite backend to check household mail.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } else if viewModel.inboxDisabled {
                Button {
                    onOpenInbox(nil)
                } label: {
                    Text("Email is turned off on this server")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } else if viewModel.isLoadingInbox && viewModel.inboxMessages.isEmpty {
                HStack(spacing: 10) {
                    ProgressView()
                        .controlSize(.small)
                        .tint(EmberTheme.accent)
                    Text("Checking household inbox…")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                }
            } else if let error = viewModel.inboxError, viewModel.inboxMessages.isEmpty {
                Button {
                    onOpenInbox(nil)
                } label: {
                    Text(error)
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } else if viewModel.inboxMessages.isEmpty {
                Button {
                    onOpenInbox(nil)
                } label: {
                    Text("Inbox is calm — no messages yet.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } else {
                VStack(alignment: .leading, spacing: 8) {
                    Button {
                        onOpenInbox(nil)
                    } label: {
                        HearthMetricRow(
                            value: "\(viewModel.inboxMessages.count)",
                            unit: viewModel.inboxMessages.count == 1 ? "message" : "messages"
                        )
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)

                    VStack(alignment: .leading, spacing: 7) {
                        ForEach(Array(viewModel.inboxMessages.prefix(3))) { message in
                            let sender = HearthHelpers.formatSenderName(message.from)
                            let rawSubject = message.subject.trimmingCharacters(in: .whitespacesAndNewlines)
                            let subject = rawSubject.isEmpty ? "(No subject)" : rawSubject
                            let relTime = HearthHelpers.formatRelativeTime(message.timestamp)
                            let timeLabel = relTime.isEmpty ? "Mail" : relTime

                            Button {
                                onOpenInbox(message.id)
                            } label: {
                                HStack(alignment: .firstTextBaseline, spacing: 8) {
                                    Text(timeLabel)
                                        .font(.caption)
                                        .foregroundStyle(EmberTheme.muted)

                                    Text("\(sender): \(subject)")
                                        .font(.subheadline)
                                        .foregroundStyle(EmberTheme.text)
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)

                                    Spacer(minLength: 0)
                                }
                                .padding(.vertical, 3)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
    }

    // MARK: - 6. Memory Card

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

    // MARK: - 7. Routing Card

    private var routingCard: some View {
        let status = onDeviceStatusSummary

        return HearthHomeCard(
            systemImage: "arrow.triangle.branch",
            title: "Routing",
            primaryFooterLabel: "Open Settings",
            onPrimaryFooterClick: onOpenSettings,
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

    // MARK: - 8. Ask Ember Shortcut Card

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
                        Text("Start a conversation in \(viewModel.currentThreadTitle)")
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

    nonisolated static func formatForecastDayLabel(_ dateString: String, index: Int) -> String {
        if index == 0 { return "Today" }
        let trimmed = dateString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }

        let parser = DateFormatter()
        parser.locale = Locale(identifier: "en_US_POSIX")
        parser.dateFormat = "yyyy-MM-dd"
        if let date = parser.date(from: trimmed) {
            let output = DateFormatter()
            output.locale = .autoupdatingCurrent
            output.dateFormat = "EEE"
            return output.string(from: date)
        }
        return String(trimmed.prefix(10))
    }

    nonisolated static func formatReminderTime(_ rawISO: String) -> String {
        let trimmed = rawISO.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "Soon" }

        guard let date = HearthHelpers.parseISODate(trimmed) else {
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

            content()
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.bottom, 14)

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
