import SwiftUI
import UIKit

/// Shared Hearth top navigation bar matching `HearthRootScreen.kt` and `h1.png` / `h2.png`:
/// view title on the leading side and Apple Intelligence + Online status chips on the trailing side.
struct HearthTopBar: View {
    let title: String
    @Bindable var viewModel: HearthViewModel
    var onBack: (() -> Void)? = nil
    @Environment(\.openURL) private var openURL
    @State private var showAvailabilityPopover: Bool = false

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
        VStack(spacing: 0) {
            HStack(spacing: 10) {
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
                    Text(title)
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
            .padding(.horizontal, 16)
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
