import Router
import SwiftUI

/// Inspectable "Why?" sheet explaining how Ember routed a message and showing
/// any locally redacted prompt + restored placeholder mapping, styled with Hearth paper cards.
struct WhySheetView: View {
    let details: WhyDetails
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // Header reason & route summary card
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            RouteBadgeView(
                                label: details.badge,
                                style: RouteBadgeView.Style(
                                    actualSide: details.actualSide,
                                    badge: details.badge
                                )
                            )
                            Spacer()
                            Text("\(details.latencyMs) ms")
                                .font(.caption.monospacedDigit())
                                .foregroundStyle(EmberTheme.muted)
                        }

                        Text(details.reason)
                            .font(.body.weight(.medium))
                            .foregroundStyle(EmberTheme.text)

                        Rectangle()
                            .fill(EmberTheme.border)
                            .frame(height: 1)

                        detailRow("Matched rule", value: details.ruleID, monospace: true)
                        detailRow("Intended route", value: details.intendedRoute.rawValue, monospace: true)
                        detailRow(
                            "Actually ran on",
                            value: details.ranOn == .device
                                ? "On device (Apple Intelligence)"
                                : "Cloud (Gemini)"
                        )
                        detailRow(
                            "Tokens (local / cloud)",
                            value: "\(details.tokensLocal) local · \(details.tokensCloud) cloud"
                        )
                    }
                    .padding(14)
                    .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12)
                            .stroke(EmberTheme.border, lineWidth: 1)
                    )

                    // On-device classifier signals
                    sectionCard(title: "On-device Classifier") {
                        detailRow(
                            "Classifier engine",
                            value: details.usedFallbackClassifier
                                ? "Local regex fallback"
                                : "Apple Intelligence (ONLY_ON_DEVICE)"
                        )
                        detailRow(
                            "Sensitive / private",
                            value: details.classifier.sensitive ? "true" : "false",
                            monospace: true
                        )
                        detailRow(
                            "Complexity",
                            value: details.classifier.complexity.rawValue,
                            monospace: true
                        )
                        detailRow(
                            "Needs world knowledge",
                            value: details.classifier.needsWorldKnowledge ? "true" : "false",
                            monospace: true
                        )
                    }

                    // Redaction breakdown (when redact_then_cloud was used)
                    if let redacted = details.redactedPrompt {
                        let mapping = details.redactionMapping ?? [:]
                        VStack(alignment: .leading, spacing: 10) {
                            Text(details.ranOn == .cloud ? "Redacted Prompt Sent to Cloud" : "Redacted Prompt")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(EmberTheme.badgeRedactedFG)

                            Text(redacted)
                                .font(.footnote.monospaced())
                                .foregroundStyle(EmberTheme.text)
                                .textSelection(.enabled)
                                .padding(10)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(EmberTheme.codeBG, in: RoundedRectangle(cornerRadius: 8))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(EmberTheme.border, lineWidth: 1)
                                )

                            if !mapping.isEmpty {
                                Text("Local Placeholder Mapping (\(mapping.count))")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(EmberTheme.badgeRedactedFG)
                                    .padding(.top, 2)

                                ForEach(mapping.keys.sorted(), id: \.self) { placeholder in
                                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                                        Text(placeholder)
                                            .font(.caption.monospaced().weight(.semibold))
                                            .foregroundStyle(EmberTheme.badgeRedactedFG)
                                        Image(systemName: "arrow.right")
                                            .font(.caption2)
                                            .foregroundStyle(EmberTheme.muted)
                                        Text(mapping[placeholder] ?? "")
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(EmberTheme.text)
                                        Spacer()
                                    }
                                }
                            }
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(EmberTheme.badgeRedactedBG, in: RoundedRectangle(cornerRadius: 12))
                        .overlay(
                            RoundedRectangle(cornerRadius: 12)
                                .stroke(EmberTheme.badgeRedactedBorder, lineWidth: 1)
                        )
                    }
                }
                .padding(16)
            }
            .background(EmberTheme.canvas)
            .navigationTitle("Why this route?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                        .foregroundStyle(EmberTheme.accent)
                }
            }
        }
    }

    @ViewBuilder
    private func sectionCard<Content: View>(
        title: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(EmberTheme.text)
            content()
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    @ViewBuilder
    private func detailRow(_ label: String, value: String, monospace: Bool = false) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label)
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.muted)
            Spacer()
            Text(value)
                .font(monospace ? .caption.monospaced() : .caption.weight(.semibold))
                .foregroundStyle(EmberTheme.text)
                .multilineTextAlignment(.trailing)
        }
    }
}
