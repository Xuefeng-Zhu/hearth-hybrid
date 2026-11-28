import SwiftUI
import UIKit

/// Semantic Hearth design tokens matching `web/src/style.css` and Android's `EmberTheme.kt`
/// with dynamic light and dark mode trait resolution.
enum EmberTheme {
    // MARK: - Core Surfaces

    static let canvas = Color(light: 0xFBF9F6, dark: 0x211B24)
    static let paper = Color(light: 0xFFFDFC, dark: 0x2C2431)
    static let sidebar = Color(light: 0xF4EFED, dark: 0x342A39)
    static let panelMuted = Color(light: 0xF8F4F2, dark: 0x342A39)
    static let fieldSurface = Color(light: 0xFFFFFF, dark: 0x2C2431)
    static let codeBG = Color(light: 0xF3EDF3, dark: 0x342A39)
    static let onSolid = Color(light: 0xFFFFFF, dark: 0xFFFFFF)

    // MARK: - Typography Colors

    static let text = Color(light: 0x271F2C, dark: 0xEEE7EE)
    static let secondaryText = Color(light: 0x514257, dark: 0xC0B2C2)
    static let muted = Color(light: 0x6E6572, dark: 0xC0B2C2)
    static let statusText = Color(light: 0x594C60, dark: 0xC0B2C2)
    static let avatarCaption = Color(light: 0x785669, dark: 0xC0B2C2)
    static let timelineNumber = Color(light: 0x4D2B59, dark: 0xF3E3F7)

    // MARK: - Plum Accent & Interactive States

    static let accent = Color(light: 0x693E75, dark: 0xE0B7EC)
    static let accentFill = Color(light: 0x693E75, dark: 0x865D93)
    static let accentFillHover = Color(light: 0x572F63, dark: 0x895B99)
    static let accentLight = Color(light: 0xF2E9F3, dark: 0x402C49)
    static let focus = Color(light: 0x895296, dark: 0xE0B7EC)
    static let composerFocus = Color(light: 0xAA83B3, dark: 0xE0B7EC)
    static let selectionText = Color(light: 0x563061, dark: 0xE0B7EC)
    static let actionText = Color(light: 0x63376F, dark: 0xE0B7EC)
    static let noticeText = Color(light: 0x51305B, dark: 0xE0B7EC)
    static let activityDot = Color(light: 0x90609E, dark: 0xE0B7EC)
    static let navHover = Color(light: 0xEFE6EE, dark: 0x402C49)
    static let navActive = Color(light: 0xEADEEB, dark: 0x402C49)
    static let micBG = Color(light: 0xF3EBF2, dark: 0x402C49)

    // MARK: - Borders & Shadows

    static let border = Color(light: 0xE8E1E7, dark: 0x493B4E)
    static let controlBorder = Color(light: 0xDFD2DE, dark: 0xA292AA)
    static let fieldEdge = Color(light: 0x8B758E, dark: 0xA292AA)
    static let fieldBorder = Color(light: 0xDCD1DB, dark: 0xA292AA)
    static let secondaryButtonBorder = Color(light: 0xE6D5E9, dark: 0xA292AA)
    static let promptHoverBorder = Color(light: 0xAF8BB8, dark: 0xA292AA)

    static let composerShadow = Color(
        light: 0x432146,
        lightAlpha: CGFloat(0x0B) / 255.0,
        dark: 0x120B16,
        darkAlpha: CGFloat(0x40) / 255.0
    )
    static let faceGlow = Color(
        light: 0xFFEAD7,
        lightAlpha: CGFloat(0x88) / 255.0,
        dark: 0x211B24,
        darkAlpha: 0.0
    )

    // MARK: - Semantic & Route Badges (`web/src/style.css`)

    static let connectionDot = Color(light: 0x538060, dark: 0xA5DEBD)

    static let badgeDeviceBG = Color(light: 0xE9F1E9, dark: 0x283C33)
    static let badgeDeviceFG = Color(light: 0x305C3D, dark: 0xA5DEBD)
    static let badgeDeviceBorder = Color(light: 0xC9DEC9, dark: 0x406152)

    static let badgeCloudBG = Color(light: 0xE7F0FB, dark: 0x273748)
    static let badgeCloudFG = Color(light: 0x245477, dark: 0xBBDBF7)
    static let badgeCloudBorder = Color(light: 0xD3E2EF, dark: 0x486481)

    static let badgeRedactedBG = Color(light: 0xF8EEE3, dark: 0x433226)
    static let badgeRedactedFG = Color(light: 0x865023, dark: 0xF0CCAB)
    static let badgeRedactedBorder = Color(light: 0xEBD7C0, dark: 0x6F543F)

    static let badgeOfflineBG = Color(light: 0xEEE8ED, dark: 0x342A39)
    static let badgeOfflineFG = Color(light: 0x594C60, dark: 0xC0B2C2)
    static let badgeOfflineBorder = Color(light: 0xDCD1DB, dark: 0x5C4E64)

    static let badgePrivateBG = Color(light: 0xF2E9F3, dark: 0x402C49)
    static let badgePrivateFG = Color(light: 0x563061, dark: 0xE0B7EC)
    static let badgePrivateBorder = Color(light: 0xDFC9E1, dark: 0x6F517D)

    static let warnBG = Color(light: 0xFFF6E9, dark: 0x433226)
    static let warnFG = Color(light: 0x694518, dark: 0xF0CCAB)
    static let warnBorder = Color(light: 0xEEDEC9, dark: 0xB49A83)

    static let errorBG = Color(light: 0xFAECEC, dark: 0x4B2B38)
    static let errorFG = Color(light: 0x894352, dark: 0xF4B7C4)
    static let errorBorder = Color(light: 0xECC9CE, dark: 0xCC96A3)
    static let dangerFill = Color(light: 0xA13749, dark: 0xA7455B)

    // MARK: - Backwards-Compatible Property Aliases

    static let background = canvas
    static let surface = paper
    static let surfaceWarm = panelMuted
    static let cardTint = paper
    static let textMuted = muted
    static let ember = accent
    static let emberDark = accentFillHover
    static let emberSoft = accentLight
    static let emberBorder = secondaryButtonBorder
}

extension UIColor {
    convenience init(hex: UInt32, alpha: CGFloat = 1.0) {
        let r = CGFloat((hex >> 16) & 0xFF) / 255.0
        let g = CGFloat((hex >> 8) & 0xFF) / 255.0
        let b = CGFloat(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b, alpha: alpha)
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }

    init(
        light lightHex: UInt32,
        lightAlpha: CGFloat = 1.0,
        dark darkHex: UInt32,
        darkAlpha: CGFloat = 1.0
    ) {
        self.init(
            uiColor: UIColor { traitCollection in
                traitCollection.userInterfaceStyle == .dark
                    ? UIColor(hex: darkHex, alpha: darkAlpha)
                    : UIColor(hex: lightHex, alpha: lightAlpha)
            }
        )
    }
}

/// Reusable pill badge matching Hearth's four route outcomes + private notes.
struct RouteBadgeView: View {
    let label: String
    let style: Style
    var compact: Bool = false

    enum Style {
        case onDevice
        case cloud
        case redactedCloud
        case offlineFallback
        case privateNote

        init(actualSide: ActualSide?, badge: String?) {
            if actualSide == .offlineFallback || badge == "Offline fallback" {
                self = .offlineFallback
            } else if actualSide == .redactedCloud || badge == "Redacted → Cloud" {
                self = .redactedCloud
            } else if actualSide == .cloud || badge == "Cloud" {
                self = .cloud
            } else {
                self = .onDevice
            }
        }

        var background: Color {
            switch self {
            case .onDevice: return EmberTheme.badgeDeviceBG
            case .cloud: return EmberTheme.badgeCloudBG
            case .redactedCloud: return EmberTheme.badgeRedactedBG
            case .offlineFallback: return EmberTheme.badgeOfflineBG
            case .privateNote: return EmberTheme.badgePrivateBG
            }
        }

        var foreground: Color {
            switch self {
            case .onDevice: return EmberTheme.badgeDeviceFG
            case .cloud: return EmberTheme.badgeCloudFG
            case .redactedCloud: return EmberTheme.badgeRedactedFG
            case .offlineFallback: return EmberTheme.badgeOfflineFG
            case .privateNote: return EmberTheme.badgePrivateFG
            }
        }

        var border: Color {
            switch self {
            case .onDevice: return EmberTheme.badgeDeviceBorder
            case .cloud: return EmberTheme.badgeCloudBorder
            case .redactedCloud: return EmberTheme.badgeRedactedBorder
            case .offlineFallback: return EmberTheme.badgeOfflineBorder
            case .privateNote: return EmberTheme.badgePrivateBorder
            }
        }

        var iconName: String {
            switch self {
            case .onDevice: return "iphone"
            case .cloud: return "cloud.fill"
            case .redactedCloud: return "shield.lefthalf.filled"
            case .offlineFallback: return "wifi.slash"
            case .privateNote: return "lock.fill"
            }
        }
    }

    var body: some View {
        HStack(spacing: compact ? 4 : 5) {
            Image(systemName: style.iconName)
                .font(.system(size: compact ? 10 : 11, weight: .semibold))
            Text(label)
                .font(.system(size: compact ? 10.5 : 11, weight: .semibold))
        }
        .padding(.horizontal, compact ? 7 : 9)
        .padding(.vertical, compact ? 2 : 3)
        .background(style.background, in: Capsule())
        .overlay(
            Capsule()
                .stroke(style.border, lineWidth: 1)
        )
        .foregroundStyle(style.foreground)
    }
}
