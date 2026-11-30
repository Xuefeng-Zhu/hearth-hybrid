import SwiftUI

/// Top-level tab destinations matching Hearth's mobile navigation (`HearthRootScreen.kt`).
enum HearthTab: String, Hashable, Sendable {
    case home
    case chat
    case inbox
    case reminders
    case more
}

/// Secondary household destinations hosted inside the `More` tab's `NavigationStack`.
enum HearthMoreDestination: String, CaseIterable, Hashable, Identifiable, Sendable {
    case memory
    case activity
    case skills
    case artifacts

    var id: String { rawValue }

    var title: String {
        switch self {
        case .memory: return "Memory"
        case .activity: return "Activity"
        case .skills: return "Skills"
        case .artifacts: return "Artifacts"
        }
    }

    var subtitle: String {
        switch self {
        case .memory: return "Private & synced household notes"
        case .activity: return "Timeline checkpoints & hybrid routing"
        case .skills: return "Reusable household playbooks"
        case .artifacts: return "Saved plans, lists & notes"
        }
    }

    var systemImage: String {
        switch self {
        case .memory: return "book"
        case .activity: return "clock"
        case .skills: return "sparkles"
        case .artifacts: return "doc.text"
        }
    }
}

/// Top-level tab container for Hearth Hybrid iOS with Hearth plum tint and tab labels.
struct RootTabView: View {
    @Bindable var viewModel: HearthViewModel
    @State private var selectedTab: HearthTab = .home
    @State private var morePath: [HearthMoreDestination] = []

    private var alertBinding: Binding<Bool> {
        Binding(
            get: { viewModel.alertMessage != nil },
            set: { if !$0 { viewModel.alertMessage = nil } }
        )
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            Tab("Home", systemImage: "house", value: HearthTab.home) {
                HomeView(
                    viewModel: viewModel,
                    onOpenChat: { prefill in
                        if let prefill, !prefill.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            viewModel.draftPrompt = prefill
                        }
                        selectedTab = .chat
                    },
                    onOpenInbox: { messageID in
                        viewModel.selectInboxMessage(messageID)
                        selectedTab = .inbox
                    },
                    onAskAboutInboxMessage: { summary in
                        selectedTab = .chat
                        Task { await viewModel.askAboutInboxMessage(summary) }
                    },
                    onOpenReminders: { selectedTab = .reminders },
                    onOpenMemory: { openMoreDestination(.memory) },
                    onOpenTimeline: { openMoreDestination(.activity) }
                )
            }

            Tab("Chat", systemImage: "message", value: HearthTab.chat) {
                ChatView(
                    viewModel: viewModel,
                    onOpenArtifacts: { openMoreDestination(.artifacts) }
                )
            }

            Tab("Inbox", systemImage: "tray", value: HearthTab.inbox) {
                InboxView(
                    viewModel: viewModel,
                    onAskAboutMessage: { summary in
                        selectedTab = .chat
                        Task { await viewModel.askAboutInboxMessage(summary) }
                    }
                )
            }

            Tab("Reminders", systemImage: "bell", value: HearthTab.reminders) {
                RemindersView(viewModel: viewModel)
            }

            Tab("More", systemImage: "ellipsis.circle", value: HearthTab.more) {
                moreNavigationStack
            }
        }
        .tint(EmberTheme.accent)
        .task {
            await viewModel.boot()
        }
        .onChange(of: viewModel.isOnline) { _, isOnline in
            if isOnline {
                Task { await viewModel.refreshSprite() }
            }
        }
        .alert("Hearth", isPresented: alertBinding) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(viewModel.alertMessage ?? "")
        }
    }

    // MARK: - More Tab NavigationStack

    private var moreNavigationStack: some View {
        NavigationStack(path: $morePath) {
            VStack(spacing: 0) {
                HearthTopBar(title: "More", viewModel: viewModel)

                List {
                    Section {
                        ForEach(HearthMoreDestination.allCases) { destination in
                            NavigationLink(value: destination) {
                                moreRow(for: destination)
                            }
                            .listRowBackground(EmberTheme.paper)
                        }
                    } header: {
                        Text("Household")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .textCase(nil)
                    }
                }
                .listStyle(.insetGrouped)
                .scrollContentBackground(.hidden)
            }
            .background(EmberTheme.canvas)
            .navigationTitle("More")
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: HearthMoreDestination.self) { destination in
                switch destination {
                case .memory:
                    MemoryView(
                        viewModel: viewModel,
                        onBack: { popMore() }
                    )
                case .activity:
                    ActivityView(
                        viewModel: viewModel,
                        onBack: { popMore() }
                    )
                case .skills:
                    SkillsView(
                        viewModel: viewModel,
                        onRunSkill: { prompt in
                            let trimmed = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
                            if !trimmed.isEmpty {
                                viewModel.draftPrompt = prompt
                            }
                            selectedTab = .chat
                        },
                        onBack: { popMore() }
                    )
                case .artifacts:
                    ArtifactsView(
                        viewModel: viewModel,
                        onBack: { popMore() }
                    )
                }
            }
        }
    }

    @ViewBuilder
    private func moreRow(for destination: HearthMoreDestination) -> some View {
        HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 9)
                    .fill(EmberTheme.accentLight)
                    .frame(width: 36, height: 36)

                Image(systemName: destination.systemImage)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(EmberTheme.accent)
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(destination.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Text(destination.subtitle)
                    .font(.caption)
                    .foregroundStyle(EmberTheme.secondaryText)
            }

            Spacer(minLength: 4)
        }
        .padding(.vertical, 4)
    }

    private func openMoreDestination(_ destination: HearthMoreDestination) {
        morePath = [destination]
        selectedTab = .more
    }

    private func popMore() {
        if !morePath.isEmpty {
            morePath.removeLast()
        }
    }
}
