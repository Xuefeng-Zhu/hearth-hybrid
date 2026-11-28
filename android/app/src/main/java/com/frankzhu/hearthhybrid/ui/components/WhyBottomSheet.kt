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
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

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
    val colors = HearthTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        contentColor = colors.text,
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
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                )
                RouteBadgePill(
                    badge = result.badge,
                    actualSide = result.actualSide,
                )
            }

            Surface(
                color = colors.paper,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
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
                        color = colors.text,
                    )
                    HorizontalDivider(color = colors.border)
                    DetailRow("Matched rule", result.routeDecision.ruleId)
                    DetailRow("Intended route", "${result.routeDecision.route.wireValue} (${result.routeDecision.route.inferenceMode})")
                    DetailRow("Actually ran on", if (result.ranOn == RanOn.DEVICE) "On device (Gemini Nano)" else "Cloud (Gemini)")
                    DetailRow("Latency", "${result.latencyMs} ms")
                    DetailRow("Tokens (local / cloud)", "${result.tokensLocal} local · ${result.tokensCloud} cloud")
                }
            }

            Surface(
                color = colors.paper,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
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
                        color = colors.text,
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
                    color = colors.badgeRedactedBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.badgeRedactedBorder),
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
                            color = colors.badgeRedactedFg,
                        )
                        Surface(
                            color = colors.codeBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = result.redactedPrompt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                color = colors.text,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            )
                        }

                        if (result.redactionMapping.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Placeholders Restored Locally",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.badgeRedactedFg,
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
    val colors = HearthTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.text,
        )
    }
}
