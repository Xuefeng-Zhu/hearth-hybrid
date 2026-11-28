import SwiftUI

/// Inspectable "Why?" sheet explaining how Ember routed a message and showing
/// any locally redacted prompt + restored placeholder mapping.
struct WhySheetView: View {
    let details: WhyDetails
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Header badge & reason
                    VStack(alignment: .leading, spacing: 8) {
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
                                .foregroundStyle(EmberTheme.textMuted)
                        }

                        Text(details.reason)
                            .font(.body.weight(.medium))
                            .foregroundStyle(EmberTheme.text)
                    }
                    .padding(14)
                    .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 14))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(EmberTheme.border, lineWidth: 1)
                    )

                    // Routing metadata
                    sectionCard(title: "Routing Decision") {
                        detailRow("Rule ID", value: details.ruleID, monospace: true)
                        detailRow("Intended route", value: details.intendedRoute.rawValue, monospace: true)
                        detailRow("Ran on", value: details.ranOn == .device ? "On device (Apple Intelligence)" : "Cloud (Gemini)")
                        detailRow(
                            "Classifier",
                            value: details.usedFallbackClassifier ? "Local regex fallback" : "On-device AI"
                        )
                        detailRow("Tokens (local / cloud)", value: "\(details.tokensLocal) / \(details.tokensCloud)")
                    }

                    // Classifier signals
                    sectionCard(title: "Classifier Signals") {
                        detailRow("Sensitive", value: details.classifier.sensitive ? "true" : "false", monospace: true)
                        detailRow("Complexity", value: details.classifier.complexity.rawValue, monospace: true)
                        detailRow(
                            "Needs world knowledge",
                            value: details.classifier.needsWorldKnowledge ? "true" : "false",
                            monospace: true
                        )
                    }

                    // Redaction breakdown (when redact_then_cloud was used)
                    if let redacted = details.redactedPrompt {
                        let mapping = details.redactionMapping ?? [:]
                        sectionCard(title: "Local Redaction (Stayed on iPhone)") {
                            VStack(alignment: .leading, spacing: 8) {
                                Text("Prompt sent to cloud:")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(EmberTheme.textMuted)
                                Text(redacted)
                                    .font(.footnote.monospaced())
                                    .foregroundStyle(EmberTheme.text)
                                    .padding(10)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .background(EmberTheme.background, in: RoundedRectangle(cornerRadius: 8))

                                if !mapping.isEmpty {
                                    Text("Restored locally (\(mapping.count) placeholder\(mapping.count == 1 ? "" : "s")):")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(EmberTheme.textMuted)
                                        .padding(.top, 4)

                                    ForEach(mapping.keys.sorted(), id: \.self) { placeholder in
                                        HStack {
                                            Text(placeholder)
                                                .font(.caption.monospaced().weight(.semibold))
                                                .foregroundStyle(EmberTheme.badgeRedactedFG)
                                            Image(systemName: "arrow.right")
                                                .font(.caption2)
                                                .foregroundStyle(EmberTheme.textMuted)
                                            Text(mapping[placeholder] ?? "")
                                                .font(.caption)
                                                .foregroundStyle(EmberTheme.text)
                                            Spacer()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(EmberTheme.background)
            .navigationTitle("Why this route?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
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
                .font(.subheadline.weight(.bold))
                .foregroundStyle(EmberTheme.text)
            content()
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.surface, in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    @ViewBuilder
    private func detailRow(_ label: String, value: String, monospace: Bool = false) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label)
                .font(.caption.weight(.semibold))
                .foregroundStyle(EmberTheme.textMuted)
            Spacer()
            Text(value)
                .font(monospace ? .caption.monospaced() : .caption)
                .foregroundStyle(EmberTheme.text)
                .multilineTextAlignment(.trailing)
        }
    }
}
