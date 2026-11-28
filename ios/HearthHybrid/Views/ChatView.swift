import SwiftUI
import UIKit

/// Hearth Chat screen matching `web/index.html`, `web/src/style.css`, and Android's `ChatScreen.kt`:
/// top status pills, Ember mascot thread header, serif empty welcome state, mascot-paired paper reply cards,
/// SF Symbol suggestion chips, and rounded plum composer card.
struct ChatView: View {
    @Bindable var viewModel: HearthViewModel
    @FocusState private var isComposerFocused: Bool

    /// Filter out the ViewModel's seeded placeholder greeting so the Hearth empty welcome state
    /// displays cleanly until the user sends a prompt (matching `ChatScreen.kt`).
    private var conversationMessages: [ChatMessage] {
        viewModel.messages.filter {
            $0.sender == .user || $0.whyDetails != nil || $0.sender == .error
        }
    }

    private var hasConversation: Bool {
        !conversationMessages.isEmpty || viewModel.isSending
    }

    private var headerPose: EmberPose {
        if viewModel.isSending {
            return .thinking
        } else if conversationMessages.last?.sender == .error {
            return .concerned
        } else {
            return .idle
        }
    }

    private var headerStatusSubtitle: String {
        if viewModel.isSending {
            return "Thinking · Private household helper"
        } else if conversationMessages.last?.sender == .error {
            return "Needs attention · Private household helper"
        } else {
            return "Ready · Private household helper"
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                topHeaderBar

                if viewModel.showAvailabilityHint {
                    availabilityHintBanner
                        .padding(.horizontal, 14)
                        .padding(.top, 10)
                }

                if !viewModel.isFirebaseConfigured {
                    firebaseConfigBanner
                        .padding(.horizontal, 14)
                        .padding(.top, 10)
                }

                threadHeader

                if !hasConversation {
                    emptyWelcomeState
                } else {
                    transcriptView
                }

                samplePromptsStrip
                composerCard
            }
            .background(EmberTheme.canvas)
            .toolbar(.hidden, for: .navigationBar)
            .sheet(item: $viewModel.selectedWhy) { details in
                WhySheetView(details: details)
                    .presentationDetents([.medium, .large])
            }
        }
    }

    // MARK: - Top Header & Status Chips

    private var topHeaderBar: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                Text("Chat")
                    .font(.headline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        Button {
                            withAnimation(.easeOut(duration: 0.18)) {
                                viewModel.showAvailabilityHint.toggle()
                            }
                        } label: {
                            statusPill(
                                label: viewModel.onDeviceAvailability.chipLabel,
                                dotColor: viewModel.onDeviceAvailability.isAvailable
                                    ? EmberTheme.badgeDeviceFG
                                    : EmberTheme.badgeRedactedFG,
                                background: viewModel.onDeviceAvailability.isAvailable
                                    ? EmberTheme.badgeDeviceBG
                                    : EmberTheme.badgeRedactedBG,
                                foreground: viewModel.onDeviceAvailability.isAvailable
                                    ? EmberTheme.badgeDeviceFG
                                    : EmberTheme.badgeRedactedFG,
                                border: viewModel.onDeviceAvailability.isAvailable
                                    ? EmberTheme.badgeDeviceBorder
                                    : EmberTheme.badgeRedactedBorder
                            )
                        }
                        .buttonStyle(.plain)

                        statusPill(
                            label: viewModel.isOnline ? "Online" : "Offline",
                            dotColor: viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG,
                            background: viewModel.isOnline ? EmberTheme.badgeDeviceBG : EmberTheme.errorBG,
                            foreground: viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG,
                            border: viewModel.isOnline ? EmberTheme.badgeDeviceBorder : EmberTheme.errorBorder
                        )

                        Button {
                            Task { await viewModel.refreshSprite() }
                        } label: {
                            statusPill(
                                label: viewModel.spriteOnline ? "Sprite" : "Sprite offline",
                                dotColor: viewModel.spriteOnline ? EmberTheme.badgeDeviceFG : EmberTheme.muted,
                                background: viewModel.spriteOnline ? EmberTheme.badgeDeviceBG : EmberTheme.panelMuted,
                                foreground: viewModel.spriteOnline ? EmberTheme.badgeDeviceFG : EmberTheme.muted,
                                border: viewModel.spriteOnline ? EmberTheme.badgeDeviceBorder : EmberTheme.border
                            )
                        }
                        .buttonStyle(.plain)
                    }
                    .frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(EmberTheme.paper)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)
        }
    }

    @ViewBuilder
    private func statusPill(
        label: String,
        dotColor: Color,
        background: Color,
        foreground: Color,
        border: Color
    ) -> some View {
        HStack(spacing: 5) {
            Circle()
                .fill(dotColor)
                .frame(width: 7, height: 7)
            Text(label)
                .font(.caption2.weight(.semibold))
                .lineLimit(1)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 5)
        .background(background, in: Capsule())
        .overlay(Capsule().stroke(border, lineWidth: 1))
        .foregroundStyle(foreground)
    }

    private var availabilityHintBanner: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: "apple.intelligence")
                    .foregroundStyle(EmberTheme.warnFG)
                Text(viewModel.onDeviceAvailability.hintMessage)
                    .font(.caption)
                    .foregroundStyle(EmberTheme.warnFG)
                Spacer(minLength: 4)
                Button {
                    withAnimation(.easeOut(duration: 0.18)) {
                        viewModel.showAvailabilityHint = false
                    }
                } label: {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.warnFG)
                }
                .buttonStyle(.plain)
            }
            HStack(spacing: 12) {
                if !viewModel.onDeviceAvailability.isAvailable,
                   let settingsURL = URL(string: UIApplication.openSettingsURLString)
                {
                    Button("Open Settings") {
                        UIApplication.shared.open(settingsURL)
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.accent)
                }
                Button("Re-check") {
                    Task { await viewModel.refreshAvailability() }
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.warnFG)
            }
        }
        .padding(12)
        .background(EmberTheme.warnBG, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.warnBorder, lineWidth: 1)
        )
    }

    private var firebaseConfigBanner: some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(EmberTheme.errorFG)
            Text("Firebase not configured: add GoogleService-Info.plist to ios/HearthHybrid/ and rebuild in Xcode.")
                .font(.caption)
                .foregroundStyle(EmberTheme.errorFG)
            Spacer(minLength: 0)
        }
        .padding(12)
        .background(EmberTheme.errorBG, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.errorBorder, lineWidth: 1)
        )
    }

    // MARK: - Ember Thread Header ("Ember · Ready · Private household helper")

    private var threadHeader: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                EmberMascotView(pose: headerPose)
                    .frame(width: 46)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Ember")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)
                    Text(headerStatusSubtitle)
                        .font(.caption)
                        .foregroundStyle(EmberTheme.avatarCaption)
                }
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Ember · \(headerStatusSubtitle)")

                Spacer()

                if viewModel.isSending {
                    HStack(spacing: 6) {
                        Circle()
                            .fill(EmberTheme.activityDot)
                            .frame(width: 7, height: 7)
                        Text("Thinking")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.accent)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)
                .padding(.horizontal, 16)
        }
    }

    // MARK: - Empty Welcome State

    private var emptyWelcomeState: some View {
        ZStack {
            RadialGradient(
                colors: [EmberTheme.faceGlow, .clear],
                center: .center,
                startRadius: 0,
                endRadius: 230
            )
            .allowsHitTesting(false)

            VStack(spacing: 10) {
                EmberMascotView(pose: .idle)
                    .frame(width: 112)

                Text("What’s on your mind?")
                    .font(.system(size: 32, weight: .medium, design: .serif))
                    .tracking(-0.8)
                    .foregroundStyle(EmberTheme.text)
                    .multilineTextAlignment(.center)

                Text("Private notes stay on your device, and complex private requests are redacted locally before reaching cloud Gemini.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
                    .multilineTextAlignment(.center)
                    .lineSpacing(2)
                    .frame(maxWidth: 360)
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 16)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .contentShape(Rectangle())
        .onTapGesture {
            isComposerFocused = false
        }
    }

    // MARK: - Conversation Transcript

    private var transcriptView: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 14) {
                    ForEach(conversationMessages) { message in
                        messageRow(message)
                            .id(message.id)
                    }

                    if viewModel.isSending {
                        thinkingRow
                            .id("ember-thinking")
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 14)
            }
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: conversationMessages.count) { _, _ in
                scrollToBottom(proxy: proxy)
            }
            .onChange(of: viewModel.isSending) { _, _ in
                scrollToBottom(proxy: proxy)
            }
        }
    }

    private func scrollToBottom(proxy: ScrollViewProxy) {
        if viewModel.isSending {
            withAnimation(.easeOut(duration: 0.2)) {
                proxy.scrollTo("ember-thinking", anchor: .bottom)
            }
        } else if let lastID = conversationMessages.last?.id {
            withAnimation(.easeOut(duration: 0.2)) {
                proxy.scrollTo(lastID, anchor: .bottom)
            }
        }
    }

    @ViewBuilder
    private func messageRow(_ message: ChatMessage) -> some View {
        if message.sender == .user {
            HStack {
                Spacer(minLength: 48)
                Text(message.text)
                    .font(.body)
                    .foregroundStyle(EmberTheme.text)
                    .textSelection(.enabled)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(
                        EmberTheme.accentLight,
                        in: UnevenRoundedRectangle(
                            topLeadingRadius: 14,
                            bottomLeadingRadius: 14,
                            bottomTrailingRadius: 4,
                            topTrailingRadius: 14
                        )
                    )
            }
        } else {
            let isError = message.sender == .error
            let cardBG = isError ? EmberTheme.errorBG : EmberTheme.paper
            let cardBorder = isError ? EmberTheme.errorBorder : EmberTheme.border
            let bodyColor = isError ? EmberTheme.errorFG : EmberTheme.text

            HStack(alignment: .top, spacing: 10) {
                EmberMascotView(
                    pose: isError ? .concerned : .idle,
                    showGlow: false
                )
                .frame(width: 36)
                .padding(.top, 2)

                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 8) {
                        Text("Ember")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(isError ? EmberTheme.errorFG : EmberTheme.text)

                        if let badge = message.badge {
                            let badgeView = RouteBadgeView(
                                label: badge,
                                style: RouteBadgeView.Style(
                                    actualSide: message.actualSide,
                                    badge: badge
                                )
                            )
                            if let why = message.whyDetails {
                                Button {
                                    viewModel.selectedWhy = why
                                } label: {
                                    badgeView
                                }
                                .buttonStyle(.plain)
                            } else {
                                badgeView
                            }
                        }

                        if let why = message.whyDetails {
                            Button("Why?") {
                                viewModel.selectedWhy = why
                            }
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .underline()
                            .buttonStyle(.plain)

                            Text("\(why.latencyMs)ms")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(EmberTheme.muted)
                        }

                        Spacer(minLength: 0)
                    }

                    if message.sender == .ember {
                        MarkdownText(text: message.text)
                            .font(.body)
                            .lineSpacing(3)
                            .foregroundStyle(bodyColor)
                            .textSelection(.enabled)
                    } else {
                        Text(message.text)
                            .font(.body)
                            .lineSpacing(3)
                            .foregroundStyle(bodyColor)
                            .textSelection(.enabled)
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(cardBG, in: RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(cardBorder, lineWidth: 1)
                )
            }
        }
    }

    private var thinkingRow: some View {
        HStack(alignment: .top, spacing: 10) {
            EmberMascotView(pose: .thinking, showGlow: false)
                .frame(width: 36)
                .padding(.top, 2)

            HStack(spacing: 10) {
                ProgressView()
                    .controlSize(.small)
                    .tint(EmberTheme.accent)
                Text("Ember is routing and thinking…")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .stroke(EmberTheme.border, lineWidth: 1)
            )

            Spacer(minLength: 0)
        }
    }

    // MARK: - Suggestion Chips with SF Symbols

    private var samplePromptsStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(SamplePrompt.defaults) { sample in
                    Button {
                        guard !viewModel.isSending else { return }
                        viewModel.draftPrompt = sample.prompt
                        Task { await viewModel.sendPrompt() }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: iconName(for: sample))
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(EmberTheme.accent)
                            Text(sample.label)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(EmberTheme.secondaryText)
                        }
                        .padding(.horizontal, 11)
                        .padding(.vertical, 7)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.border, lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(viewModel.isSending)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 6)
        }
    }

    private func iconName(for sample: SamplePrompt) -> String {
        switch sample.id {
        case "private": return "shield.fill"
        case "redacted": return "sparkles"
        case "cloud": return "cloud.fill"
        case "hybrid": return "bell.fill"
        default: return "sparkles"
        }
    }

    // MARK: - Rounded Plum Composer Card

    private var composerCard: some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                HStack(spacing: 6) {
                    Toggle("", isOn: $viewModel.keepOnDevice)
                        .labelsHidden()
                        .tint(EmberTheme.accentFill)
                        .scaleEffect(0.8, anchor: .leading)
                        .frame(width: 42, height: 24, alignment: .leading)

                    Text("Keep on device")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(
                            viewModel.keepOnDevice ? EmberTheme.accent : EmberTheme.secondaryText
                        )
                }

                Spacer(minLength: 6)

                Text(composerRouteLabel)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(EmberTheme.muted)
                    .lineLimit(1)
            }
            .padding(.horizontal, 4)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            HStack(alignment: .bottom, spacing: 8) {
                TextField(
                    "Message Ember…",
                    text: $viewModel.draftPrompt,
                    axis: .vertical
                )
                .font(.body)
                .foregroundStyle(EmberTheme.text)
                .tint(EmberTheme.accent)
                .lineLimit(1...4)
                .focused($isComposerFocused)
                .padding(.horizontal, 6)
                .padding(.vertical, 7)

                Button {
                    Task { await viewModel.sendPrompt() }
                } label: {
                    Image(systemName: "paperplane.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(EmberTheme.onSolid)
                        .frame(width: 38, height: 38)
                        .background(
                            canSend ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.4),
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                }
                .buttonStyle(.plain)
                .disabled(!canSend)
                .accessibilityLabel("Send message")
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(
                    isComposerFocused ? EmberTheme.composerFocus : EmberTheme.fieldEdge,
                    lineWidth: 1
                )
        )
        .shadow(color: EmberTheme.composerShadow, radius: 7, x: 0, y: 3)
        .padding(.horizontal, 14)
        .padding(.top, 2)
        .padding(.bottom, 10)
    }

    private var composerRouteLabel: String {
        if viewModel.keepOnDevice {
            return "Forcing on-device"
        } else if !viewModel.isOnline {
            return "Offline — local fallback"
        } else {
            return "Smart routing active"
        }
    }

    private var canSend: Bool {
        !viewModel.isSending
            && !viewModel.draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}
