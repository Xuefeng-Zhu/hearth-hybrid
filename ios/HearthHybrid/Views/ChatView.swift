import SwiftUI
import UIKit

private enum FeedbackVote: String, Sendable, Equatable {
    case up
    case down
}

/// Hearth Chat screen matching `ChatScreen.kt`, `h2.png`, and `mobile-stop.png`:
/// top status bar, "Main" thread header with Ember mascot + "Listening"/"Thinking" + search button,
/// plum right-aligned user bubbles, mascot-paired paper assistant bubbles with subtle route/Why?/latency row,
/// reply actions toolbar (copy, retry, thumbs up/down, timestamp), horizontal Keep-on-device + suggestion chips,
/// and Hearth composer card (disabled paperclip, vertical TextField, disabled mic, plum arrow.up send).
struct ChatView: View {
    @Bindable var viewModel: HearthViewModel
    @FocusState private var isComposerFocused: Bool

    @State private var showSearch: Bool = false
    @State private var searchQuery: String = ""
    @State private var messageTimestamps: [UUID: Date] = [:]
    @State private var votesByMessage: [UUID: FeedbackVote] = [:]
    @State private var copiedMessageID: UUID?

    /// Filter out the ViewModel's seeded placeholder greeting so the Hearth empty welcome state
    /// displays cleanly until a real user turn or assistant reply exists (matching `ChatScreen.kt`).
    private var conversationMessages: [ChatMessage] {
        viewModel.messages.filter {
            $0.sender == .user || $0.whyDetails != nil || $0.sender == .error
        }
    }

    private var visibleMessages: [ChatMessage] {
        let query = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard showSearch, !query.isEmpty else {
            return conversationMessages
        }
        return conversationMessages.filter {
            $0.text.localizedCaseInsensitiveContains(query)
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

    private var canSend: Bool {
        !viewModel.isSending
            && !viewModel.draftPrompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HearthTopBar(title: "Chat", viewModel: viewModel)

                threadHeader

                if !hasConversation {
                    emptyWelcomeState
                } else {
                    transcriptView
                }

                chipsStrip
                composerCard
            }
            .background(EmberTheme.canvas)
            .navigationTitle("Chat")
            .toolbar(.hidden, for: .navigationBar)
            .onAppear {
                recordMissingTimestamps(in: viewModel.messages)
            }
            .onChange(of: viewModel.messages) { _, updated in
                recordMissingTimestamps(in: updated)
            }
            .sheet(item: $viewModel.selectedWhy) { details in
                WhySheetView(details: details)
                    .presentationDetents([.medium, .large])
            }
        }
    }

    // MARK: - Thread Header ("Main" + "Listening"/"Thinking" + Search Button)

    private var threadHeader: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                EmberMascotView(pose: headerPose, showGlow: true)
                    .frame(width: 40, height: 40)

                VStack(alignment: .leading, spacing: 1) {
                    Text("Main")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(EmberTheme.text)
                    Text(viewModel.isSending ? "Thinking" : "Listening")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.avatarCaption)
                }
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Main · \(viewModel.isSending ? "Thinking" : "Listening")")

                Spacer(minLength: 8)

                Button {
                    withAnimation(.easeOut(duration: 0.16)) {
                        showSearch.toggle()
                        if !showSearch {
                            searchQuery = ""
                        }
                    }
                } label: {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(showSearch ? EmberTheme.accent : EmberTheme.text)
                        .frame(width: 40, height: 40)
                        .background(
                            showSearch ? EmberTheme.accentLight : EmberTheme.paper,
                            in: RoundedRectangle(cornerRadius: 10)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(
                                    showSearch ? EmberTheme.focus : EmberTheme.fieldEdge,
                                    lineWidth: 1
                                )
                        )
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Search messages")
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)

            if showSearch {
                HStack(spacing: 8) {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 14))
                            .foregroundStyle(EmberTheme.muted)

                        TextField("Find in Main…", text: $searchQuery)
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.text)
                            .tint(EmberTheme.accent)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.fieldEdge, lineWidth: 1)
                    )

                    if !searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        Text("\(visibleMessages.count)")
                            .font(.caption2.monospacedDigit())
                            .foregroundStyle(EmberTheme.muted)
                    }

                    Button {
                        withAnimation(.easeOut(duration: 0.16)) {
                            showSearch = false
                            searchQuery = ""
                        }
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(EmberTheme.muted)
                            .frame(width: 34, height: 34)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Close search")
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(EmberTheme.paper)
            }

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
                endRadius: 240
            )
            .allowsHitTesting(false)

            VStack(spacing: 10) {
                EmberMascotView(pose: .idle, showGlow: true)
                    .frame(width: 88, height: 88)

                Text("What’s on your mind?")
                    .font(.system(size: 32, weight: .medium, design: .serif))
                    .tracking(-0.8)
                    .foregroundStyle(EmberTheme.text)
                    .multilineTextAlignment(.center)

                Text("Make a plan, recall a household detail, or jot down a private note that stays on this device.")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
                    .multilineTextAlignment(.center)
                    .lineSpacing(2)
                    .frame(maxWidth: 340)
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
                LazyVStack(spacing: 16) {
                    ForEach(visibleMessages) { message in
                        messageRow(message)
                            .id(message.id)
                    }

                    if viewModel.isSending {
                        thinkingRow
                            .id("ember-thinking")
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 16)
            }
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: conversationMessages.count) { _, _ in
                if !showSearch || searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    scrollToBottom(proxy: proxy)
                }
            }
            .onChange(of: viewModel.isSending) { _, _ in
                if !showSearch || searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    scrollToBottom(proxy: proxy)
                }
            }
        }
    }

    private func scrollToBottom(proxy: ScrollViewProxy) {
        if viewModel.isSending {
            withAnimation(.easeOut(duration: 0.2)) {
                proxy.scrollTo("ember-thinking", anchor: .bottom)
            }
        } else if let lastID = visibleMessages.last?.id {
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
                    .font(.system(size: 16))
                    .lineSpacing(3)
                    .foregroundStyle(EmberTheme.text)
                    .textSelection(.enabled)
                    .padding(.horizontal, 15)
                    .padding(.vertical, 11)
                    .background(
                        EmberTheme.accentLight,
                        in: UnevenRoundedRectangle(
                            topLeadingRadius: 16,
                            bottomLeadingRadius: 16,
                            bottomTrailingRadius: 4,
                            topTrailingRadius: 16
                        )
                    )
            }
        } else {
            assistantBubbleRow(message)
        }
    }

    @ViewBuilder
    private func assistantBubbleRow(_ message: ChatMessage) -> some View {
        let isError = message.sender == .error
        let cardBG = isError ? EmberTheme.errorBG : EmberTheme.paper
        let cardBorder = isError ? EmberTheme.errorBorder : EmberTheme.border
        let bodyColor = isError ? EmberTheme.errorFG : EmberTheme.text
        let precedingPrompt = precedingUserPrompt(for: message)
        let isCopied = copiedMessageID == message.id
        let vote = votesByMessage[message.id]
        let timestampLabel = formatTimestamp(messageTimestamps[message.id] ?? Date())

        HStack(alignment: .top, spacing: 8) {
            EmberMascotView(
                pose: isError ? .concerned : .idle,
                showGlow: true
            )
            .frame(width: 30, height: 30)
            .padding(.top, 2)

            VStack(alignment: .leading, spacing: 5) {
                // Paper bubble card with 1pt border
                Group {
                    if message.sender == .ember {
                        MarkdownText(text: message.text)
                    } else {
                        Text(message.text)
                    }
                }
                .font(.system(size: 16))
                .lineSpacing(4)
                .foregroundStyle(bodyColor)
                .textSelection(.enabled)
                .padding(.horizontal, 15)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(cardBG, in: RoundedRectangle(cornerRadius: 14))
                .overlay(
                    RoundedRectangle(cornerRadius: 14)
                        .stroke(cardBorder, lineWidth: 1)
                )

                // Subtle route badge + Why? + latency row
                if message.badge != nil || message.whyDetails != nil {
                    HStack(spacing: 6) {
                        if let badge = message.badge {
                            let badgeView = RouteBadgeView(
                                label: badge,
                                style: RouteBadgeView.Style(
                                    actualSide: message.actualSide,
                                    badge: badge
                                ),
                                compact: true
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
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(EmberTheme.accent)
                            .underline()
                            .buttonStyle(.plain)

                            Text("· \(why.latencyMs)ms")
                                .font(.system(size: 11).monospacedDigit())
                                .foregroundStyle(EmberTheme.muted)
                        }

                        Spacer(minLength: 0)
                    }
                    .padding(.leading, 2)
                    .padding(.top, 1)
                }

                // Actions row under assistant reply (copy, retry, thumbs up/down) + time on right
                HStack(spacing: 2) {
                    toolbarActionButton(
                        systemImage: isCopied ? "checkmark" : "doc.on.doc",
                        label: "Copy reply",
                        isActive: isCopied,
                        isEnabled: true
                    ) {
                        UIPasteboard.general.string = message.text
                        copiedMessageID = message.id
                        let targetID = message.id
                        Task {
                            try? await Task.sleep(for: .milliseconds(1600))
                            if copiedMessageID == targetID {
                                copiedMessageID = nil
                            }
                        }
                    }

                    toolbarActionButton(
                        systemImage: "arrow.counterclockwise",
                        label: "Retry prompt",
                        isActive: false,
                        isEnabled: precedingPrompt != nil && !viewModel.isSending
                    ) {
                        guard let prompt = precedingPrompt, !viewModel.isSending else { return }
                        viewModel.draftPrompt = prompt
                        Task { await viewModel.sendPrompt() }
                    }

                    toolbarActionButton(
                        systemImage: vote == .up ? "hand.thumbsup.fill" : "hand.thumbsup",
                        label: "Helpful",
                        isActive: vote == .up,
                        isEnabled: true
                    ) {
                        votesByMessage[message.id] = (vote == .up) ? nil : .up
                    }

                    toolbarActionButton(
                        systemImage: vote == .down ? "hand.thumbsdown.fill" : "hand.thumbsdown",
                        label: "Unhelpful",
                        isActive: vote == .down,
                        isEnabled: true
                    ) {
                        votesByMessage[message.id] = (vote == .down) ? nil : .down
                    }

                    Spacer(minLength: 8)

                    Text(timestampLabel)
                        .font(.system(size: 11.5))
                        .foregroundStyle(EmberTheme.muted)
                        .padding(.trailing, 2)
                }
            }
        }
    }

    @ViewBuilder
    private func toolbarActionButton(
        systemImage: String,
        label: String,
        isActive: Bool,
        isEnabled: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(
                    !isEnabled
                        ? EmberTheme.muted.opacity(0.4)
                        : (isActive ? EmberTheme.accent : EmberTheme.muted)
                )
                .frame(width: 32, height: 32)
                .background(
                    isActive ? EmberTheme.accentLight : Color.clear,
                    in: RoundedRectangle(cornerRadius: 8)
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!isEnabled)
        .accessibilityLabel(label)
    }

    private var thinkingRow: some View {
        HStack(alignment: .top, spacing: 8) {
            EmberMascotView(pose: .thinking, showGlow: true)
                .frame(width: 30, height: 30)
                .padding(.top, 2)

            HStack(spacing: 10) {
                ProgressView()
                    .controlSize(.small)
                    .tint(EmberTheme.accent)
                Text("Thinking…")
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.muted)
            }
            .padding(.horizontal, 15)
            .padding(.vertical, 12)
            .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
            .overlay(
                RoundedRectangle(cornerRadius: 14)
                    .stroke(EmberTheme.border, lineWidth: 1)
            )

            Spacer(minLength: 0)
        }
    }

    // MARK: - Horizontal Keep-on-Device + Suggestion Chips Row

    private var chipsStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                keepOnDeviceChip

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
                            Text(displayLabel(for: sample))
                                .font(.caption.weight(.medium))
                                .foregroundStyle(EmberTheme.secondaryText)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.controlBorder, lineWidth: 1)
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

    private var keepOnDeviceChip: some View {
        Button {
            withAnimation(.easeOut(duration: 0.15)) {
                viewModel.keepOnDevice.toggle()
            }
        } label: {
            HStack(spacing: 7) {
                ZStack(alignment: viewModel.keepOnDevice ? .trailing : .leading) {
                    Capsule()
                        .fill(
                            viewModel.keepOnDevice
                                ? EmberTheme.accentFill
                                : EmberTheme.controlBorder.opacity(0.65)
                        )
                        .frame(width: 26, height: 15)

                    Circle()
                        .fill(EmberTheme.onSolid)
                        .frame(width: 11, height: 11)
                        .padding(.horizontal, 2)
                }

                Text("Keep on device")
                    .font(.caption.weight(viewModel.keepOnDevice ? .semibold : .medium))
                    .foregroundStyle(
                        viewModel.keepOnDevice ? EmberTheme.selectionText : EmberTheme.secondaryText
                    )
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(
                viewModel.keepOnDevice ? EmberTheme.accentLight : EmberTheme.paper,
                in: RoundedRectangle(cornerRadius: 8)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 8)
                    .stroke(
                        viewModel.keepOnDevice ? EmberTheme.focus : EmberTheme.controlBorder,
                        lineWidth: 1
                    )
            )
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(viewModel.keepOnDevice ? .isSelected : [])
        .accessibilityLabel("Keep on device")
    }

    private func iconName(for sample: SamplePrompt) -> String {
        switch sample.id {
        case "private": return "shield"
        case "redacted": return "sparkles"
        case "cloud": return "book"
        case "hybrid": return "bell"
        default: return "sparkles"
        }
    }

    private func displayLabel(for sample: SamplePrompt) -> String {
        switch sample.id {
        case "redacted": return "Health budget → Redacted"
        default: return sample.label
        }
    }

    // MARK: - Hearth Composer Card

    private var composerCard: some View {
        HStack(alignment: .bottom, spacing: 6) {
            // Disabled paperclip attachment button
            Button {} label: {
                Image(systemName: "paperclip")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(EmberTheme.muted.opacity(0.65))
                    .frame(width: 38, height: 38)
            }
            .buttonStyle(.plain)
            .disabled(true)
            .accessibilityLabel("Attach files")

            // Vertical multiline TextField
            TextField(
                viewModel.keepOnDevice ? "Message Hearth (on device)…" : "Message Hearth…",
                text: $viewModel.draftPrompt,
                axis: .vertical
            )
            .font(.system(size: 16))
            .foregroundStyle(EmberTheme.text)
            .tint(EmberTheme.accent)
            .lineLimit(1...5)
            .focused($isComposerFocused)
            .padding(.horizontal, 4)
            .padding(.vertical, 8)

            // Disabled microphone button
            Button {} label: {
                Image(systemName: "mic")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(EmberTheme.accent)
                    .frame(width: 38, height: 38)
                    .background(EmberTheme.micBG, in: RoundedRectangle(cornerRadius: 10))
                    .overlay(
                        RoundedRectangle(cornerRadius: 10)
                            .stroke(EmberTheme.secondaryButtonBorder, lineWidth: 1)
                    )
            }
            .buttonStyle(.plain)
            .disabled(true)
            .accessibilityLabel("Voice input")

            // Plum arrow.up send button
            Button {
                Task { await viewModel.sendPrompt() }
            } label: {
                Image(systemName: "arrow.up")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(EmberTheme.onSolid.opacity(canSend ? 1.0 : 0.75))
                    .frame(width: 38, height: 38)
                    .background(
                        canSend ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.55),
                        in: RoundedRectangle(cornerRadius: 10)
                    )
            }
            .buttonStyle(.plain)
            .disabled(!canSend)
            .accessibilityLabel("Send message")
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 7)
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

    // MARK: - Helpers

    private func precedingUserPrompt(for message: ChatMessage) -> String? {
        guard let index = conversationMessages.firstIndex(where: { $0.id == message.id }),
              index > 0
        else {
            return nil
        }
        return conversationMessages[..<index].last(where: { $0.sender == .user })?.text
    }

    private func recordMissingTimestamps(in messages: [ChatMessage]) {
        let now = Date()
        for message in messages where messageTimestamps[message.id] == nil {
            messageTimestamps[message.id] = now
        }
    }

    private func formatTimestamp(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = .autoupdatingCurrent
        formatter.dateFormat = "h:mm a"
        return formatter.string(from: date)
    }
}
