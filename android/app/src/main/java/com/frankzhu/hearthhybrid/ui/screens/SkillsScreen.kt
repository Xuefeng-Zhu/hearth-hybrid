package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.data.Skill
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.components.EmberMascot
import com.frankzhu.hearthhybrid.ui.components.EmberPose
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

@Composable
fun SkillsScreen(
    state: HearthUiState,
    onRunSkill: (prompt: String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = HearthTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "skills_intro") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Reusable playbooks",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Start a household routine in Chat. High-sensitivity playbooks stay on device or redact personal details before cloud calls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.paper,
                        contentColor = colors.accent,
                    ),
                    border = BorderStroke(1.dp, colors.controlBorder),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Refresh", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        when {
            state.isLoadingSkills && state.skills.isEmpty() -> {
                item(key = "skills_loading") {
                    Surface(
                        color = colors.paper,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                text = "Loading household playbooks…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }

            state.skillsError != null && state.skills.isEmpty() -> {
                item(key = "skills_error") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.dangerBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = state.skillsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.dangerFg,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            state.skills.isEmpty() -> {
                item(key = "skills_empty") {
                    Surface(
                        color = colors.paper,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EmberMascot(
                                pose = EmberPose.IDLE,
                                modifier = Modifier.size(64.dp),
                                showGlow = false,
                            )
                            Text(
                                text = if (state.isOnline) {
                                    "No household playbooks available right now."
                                } else {
                                    "Connect Sprite backend to browse reusable household playbooks."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            else -> {
                items(state.skills, key = { it.id }) { skill ->
                    SkillCard(
                        skill = skill,
                        onRun = { onRunSkill(skill.prompt) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillCard(
    skill: Skill,
    onRun: () -> Unit,
) {
    val colors = HearthTheme.colors
    val isHighSensitivity = skill.sensitivity.equals("high", ignoreCase = true)
    val sensLabel = if (isHighSensitivity) "Private / Redacted" else "Smart hybrid"
    val sensBg = if (isHighSensitivity) colors.badgePrivateBg else colors.badgeCloudBg
    val sensFg = if (isHighSensitivity) colors.badgePrivateFg else colors.badgeCloudFg
    val sensBorder = if (isHighSensitivity) colors.badgePrivateBorder else colors.badgeCloudBorder

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.paper,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        color = colors.accentLight,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = HearthIcons.forName(skill.icon),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = sensBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, sensBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isHighSensitivity) HearthIcons.Shield else HearthIcons.Route,
                                    contentDescription = null,
                                    tint = sensFg,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = sensLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = sensFg,
                                )
                            }
                        }

                        skill.tools.forEach { toolName ->
                            val (toolLabel, toolIcon) = when (toolName) {
                                "web_search" -> "Web search" to HearthIcons.Globe
                                "draft_email" -> "Email draft" to HearthIcons.Mail
                                else -> toolName to HearthIcons.Sparkle
                            }
                            Surface(
                                color = colors.badgeOfflineBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.badgeOfflineBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = toolIcon,
                                        contentDescription = null,
                                        tint = colors.badgeOfflineFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = toolLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.badgeOfflineFg,
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = skill.title.ifBlank { skill.id.ifBlank { "Playbook" } },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )

                if (skill.description.isNotBlank()) {
                    Text(
                        text = skill.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sensitivity: ${skill.sensitivity}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = colors.muted,
                )

                Button(
                    onClick = onRun,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentFill,
                        contentColor = colors.onSolid,
                    ),
                ) {
                    Icon(
                        imageVector = HearthIcons.Play,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Run", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
