import SwiftUI

/// Top-level tab container for Hearth Hybrid iOS with Hearth plum tint and tab labels.
struct RootTabView: View {
    @Bindable var viewModel: HearthViewModel

    private var alertBinding: Binding<Bool> {
        Binding(
            get: { viewModel.alertMessage != nil },
            set: { if !$0 { viewModel.alertMessage = nil } }
        )
    }

    var body: some View {
        TabView {
            Tab("Chat", systemImage: "message") {
                ChatView(viewModel: viewModel)
            }

            Tab("Memory", systemImage: "book.closed") {
                MemoryView(viewModel: viewModel)
            }

            Tab("Reminders", systemImage: "bell") {
                RemindersView(viewModel: viewModel)
            }

            Tab("Activity", systemImage: "clock.arrow.circlepath") {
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
