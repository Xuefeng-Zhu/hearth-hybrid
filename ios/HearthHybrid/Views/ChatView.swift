import Foundation
import Helpers
import SwiftUI
import UIKit

private enum FeedbackVote: String, Sendable, Equatable {
    case up
    case down
}

/// Hearth Chat screen matching `ChatScreen.kt`, `h2.png`, and `mobile-stop.png`:
/// top status bar, active thread header with Ember mascot + "Listening"/"Thinking" + search button,
/// plum right-aligned user bubbles, mascot-paired paper assistant bubbles, `web_search` citation chips + links,
/// `EmailDraftCard` and `ReminderApprovalCard` / `MemoryApprovalCard` confirmation cards,
/// subtle route/Why?/latency row, reply actions toolbar, suggestion chips, and Hearth composer card.
struct ChatView: View {
    @Bindable var viewModel: HearthViewModel
    var onOpenArtifacts: (() -> Void)? = nil

    @FocusState private var isComposerFocused: Bool

    @State private var showSearch: Bool = false
    @State private var searchQuery: String = ""
    @State private var messageTimestamps: [UUID: Date] = [:]
    @State private var votesByMessage: [UUID: FeedbackVote] = [:]
    @State private var copiedMessageID: UUID?

    private var conversationMessages: [ChatMessage] {
        viewModel.messages.filter { !$0.isWelcomePlaceholder }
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

    private var canRequestReply: Bool {
        viewModel.isFirebaseConfigured && !viewModel.isSending
    }

    private var canSend: Bool {
        canRequestReply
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

                if let banner = viewModel.toastBanner {
                    undoToastView(banner)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 4)
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }

                chipsStrip
                if !viewModel.isFirebaseConfigured {
                    Text("Add GoogleService-Info.plist and rebuild to use Ember.")
                        .font(.footnote)
                        .foregroundStyle(EmberTheme.secondaryText)
                        .padding(.horizontal, 16)
                        .padding(.bottom, 6)
                }
                composerCard
            }
            .animation(.easeOut(duration: 0.18), value: viewModel.toastBanner?.id)
            .background(EmberTheme.canvas)
            .navigationTitle("Chat")
            .toolbar(.hidden, for: .navigationBar)
            .onAppear {
                recordMissingTimestamps(in: viewModel.messages)
            }
            .onChange(of: viewModel.messages) { _, updated in
                recordMissingTimestamps(in: updated)
            }
            .task(id: searchQuery) {
                let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
                guard showSearch, !q.isEmpty else {
                    viewModel.threadSearchResults = []
                    return
                }
                try? await Task.sleep(for: .milliseconds(250))
                await viewModel.searchAllThreads(query: q)
            }
            .sheet(item: $viewModel.selectedWhy) { details in
                WhySheetView(details: details)
                    .presentationDetents([.medium, .large])
            }
        }
    }

    // MARK: - Thread Header (Active Thread Title + "Listening"/"Thinking" + Search Button)

    private var threadHeader: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                EmberMascotView(pose: headerPose, showGlow: true)
                    .frame(width: 40, height: 40)

                VStack(alignment: .leading, spacing: 1) {
                    Text(viewModel.currentThreadTitle)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(EmberTheme.text)
                        .lineLimit(1)
                    Text(viewModel.isSending ? "Thinking" : "Listening")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.avatarCaption)
                }
                .accessibilityElement(children: .combine)
                .accessibilityLabel("\(viewModel.currentThreadTitle) · \(viewModel.isSending ? "Thinking" : "Listening")")

                Spacer(minLength: 8)

                Button {
                    withAnimation(.easeOut(duration: 0.16)) {
                        showSearch.toggle()
                        if !showSearch {
                            searchQuery = ""
                            viewModel.threadSearchResults = []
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
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 8) {
                        HStack(spacing: 8) {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 14))
                                .foregroundStyle(EmberTheme.muted)

                            TextField("Search messages…", text: $searchQuery)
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
                                viewModel.threadSearchResults = []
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

                    let crossThreadMatches = viewModel.threadSearchResults.filter {
                        $0.threadID != viewModel.activeThreadID
                    }
                    if !crossThreadMatches.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(crossThreadMatches.prefix(5)) { match in
                                    Button {
                                        showSearch = false
                                        searchQuery = ""
                                        viewModel.threadSearchResults = []
                                        Task { await viewModel.openThreadSearchResult(match) }
                                    } label: {
                                        HStack(spacing: 5) {
                                            Image(systemName: "bubble.left")
                                                .font(.system(size: 10, weight: .semibold))
                                                .foregroundStyle(EmberTheme.accent)
                                            Text("\(match.threadTitle): \(match.snippet)")
                                                .font(.caption)
                                                .foregroundStyle(EmberTheme.text)
                                                .lineLimit(1)
                                        }
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .frame(maxWidth: 240)
                                        .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 7))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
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
        let timestampLabel = formatTimestamp(message.createdAt ?? messageTimestamps[message.id] ?? Date())
        let maySave = canSaveMessage(message)

        HStack(alignment: .top, spacing: 8) {
            EmberMascotView(
                pose: isError ? .concerned : .idle,
                showGlow: true
            )
            .frame(width: 30, height: 30)
            .padding(.top, 2)

            VStack(alignment: .leading, spacing: 6) {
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

                // Web search citations under assistant replies that used web_search
                if !isError, !message.webSearches.isEmpty {
                    webSearchSection(message.webSearches)
                }

                // Email draft confirmation cards — only explicit Send calls sendEmailDraft
                if !isError, !message.emailDrafts.isEmpty {
                    ForEach(message.emailDrafts) { draft in
                        EmailDraftCard(
                            draft: draft,
                            state: viewModel.emailDraftStates[draft.id] ?? EmailDraftUIState(),
                            onSend: { to, subject, body in
                                Task {
                                    await viewModel.sendEmailDraft(
                                        draftID: draft.id,
                                        to: to,
                                        subject: subject,
                                        body: body
                                    )
                                }
                            },
                            onCancel: {
                                viewModel.cancelEmailDraft(draftID: draft.id)
                            }
                        )
                    }
                }

                // Reminder approval cards — NEVER executed automatically
                if !isError, !message.reminderProposals.isEmpty {
                    ForEach(message.reminderProposals) { proposal in
                        ReminderApprovalCard(
                            proposal: proposal,
                            state: viewModel.approvalStates[proposal.id] ?? ApprovalCardUIState(),
                            onApprove: {
                                Task {
                                    await viewModel.approveReminderProposal(proposal)
                                }
                            },
                            onDecline: {
                                viewModel.declineApproval(id: proposal.id)
                            },
                            onUndo: {
                                Task {
                                    await viewModel.undoApproval(id: proposal.id)
                                }
                            }
                        )
                    }
                }

                // Memory approval cards — NEVER executed automatically
                if !isError, !message.memoryProposals.isEmpty {
                    ForEach(message.memoryProposals) { proposal in
                        MemoryApprovalCard(
                            proposal: proposal,
                            state: viewModel.approvalStates[proposal.id] ?? ApprovalCardUIState(),
                            onApprove: {
                                Task {
                                    await viewModel.approveMemoryProposal(proposal)
                                }
                            },
                            onDecline: {
                                viewModel.declineApproval(id: proposal.id)
                            },
                            onUndo: {
                                Task {
                                    await viewModel.undoApproval(id: proposal.id)
                                }
                            }
                        )
                    }
                }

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

                // Actions row under assistant reply (copy, retry, thumbs up/down, conditional Save) + time on right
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
                        isEnabled: precedingPrompt != nil && canRequestReply
                    ) {
                        guard let prompt = precedingPrompt, canRequestReply else { return }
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

                    if maySave {
                        saveReplyActionChip(for: message)
                            .padding(.leading, 4)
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

    // MARK: - Web Search Citations ("Searched the web · exa" + up to 5 Links)

    @ViewBuilder
    private func webSearchSection(_ searches: [WebSearchResponse]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            ForEach(Array(searches.enumerated()), id: \.offset) { _, search in
                let provider = resolvedWebSearchProvider(for: search)
                let topLinks = safeWebSearchLinks(from: search.results)

                VStack(alignment: .leading, spacing: 5) {
                    HStack(spacing: 5) {
                        Image(systemName: "globe")
                            .font(.system(size: 11, weight: .semibold))
                        Text("Searched the web · \(provider)")
                            .font(.system(size: 11, weight: .semibold))
                            .lineLimit(1)
                    }
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(EmberTheme.badgeCloudBG, in: Capsule())
                    .overlay(
                        Capsule()
                            .stroke(EmberTheme.badgeCloudBorder, lineWidth: 1)
                    )
                    .foregroundStyle(EmberTheme.badgeCloudFG)

                    if !topLinks.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            ForEach(Array(topLinks.enumerated()), id: \.offset) { _, entry in
                                let host = HearthHelpers.extractHostLabel(entry.url.absoluteString)
                                let rawTitle = entry.item.title.trimmingCharacters(in: .whitespacesAndNewlines)
                                let displayTitle = rawTitle.isEmpty
                                    ? (host.isEmpty ? entry.url.absoluteString : host)
                                    : rawTitle

                                Link(destination: entry.url) {
                                    HStack(spacing: 8) {
                                        Text(displayTitle)
                                            .font(.caption.weight(.medium))
                                            .foregroundStyle(EmberTheme.text)
                                            .lineLimit(1)
                                            .truncationMode(.tail)

                                        Spacer(minLength: 4)

                                        if !host.isEmpty {
                                            Text(host)
                                                .font(.caption2)
                                                .foregroundStyle(EmberTheme.muted)
                                                .lineLimit(1)
                                        }

                                        Image(systemName: "arrow.up.right")
                                            .font(.system(size: 10.5, weight: .semibold))
                                            .foregroundStyle(EmberTheme.accent)
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 9))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 9)
                                            .stroke(EmberTheme.border, lineWidth: 1)
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }
        }
    }

    private func resolvedWebSearchProvider(for search: WebSearchResponse) -> String {
        if let raw = search.provider?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty {
            return raw
        }
        if let fallback = viewModel.toolsStatus?.webSearchProvider?.trimmingCharacters(in: .whitespacesAndNewlines),
           !fallback.isEmpty
        {
            return fallback
        }
        return "exa"
    }

    private func safeWebSearchLinks(from items: [WebSearchItem]) -> [(item: WebSearchItem, url: URL)] {
        var resolved: [(item: WebSearchItem, url: URL)] = []
        for item in items {
            let cleanURL = item.url.trimmingCharacters(in: .whitespacesAndNewlines)
            guard HearthHelpers.isSafeHttpsURL(cleanURL),
                  let url = URL(string: cleanURL)
            else {
                continue
            }
            resolved.append((item, url))
            if resolved.count >= 5 {
                break
            }
        }
        return resolved
    }

    // MARK: - Save Action & Undo Toast

    private func canSaveMessage(_ message: ChatMessage) -> Bool {
        guard message.sender == .ember, message.canSaveAsArtifact else { return false }
        if let why = message.whyDetails {
            return HearthHelpers.canSaveReply(
                route: why.intendedRoute,
                actualSideWire: why.actualSide.rawValue,
                sensitive: why.classifier.sensitive,
                keepOnDevice: why.ruleID == "user_keep_on_device",
                ruleID: why.ruleID,
                text: message.text
            )
        }
        return true
    }

    @ViewBuilder
    private func saveReplyActionChip(for message: ChatMessage) -> some View {
        let isSaving = viewModel.savingReplyIDs.contains(message.id)
        let isSaved = viewModel.savedReplyIDs.contains(message.id)

        Button {
            if isSaved {
                onOpenArtifacts?()
            } else if !isSaving {
                Task { await viewModel.saveReplyAsArtifact(message) }
            }
        } label: {
            HStack(spacing: 4) {
                if isSaving {
                    ProgressView()
                        .controlSize(.mini)
                        .tint(EmberTheme.accent)
                } else {
                    Image(systemName: isSaved ? "checkmark" : "bookmark")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                }

                Text(isSaving ? "Saving…" : (isSaved ? "Saved" : "Save"))
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundStyle(isSaved ? EmberTheme.selectionText : EmberTheme.actionText)
            }
            .padding(.horizontal, 9)
            .padding(.vertical, 5)
            .background(
                isSaved ? EmberTheme.accentLight : EmberTheme.paper,
                in: RoundedRectangle(cornerRadius: 8)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 8)
                    .stroke(isSaved ? EmberTheme.focus : EmberTheme.controlBorder, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
        .disabled(isSaving)
        .accessibilityLabel(isSaved ? "Saved to Artifacts" : "Save reply to Artifacts")
    }

    @ViewBuilder
    private func undoToastView(_ banner: UndoToastBanner) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "bookmark.fill")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(EmberTheme.accent)

            Text(banner.message)
                .font(.caption.weight(.medium))
                .foregroundStyle(EmberTheme.text)
                .lineLimit(2)

            Spacer(minLength: 4)

            if banner.undoCheckpointID != nil {
                Button {
                    Task { await viewModel.undoToastAction(banner) }
                } label: {
                    Text("Undo")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(EmberTheme.accent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 6))
                }
                .buttonStyle(.plain)
            }

            Button {
                viewModel.dismissToast(id: banner.id)
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(EmberTheme.muted)
                    .frame(width: 24, height: 24)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Dismiss notification")
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.controlBorder, lineWidth: 1)
        )
        .shadow(color: EmberTheme.composerShadow, radius: 6, x: 0, y: 2)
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
                        guard canRequestReply else { return }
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
                    .disabled(!canRequestReply)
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
            Button {} label: {
                Image(systemName: "paperclip")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(EmberTheme.muted.opacity(0.65))
                    .frame(width: 38, height: 38)
            }
            .buttonStyle(.plain)
            .disabled(true)
            .accessibilityLabel("Attach files")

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
            messageTimestamps[message.id] = message.createdAt ?? now
        }
    }

    private func formatTimestamp(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = .autoupdatingCurrent
        formatter.dateFormat = "h:mm a"
        return formatter.string(from: date)
    }
}

// MARK: - Approval Cards (`create_reminder`, `save_memory`)

private func approvalStageBadge(_ stage: ApprovalCardStage) -> (text: String, bg: Color, fg: Color, border: Color) {
    switch stage {
    case .approved:
        return ("Approved", EmberTheme.badgeDeviceBG, EmberTheme.badgeDeviceFG, EmberTheme.badgeDeviceBorder)
    case .declined:
        return ("Declined", EmberTheme.badgeOfflineBG, EmberTheme.badgeOfflineFG, EmberTheme.badgeOfflineBorder)
    case .undone:
        return ("Undone", EmberTheme.badgeOfflineBG, EmberTheme.badgeOfflineFG, EmberTheme.badgeOfflineBorder)
    case .failed:
        return ("Failed", EmberTheme.errorBG, EmberTheme.errorFG, EmberTheme.errorBorder)
    case .approving:
        return ("Saving…", EmberTheme.badgeCloudBG, EmberTheme.badgeCloudFG, EmberTheme.badgeCloudBorder)
    case .pending:
        return ("Needs approval", EmberTheme.badgeRedactedBG, EmberTheme.badgeRedactedFG, EmberTheme.badgeRedactedBorder)
    }
}

struct ReminderApprovalCard: View {
    let proposal: ReminderApprovalProposal
    let state: ApprovalCardUIState
    let onApprove: () -> Void
    let onDecline: () -> Void
    let onUndo: () -> Void

    private var formattedDue: String {
        if let date = HearthHelpers.parseFlexibleISODate(proposal.dueAt) {
            return date.formatted(date: .abbreviated, time: .shortened)
        }
        return proposal.dueAt
    }

    var body: some View {
        let badge = approvalStageBadge(state.stage)
        let repeatLabel = HearthHelpers.formatRepeatLabel(proposal.repeatRule)
        let showDecisionButtons = state.stage == .pending || state.stage == .failed

        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                ZStack {
                    RoundedRectangle(cornerRadius: 7)
                        .fill(EmberTheme.accentLight)
                        .frame(width: 28, height: 28)

                    Image(systemName: "bell")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                }

                Text("Reminder proposal")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 6)

                Text(badge.text)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(badge.fg)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background(badge.bg, in: Capsule())
                    .overlay(Capsule().stroke(badge.border, lineWidth: 1))
            }

            VStack(alignment: .leading, spacing: 4) {
                Text(proposal.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                HStack(spacing: 8) {
                    Text("Due: \(formattedDue)")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.secondaryText)

                    if !repeatLabel.isEmpty {
                        Text("· \(repeatLabel)")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(EmberTheme.accent)
                    }
                }
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 8))

            if let statusMessage = state.statusMessage, !statusMessage.isEmpty {
                HStack(spacing: 8) {
                    Text(statusMessage)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(state.isError ? EmberTheme.errorFG : EmberTheme.secondaryText)

                    Spacer(minLength: 4)

                    if state.stage == .approved && state.undoCheckpointID != nil {
                        Button("Undo", action: onUndo)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(EmberTheme.accent)
                            .buttonStyle(.plain)
                    }
                }
            }

            if showDecisionButtons {
                HStack(spacing: 10) {
                    Spacer(minLength: 0)

                    Button(action: onDecline) {
                        Text("Decline")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 8))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(EmberTheme.border, lineWidth: 1)
                            )
                    }
                    .buttonStyle(.plain)

                    Button(action: onApprove) {
                        HStack(spacing: 5) {
                            Image(systemName: "checkmark")
                                .font(.system(size: 11, weight: .semibold))
                            Text("Approve")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}

struct MemoryApprovalCard: View {
    let proposal: MemoryApprovalProposal
    let state: ApprovalCardUIState
    let onApprove: () -> Void
    let onDecline: () -> Void
    let onUndo: () -> Void

    var body: some View {
        let badge = approvalStageBadge(state.stage)
        let kindObj = HearthHelpers.normalizeMemoryKind(proposal.kind)
        let showDecisionButtons = state.stage == .pending || state.stage == .failed

        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                ZStack {
                    RoundedRectangle(cornerRadius: 7)
                        .fill(EmberTheme.accentLight)
                        .frame(width: 28, height: 28)

                    Image(systemName: "book")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                }

                Text("Memory proposal")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 6)

                Text(badge.text)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(badge.fg)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background(badge.bg, in: Capsule())
                    .overlay(Capsule().stroke(badge.border, lineWidth: 1))
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(proposal.key)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)

                    Spacer(minLength: 4)

                    Text(kindObj.sectionTitle)
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 2)
                        .background(EmberTheme.accentLight, in: Capsule())
                }

                Text(proposal.value)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.secondaryText)
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 8))

            if let statusMessage = state.statusMessage, !statusMessage.isEmpty {
                HStack(spacing: 8) {
                    Text(statusMessage)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(state.isError ? EmberTheme.errorFG : EmberTheme.secondaryText)

                    Spacer(minLength: 4)

                    if state.stage == .approved && state.undoCheckpointID != nil {
                        Button("Undo", action: onUndo)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(EmberTheme.accent)
                            .buttonStyle(.plain)
                    }
                }
            }

            if showDecisionButtons {
                HStack(spacing: 10) {
                    Spacer(minLength: 0)

                    Button(action: onDecline) {
                        Text("Decline")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 8))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(EmberTheme.border, lineWidth: 1)
                            )
                    }
                    .buttonStyle(.plain)

                    Button(action: onApprove) {
                        HStack(spacing: 5) {
                            Image(systemName: "checkmark")
                                .font(.system(size: 11, weight: .semibold))
                            Text("Approve")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}

// MARK: - Email Draft Confirmation Card

/// Explicit confirmation card for `draft_email` tool turns (`EmailDraftCard`).
/// Never auto-sends: only tapping Send invokes `HearthViewModel.sendEmailDraft`.
struct EmailDraftCard: View {
    let draft: EmailDraft
    let state: EmailDraftUIState
    let onSend: (String, String, String) -> Void
    let onCancel: () -> Void

    @State private var toText: String
    @State private var subjectText: String
    @State private var bodyText: String

    init(
        draft: EmailDraft,
        state: EmailDraftUIState,
        onSend: @escaping (String, String, String) -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.draft = draft
        self.state = state
        self.onSend = onSend
        self.onCancel = onCancel
        _toText = State(initialValue: draft.to)
        _subjectText = State(initialValue: draft.subject)
        _bodyText = State(initialValue: draft.body)
    }

    private var inputsEnabled: Bool {
        state.stage == .pending || state.stage == .failed
    }

    private var showFooterActions: Bool {
        state.stage != .sent && state.stage != .cancelled
    }

    private var stageBadge: (text: String, bg: Color, fg: Color, border: Color) {
        switch state.stage {
        case .sent:
            return ("Sent", EmberTheme.badgeDeviceBG, EmberTheme.badgeDeviceFG, EmberTheme.badgeDeviceBorder)
        case .cancelled:
            return ("Cancelled", EmberTheme.badgeOfflineBG, EmberTheme.badgeOfflineFG, EmberTheme.badgeOfflineBorder)
        case .failed:
            return ("Failed", EmberTheme.errorBG, EmberTheme.errorFG, EmberTheme.errorBorder)
        case .sending:
            return ("Sending…", EmberTheme.badgeCloudBG, EmberTheme.badgeCloudFG, EmberTheme.badgeCloudBorder)
        case .pending:
            return ("Confirm to send", EmberTheme.badgeRedactedBG, EmberTheme.badgeRedactedFG, EmberTheme.badgeRedactedBorder)
        }
    }

    var body: some View {
        let badge = stageBadge
        let fieldBG = inputsEnabled ? EmberTheme.fieldSurface : EmberTheme.panelMuted
        let fieldBorder = inputsEnabled ? EmberTheme.fieldEdge : EmberTheme.border

        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                ZStack {
                    RoundedRectangle(cornerRadius: 7)
                        .fill(EmberTheme.accentLight)
                        .frame(width: 28, height: 28)

                    Image(systemName: "envelope")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                }

                Text("Email draft")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 6)

                Text(badge.text)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(badge.fg)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background(badge.bg, in: Capsule())
                    .overlay(
                        Capsule()
                            .stroke(badge.border, lineWidth: 1)
                    )
            }

            VStack(alignment: .leading, spacing: 4) {
                Text("To")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)

                TextField("recipient@example.com", text: $toText)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .font(.subheadline)
                    .foregroundStyle(inputsEnabled ? EmberTheme.text : EmberTheme.secondaryText)
                    .tint(EmberTheme.accent)
                    .disabled(!inputsEnabled)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(fieldBG, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(fieldBorder, lineWidth: 1)
                    )
            }

            VStack(alignment: .leading, spacing: 4) {
                Text("Subject")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)

                TextField("Subject", text: $subjectText)
                    .font(.subheadline)
                    .foregroundStyle(inputsEnabled ? EmberTheme.text : EmberTheme.secondaryText)
                    .tint(EmberTheme.accent)
                    .disabled(!inputsEnabled)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(fieldBG, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(fieldBorder, lineWidth: 1)
                    )
            }

            VStack(alignment: .leading, spacing: 4) {
                Text("Body")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.secondaryText)

                TextEditor(text: $bodyText)
                    .font(.subheadline)
                    .foregroundStyle(inputsEnabled ? EmberTheme.text : EmberTheme.secondaryText)
                    .tint(EmberTheme.accent)
                    .scrollContentBackground(.hidden)
                    .disabled(!inputsEnabled)
                    .frame(minHeight: 88, maxHeight: 160)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 4)
                    .background(fieldBG, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(fieldBorder, lineWidth: 1)
                    )
            }

            if let statusMessage = state.statusMessage?.trimmingCharacters(in: .whitespacesAndNewlines),
               !statusMessage.isEmpty
            {
                let statusBG: Color = state.isError
                    ? EmberTheme.errorBG
                    : (state.stage == .sent ? EmberTheme.badgeDeviceBG : EmberTheme.panelMuted)
                let statusFG: Color = state.isError
                    ? EmberTheme.errorFG
                    : (state.stage == .sent ? EmberTheme.badgeDeviceFG : EmberTheme.secondaryText)
                let statusBorder: Color = state.isError
                    ? EmberTheme.errorBorder
                    : (state.stage == .sent ? EmberTheme.badgeDeviceBorder : EmberTheme.border)

                Text(statusMessage)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(statusFG)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 7)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(statusBG, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(statusBorder, lineWidth: 1)
                    )
            }

            if showFooterActions {
                HStack(spacing: 10) {
                    Spacer(minLength: 0)

                    Button {
                        onCancel()
                    } label: {
                        Text("Cancel")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(EmberTheme.panelMuted, in: RoundedRectangle(cornerRadius: 8))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(EmberTheme.border, lineWidth: 1)
                            )
                    }
                    .buttonStyle(.plain)
                    .disabled(state.stage == .sending)

                    Button {
                        onSend(toText, subjectText, bodyText)
                    } label: {
                        HStack(spacing: 6) {
                            if state.stage == .sending {
                                ProgressView()
                                    .controlSize(.mini)
                                    .tint(EmberTheme.onSolid)
                            } else {
                                Image(systemName: "paperplane.fill")
                                    .font(.system(size: 11, weight: .semibold))
                            }
                            Text(state.stage == .sending ? "Sending…" : "Send")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(
                            state.stage == .sending
                                ? EmberTheme.accentFill.opacity(0.6)
                                : EmberTheme.accentFill,
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(state.stage == .sending)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}
