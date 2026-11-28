import SwiftUI

/// Top-level tab destinations matching Hearth's mobile navigation (`HearthRootScreen.kt`).
enum HearthTab: String, Hashable, Sendable {
    case home
    case chat
    case reminders
    case memory
    case timeline
}

/// Top-level tab container for Hearth Hybrid iOS with Hearth plum tint and tab labels.
struct RootTabView: View {
    @Bindable var viewModel: HearthViewModel
    @State private var selectedTab: HearthTab = .home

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
                    onOpenReminders: { selectedTab = .reminders },
                    onOpenMemory: { selectedTab = .memory },
                    onOpenTimeline: { selectedTab = .timeline }
                )
            }

            Tab("Chat", systemImage: "message", value: HearthTab.chat) {
                ChatView(viewModel: viewModel)
            }

            Tab("Reminders", systemImage: "bell", value: HearthTab.reminders) {
                RemindersView(viewModel: viewModel)
            }

            Tab("Memory", systemImage: "book", value: HearthTab.memory) {
                MemoryView(viewModel: viewModel)
            }

            Tab("Timeline", systemImage: "clock", value: HearthTab.timeline) {
                ActivityView(viewModel: viewModel)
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
}
