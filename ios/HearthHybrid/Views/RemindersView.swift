import SwiftUI

/// Scheduled reminders synced through the Sprite API, with on-device prep summaries.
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

    var body: some View {
        NavigationStack {
            List {
                Section("Schedule Reminder") {
                    TextField("Reminder title (e.g. Soccer pickup)", text: $titleText)
                    TextField("Details (optional)", text: $bodyText)
                    DatePicker("Due", selection: $dueDate, displayedComponents: [.date, .hourAndMinute])

                    Button {
                        Task { await schedule() }
                    } label: {
                        HStack {
                            Spacer()
                            if isScheduling {
                                ProgressView()
                            } else {
                                Text("Schedule via Sprite")
                                    .font(.subheadline.weight(.semibold))
                            }
                            Spacer()
                        }
                    }
                    .disabled(
                        isScheduling
                            || !viewModel.spriteOnline
                            || titleText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    )
                    .foregroundStyle(EmberTheme.ember)
                }

                Section("Reminders") {
                    if !viewModel.spriteOnline {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Sprite backend unreachable")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(EmberTheme.text)
                            Text("Check SPRITE_URL (\(viewModel.spriteBaseURL)) in Info.plist or pull to refresh.")
                                .font(.caption)
                                .foregroundStyle(EmberTheme.textMuted)
                        }
                        .padding(.vertical, 6)
                    } else if viewModel.reminders.isEmpty {
                        Text("No reminders scheduled yet.")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.textMuted)
                            .padding(.vertical, 6)
                    } else {
                        ForEach(viewModel.reminders) { reminder in
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(reminder.title)
                                        .font(.subheadline.weight(.bold))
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
                                        .foregroundStyle(EmberTheme.text)
                                }

                                HStack {
                                    Text("Due: \(formatISODate(reminder.dueAt))")
                                        .font(.caption)
                                        .foregroundStyle(EmberTheme.textMuted)
                                    Spacer()
                                    Button("On-device prep") {
                                        Task { await viewModel.prepareReminderOnDevice(reminder) }
                                    }
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(EmberTheme.ember)
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(EmberTheme.background)
            .navigationTitle("Reminders")
            .refreshable {
                await viewModel.refreshSprite()
            }
            .sheet(isPresented: showingPrepSheet) {
                NavigationStack {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            RouteBadgeView(label: "On device", style: .onDevice)
                            if viewModel.isPreparingReminder {
                                HStack(spacing: 8) {
                                    ProgressView()
                                    Text("Running on-device prep summary…")
                                        .font(.subheadline)
                                        .foregroundStyle(EmberTheme.textMuted)
                                }
                            } else if let summary = viewModel.prepSummary {
                                Text(summary)
                                    .font(.body)
                                    .foregroundStyle(EmberTheme.text)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                    }
                    .background(EmberTheme.background)
                    .navigationTitle(viewModel.prepTitle ?? "Prep Summary")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showingPrepSheet.wrappedValue = false }
                        }
                    }
                }
                .presentationDetents([.medium])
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
