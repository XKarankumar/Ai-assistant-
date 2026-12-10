package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.BackendHealthStatus
import com.example.domain.model.UiState
import com.example.domain.model.VideoJob
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StatusTone
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.OnePlusRed
import com.example.ui.viewmodel.VideoTeamViewModel

@Composable
fun VideoStudioScreen(
    viewModel: VideoTeamViewModel,
    backendHealth: BackendHealthStatus,
    backendUrl: String
) {
    val jobsState by viewModel.jobsState.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val storyboardBitmap by viewModel.storyboardBitmap.collectAsStateWithLifecycle()
    val storyboardLoading by viewModel.storyboardLoading.collectAsStateWithLifecycle()
    val storyboardError by viewModel.storyboardError.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var durationSec by remember { mutableLongStateOf(15L) }
    var resolution by remember { mutableStateOf("1080p") }
    var mode by remember { mutableStateOf("REVIEW") }
    var batchCount by remember { mutableIntStateOf(1) }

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
                    title = "AI Video Studio (9:16 Reels)",
                    subtitle = "Prompt analysis • Hindi script • Scenes • Render dispatch",
                    trailing = {
                        StatusBadgePill(
                            label = if (backendHealth.videoProviderConfigured) "Render Live" else "Render Unset",
                            tone = if (backendHealth.videoProviderConfigured) StatusTone.POSITIVE else StatusTone.WARNING
                        )
                    }
                )
            }

            if (errorMessage != null) {
                item {
                    ErrorBannerCard(
                        message = errorMessage.orEmpty(),
                        onDismiss = { viewModel.dismissError() }
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("Reel Topic / Prompt (Hindi or English)") },
                            placeholder = { Text("e.g., vivo X300 flagship camera review in Hindi for tech creators") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_prompt_input")
                        )

                        Text("Duration (9:16 Vertical)", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(7L, 15L, 30L, 60L).forEach { sec ->
                                FilterChip(
                                    selected = durationSec == sec,
                                    onClick = { durationSec = sec },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }

                        Text("Resolution & Provider Support", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = resolution == "1080p",
                                onClick = { resolution = "1080p" },
                                label = { Text("1080p FHD") }
                            )
                            FilterChip(
                                selected = resolution == "4K",
                                onClick = { if (backendHealth.supports4k) resolution = "4K" },
                                enabled = backendHealth.supports4k,
                                label = {
                                    Text(if (backendHealth.supports4k) "4K UHD" else "4K (Provider Unsupported)")
                                }
                            )
                        }

                        Text("Production Mode & Batch", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = mode == "REVIEW",
                                onClick = { mode = "REVIEW" },
                                label = { Text("Review Mode") }
                            )
                            FilterChip(
                                selected = mode == "AUTO",
                                onClick = { mode = "AUTO" },
                                label = { Text("Full Auto") }
                            )
                            listOf(1, 2, 3).forEach { count ->
                                FilterChip(
                                    selected = batchCount == count,
                                    onClick = { batchCount = count },
                                    label = { Text("Batch x$count") }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.startProductionBatch(
                                    prompt = prompt,
                                    durationSec = durationSec,
                                    resolution = resolution,
                                    supports4k = backendHealth.supports4k,
                                    mode = mode,
                                    batchCount = batchCount,
                                    backendUrl = backendUrl
                                )
                            },
                            enabled = prompt.trim().length >= 3 && !isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("video_generate_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Processing Pipeline…")
                            } else {
                                Icon(Icons.Filled.Movie, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Run AI Video Pipeline")
                            }
                        }

                        if (!backendHealth.videoProviderConfigured) {
                            Text(
                                text = "Note: Script, Hindi voiceover cues, and scene breakdowns run via Gemini AI. Real MP4 video/audio rendering requires your HTTPS render backend URL in Security Settings (no fake video is ever generated).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (storyboardLoading || storyboardBitmap != null || storyboardError != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("AI Storyboard Keyframe (Nano Banana 2.1)", style = MaterialTheme.typography.titleMedium)
                            when {
                                storyboardLoading -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OnePlusRed)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generating real keyframe image (30–60s)…")
                                    }
                                }
                                storyboardError != null -> {
                                    Text(
                                        text = "Storyboard unavailable: $storyboardError",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                storyboardBitmap != null -> {
                                    Image(
                                        bitmap = storyboardBitmap!!.asImageBitmap(),
                                        contentDescription = "Generated Storyboard Keyframe",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(240.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Production Queue", subtitle = "Persistent batch & recovery status")
            }

            val jobs = (jobsState as? UiState.Success)?.data.orEmpty()
            if (jobsState is UiState.Loading) {
                item { CircularProgressIndicator(color = OnePlusRed) }
            } else if (jobs.isEmpty()) {
                item {
                    Text(
                        text = "No video production jobs yet. Submit a prompt above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(jobs, key = { it.id }) { job ->
                    VideoJobCard(
                        job = job,
                        onApproveReview = { script, scenes ->
                            viewModel.approveReviewAndDispatch(job, script, scenes, backendUrl)
                        },
                        onRetry = { viewModel.retryJobRender(job, backendUrl) },
                        onRefresh = { viewModel.refreshRemoteStatus(job, backendUrl) },
                        onGenerateStoryboard = { viewModel.generateStoryboardPreview(job.prompt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoJobCard(
    job: VideoJob,
    onApproveReview: (String, String) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onGenerateStoryboard: () -> Unit
) {
    var editedScript by remember(job.id, job.hindiScript) { mutableStateOf(job.hindiScript) }
    var editedScenes by remember(job.id, job.scenesSummary) { mutableStateOf(job.scenesSummary) }

    val tone = when (job.status) {
        "COMPLETED" -> StatusTone.POSITIVE
        "REVIEW_PENDING", "PROVIDER_UNAVAILABLE" -> StatusTone.WARNING
        "FAILED" -> StatusTone.CRIMSON
        else -> StatusTone.NEUTRAL
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${job.aspectRatio} • ${job.durationSec}s • ${job.resolution} • ${job.mode}",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnePlusRed
                )
                StatusBadgePill(job.status, tone)
            }

            Text(job.prompt, style = MaterialTheme.typography.titleMedium)

            if (job.hindiScript.isNotBlank()) {
                if (job.status == "REVIEW_PENDING") {
                    OutlinedTextField(
                        value = editedScript,
                        onValueChange = { editedScript = it },
                        label = { Text("Review Hindi Voiceover Script") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editedScenes,
                        onValueChange = { editedScenes = it },
                        label = { Text("Review Scene Breakdown & QC") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Hindi Script:\n${job.hindiScript}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (job.scenesSummary.isNotBlank()) {
                        Text(
                            text = "Scenes & QC:\n${job.scenesSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (job.audioCue.isNotBlank()) {
                Text(
                    text = "Audio / SFX Cue: ${job.audioCue}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (job.videoUrl.isNotBlank()) {
                Text(
                    text = "Rendered MP4 URL: ${job.videoUrl}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            if (job.errorMessage.isNotBlank()) {
                Text(
                    text = job.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (job.status == "REVIEW_PENDING") {
                    Button(
                        onClick = { onApproveReview(editedScript, editedScenes) },
                        colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Approve & Render")
                    }
                }
                OutlinedButton(onClick = onGenerateStoryboard) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Storyboard Frame")
                }
                if (job.status == "FAILED" || job.status == "PROVIDER_UNAVAILABLE") {
                    OutlinedButton(onClick = onRetry) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Render")
                    }
                }
                if (job.status == "DISPATCHED") {
                    OutlinedButton(onClick = onRefresh) {
                        Text("Check Status")
                    }
                }
            }
        }
    }
}
