import SwiftUI
import UIKit

/// Warm Ember chat screen with Apple Intelligence availability chip, route badges,
/// "Why?" inspection sheet, sample prompts, and "Keep on device" override toggle.
struct ChatView: View {
    @Bindable var viewModel: HearthViewModel

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                statusStrip

                if viewModel.showAvailabilityHint {
                    availabilityHintBanner
                }

                if !viewModel.isFirebaseConfigured {
                    firebaseConfigBanner
                }

                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 12) {
                            ForEach(viewModel.messages) { message in
                                messageBubble(message)
                                    .id(message.id)
                            }
                            if viewModel.isSending {
                                HStack(spacing: 8) {
                                    ProgressView()
                                        .tint(EmberTheme.ember)
                                    Text("Ember is thinking…")
                                        .font(.caption)
                                        .foregroundStyle(EmberTheme.textMuted)
                                    Spacer()
                                }
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                    }
                    .onChange(of: viewModel.messages.count) { _, _ in
                        if let lastID = viewModel.messages.last?.id {
                            withAnimation {
                                proxy.scrollTo(lastID, anchor: .bottom)
                            }
                        }
                    }
                }

                samplePromptsStrip
                composerBar
            }
            .background(EmberTheme.background)
            .navigationTitle("Hearth · Ember")
            .navigationBarTitleDisplayMode(.inline)
            .sheet(item: $viewModel.selectedWhy) { details in
                WhySheetView(details: details)
                    .presentationDetents([.medium, .large])
            }
        }
    }

    // MARK: - Top Status Strip

    private var statusStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Button {
                    withAnimation {
                        viewModel.showAvailabilityHint.toggle()
                    }
                } label: {
                    HStack(spacing: 6) {
                        Circle()
                            .fill(viewModel.onDeviceAvailability.isAvailable ? EmberTheme.badgeDeviceFG : EmberTheme.badgeRedactedFG)
                            .frame(width: 7, height: 7)
                        Text(viewModel.onDeviceAvailability.chipLabel)
                            .font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 6)
                    .background(
                        viewModel.onDeviceAvailability.isAvailable ? EmberTheme.badgeDeviceBG : EmberTheme.badgeRedactedBG,
                        in: Capsule()
                    )
                    .foregroundStyle(
                        viewModel.onDeviceAvailability.isAvailable ? EmberTheme.badgeDeviceFG : EmberTheme.badgeRedactedFG
                    )
                }
                .buttonStyle(.plain)

                HStack(spacing: 6) {
                    Circle()
                        .fill(viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG)
                        .frame(width: 7, height: 7)
                    Text(viewModel.isOnline ? "Online" : "Offline — local only")
                        .font(.caption.weight(.semibold))
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 6)
                .background(
                    viewModel.isOnline ? EmberTheme.badgeDeviceBG : EmberTheme.errorBG,
                    in: Capsule()
                )
                .foregroundStyle(viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG)

                Button {
                    Task { await viewModel.refreshSprite() }
                } label: {
                    HStack(spacing: 6) {
                        Circle()
                            .fill(viewModel.spriteOnline ? EmberTheme.badgeDeviceFG : EmberTheme.textMuted)
                            .frame(width: 7, height: 7)
                        Text(viewModel.spriteOnline ? "Sprite connected" : "Sprite offline")
                            .font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 6)
                    .background(
                        viewModel.spriteOnline ? EmberTheme.badgeDeviceBG : EmberTheme.surfaceWarm,
                        in: Capsule()
                    )
                    .foregroundStyle(viewModel.spriteOnline ? EmberTheme.badgeDeviceFG : EmberTheme.textMuted)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
        }
        .background(EmberTheme.surface)
        .overlay(alignment: .bottom) {
            Divider().overlay(EmberTheme.border)
        }
    }

    private var availabilityHintBanner: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: "apple.intelligence")
                    .foregroundStyle(EmberTheme.ember)
                Text(viewModel.onDeviceAvailability.hintMessage)
                    .font(.caption)
                    .foregroundStyle(EmberTheme.text)
                Spacer()
                Button {
                    withAnimation { viewModel.showAvailabilityHint = false }
                } label: {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.textMuted)
                }
                .buttonStyle(.plain)
            }
            HStack(spacing: 10) {
                if !viewModel.onDeviceAvailability.isAvailable,
                   let settingsURL = URL(string: UIApplication.openSettingsURLString)
                {
                    Button("Open Settings") {
                        UIApplication.shared.open(settingsURL)
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.ember)
                }
                Button("Re-check") {
                    Task { await viewModel.refreshAvailability() }
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.textMuted)
            }
        }
        .padding(12)
        .background(EmberTheme.warnBG)
        .overlay(alignment: .bottom) {
            Divider().overlay(EmberTheme.warnBorder)
        }
    }

    private var firebaseConfigBanner: some View {
        HStack(spacing: 8) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(EmberTheme.ember)
            Text("Firebase not configured: add GoogleService-Info.plist to ios/HearthHybrid/ and rebuild in Xcode.")
                .font(.caption)
                .foregroundStyle(EmberTheme.text)
            Spacer()
        }
        .padding(12)
        .background(EmberTheme.emberSoft)
        .overlay(alignment: .bottom) {
            Divider().overlay(EmberTheme.emberBorder)
        }
    }

    // MARK: - Message Bubbles

    @ViewBuilder
    private func messageBubble(_ message: ChatMessage) -> some View {
        HStack {
            if message.sender == .user {
                Spacer(minLength: 36)
            }

            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 6) {
                    Text(message.sender == .user ? "You" : "Ember")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(EmberTheme.text)

                    if let badge = message.badge {
                        RouteBadgeView(
                            label: badge,
                            style: RouteBadgeView.Style(
                                actualSide: message.actualSide,
                                badge: badge
                            )
                        )
                    }

                    if let why = message.whyDetails {
                        Button("Why?") {
                            viewModel.selectedWhy = why
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.textMuted)
                        .underline()
                        .buttonStyle(.plain)
                    }
                }

                Text(message.text)
                    .font(.subheadline)
                    .foregroundStyle(message.sender == .error ? EmberTheme.errorFG : EmberTheme.text)
                    .textSelection(.enabled)
            }
            .padding(12)
            .background(bubbleBackground(for: message.sender), in: RoundedRectangle(cornerRadius: 14))
            .overlay(
                RoundedRectangle(cornerRadius: 14)
                    .stroke(bubbleBorder(for: message.sender), lineWidth: 1)
            )

            if message.sender != .user {
                Spacer(minLength: 36)
            }
        }
    }

    private func bubbleBackground(for sender: ChatSender) -> Color {
        switch sender {
        case .user: return EmberTheme.emberSoft
        case .ember: return EmberTheme.cardTint
        case .error: return EmberTheme.errorBG
        }
    }

    private func bubbleBorder(for sender: ChatSender) -> Color {
        switch sender {
        case .user: return EmberTheme.emberBorder
        case .ember: return EmberTheme.border
        case .error: return EmberTheme.errorBorder
        }
    }

    // MARK: - Sample Prompts & Composer

    private var samplePromptsStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(SamplePrompt.defaults) { sample in
                    Button(sample.label) {
                        viewModel.draftPrompt = sample.prompt
                    }
                    .font(.caption.weight(.medium))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(EmberTheme.background, in: Capsule())
                    .overlay(Capsule().stroke(EmberTheme.border, lineWidth: 1))
                    .foregroundStyle(EmberTheme.textMuted)
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
        }
        .background(EmberTheme.surface)
        .overlay(alignment: .top) {
            Divider().overlay(EmberTheme.border)
        }
    }

    private var composerBar: some View {
        VStack(spacing: 8) {
            HStack {
                Toggle(isOn: $viewModel.keepOnDevice) {
                    Text("Keep on device")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)
                }
                .toggleStyle(.switch)
                .tint(EmberTheme.badgeDeviceFG)
                .fixedSize()

                Spacer()

                Text(viewModel.routePreviewText)
                    .font(.caption2)
                    .foregroundStyle(EmberTheme.textMuted)
                    .lineLimit(1)
            }

            HStack(alignment: .bottom, spacing: 8) {
                TextField(
                    "Ask Ember about notes, reminders, meals, or plans…",
                    text: $viewModel.draftPrompt,
                    axis: .vertical
                )
                .lineLimit(1...4)
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(EmberTheme.background, in: RoundedRectangle(cornerRadius: 10))
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(EmberTheme.border, lineWidth: 1)
                )

                Button {
                    Task { await viewModel.sendPrompt() }
                } label: {
                    Image(systemName: "arrow.up.circle.fill")
                        .font(.title)
                        .foregroundStyle(
                            canSend ? EmberTheme.ember : EmberTheme.border
                        )
                }
                .disabled(!canSend)
            }
        }
        .padding(.horizontal, 14)
        .padding(.top, 6)
        .padding(.bottom, 10)
        .background(EmberTheme.surface)
    }

    private var canSend: Bool {
        !viewModel.isSending && !viewModel.draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}
