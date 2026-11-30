import Observation
import SwiftUI
import UIKit

/// Shared observable drawer controller injected from `RootTabView` so every screen's `HearthTopBar`
/// can open the Hearth navigation drawer without altering individual screen signatures.
@Observable
@MainActor
final class HearthDrawerState {
    var isOpen: Bool = false
    var currentTitle: String? = "Home"

    func open() {
        withAnimation(.easeOut(duration: 0.22)) {
            isOpen = true
        }
    }

    func close() {
        withAnimation(.easeOut(duration: 0.22)) {
            isOpen = false
        }
    }
}

/// Shared Hearth top navigation bar matching `HearthRootScreen.kt` and `h1.png` / `h2.png`:
/// leading menu button + view title, and Apple Intelligence + Online status chips on the trailing side.
struct HearthTopBar: View {
    let title: String
    @Bindable var viewModel: HearthViewModel
    var onBack: (() -> Void)? = nil
    var onOpenMenu: (() -> Void)? = nil
    @Environment(\.openURL) private var openURL
    @Environment(HearthDrawerState.self) private var drawerState: HearthDrawerState?
    @State private var showAvailabilityPopover: Bool = false

    private var resolvedOpenMenu: (() -> Void)? {
        if let onOpenMenu {
            return onOpenMenu
        }
        if let drawerState {
            return { drawerState.open() }
        }
        return nil
    }

    private var displayTitle: String {
        if onBack == nil, let currentTitle = drawerState?.currentTitle {
            return currentTitle
        }
        return title
    }

    private var onDeviceShortLabel: String {
        switch viewModel.onDeviceAvailability {
        case .available:
            return "Apple Intelligence"
        case .appleIntelligenceNotEnabled:
            return "Apple Intelligence off"
        case .modelNotReady:
            return "Model downloading"
        case .deviceNotEligible:
            return "On-device off"
        case .unavailable:
            return "On-device off"
        }
    }

    private var onDeviceColors: (bg: Color, fg: Color, border: Color) {
        switch viewModel.onDeviceAvailability {
        case .available:
            return (EmberTheme.badgeDeviceBG, EmberTheme.badgeDeviceFG, EmberTheme.badgeDeviceBorder)
        case .modelNotReady:
            return (EmberTheme.badgeCloudBG, EmberTheme.badgeCloudFG, EmberTheme.badgeCloudBorder)
        case .appleIntelligenceNotEnabled, .deviceNotEligible, .unavailable:
            return (EmberTheme.badgeRedactedBG, EmberTheme.badgeRedactedFG, EmberTheme.badgeRedactedBorder)
        }
    }

    var body: some View {
        let openMenu = resolvedOpenMenu

        VStack(spacing: 0) {
            HStack(spacing: 8) {
                if let onBack {
                    Button(action: onBack) {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                                .font(.system(size: 15, weight: .semibold))
                            Text(title)
                                .font(.system(size: 17, weight: .bold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(EmberTheme.accent)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .layoutPriority(1)
                    .accessibilityLabel("Back from \(title)")
                } else {
                    if let openMenu {
                        Button(action: openMenu) {
                            Image(systemName: "line.3.horizontal")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundStyle(EmberTheme.accent)
                                .frame(width: 36, height: 36)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Open menu")
                    }

                    Text(displayTitle)
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(EmberTheme.text)
                        .lineLimit(1)
                        .layoutPriority(1)
                }

                Spacer(minLength: 6)

                HStack(spacing: 6) {
                    Button {
                        showAvailabilityPopover = true
                        Task { await viewModel.refreshAvailability() }
                    } label: {
                        let colors = onDeviceColors
                        statusChip(
                            label: onDeviceShortLabel,
                            dotColor: colors.fg,
                            background: colors.bg,
                            foreground: colors.fg,
                            border: colors.border,
                            isDownloading: viewModel.onDeviceAvailability == .modelNotReady
                        )
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(viewModel.onDeviceAvailability.chipLabel)
                    .popover(isPresented: $showAvailabilityPopover, arrowEdge: .top) {
                        availabilityDetailSheet
                            .presentationCompactAdaptation(.popover)
                            .presentationBackground(EmberTheme.paper)
                    }

                    statusChip(
                        label: viewModel.isOnline ? "Online" : "Offline",
                        dotColor: viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG,
                        background: viewModel.isOnline ? EmberTheme.badgeDeviceBG : EmberTheme.errorBG,
                        foreground: viewModel.isOnline ? EmberTheme.badgeDeviceFG : EmberTheme.errorFG,
                        border: viewModel.isOnline ? EmberTheme.badgeDeviceBorder : EmberTheme.errorBorder,
                        isDownloading: false
                    )
                }
            }
            .frame(minHeight: 36)
            .padding(.leading, onBack == nil && openMenu != nil ? 8 : 16)
            .padding(.trailing, 16)
            .padding(.vertical, 8)
            .background(EmberTheme.paper)

            Rectangle()
                .fill(EmberTheme.border)
                .frame(height: 1)
        }
    }

    @ViewBuilder
    private func statusChip(
        label: String,
        dotColor: Color,
        background: Color,
        foreground: Color,
        border: Color,
        isDownloading: Bool
    ) -> some View {
        HStack(spacing: 5) {
            if isDownloading {
                ProgressView()
                    .controlSize(.mini)
                    .tint(foreground)
                    .scaleEffect(0.75)
                    .frame(width: 10, height: 10)
            } else {
                Circle()
                    .fill(dotColor)
                    .frame(width: 6, height: 6)
            }
            Text(label)
                .font(.system(size: 11, weight: .semibold))
                .lineLimit(1)
        }
        .padding(.horizontal, 9)
        .padding(.vertical, 4)
        .background(background, in: Capsule())
        .overlay(Capsule().stroke(border, lineWidth: 1))
        .foregroundStyle(foreground)
    }

    private var availabilityDetailSheet: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "apple.intelligence")
                    .foregroundStyle(EmberTheme.accent)
                Text(viewModel.onDeviceAvailability.chipLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(EmberTheme.text)
            }

            Text(viewModel.onDeviceAvailability.hintMessage)
                .font(.caption)
                .foregroundStyle(EmberTheme.secondaryText)
                .fixedSize(horizontal: false, vertical: true)

            HStack(spacing: 12) {
                if !viewModel.onDeviceAvailability.isAvailable,
                   let settingsURL = URL(string: UIApplication.openSettingsURLString)
                {
                    Button("Open Settings") {
                        showAvailabilityPopover = false
                        openURL(settingsURL)
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(EmberTheme.accent)
                }

                Button("Re-check") {
                    Task { await viewModel.refreshAvailability() }
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.actionText)
            }
        }
        .padding(14)
        .frame(width: 280, alignment: .leading)
        .background(EmberTheme.paper)
    }
}
