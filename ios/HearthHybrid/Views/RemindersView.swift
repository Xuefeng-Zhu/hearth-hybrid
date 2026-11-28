import SwiftUI

/// Scheduled reminders synced through the Sprite API, with strictly on-device prep summaries,
/// styled with Hearth's paper cards, 1pt borders, and plum controls.
struct RemindersView: View {
    @Bindable var viewModel: HearthViewModel

    @State private var titleText: String = ""
    @State private var bodyText: String = ""
    @State private var dueDate: Date = Date().addingTimeInterval(3600)
    @State private var isScheduling: Bool = false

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

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                topBar

                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        sectionIntro
                        scheduleCard
                        remindersSection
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
            .sheet(isPresented: showingPrepSheet) {
                prepSheet
                    .presentationDetents([.medium])
            }
        }
    }

    // MARK: - Header & Section Intro

    private var topBar: some View {
        VStack(spacing: 0) {
            HStack {
                Text("Reminders")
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
            Text("Reminders")
                .font(.system(size: 28, weight: .medium, design: .serif))
                .tracking(-0.6)
                .foregroundStyle(EmberTheme.text)
            Text("Schedule upcoming household reminders synced through your Sprite backend.")
                .font(.subheadline)
                .foregroundStyle(EmberTheme.muted)
        }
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
            Text("Scheduled (\(viewModel.reminders.count))")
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
            } else {
                ForEach(viewModel.reminders) { reminder in
                    reminderCard(reminder)
                }
            }
        }
    }

    @ViewBuilder
    private func reminderCard(_ reminder: SpriteReminder) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(reminder.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                Spacer()
                RouteBadgeView(
                    label: reminder.status.capitalized,
                    style: reminder.status == "cancelled" ? .offlineFallback : .onDevice
                )
            }

            if !reminder.body.isEmpty {
                Text(reminder.body)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.secondaryText)
            }

            HStack {
                Text("Due: \(formatISODate(reminder.dueAt))")
                    .font(.caption)
                    .foregroundStyle(EmberTheme.muted)

                Spacer()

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
            dueAt: dueDate
        )
        if ok {
            titleText = ""
            bodyText = ""
            dueDate = Date().addingTimeInterval(3600)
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
