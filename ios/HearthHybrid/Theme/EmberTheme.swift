import SwiftUI

/// Warm "Ember" color palette matching `web/src/style.css`.
enum EmberTheme {
    static let background = Color(hex: 0xFAF6F0)
    static let surface = Color(hex: 0xFFFFFF)
    static let surfaceWarm = Color(hex: 0xF5EDE2)
    static let cardTint = Color(hex: 0xFFFDFB)
    static let border = Color(hex: 0xE6DACB)
    static let text = Color(hex: 0x271D16)
    static let textMuted = Color(hex: 0x6F5D50)

    static let ember = Color(hex: 0xC85A28)
    static let emberDark = Color(hex: 0xA6461B)
    static let emberSoft = Color(hex: 0xFCECE3)
    static let emberBorder = Color(hex: 0xF0CBB5)

    static let badgeDeviceBG = Color(hex: 0xE6F4EA)
    static let badgeDeviceFG = Color(hex: 0x1D6A37)
    static let badgeCloudBG = Color(hex: 0xE7F0FB)
    static let badgeCloudFG = Color(hex: 0x1C5BA0)
    static let badgeRedactedBG = Color(hex: 0xFDF0DD)
    static let badgeRedactedFG = Color(hex: 0x9C4A12)
    static let badgeOfflineBG = Color(hex: 0xEFEAE4)
    static let badgeOfflineFG = Color(hex: 0x594B42)
    static let badgePrivateBG = Color(hex: 0xF2E8F8)
    static let badgePrivateFG = Color(hex: 0x6B3191)
    static let errorBG = Color(hex: 0xFDF0EE)
    static let errorBorder = Color(hex: 0xF0C2BC)
    static let errorFG = Color(hex: 0xA62B21)
    static let warnBG = Color(hex: 0xFFF8ED)
    static let warnBorder = Color(hex: 0xEFD2A6)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

/// Reusable pill badge matching Hearth's four route outcomes + private notes.
struct RouteBadgeView: View {
    let label: String
    let style: Style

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
        HStack(spacing: 4) {
            Image(systemName: style.iconName)
                .font(.caption2.weight(.semibold))
            Text(label)
                .font(.caption2.weight(.bold))
        }
        .padding(.horizontal, 9)
        .padding(.vertical, 3)
        .background(style.background, in: Capsule())
        .foregroundStyle(style.foreground)
    }
}
