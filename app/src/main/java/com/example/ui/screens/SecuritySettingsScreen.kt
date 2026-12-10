package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.domain.model.AuditLog
import com.example.domain.model.BackendHealthStatus
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StatusTone
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.OnePlusRed
import com.example.ui.viewmodel.CoreViewModel
import com.example.util.DocumentExportHelper

@Composable
fun SecuritySettingsScreen(
    coreViewModel: CoreViewModel,
    profileState: UiState<UserProfile?>,
    backendHealth: BackendHealthStatus,
    auditLogsState: UiState<List<AuditLog>>,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val actionMessage by coreViewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by coreViewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    var backendUrlInput by remember(profile?.backendUrl) {
        mutableStateOf(profile?.backendUrl.orEmpty())
    }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            DocumentExportHelper.writeTextToUri(context, uri, json)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Account & Cloud Data?") },
            text = {
                Text("This permanently deletes all your chats, video jobs, finance ledger, research reports, automation tasks, audit logs, and Firebase session. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        coreViewModel.deleteAccount(onDeleted = onSignOut)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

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
                    title = "Security & Backend Console",
                    subtitle = "v${BuildConfig.VERSION_NAME} • Zero hardcoded secrets • AMOLED Low-Battery",
                    trailing = {
                        StatusBadgePill(
                            label = if (backendHealth.reachable) "HTTPS Ready" else "Standalone",
                            tone = if (backendHealth.reachable) StatusTone.POSITIVE else StatusTone.NEUTRAL
                        )
                    }
                )
            }

            if (actionMessage != null) {
                item {
                    ErrorBannerCard(
                        message = actionMessage.orEmpty(),
                        onDismiss = { coreViewModel.clearActionMessage() }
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Https, contentDescription = null, tint = OnePlusRed, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("PostgreSQL & Render HTTPS Backend", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Connect your deployed AITrendPilot HTTPS server (in /backend) to unlock server-side PostgreSQL sync, 9:16 Video Provider rendering, and Official Instagram Graph API publishing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = backendUrlInput,
                            onValueChange = { backendUrlInput = it },
                            label = { Text("HTTPS Backend URL (https://...)") },
                            placeholder = { Text("https://api.yourdomain.com") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_backend_url_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { coreViewModel.saveBackendUrl(backendUrlInput) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save HTTPS URL")
                            }
                            OutlinedButton(
                                onClick = { coreViewModel.refreshBackendHealth() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Health")
                            }
                        }
                        Text(
                            text = "Status: ${backendHealth.message}\nPostgreSQL: ${backendHealth.postgresConnected} • Video Provider: ${backendHealth.videoProviderName.ifBlank { "Not configured" }} • 4K: ${backendHealth.supports4k} • Instagram API: ${backendHealth.instagramApiConfigured}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Account & Privacy Controls", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Signed in as ${profile?.displayName ?: "Creator"} (${profile?.email ?: ""})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                coreViewModel.prepareUserDataExport { json ->
                                    pendingExportJson = json
                                    jsonExportLauncher.launch("aitrendpilot_data_export.json")
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_export_json_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export All My Data (JSON)")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out")
                        }
                        Button(
                            onClick = { showDeleteDialog = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_delete_account_button")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Delete Account & Data")
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Immutable Security Audit Log",
                    subtitle = "Last 50 verified actions"
                )
            }

            val logs = (auditLogsState as? UiState.Success)?.data.orEmpty()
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
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${log.team} • ${log.action}", style = MaterialTheme.typography.labelMedium, color = OnePlusRed)
                            Text(log.detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
