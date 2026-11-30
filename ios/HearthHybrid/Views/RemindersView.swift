import Helpers
import SwiftUI

private enum ReminderRepeatOption: String, CaseIterable, Identifiable {
    case none
    case daily
    case weekdays
    case weekly
    case monthly

    var id: String { rawValue }

    var label: String {
        switch self {
        case .none: return "Does not repeat"
        case .daily: return "Daily"
        case .weekdays: return "Weekdays"
        case .weekly: return "Weekly"
        case .monthly: return "Monthly"
        }
    }
}

/// Scheduled reminders synced through the Sprite API, with Cancel for scheduled items,
/// History `DisclosureGroup` for fired runs, `.searchable` filtering, and strictly on-device prep summaries.
struct RemindersView: View {
    @Bindable var viewModel: HearthViewModel

    @State private var titleText: String = ""
    @State private var bodyText: String = ""
    @State private var dueDate: Date = Date().addingTimeInterval(3600)
    @State private var repeatSelection: ReminderRepeatOption = .none
    @State private var isScheduling: Bool = false
    @State private var searchQuery: String = ""
    @State private var isHistoryExpanded: Bool = false

    private var showingPrepSheet: Binding<Bool> {
        Binding(
            get: { viewModel.prepTitle != nil },
            set: { shown in
                if !shown {
                    viewModel.prepTitle = nil
                    viewModel.prepSummary = nil
                }
            }
        )
    }

    private var canSchedule: Bool {
        !isScheduling
            && viewModel.spriteOnline
            && !titleText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private var filteredReminders: [SpriteReminder] {
        HearthHelpers.filterItems(viewModel.reminders, query: searchQuery) { reminder in
            [
                reminder.title,
                reminder.body,
                reminder.status,
                HearthHelpers.formatRepeatLabel(reminder.repeatRule),
            ]
        }
    }

    private var filteredRuns: [ReminderRun] {
        HearthHelpers.filterItems(viewModel.reminderRuns, query: searchQuery) { run in
            [
                run.title,
                run.channel,
                run.firedAt,
                run.delivered ? "delivered" : "pending",
            ]
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HearthTopBar(title: "Reminders", viewModel: viewModel)

                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        sectionIntro
                        searchFilterField
                        scheduleCard
                        remindersSection
                        historySection
                    }
                    .padding(16)
                }
                .scrollDismissesKeyboard(.interactively)
                .refreshable {
                    await viewModel.refreshSprite()
                }
            }
            .background(EmberTheme.canvas)
            .navigationTitle("Reminders")
            .searchable(text: $searchQuery, prompt: "Search reminders")
            .toolbar(.hidden, for: .navigationBar)
            .task {
                if viewModel.reminderRuns.isEmpty && viewModel.isOnline {
                    await viewModel.refreshReminderRunsQuietly()
                }
            }
            .onChange(of: isHistoryExpanded) { _, expanded in
                if expanded && viewModel.reminderRuns.isEmpty && viewModel.isOnline {
                    Task { await viewModel.refreshReminderRunsQuietly() }
                }
            }
            .sheet(isPresented: showingPrepSheet) {
                prepSheet
                    .presentationDetents([.medium])
            }
        }
    }

    // MARK: - Header & Search

    private var sectionIntro: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Reminders")
                    .font(.system(size: 28, weight: .medium, design: .serif))
                    .tracking(-0.6)
                    .foregroundStyle(EmberTheme.text)
                Text("Schedule upcoming household reminders synced through your Sprite backend.")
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

    private var searchFilterField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(EmberTheme.muted)

            TextField("Search reminders…", text: $searchQuery)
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
                .accessibilityLabel("Clear reminder search")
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

    // MARK: - Schedule Reminder Card

    private var scheduleCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 5) {
                Text("Title")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
                TextField("e.g. Soccer pickup", text: $titleText)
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
                Text("Details")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
                TextField("Optional details", text: $bodyText)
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

            DatePicker(
                selection: $dueDate,
                displayedComponents: [.date, .hourAndMinute]
            ) {
                Text("Due")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)
            }
            .tint(EmberTheme.accent)

            HStack {
                Text("Repeat")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)

                Spacer()

                Picker("Repeat", selection: $repeatSelection) {
                    ForEach(ReminderRepeatOption.allCases) { option in
                        Text(option.label).tag(option)
                    }
                }
                .pickerStyle(.menu)
                .tint(EmberTheme.accent)
            }

            HStack {
                Spacer()
                Button {
                    Task { await schedule() }
                } label: {
                    HStack(spacing: 6) {
                        if isScheduling {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.onSolid)
                        }
                        Text("Schedule reminder")
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.onSolid)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 9)
                    .background(
                        canSchedule ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.45),
                        in: RoundedRectangle(cornerRadius: 8)
                    )
                }
                .buttonStyle(.plain)
                .disabled(!canSchedule)
            }
        }
        .padding(16)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - Reminders List

    private var remindersSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Scheduled (\(filteredReminders.count))")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(EmberTheme.text)

            if !viewModel.spriteOnline {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Sprite backend unreachable")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(EmberTheme.warnFG)
                    Text("Check SPRITE_URL (\(viewModel.spriteBaseURL)) in Info.plist or tap Refresh.")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.warnFG)
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(EmberTheme.warnBG, in: RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(EmberTheme.warnBorder, lineWidth: 1)
                )
            } else if viewModel.reminders.isEmpty {
                VStack(spacing: 10) {
                    EmberMascotView(pose: .idle, showGlow: false)
                        .frame(width: 64)
                    Text("No scheduled reminders yet. Schedule one above to sync across devices.")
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
            } else if filteredReminders.isEmpty {
                VStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 18, weight: .medium))
                        .foregroundStyle(EmberTheme.muted)
                    Text("No reminders match \"\(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines))\".")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .multilineTextAlignment(.center)
                }
                .padding(20)
                .frame(maxWidth: .infinity)
                .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(EmberTheme.border, lineWidth: 1)
                )
            } else {
                ForEach(filteredReminders) { reminder in
                    reminderCard(reminder)
                }
            }
        }
    }

    @ViewBuilder
    private func reminderCard(_ reminder: SpriteReminder) -> some View {
        let repeatLabel = HearthHelpers.formatRepeatLabel(reminder.repeatRule)
        let normalizedStatus = reminder.status.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let isScheduled = normalizedStatus == "scheduled"
        let isCancelling = viewModel.cancellingReminderIDs.contains(reminder.id)

        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Text(reminder.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer(minLength: 4)

                if !repeatLabel.isEmpty {
                    HStack(spacing: 4) {
                        Image(systemName: "repeat")
                            .font(.system(size: 10, weight: .semibold))
                        Text(repeatLabel)
                            .font(.system(size: 10.5, weight: .semibold))
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(EmberTheme.badgePrivateBG, in: Capsule())
                    .overlay(
                        Capsule()
                            .stroke(EmberTheme.badgePrivateBorder, lineWidth: 1)
                    )
                    .foregroundStyle(EmberTheme.badgePrivateFG)
                }

                RouteBadgeView(
                    label: reminder.status.capitalized,
                    style: normalizedStatus == "cancelled" ? .offlineFallback : .onDevice
                )
            }

            if !reminder.body.isEmpty {
                Text(reminder.body)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.secondaryText)
            }

            HStack(spacing: 8) {
                Text("Due: \(formatISODate(reminder.dueAt))")
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)

                Spacer(minLength: 4)

                if isScheduled {
                    Button(role: .destructive) {
                        Task { await viewModel.cancelReminder(reminder) }
                    } label: {
                        HStack(spacing: 4) {
                            if isCancelling {
                                ProgressView()
                                    .controlSize(.mini)
                                    .tint(EmberTheme.errorFG)
                            } else {
                                Image(systemName: "xmark")
                                    .font(.system(size: 10, weight: .bold))
                            }
                            Text(isCancelling ? "Cancelling…" : "Cancel")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.errorFG)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(EmberTheme.errorBG, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.errorBorder, lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(isCancelling)
                }

                Button {
                    Task { await viewModel.prepareReminderOnDevice(reminder) }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "sparkles")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.accent)
                        Text("Prep on device")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.actionText)
                    }
                    .padding(.horizontal, 11)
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
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - History DisclosureGroup (Runs)

    private var historySection: some View {
        DisclosureGroup(isExpanded: $isHistoryExpanded) {
            VStack(alignment: .leading, spacing: 10) {
                if viewModel.isLoadingReminderRuns && viewModel.reminderRuns.isEmpty {
                    HStack(spacing: 8) {
                        ProgressView()
                            .controlSize(.small)
                            .tint(EmberTheme.accent)
                        Text("Loading reminder run history…")
                            .font(.caption)
                            .foregroundStyle(EmberTheme.muted)
                    }
                    .padding(.top, 8)
                } else if viewModel.reminderRuns.isEmpty {
                    Text("No reminder runs recorded yet.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .padding(.top, 8)
                } else if filteredRuns.isEmpty {
                    Text("No reminder runs match \"\(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines))\".")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .padding(.top, 8)
                } else {
                    ForEach(filteredRuns) { run in
                        reminderRunRow(run)
                    }
                }
            }
            .padding(.top, 8)
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "clock.arrow.circlepath")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.accent)
                Text("History (\(filteredRuns.count))")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer(minLength: 0)
            }
        }
        .tint(EmberTheme.accent)
        .padding(16)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    @ViewBuilder
    private func reminderRunRow(_ run: ReminderRun) -> some View {
        let firedText = run.firedAt.isEmpty ? "Unknown time" : formatISODate(run.firedAt)
        let channelText = run.channel.trimmingCharacters(in: .whitespacesAndNewlines)

        HStack(alignment: .center, spacing: 10) {
            VStack(alignment: .leading, spacing: 3) {
                Text(run.title.isEmpty ? "Reminder" : run.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Text(channelText.isEmpty ? "Fired: \(firedText)" : "Fired: \(firedText) · \(channelText)")
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)
            }

            Spacer(minLength: 4)

            RouteBadgeView(
                label: run.delivered ? "Delivered" : "Pending",
                style: run.delivered ? .onDevice : .offlineFallback,
                compact: true
            )
        }
        .padding(12)
        .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 10))
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - On-Device Prep Sheet

    private var prepSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    RouteBadgeView(label: "On device", style: .onDevice)

                    VStack(alignment: .leading, spacing: 10) {
                        if viewModel.isPreparingReminder {
                            HStack(spacing: 8) {
                                ProgressView()
                                    .tint(EmberTheme.accent)
                                Text("Running on-device prep summary…")
                                    .font(.subheadline)
                                    .foregroundStyle(EmberTheme.muted)
                            }
                        } else if let summary = viewModel.prepSummary {
                            Text(summary)
                                .font(.body)
                                .foregroundStyle(EmberTheme.text)
                                .textSelection(.enabled)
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
                .padding(16)
            }
            .background(EmberTheme.canvas)
            .navigationTitle(viewModel.prepTitle ?? "Prep Summary")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { showingPrepSheet.wrappedValue = false }
                        .foregroundStyle(EmberTheme.accent)
                }
            }
        }
    }

    private func schedule() async {
        isScheduling = true
        defer { isScheduling = false }
        let ok = await viewModel.scheduleReminder(
            title: titleText,
            body: bodyText,
            dueAt: dueDate,
            repeatRule: repeatSelection.rawValue
        )
        if ok {
            titleText = ""
            bodyText = ""
            dueDate = Date().addingTimeInterval(3600)
            repeatSelection = .none
        }
    }

    private func formatISODate(_ iso: String) -> String {
        let parser = ISO8601DateFormatter()
        parser.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = parser.date(from: iso) {
            return date.formatted(date: .abbreviated, time: .shortened)
        }
        parser.formatOptions = [.withInternetDateTime]
        if let date = parser.date(from: iso) {
            return date.formatted(date: .abbreviated, time: .shortened)
        }
        return iso
    }
}
