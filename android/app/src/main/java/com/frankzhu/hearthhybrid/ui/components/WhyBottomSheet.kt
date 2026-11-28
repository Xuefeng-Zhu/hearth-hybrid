package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.core.RanOn
import com.frankzhu.hearthhybrid.ui.ChatMessage
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

/**
 * "Why?" bottom sheet explaining exactly how Hearth routed a message:
 * matched policy rule, classifier breakdown, actual execution side, token split,
 * and (when redacted) the exact redacted prompt + local placeholder restoration map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhyBottomSheet(
    message: ChatMessage,
    onDismiss: () -> Unit,
) {
    val result = message.result ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = EmberColors.Background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Why this route?",
                    style = MaterialTheme.typography.titleLarge,
                )
                RouteBadgePill(
                    badge = result.badge,
                    actualSide = result.actualSide,
                )
            }

            Surface(
                color = EmberColors.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmberColors.Border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = result.routeDecision.reason,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    HorizontalDivider(color = EmberColors.Border)
                    DetailRow("Matched rule", result.routeDecision.ruleId)
                    DetailRow("Intended route", "${result.routeDecision.route.wireValue} (${result.routeDecision.route.inferenceMode})")
                    DetailRow("Actually ran on", if (result.ranOn == RanOn.DEVICE) "On device (Gemini Nano)" else "Cloud (Gemini)")
                    DetailRow("Latency", "${result.latencyMs} ms")
                    DetailRow("Tokens (local / cloud)", "${result.tokensLocal} local · ${result.tokensCloud} cloud")
                }
            }

            Surface(
                color = EmberColors.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmberColors.Border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "On-device Classifier",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    DetailRow(
                        "Classifier engine",
                        if (result.usedFallbackClassifier) "Local regex/keyword fallback" else "Gemini Nano (ONLY_ON_DEVICE)",
                    )
                    DetailRow("Sensitive / private", if (result.classifier.sensitive) "Yes" else "No")
                    DetailRow("Complexity", result.classifier.complexity.wireValue)
                    DetailRow("Needs world knowledge", if (result.classifier.needsWorldKnowledge) "Yes" else "No")
                }
            }

            if (result.redactedPrompt != null) {
                Surface(
                    color = EmberColors.BadgeRedactedBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, EmberColors.EmberBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Redacted Prompt Sent to Cloud",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmberColors.BadgeRedactedFg,
                        )
                        Text(
                            text = result.redactedPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            color = EmberColors.Text,
                        )

                        if (result.redactionMapping.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Placeholders Restored Locally",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmberColors.BadgeRedactedFg,
                            )
                            result.redactionMapping.forEach { (placeholder, original) ->
                                DetailRow(placeholder, original)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = EmberColors.TextMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = EmberColors.Text,
        )
    }
}
