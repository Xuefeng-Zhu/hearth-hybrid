import Helpers
import SwiftUI

/// Household Inbox screen (AgentMail) with `.searchable` filtering, list + detail views,
/// locally-redacted "Ask about this", and explicit-confirm Reply (`TextEditor` + `Send`),
/// hidden when the Settings email toggle (`viewModel.showEmail`) is off.
struct InboxView: View {
    @Bindable var viewModel: HearthViewModel
    let onAskAboutMessage: (InboxMessageSummary) -> Void

    @State private var searchQuery: String = ""
    @State private var replyDrafts: [String: String] = [:]

    private var selectedSummary: InboxMessageSummary? {
        guard let selectedID = viewModel.selectedInboxMessageID else { return nil }
        return viewModel.inboxMessages.first(where: { $0.id == selectedID })
    }

    private var filteredMessages: [InboxMessageSummary] {
        HearthHelpers.filterItems(viewModel.inboxMessages, query: searchQuery) { message in
            let cachedBody = viewModel.inboxDetails[message.id]?.text ?? ""
            return [
                message.from,
                HearthHelpers.formatSenderName(message.from),
                message.subject,
                message.preview,
                cachedBody,
            ]
        }
    }

    var body: some View {
        if viewModel.showEmail {
            NavigationStack {
                VStack(spacing: 0) {
                    HearthTopBar(title: "Inbox", viewModel: viewModel)

                    if let summary = selectedSummary {
                        detailPane(summary: summary)
                    } else {
                        listPane
                    }
                }
                .background(EmberTheme.canvas)
                .navigationTitle("Inbox")
                .searchable(text: $searchQuery, prompt: "Search inbox")
                .toolbar(.hidden, for: .navigationBar)
                .task {
                    if viewModel.showEmail
                        && viewModel.inboxMessages.isEmpty
                        && !viewModel.inboxDisabled
                        && viewModel.isOnline
                    {
                        await viewModel.refreshInbox()
                    }
                }
            }
        } else {
            EmptyView()
        }
    }

    // MARK: - List Pane

    private var listPane: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                introSection

                if !viewModel.inboxDisabled {
                    searchFilterField
                }

                if viewModel.inboxDisabled {
                    statusCard(message: "Email is turned off on this server", showMascot: true)
                } else if viewModel.isLoadingInbox && viewModel.inboxMessages.isEmpty {
                    HStack(spacing: 12) {
                        ProgressView()
                            .controlSize(.small)
                            .tint(EmberTheme.accent)
                        Text("Checking household mail…")
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.muted)
                        Spacer(minLength: 0)
                    }
                    .padding(20)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(EmberTheme.border, lineWidth: 1)
                    )
                } else if let error = viewModel.inboxError, viewModel.inboxMessages.isEmpty {
                    Text(error)
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.errorFG)
                        .padding(16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(EmberTheme.errorBG, in: RoundedRectangle(cornerRadius: 16))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke(EmberTheme.errorBorder, lineWidth: 1)
                        )
                } else if viewModel.inboxMessages.isEmpty {
                    statusCard(
                        message: viewModel.isOnline
                            ? "Your household inbox is calm — no messages yet."
                            : "Connect Sprite backend to check household mail.",
                        showMascot: true
                    )
                } else if filteredMessages.isEmpty {
                    statusCard(
                        message: "No messages match \"\(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines))\".",
                        showMascot: false
                    )
                } else {
                    LazyVStack(spacing: 12) {
                        ForEach(filteredMessages) { message in
                            messageRowCard(message)
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 18)
        }
        .scrollDismissesKeyboard(.interactively)
        .refreshable {
            await viewModel.refreshInbox()
        }
    }

    private var introSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Inbox")
                        .font(.system(size: 28, weight: .medium, design: .serif))
                        .tracking(-0.6)
                        .foregroundStyle(EmberTheme.text)
                    Text("Review household mail, reply directly, or ask Ember for redacted summaries.")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.secondaryText)
                }

                Spacer(minLength: 0)

                Button {
                    Task { await viewModel.refreshInbox() }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "arrow.clockwise")
                            .font(.caption.weight(.semibold))
                        Text("Check mail")
                            .font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.controlBorder, lineWidth: 1)
                    )
                    .foregroundStyle(EmberTheme.accent)
                }
                .buttonStyle(.plain)
            }

            if let address = viewModel.inboxAddress?.trimmingCharacters(in: .whitespacesAndNewlines),
               !address.isEmpty
            {
                HStack(spacing: 6) {
                    Image(systemName: "envelope")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                    Text(address)
                        .font(.caption)
                        .foregroundStyle(EmberTheme.secondaryText)
                        .lineLimit(1)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 4)
                .background(EmberTheme.panelMuted, in: Capsule())
                .overlay(
                    Capsule()
                        .stroke(EmberTheme.border, lineWidth: 1)
                )
            }
        }
    }

    private var searchFilterField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(EmberTheme.muted)

            TextField("Search inbox…", text: $searchQuery)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.text)
                .tint(EmberTheme.accent)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 14))
                        .foregroundStyle(EmberTheme.muted)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Clear inbox search")
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 10))
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(EmberTheme.fieldBorder, lineWidth: 1)
        )
    }

    @ViewBuilder
    private func messageRowCard(_ message: InboxMessageSummary) -> some View {
        let sender = HearthHelpers.formatSenderName(message.from)
        let relTime = HearthHelpers.formatRelativeTime(message.timestamp)
        let subject = message.subject.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "(No subject)"
            : message.subject

        VStack(alignment: .leading, spacing: 0) {
            Button {
                viewModel.selectInboxMessage(message.id)
            } label: {
                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Text(sender)
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(EmberTheme.accent)
                            .lineLimit(1)

                        Spacer(minLength: 4)

                        if !relTime.isEmpty {
                            Text(relTime)
                                .font(.caption2)
                                .foregroundStyle(EmberTheme.muted)
                        }
                    }

                    Text(subject)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(EmberTheme.text)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)

                    if !message.preview.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        Text(message.preview)
                            .font(.subheadline)
                            .foregroundStyle(EmberTheme.secondaryText)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            HStack {
                Button {
                    viewModel.selectInboxMessage(message.id)
                } label: {
                    Text("Tap to read")
                        .font(.caption)
                        .foregroundStyle(EmberTheme.muted)
                }
                .buttonStyle(.plain)

                Spacer(minLength: 8)

                Button {
                    onAskAboutMessage(message)
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "shield.lefthalf.filled")
                            .font(.system(size: 12, weight: .semibold))
                        Text("Ask about this")
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(viewModel.isSending ? EmberTheme.muted : EmberTheme.accent)
                    .padding(.vertical, 3)
                }
                .buttonStyle(.plain)
                .disabled(viewModel.isSending)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 9)
        }
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    // MARK: - Detail Pane & Explicit Reply Card

    @ViewBuilder
    private func detailPane(summary: InboxMessageSummary) -> some View {
        let detail = viewModel.inboxDetails[summary.id]
        let rawSubject = (detail?.subject.isEmpty == false ? detail?.subject : summary.subject) ?? summary.subject
        let subject = rawSubject.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "(No subject)" : rawSubject
        let rawFrom = (detail?.from.isEmpty == false ? detail?.from : summary.from) ?? summary.from
        let from = rawFrom.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Household inbox" : rawFrom
        let rawTimestamp = (detail?.timestamp.isEmpty == false ? detail?.timestamp : summary.timestamp) ?? summary.timestamp
        let formattedTime = rawTimestamp.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? ""
            : HomeView.formatReminderTime(rawTimestamp)

        let bodyText: String = {
            if let detail, !detail.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                return detail.text
            } else if viewModel.isLoadingInboxDetail && !summary.preview.isEmpty {
                return "\(summary.preview)\n\nLoading full message…"
            } else if viewModel.isLoadingInboxDetail {
                return "Loading message…"
            } else if !summary.preview.isEmpty {
                return summary.preview
            } else {
                return "(Empty message body)"
            }
        }()

        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Button {
                        viewModel.selectInboxMessage(nil)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.left")
                                .font(.caption.weight(.semibold))
                            Text("All messages")
                                .font(.caption.weight(.semibold))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(EmberTheme.controlBorder, lineWidth: 1)
                        )
                        .foregroundStyle(EmberTheme.accent)
                    }
                    .buttonStyle(.plain)

                    Spacer(minLength: 8)

                    Button {
                        onAskAboutMessage(summary)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "shield.lefthalf.filled")
                                .font(.caption.weight(.semibold))
                            Text("Ask about this")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(
                            viewModel.isSending ? EmberTheme.accentFill.opacity(0.5) : EmberTheme.accentFill,
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(viewModel.isSending)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text(subject)
                        .font(.system(size: 22, weight: .semibold, design: .serif))
                        .foregroundStyle(EmberTheme.text)

                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Text("From \(from)")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(EmberTheme.secondaryText)

                        Spacer(minLength: 4)

                        if !formattedTime.isEmpty {
                            Text(formattedTime)
                                .font(.caption2)
                                .foregroundStyle(EmberTheme.muted)
                        }
                    }

                    HStack(spacing: 6) {
                        Image(systemName: "shield.lefthalf.filled")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(EmberTheme.badgePrivateFG)
                        Text("Personal details are redacted on device before asking Ember.")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(EmberTheme.badgePrivateFG)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(EmberTheme.badgePrivateBG, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(EmberTheme.badgePrivateBorder, lineWidth: 1)
                    )

                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)

                    if viewModel.isLoadingInboxDetail && detail == nil {
                        HStack(spacing: 8) {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.accent)
                            Text("Loading full message…")
                                .font(.caption)
                                .foregroundStyle(EmberTheme.muted)
                        }
                    }

                    Text(bodyText)
                        .font(.body)
                        .lineSpacing(3)
                        .foregroundStyle(EmberTheme.text)
                        .textSelection(.enabled)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(16)
                .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
                .overlay(
                    RoundedRectangle(cornerRadius: 16)
                        .stroke(EmberTheme.border, lineWidth: 1)
                )

                if viewModel.showEmail && !viewModel.inboxDisabled {
                    replyCard(summary: summary, senderLabel: HearthHelpers.formatSenderName(from))
                }
            }
            .padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    @ViewBuilder
    private func replyCard(summary: InboxMessageSummary, senderLabel: String) -> some View {
        let currentDraft = replyDrafts[summary.id, default: ""]
        let canSendReply = viewModel.showEmail
            && !viewModel.inboxDisabled
            && viewModel.isOnline
            && !viewModel.isSendingInboxReply
            && !currentDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty

        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 7) {
                Image(systemName: "arrowshape.turn.up.left")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(EmberTheme.accent)
                Text("Reply to \(senderLabel)")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
                    .lineLimit(1)
                Spacer(minLength: 4)
            }

            ZStack(alignment: .topLeading) {
                if currentDraft.isEmpty {
                    Text("Write a reply…")
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.muted)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 13)
                        .allowsHitTesting(false)
                }

                TextEditor(text: replyBinding(for: summary.id))
                    .scrollContentBackground(.hidden)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.text)
                    .tint(EmberTheme.accent)
                    .frame(minHeight: 100, maxHeight: 180)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 6)
            }
            .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 10))
            .overlay(
                RoundedRectangle(cornerRadius: 10)
                    .stroke(EmberTheme.fieldEdge, lineWidth: 1)
            )

            HStack(alignment: .center, spacing: 10) {
                if let status = viewModel.inboxReplyStatuses[summary.id] {
                    Text(status.message)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(status.isError ? EmberTheme.errorFG : EmberTheme.badgeDeviceFG)
                } else {
                    Text("Only tapping Send dispatches this reply.")
                        .font(.caption2)
                        .foregroundStyle(EmberTheme.muted)
                }

                Spacer(minLength: 8)

                // Explicit user Send tap is the sole call site passing `confirmed: true`.
                Button {
                    let textToSend = currentDraft
                    Task {
                        let sent = await viewModel.sendInboxReplyFromUserTap(
                            messageID: summary.id,
                            text: textToSend,
                            confirmed: true
                        )
                        if sent {
                            replyDrafts[summary.id] = ""
                        }
                    }
                } label: {
                    HStack(spacing: 6) {
                        if viewModel.isSendingInboxReply {
                            ProgressView()
                                .controlSize(.small)
                                .tint(EmberTheme.onSolid)
                        } else {
                            Image(systemName: "paperplane.fill")
                                .font(.caption.weight(.semibold))
                        }
                        Text(viewModel.isSendingInboxReply ? "Sending…" : "Send")
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(EmberTheme.onSolid)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(
                        canSendReply ? EmberTheme.accentFill : EmberTheme.accentFill.opacity(0.45),
                        in: RoundedRectangle(cornerRadius: 8)
                    )
                }
                .buttonStyle(.plain)
                .disabled(!canSendReply)
            }
        }
        .padding(16)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    private func replyBinding(for messageID: String) -> Binding<String> {
        Binding(
            get: { replyDrafts[messageID, default: ""] },
            set: { updated in
                replyDrafts[messageID] = updated
                if viewModel.inboxReplyStatuses[messageID] != nil {
                    viewModel.inboxReplyStatuses[messageID] = nil
                }
            }
        )
    }

    @ViewBuilder
    private func statusCard(message: String, showMascot: Bool) -> some View {
        VStack(spacing: 10) {
            if showMascot {
                EmberMascotView(pose: .idle, showGlow: false)
                    .frame(width: 64)
            }
            Text(message)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.muted)
                .multilineTextAlignment(.center)
        }
        .padding(24)
        .frame(maxWidth: .infinity)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 16))
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }
}
