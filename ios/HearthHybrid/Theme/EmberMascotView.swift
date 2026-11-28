import SwiftUI

/// Pose states for the Ember household mascot matching `web/src/ember.js` and Android's `EmberMascot.kt`.
enum EmberPose: Sendable, Equatable {
    case idle
    case thinking
    case happy
    case concerned
}

/// Static `--ember-*` mascot tokens from Hearth's `theme.css` (`web/src/style.css`).
enum EmberMascotTokens {
    static let base = Color(hex: 0xF57F4D)
    static let ink = Color(hex: 0x452B40)
    static let highlight = Color(hex: 0xFFFADF)
    static let shade = Color(hex: 0x6B2A57)
    static let rim = Color(hex: 0xFFF6E4)
    static let wire = Color(hex: 0x624059)
    static let shadow = Color(hex: 0x533148)
    static let cheek = Color(hex: 0xBE4D78)
    static let handFill = Color(hex: 0xFFF2C9)
    static let handStroke = Color(hex: 0xFFF2E5)
    static let puff = Color(hex: 0x85597C)
    static let star = Color(hex: 0xED9C40)
    static let innerLight = Color(hex: 0xFFF3D0)
    static let speck = Color(hex: 0xFFF7D6)

    // CSS `color-mix(in srgb, ...)` equivalents from `web/src/style.css`
    static let mascotTop = mix(0xF57F4D, weight: 0.48, with: 0xFFFADF)
    static let mascotBase = mix(0xF57F4D, weight: 0.82, with: 0x6B2A57)
    static let puffFill = mix(0xF57F4D, weight: 0.68, with: 0x85597C)

    private static func mix(_ first: UInt32, weight: Double, with second: UInt32) -> Color {
        let w1 = min(max(weight, 0.0), 1.0)
        let w2 = 1.0 - w1
        let r1 = Double((first >> 16) & 0xFF) / 255.0
        let g1 = Double((first >> 8) & 0xFF) / 255.0
        let b1 = Double(first & 0xFF) / 255.0
        let r2 = Double((second >> 16) & 0xFF) / 255.0
        let g2 = Double((second >> 8) & 0xFF) / 255.0
        let b2 = Double(second & 0xFF) / 255.0
        return Color(
            .sRGB,
            red: r1 * w1 + r2 * w2,
            green: g1 * w1 + g2 * w2,
            blue: b1 * w1 + b2 * w2,
            opacity: 1.0
        )
    }
}

/// Nonisolated vector paths in the 230×215 coordinate space (`web/src/ember.js`),
/// safe to reference from both `Shape.path(in:)` and `Canvas` under Swift 6 concurrency.
enum EmberMascotPaths {
    static let viewWidth: CGFloat = 230
    static let viewHeight: CGFloat = 215

    static let body: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 77, y: 161))
        path.addCurve(
            to: CGPoint(x: 53, y: 110),
            control1: CGPoint(x: 55, y: 147),
            control2: CGPoint(x: 48, y: 128)
        )
        path.addCurve(
            to: CGPoint(x: 87, y: 62),
            control1: CGPoint(x: 58, y: 91),
            control2: CGPoint(x: 78, y: 80)
        )
        path.addCurve(
            to: CGPoint(x: 91, y: 34),
            control1: CGPoint(x: 93, y: 51),
            control2: CGPoint(x: 93, y: 42)
        )
        path.addCurve(
            to: CGPoint(x: 130, y: 87),
            control1: CGPoint(x: 126, y: 47),
            control2: CGPoint(x: 131, y: 78)
        )
        path.addCurve(
            to: CGPoint(x: 148, y: 67),
            control1: CGPoint(x: 141, y: 83),
            control2: CGPoint(x: 146, y: 75)
        )
        path.addCurve(
            to: CGPoint(x: 177, y: 127),
            control1: CGPoint(x: 168, y: 83),
            control2: CGPoint(x: 180, y: 105)
        )
        path.addCurve(
            to: CGPoint(x: 115, y: 173),
            control1: CGPoint(x: 174, y: 156),
            control2: CGPoint(x: 148, y: 173)
        )
        path.addCurve(
            to: CGPoint(x: 77, y: 161),
            control1: CGPoint(x: 100, y: 173),
            control2: CGPoint(x: 86, y: 169)
        )
        path.closeSubpath()
        return path
    }()

    static let innerLight: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 84, y: 146))
        path.addCurve(
            to: CGPoint(x: 101, y: 93),
            control1: CGPoint(x: 68, y: 123),
            control2: CGPoint(x: 91, y: 114)
        )
        path.addCurve(
            to: CGPoint(x: 128, y: 119),
            control1: CGPoint(x: 103, y: 106),
            control2: CGPoint(x: 115, y: 113)
        )
        path.addCurve(
            to: CGPoint(x: 140, y: 148),
            control1: CGPoint(x: 141, y: 126),
            control2: CGPoint(x: 145, y: 138)
        )
        path.addCurve(
            to: CGPoint(x: 84, y: 146),
            control1: CGPoint(x: 132, y: 166),
            control2: CGPoint(x: 98, y: 169)
        )
        path.closeSubpath()
        return path
    }()

    static let rim: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 64, y: 103))
        path.addCurve(
            to: CGPoint(x: 95, y: 65),
            control1: CGPoint(x: 71, y: 90),
            control2: CGPoint(x: 89, y: 78)
        )
        path.move(to: CGPoint(x: 152, y: 86))
        path.addCurve(
            to: CGPoint(x: 164, y: 118),
            control1: CGPoint(x: 160, y: 97),
            control2: CGPoint(x: 164, y: 107)
        )
        return path
    }()

    static let smile: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 108, y: 130))
        path.addQuadCurve(to: CGPoint(x: 120, y: 130), control: CGPoint(x: 114, y: 136))
        return path
    }()

    static let happySmile: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 106, y: 129))
        path.addQuadCurve(to: CGPoint(x: 122, y: 129), control: CGPoint(x: 114, y: 138))
        return path
    }()

    static let frown: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 108, y: 135))
        path.addQuadCurve(to: CGPoint(x: 120, y: 135), control: CGPoint(x: 114, y: 128))
        return path
    }()

    static let brows: Path = {
        var path = Path()
        path.move(to: CGPoint(x: 91, y: 112))
        path.addLine(to: CGPoint(x: 101, y: 106))
        path.move(to: CGPoint(x: 127, y: 106))
        path.addLine(to: CGPoint(x: 137, y: 112))
        return path
    }()

    static let stars: Path = {
        var path = Path()
        addSpark(to: &path, x: 47, y: 92)
        addSpark(to: &path, x: 179, y: 69)
        addSpark(to: &path, x: 191, y: 124)
        return path
    }()

    private static func addSpark(to path: inout Path, x: CGFloat, y: CGFloat) {
        path.move(to: CGPoint(x: x, y: y - 8))
        path.addQuadCurve(to: CGPoint(x: x + 8, y: y), control: CGPoint(x: x, y: y))
        path.addQuadCurve(to: CGPoint(x: x, y: y + 8), control: CGPoint(x: x, y: y))
        path.addQuadCurve(to: CGPoint(x: x - 8, y: y), control: CGPoint(x: x, y: y))
        path.addQuadCurve(to: CGPoint(x: x, y: y - 8), control: CGPoint(x: x, y: y))
        path.closeSubpath()
    }
}

/// SwiftUI `Shape` for Ember's flame silhouette in the 230×215 SVG coordinate space (`web/src/ember.js`).
struct EmberBodyShape: Shape {
    func path(in rect: CGRect) -> Path {
        let scale = min(
            rect.width / EmberMascotPaths.viewWidth,
            rect.height / EmberMascotPaths.viewHeight
        )
        let offsetX = rect.minX + (rect.width - EmberMascotPaths.viewWidth * scale) / 2.0
        let offsetY = rect.minY + (rect.height - EmberMascotPaths.viewHeight * scale) / 2.0
        let transform = CGAffineTransform(translationX: offsetX, y: offsetY)
            .scaledBy(x: scale, y: scale)
        return EmberMascotPaths.body.applying(transform)
    }
}

/// SwiftUI `Canvas` + `Shape` port of the Hearth Ember mascot SVG (`web/src/ember.js`).
struct EmberMascotView: View {
    var pose: EmberPose = .idle
    var showGlow: Bool = true

    var body: some View {
        let currentPose = pose
        let shouldShowGlow = showGlow

        Canvas { context, size in
            let viewW = EmberMascotPaths.viewWidth
            let viewH = EmberMascotPaths.viewHeight
            let uniformScale = min(size.width / viewW, size.height / viewH)
            let offsetX = (size.width - viewW * uniformScale) / 2.0
            let offsetY = (size.height - viewH * uniformScale) / 2.0

            var ctx = context
            ctx.translateBy(x: offsetX, y: offsetY)
            ctx.scaleBy(x: uniformScale, y: uniformScale)

            // Ambient radial glow (`<ellipse class="mascot-glow" cx="114" cy="126" rx="111" ry="85"/>`)
            if shouldShowGlow {
                var glowCtx = ctx
                glowCtx.translateBy(x: 114, y: 126)
                glowCtx.scaleBy(x: 111.0 / 85.0, y: 1.0)
                let glowRect = CGRect(x: -85, y: -85, width: 170, height: 170)
                glowCtx.fill(
                    Path(ellipseIn: glowRect),
                    with: .radialGradient(
                        Gradient(colors: [
                            EmberMascotTokens.base.opacity(0.37),
                            EmberMascotTokens.base.opacity(0.0),
                        ]),
                        center: .zero,
                        startRadius: 0,
                        endRadius: 85
                    )
                )
            }

            // Ground shadow (`<ellipse class="mascot-shadow" cx="115" cy="177" rx="51" ry="7"/>`)
            ctx.fill(
                Path(ellipseIn: CGRect(x: 115 - 51, y: 177 - 7, width: 102, height: 14)),
                with: .color(EmberMascotTokens.shadow.opacity(0.12))
            )

            // Flame body gradient matching SVG `<linearGradient x2=".28" y2="1">`
            ctx.fill(
                EmberMascotPaths.body,
                with: .linearGradient(
                    Gradient(stops: [
                        .init(color: EmberMascotTokens.mascotTop, location: 0.0),
                        .init(color: EmberMascotTokens.base, location: 0.52),
                        .init(color: EmberMascotTokens.mascotBase, location: 1.0),
                    ]),
                    startPoint: CGPoint(x: 48, y: 34),
                    endPoint: CGPoint(x: 85, y: 173)
                )
            )

            // Inner warm highlight
            ctx.fill(
                EmberMascotPaths.innerLight,
                with: .linearGradient(
                    Gradient(colors: [
                        EmberMascotTokens.innerLight.opacity(0.62),
                        EmberMascotTokens.innerLight.opacity(0.0),
                    ]),
                    startPoint: CGPoint(x: 68, y: 169),
                    endPoint: CGPoint(x: 99, y: 93)
                )
            )

            // Rim highlight strokes
            ctx.stroke(
                EmberMascotPaths.rim,
                with: .color(EmberMascotTokens.rim.opacity(0.53)),
                style: StrokeStyle(lineWidth: 3.0, lineCap: .round, lineJoin: .round)
            )

            // Warm speck (`<circle cx="76" cy="120" r="2"/>`)
            ctx.fill(
                Path(ellipseIn: CGRect(x: 76 - 2, y: 120 - 2, width: 4, height: 4)),
                with: .color(EmberMascotTokens.speck.opacity(0.58))
            )

            // Cheeks
            ctx.fill(
                Path(ellipseIn: CGRect(x: 87 - 7, y: 132 - 3.4, width: 14, height: 6.8)),
                with: .color(EmberMascotTokens.cheek.opacity(0.33))
            )
            ctx.fill(
                Path(ellipseIn: CGRect(x: 141 - 7, y: 132 - 3.4, width: 14, height: 6.8)),
                with: .color(EmberMascotTokens.cheek.opacity(0.33))
            )

            // Eyes
            let eyeDx: CGFloat = currentPose == .thinking ? 3.0 : 0.0
            let eyeDy: CGFloat = currentPose == .thinking ? -5.0 : 0.0
            ctx.fill(
                Path(ellipseIn: CGRect(x: 97 + eyeDx - 4.2, y: 119 + eyeDy - 5.1, width: 8.4, height: 10.2)),
                with: .color(EmberMascotTokens.ink)
            )
            ctx.fill(
                Path(ellipseIn: CGRect(x: 131 + eyeDx - 4.2, y: 119 + eyeDy - 5.1, width: 8.4, height: 10.2)),
                with: .color(EmberMascotTokens.ink)
            )

            // Expression & pose props
            let faceStroke = StrokeStyle(lineWidth: 2.8, lineCap: .round, lineJoin: .round)
            switch currentPose {
            case .concerned:
                ctx.stroke(EmberMascotPaths.brows, with: .color(EmberMascotTokens.ink), style: faceStroke)
                ctx.stroke(EmberMascotPaths.frown, with: .color(EmberMascotTokens.ink), style: faceStroke)

            case .happy:
                ctx.stroke(EmberMascotPaths.happySmile, with: .color(EmberMascotTokens.ink), style: faceStroke)
                ctx.fill(EmberMascotPaths.stars, with: .color(EmberMascotTokens.star))

            case .thinking:
                ctx.stroke(EmberMascotPaths.smile, with: .color(EmberMascotTokens.ink), style: faceStroke)
                ctx.fill(
                    Path(ellipseIn: CGRect(x: 148 - 3.5, y: 59 - 3.5, width: 7, height: 7)),
                    with: .color(EmberMascotTokens.puffFill)
                )
                ctx.fill(
                    Path(ellipseIn: CGRect(x: 164 - 5, y: 47 - 5, width: 10, height: 10)),
                    with: .color(EmberMascotTokens.puffFill)
                )
                ctx.fill(
                    Path(ellipseIn: CGRect(x: 185 - 7, y: 38 - 7, width: 14, height: 14)),
                    with: .color(EmberMascotTokens.puffFill)
                )

            case .idle:
                ctx.stroke(EmberMascotPaths.smile, with: .color(EmberMascotTokens.ink), style: faceStroke)
            }
        }
        .aspectRatio(EmberMascotPaths.viewWidth / EmberMascotPaths.viewHeight, contentMode: .fit)
        .accessibilityHidden(true)
    }
}
