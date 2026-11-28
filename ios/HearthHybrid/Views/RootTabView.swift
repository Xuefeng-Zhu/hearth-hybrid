import SwiftUI

/// Top-level tab container for Hearth Hybrid iOS.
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
            ChatView(viewModel: viewModel)
                .tabItem {
                    Label("Ember", systemImage: "flame.fill")
                }

            MemoryView(viewModel: viewModel)
                .tabItem {
                    Label("Memory", systemImage: "note.text")
                }

            RemindersView(viewModel: viewModel)
                .tabItem {
                    Label("Reminders", systemImage: "bell.badge")
                }

            ActivityView(viewModel: viewModel)
                .tabItem {
                    Label("Activity", systemImage: "chart.bar.xaxis")
                }
        }
        .tint(EmberTheme.ember)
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
