package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AiTeamType
import com.example.domain.model.AuditLog
import com.example.domain.model.BackendHealthStatus
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StatusTone
import com.example.ui.components.TeamQuickCard
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.OnePlusRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandHubScreen(
    profileState: UiState<UserProfile?>,
    backendHealth: BackendHealthStatus,
    auditLogsState: UiState<List<AuditLog>>,
    onOpenTeam: (AiTeamType) -> Unit,
    onOpenSecurity: () -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val displayName = profile?.displayName?.ifBlank { "Creator" } ?: "Creator"

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = "AITrendPilot Hub Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "NAMASTE, ${displayName.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = OnePlusRed
                        )
                        Text(
                            text = "AITrendPilot Command",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusBadgePill("Gemini AI Active", StatusTone.POSITIVE)
                            StatusBadgePill("Cloud Sync Live", StatusTone.POSITIVE)
                            StatusBadgePill(
                                label = if (backendHealth.reachable) "HTTPS Backend Online" else "Render Backend Unset",
                                tone = if (backendHealth.reachable) StatusTone.POSITIVE else StatusTone.WARNING
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "AI Teams",
                    subtitle = "6 specialized production agents • Zero mock data"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeamQuickCard(
                            title = "Personal Assistant",
                            subtitle = "Hindi voice & text chat",
                            badge = "ACTIVE",
                            icon = Icons.Filled.AutoAwesome,
                            onClick = { onOpenTeam(AiTeamType.ASSISTANT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_assistant")
                        )
                        TeamQuickCard(
                            title = "AI Video Team",
                            subtitle = "9:16 Reels pipeline",
                            badge = if (backendHealth.videoProviderConfigured) "LIVE" else "SCRIPT+",
                            icon = Icons.Filled.Movie,
                            onClick = { onOpenTeam(AiTeamType.VIDEO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_video")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeamQuickCard(
                            title = "Instagram Team",
                            subtitle = "Hooks, calendar & API",
                            badge = if (profile?.instagramConnected == true) "LINKED" else "STUDIO",
                            icon = Icons.Filled.CameraAlt,
                            onClick = { onOpenTeam(AiTeamType.INSTAGRAM) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_instagram")
                        )
                        TeamQuickCard(
                            title = "Research Team",
                            subtitle = "Reports & citations",
                            badge = "ACTIVE",
                            icon = Icons.Filled.Search,
                            onClick = { onOpenTeam(AiTeamType.RESEARCH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_research")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeamQuickCard(
                            title = "Finance Team",
                            subtitle = "Personal & Business P&L",
                            badge = "APPROVAL",
                            icon = Icons.Filled.AccountBalanceWallet,
                            onClick = { onOpenTeam(AiTeamType.FINANCE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_finance")
                        )
                        TeamQuickCard(
                            title = "Automation Team",
                            subtitle = "Low-battery scheduler",
                            badge = "QUEUE",
                            icon = Icons.Filled.Schedule,
                            onClick = { onOpenTeam(AiTeamType.AUTOMATION) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_card_automation")
                        )
                    }
                }
            }

            item {
                Card(
                    onClick = onOpenSecurity,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Security",
                            tint = OnePlusRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "External Integrations & Security Console",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = backendHealth.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Recent Audit Trail",
                    subtitle = "Real-time verified actions"
                )
            }

            val logs = (auditLogsState as? UiState.Success)?.data.orEmpty().take(5)
            if (logs.isEmpty()) {
                item {
                    Text(
                        text = "No audit events recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(logs, key = { it.id }) { log ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.team} • ${log.action}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OnePlusRed
                                )
                                Text(
                                    text = log.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
