import SwiftUI

/// Primary household navigation destinations matching Hearth's mobile drawer (`web/index.html`).
enum HearthDestination: String, CaseIterable, Hashable, Identifiable, Sendable {
    case home
    case chat
    case timeline
    case artifacts
    case reminders
    case inbox
    case memory
    case skills
    case settings

    static let primaryDrawerDestinations: [HearthDestination] = [
        .home,
        .chat,
        .timeline,
        .artifacts,
        .reminders,
        .inbox,
        .memory,
        .skills,
    ]

    var id: String { rawValue }

    var title: String {
        switch self {
        case .home: return "Home"
        case .chat: return "Chat"
        case .timeline: return "Timeline"
        case .artifacts: return "Artifacts"
        case .reminders: return "Reminders"
        case .inbox: return "Inbox"
        case .memory: return "Memory"
        case .skills: return "Skills"
        case .settings: return "Settings"
        }
    }

    var systemImage: String {
        switch self {
        case .home: return "house"
        case .chat: return "message"
        case .timeline: return "clock"
        case .artifacts: return "doc.text"
        case .reminders: return "bell"
        case .inbox: return "tray"
        case .memory: return "book"
        case .skills: return "sparkles"
        case .settings: return "gearshape"
        }
    }
}

/// Top-level container for Hearth Hybrid iOS with a single `NavigationStack` and leading slide-out drawer.
struct RootTabView: View {
    @Bindable var viewModel: HearthViewModel
    @State private var selectedDestination: HearthDestination = .home
    @State private var drawerState = HearthDrawerState()
    @State private var renamingThread: ChatThreadItem?
    @State private var renameThreadText: String = ""

    private var alertBinding: Binding<Bool> {
        Binding(
            get: { viewModel.alertMessage != nil },
            set: { if !$0 { viewModel.alertMessage = nil } }
        )
    }

    private var renameAlertBinding: Binding<Bool> {
        Binding(
            get: { renamingThread != nil },
            set: { if !$0 { renamingThread = nil } }
        )
    }

    private var modeLabel: String {
        if !viewModel.isOnline {
            return "Offline mode"
        } else if viewModel.keepOnDevice {
            return "On-device only"
        } else {
            return "Hybrid mode"
        }
    }

    var body: some View {
        ZStack(alignment: .leading) {
            NavigationStack {
                destinationView
                    .navigationTitle(selectedDestination.title)
                    .toolbar(.hidden, for: .navigationBar)
            }
            .environment(drawerState)

            if drawerState.isOpen {
                Color(hex: 0x271A2F, alpha: 0.5)
                    .ignoresSafeArea()
                    .contentShape(Rectangle())
                    .onTapGesture {
                        closeDrawer()
                    }
                    .accessibilityHidden(true)
                    .transition(.opacity)
                    .zIndex(1)

                drawerOverlay
                    .transition(.move(edge: .leading))
                    .zIndex(2)
            }

            if selectedDestination != .chat, let banner = viewModel.toastBanner {
                VStack {
                    Spacer()
                    globalUndoToast(banner)
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .zIndex(3)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.easeOut(duration: 0.18), value: viewModel.toastBanner?.id)
        .tint(EmberTheme.accent)
        .task {
            drawerState.currentTitle = selectedDestination.title
            await viewModel.boot()
        }
        .onChange(of: selectedDestination) { _, updated in
            drawerState.currentTitle = updated.title
        }
        .onChange(of: viewModel.isOnline) { _, isOnline in
            if isOnline {
                Task { await viewModel.refreshSprite() }
            }
        }
        .onChange(of: viewModel.showEmail) { _, showEmail in
            if !showEmail && selectedDestination == .inbox {
                selectDestination(.home)
            }
        }
        .alert("Hearth", isPresented: alertBinding) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(viewModel.alertMessage ?? "")
        }
        .alert("Rename chat", isPresented: renameAlertBinding) {
            TextField("Chat title", text: $renameThreadText)
            Button("Cancel", role: .cancel) {
                renamingThread = nil
            }
            Button("Save") {
                if let target = renamingThread {
                    let updatedTitle = renameThreadText
                    renamingThread = nil
                    Task {
                        await viewModel.renameThread(target, newTitle: updatedTitle)
                    }
                }
            }
        } message: {
            Text("Enter a new title for this conversation.")
        }
    }

    // MARK: - Active Destination View

    @ViewBuilder
    private var destinationView: some View {
        switch selectedDestination {
        case .home:
            HomeView(
                viewModel: viewModel,
                onOpenChat: { prefill in
                    if let prefill, !prefill.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        viewModel.draftPrompt = prefill
                    }
                    selectDestination(.chat)
                },
                onOpenInbox: { messageID in
                    viewModel.selectInboxMessage(messageID)
                    selectDestination(.inbox, resetInboxSelection: false)
                },
                onAskAboutInboxMessage: { summary in
                    selectDestination(.chat)
                    Task { await viewModel.askAboutInboxMessage(summary) }
                },
                onOpenReminders: { selectDestination(.reminders) },
                onOpenMemory: { selectDestination(.memory) },
                onOpenTimeline: { selectDestination(.timeline) }
            )

        case .chat:
            ChatView(
                viewModel: viewModel,
                onOpenArtifacts: { selectDestination(.artifacts) }
            )

        case .timeline:
            ActivityView(viewModel: viewModel)

        case .artifacts:
            ArtifactsView(viewModel: viewModel)

        case .reminders:
            RemindersView(viewModel: viewModel)

        case .inbox:
            InboxView(
                viewModel: viewModel,
                onAskAboutMessage: { summary in
                    selectDestination(.chat)
                    Task { await viewModel.askAboutInboxMessage(summary) }
                }
            )

        case .memory:
            MemoryView(viewModel: viewModel)

        case .skills:
            SkillsView(
                viewModel: viewModel,
                onRunSkill: { prompt in
                    selectDestination(.chat)
                    Task {
                        await viewModel.startNewChatThread(prefill: prompt)
                    }
                }
            )

        case .settings:
            SettingsView(viewModel: viewModel)
        }
    }

    // MARK: - Leading Drawer Overlay

    private var drawerOverlay: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                EmberMascotView(pose: .idle, showGlow: false)
                    .frame(width: 30, height: 28)

                Text("Hearth")
                    .font(.system(size: 22, weight: .semibold, design: .serif))
                    .tracking(-0.5)
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 8)

                Button {
                    closeDrawer()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(EmberTheme.accent)
                        .frame(width: 36, height: 36)
                        .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 9))
                        .overlay(
                            RoundedRectangle(cornerRadius: 9)
                                .stroke(EmberTheme.border, lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Close menu")
            }
            .padding(.leading, 16)
            .padding(.trailing, 12)
            .padding(.vertical, 12)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            ScrollView {
                let visibleDestinations = HearthDestination.primaryDrawerDestinations.filter {
                    viewModel.showEmail || $0 != .inbox
                }
                VStack(alignment: .leading, spacing: 4) {
                    ForEach(visibleDestinations) { destination in
                        drawerRow(for: destination)
                    }

                    // Chats section below the 8 nav items and above Settings
                    Rectangle()
                        .fill(EmberTheme.border)
                        .frame(height: 1)
                        .padding(.vertical, 8)

                    HStack {
                        Text("Chats")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(EmberTheme.muted)
                            .textCase(.uppercase)

                        Spacer(minLength: 4)

                        Button {
                            selectDestination(.chat, closeMenu: true)
                            Task {
                                await viewModel.startNewChatThread()
                            }
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "plus")
                                    .font(.system(size: 11, weight: .bold))
                                Text("New chat")
                                    .font(.caption.weight(.semibold))
                            }
                            .foregroundStyle(EmberTheme.accent)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 6))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("New chat")
                    }
                    .padding(.horizontal, 8)
                    .padding(.bottom, 2)

                    ForEach(viewModel.drawerThreads) { threadItem in
                        threadDrawerRow(threadItem)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
            }

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)

            VStack(alignment: .leading, spacing: 4) {
                drawerRow(for: .settings)

                HStack(spacing: 8) {
                    Circle()
                        .fill(viewModel.isOnline ? EmberTheme.connectionDot : EmberTheme.errorFG)
                        .frame(width: 7, height: 7)

                    Text(modeLabel)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(EmberTheme.secondaryText)
                        .lineLimit(1)

                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 8)
                .padding(.vertical, 6)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
        }
        .frame(width: 288)
        .frame(maxHeight: .infinity)
        .background(EmberTheme.paper)
        .overlay(alignment: .trailing) {
            Rectangle()
                .fill(EmberTheme.border)
                .frame(width: 1)
                .ignoresSafeArea()
        }
        .shadow(color: EmberTheme.composerShadow, radius: 12, x: 4, y: 0)
    }

    @ViewBuilder
    private func drawerRow(for destination: HearthDestination) -> some View {
        let isSelected = selectedDestination == destination

        Button {
            selectDestination(destination, closeMenu: true)
        } label: {
            HStack(spacing: 12) {
                Image(systemName: destination.systemImage)
                    .font(.system(size: 16, weight: isSelected ? .semibold : .medium))
                    .foregroundStyle(isSelected ? EmberTheme.accent : EmberTheme.muted)
                    .frame(width: 22)

                Text(destination.title)
                    .font(.system(size: 15, weight: isSelected ? .semibold : .medium))
                    .foregroundStyle(isSelected ? EmberTheme.selectionText : EmberTheme.text)
                    .lineLimit(1)

                Spacer(minLength: 0)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .frame(minHeight: 44)
            .background(
                isSelected ? EmberTheme.navActive : Color.clear,
                in: RoundedRectangle(cornerRadius: 10)
            )
            .contentShape(RoundedRectangle(cornerRadius: 10))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    @ViewBuilder
    private func threadDrawerRow(_ item: ChatThreadItem) -> some View {
        let isActive = selectedDestination == .chat && viewModel.isThreadSelected(item)
        let iconName = item.isMain
            ? "bubble.left.and.bubble.right"
            : (item.pinned ? "pin.fill" : "bubble.left")

        let rowButton = Button {
            selectDestination(.chat, closeMenu: true)
            Task {
                await viewModel.selectThread(item)
            }
        } label: {
            HStack(spacing: 10) {
                Image(systemName: iconName)
                    .font(.system(size: 13.5, weight: isActive ? .semibold : .regular))
                    .foregroundStyle(isActive ? EmberTheme.accent : EmberTheme.muted)
                    .frame(width: 20)

                Text(item.title)
                    .font(.system(size: 14, weight: isActive ? .semibold : .regular))
                    .foregroundStyle(isActive ? EmberTheme.selectionText : EmberTheme.text)
                    .lineLimit(1)

                Spacer(minLength: 0)

                if item.pinned && !item.isMain {
                    Image(systemName: "pin.fill")
                        .font(.system(size: 10))
                        .foregroundStyle(EmberTheme.accent)
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .frame(minHeight: 38)
            .background(
                isActive ? EmberTheme.navActive : Color.clear,
                in: RoundedRectangle(cornerRadius: 9)
            )
            .contentShape(RoundedRectangle(cornerRadius: 9))
        }
        .buttonStyle(.plain)

        if item.isMain {
            rowButton
        } else {
            rowButton
                .contextMenu {
                    Button {
                        renameThreadText = item.title
                        renamingThread = item
                    } label: {
                        Label("Rename", systemImage: "pencil")
                    }

                    Button {
                        Task {
                            await viewModel.togglePinThread(item)
                        }
                    } label: {
                        Label(
                            item.pinned ? "Unpin" : "Pin",
                            systemImage: item.pinned ? "pin.slash" : "pin"
                        )
                    }

                    Divider()

                    Button(role: .destructive) {
                        Task {
                            await viewModel.deleteThread(item)
                        }
                    } label: {
                        Label("Delete", systemImage: "trash")
                    }
                }
        }
    }

    @ViewBuilder
    private func globalUndoToast(_ banner: UndoToastBanner) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "arrow.uturn.backward.circle.fill")
                .font(.system(size: 14, weight: .semibold))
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
        .padding(.vertical, 10)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.controlBorder, lineWidth: 1)
        )
        .shadow(color: EmberTheme.composerShadow, radius: 6, x: 0, y: 2)
    }

    // MARK: - Navigation & Drawer Actions

    private func openDrawer() {
        withAnimation(.easeOut(duration: 0.22)) {
            drawerState.isOpen = true
        }
    }

    private func closeDrawer() {
        withAnimation(.easeOut(duration: 0.22)) {
            drawerState.isOpen = false
        }
    }

    private func selectDestination(
        _ destination: HearthDestination,
        resetInboxSelection: Bool = true,
        closeMenu: Bool = false
    ) {
        if resetInboxSelection && destination == .inbox && selectedDestination != .inbox {
            viewModel.selectInboxMessage(nil)
        }
        selectedDestination = destination
        drawerState.currentTitle = destination.title
        if closeMenu || drawerState.isOpen {
            closeDrawer()
        }
    }
}
