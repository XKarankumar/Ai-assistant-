package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.BackendHealthStatus
import com.example.domain.model.ContentCalendarItem
import com.example.domain.model.UiState
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StatusTone
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.OnePlusRed
import com.example.ui.viewmodel.InstagramViewModel
import java.time.LocalDate

@Composable
fun InstagramScreen(
    viewModel: InstagramViewModel,
    backendHealth: BackendHealthStatus,
    backendUrl: String
) {
    val calendarState by viewModel.calendarState.collectAsStateWithLifecycle()
    val latestDraft by viewModel.latestDraft.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val apiStatus by viewModel.apiStatus.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }
    var niche by remember { mutableStateOf("Tech & AI Creators India") }
    var scheduledDate by remember { mutableStateOf(LocalDate.now().plusDays(1).toString()) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Instagram Growth Team",
                    subtitle = "Hooks • Scripts • Captions • Official Meta Graph API",
                    trailing = {
                        StatusBadgePill(
                            label = if (apiStatus?.connected == true || backendHealth.instagramApiConfigured) "API Connected" else "API Unconnected",
                            tone = if (apiStatus?.connected == true || backendHealth.instagramApiConfigured) StatusTone.POSITIVE else StatusTone.WARNING
                        )
                    }
                )
            }

            if (statusMessage != null) {
                item {
                    ErrorBannerCard(
                        message = statusMessage.orEmpty(),
                        onDismiss = { viewModel.clearMessage() }
                    )
                }
            }

            // Official Instagram Graph API Connection & Analytics Card (No fake metrics!)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Official Meta Graph API & Analytics", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = { viewModel.checkOfficialInstagramApi(backendUrl) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync API")
                            }
                        }
                        val status = apiStatus
                        if (status != null && status.connected) {
                            Text("Account: ${status.handle}", style = MaterialTheme.typography.bodyMedium, color = OnePlusRed)
                            Text(
                                "Followers: ${status.followersCount ?: "N/A"} • 30d Reach: ${status.reach30d ?: "N/A"} • Engagement: ${status.engagementRate ?: "N/A"}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                text = status?.message ?: "Instagram Business/Creator Graph API is not connected. Configure your HTTPS OAuth Backend URL in Security Settings to view verified follower/reach analytics and publish via official Meta permissions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Generator Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = topic,
                            onValueChange = { topic = it },
                            label = { Text("Reel / Post Topic") },
                            placeholder = { Text("e.g., 3 AI tools every Indian creator needs in 2027") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ig_topic_input")
                        )
                        OutlinedTextField(
                            value = niche,
                            onValueChange = { niche = it },
                            label = { Text("Target Niche / Audience") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.generateHooksAndCaption(topic, niche) },
                            enabled = topic.isNotBlank() && !isGenerating,
                            colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ig_generate_button")
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Crafting Hooks & Caption…")
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Generate Hooks, Script & Hashtags")
                            }
                        }
                    }
                }
            }

            val draft = latestDraft
            if (draft != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, OnePlusRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(draft.title, style = MaterialTheme.typography.titleMedium, color = OnePlusRed)
                            Text("Hooks:\n" + draft.hooks.mapIndexed { i, h -> "${i + 1}. $h" }.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                            Text("Script:\n${draft.script}", style = MaterialTheme.typography.bodySmall)
                            Text("Caption:\n${draft.caption}", style = MaterialTheme.typography.bodySmall)
                            Text("Hashtags:\n${draft.hashtags}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            OutlinedTextField(
                                value = scheduledDate,
                                onValueChange = { scheduledDate = it },
                                label = { Text("Schedule Date (YYYY-MM-DD)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { viewModel.saveDraftToCalendar(draft, scheduledDate) },
                                colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save to Content Calendar")
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Content Calendar", subtitle = "Scheduled & drafted Reels")
            }

            val items = (calendarState as? UiState.Success)?.data.orEmpty()
            if (calendarState is UiState.Loading) {
                item { CircularProgressIndicator(color = OnePlusRed) }
            } else if (items.isEmpty()) {
                item {
                    Text(
                        text = "Your Content Calendar is empty. Generate a Reel package above and save it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(items, key = { it.id }) { item ->
                    CalendarItemCard(
                        item = item,
                        onPublish = { viewModel.publishCalendarItem(item, backendUrl) },
                        onDelete = { viewModel.deleteCalendarItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarItemCard(
    item: ContentCalendarItem,
    onPublish: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.scheduledIso, style = MaterialTheme.typography.labelMedium, color = OnePlusRed)
                StatusBadgePill(
                    label = item.status,
                    tone = when (item.status) {
                        "PUBLISHED" -> StatusTone.POSITIVE
                        "API_UNAVAILABLE" -> StatusTone.WARNING
                        else -> StatusTone.NEUTRAL
                    }
                )
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            if (item.hook.isNotBlank()) {
                Text("Hook: ${item.hook}", style = MaterialTheme.typography.bodySmall)
            }
            Text(item.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.hashtags, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onPublish) {
                    Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Publish via Official API")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete item")
                }
            }
        }
    }
}
