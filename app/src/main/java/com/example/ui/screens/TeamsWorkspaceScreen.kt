package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AiTeamType
import com.example.domain.model.AutomationTask
import com.example.domain.model.FinanceTransaction
import com.example.domain.model.ResearchReport
import com.example.domain.model.UiState
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.OnePlusRed
import com.example.ui.viewmodel.AutomationViewModel
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.viewmodel.PendingTransactionDraft
import com.example.ui.viewmodel.ResearchViewModel
import com.example.util.DocumentExportHelper
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun TeamsWorkspaceScreen(
    selectedTab: AiTeamType,
    onSelectTab: (AiTeamType) -> Unit,
    researchViewModel: ResearchViewModel,
    financeViewModel: FinanceViewModel,
    automationViewModel: AutomationViewModel
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == AiTeamType.RESEARCH,
                    onClick = { onSelectTab(AiTeamType.RESEARCH) },
                    label = { Text("Research Team") },
                    modifier = Modifier.testTag("tab_research")
                )
                FilterChip(
                    selected = selectedTab == AiTeamType.FINANCE,
                    onClick = { onSelectTab(AiTeamType.FINANCE) },
                    label = { Text("Finance Team") },
                    modifier = Modifier.testTag("tab_finance")
                )
                FilterChip(
                    selected = selectedTab == AiTeamType.AUTOMATION,
                    onClick = { onSelectTab(AiTeamType.AUTOMATION) },
                    label = { Text("Automation Team") },
                    modifier = Modifier.testTag("tab_automation")
                )
            }

            when (selectedTab) {
                AiTeamType.FINANCE -> FinanceTeamPane(financeViewModel)
                AiTeamType.AUTOMATION -> AutomationTeamPane(automationViewModel)
                else -> ResearchTeamPane(researchViewModel)
            }
        }
    }
}

@Composable
private fun ResearchTeamPane(viewModel: ResearchViewModel) {
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val isResearching by viewModel.isResearching.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Research Team",
                subtitle = "Structured synthesis, action plans & reference citations"
            )
        }
        if (errorMessage != null) {
            item {
                ErrorBannerCard(message = errorMessage.orEmpty(), onDismiss = { viewModel.dismissError() })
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
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text("Research Topic or Business Problem") },
                        placeholder = { Text("e.g., Best Instagram monetization models for Indian tech creators 2027") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("research_topic_input")
                    )
                    Button(
                        onClick = { viewModel.runResearch(topic) },
                        enabled = topic.trim().length >= 2 && !isResearching,
                        colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("research_run_button")
                    ) {
                        if (isResearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Generating Research Report…")
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Structured Report")
                        }
                    }
                }
            }
        }

        val reports = (reportsState as? UiState.Success)?.data.orEmpty()
        if (reports.isEmpty() && reportsState !is UiState.Loading) {
            item {
                Text(
                    text = "No saved research reports yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(reports, key = { it.id }) { report ->
                ResearchReportCard(report)
            }
        }
    }
}

@Composable
private fun ResearchReportCard(report: ResearchReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(report.topic, style = MaterialTheme.typography.titleMedium, color = OnePlusRed)
            Text("Executive Summary:\n${report.executiveSummary}", style = MaterialTheme.typography.bodySmall)
            Text("Key Findings:\n${report.findings}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Action Plan:\n${report.actionPlan}", style = MaterialTheme.typography.bodySmall)
            if (report.citations.isNotBlank()) {
                Text("Sources & Verification:\n${report.citations}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FinanceTeamPane(viewModel: FinanceViewModel) {
    val context = LocalContext.current
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val selectedAccount by viewModel.selectedAccount.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val aiAdvice by viewModel.aiAdvice.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var txType by remember { mutableStateOf("EXPENSE") }
    var category by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val allTx = (transactionsState as? UiState.Success)?.data.orEmpty()
    val filteredTx = remember(allTx, selectedAccount) {
        if (selectedAccount == "ALL") allTx else allTx.filter { it.accountType == selectedAccount }
    }
    val totalIncome = remember(filteredTx) { filteredTx.filter { it.txType == "INCOME" }.sumOf { it.amount } }
    val totalExpense = remember(filteredTx) { filteredTx.filter { it.txType == "EXPENSE" }.sumOf { it.amount } }
    val netProfit = totalIncome - totalExpense

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csv = DocumentExportHelper.buildFinanceCsv(filteredTx)
            val res = DocumentExportHelper.writeTextToUri(context, uri, csv)
            exportStatus = if (res.isSuccess) "CSV exported successfully." else "CSV export failed: ${res.exceptionOrNull()?.message}"
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val res = DocumentExportHelper.writeFinancePdfToUri(context, uri, selectedAccount, filteredTx)
            exportStatus = if (res.isSuccess) "PDF report exported successfully." else "PDF export failed: ${res.exceptionOrNull()?.message}"
        }
    }

    if (pendingApproval != null) {
        val draft = pendingApproval!!
        AlertDialog(
            onDismissRequest = { viewModel.cancelPendingApproval() },
            title = { Text("Approve Financial Entry") },
            text = {
                Text(
                    "Confirm recording this ${draft.accountType} ${draft.txType} of INR ${String.format(Locale.US, "%.2f", draft.amount)} under '${draft.category}' on ${draft.entryDate}?\n\nNo financial transaction is stored without your explicit approval."
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmAndSaveTransaction() },
                    colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                    modifier = Modifier.testTag("finance_confirm_approval_button")
                ) {
                    Text("Approve & Record")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelPendingApproval() }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Finance Team",
                subtitle = "Separated Personal & Business ledger • Approval-gated"
            )
        }

        if (message != null || exportStatus != null) {
            item {
                ErrorBannerCard(
                    message = message ?: exportStatus.orEmpty(),
                    onDismiss = {
                        viewModel.clearMessage()
                        exportStatus = null
                    }
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BUSINESS", "PERSONAL", "ALL").forEach { acct ->
                    FilterChip(
                        selected = selectedAccount == acct,
                        onClick = { viewModel.setAccountFilter(acct) },
                        label = { Text(acct) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanceMetricBox("Income", "₹${String.format(Locale.US, "%.0f", totalIncome)}", EmeraldSuccess, Modifier.weight(1f))
                FinanceMetricBox("Expense", "₹${String.format(Locale.US, "%.0f", totalExpense)}", OnePlusRed, Modifier.weight(1f))
                FinanceMetricBox(
                    "Net P&L",
                    "₹${String.format(Locale.US, "%.0f", netProfit)}",
                    if (netProfit >= 0) EmeraldSuccess else OnePlusRed,
                    Modifier.weight(1f)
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = txType == "INCOME",
                            onClick = { txType = "INCOME" },
                            label = { Text("Income (+)") }
                        )
                        FilterChip(
                            selected = txType == "EXPENSE",
                            onClick = { txType = "EXPENSE" },
                            label = { Text("Expense (-)") }
                        )
                    }
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category (e.g., Sponsorship, Equipment, Travel)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("finance_category_input")
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (INR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("finance_amount_input")
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val amt = amountText.toDoubleOrNull() ?: 0.0
                            val acct = if (selectedAccount == "PERSONAL") "PERSONAL" else "BUSINESS"
                            viewModel.requestApprovalForTransaction(
                                PendingTransactionDraft(
                                    accountType = acct,
                                    txType = txType,
                                    category = category.trim(),
                                    amount = amt,
                                    note = note.trim(),
                                    entryDate = LocalDate.now().toString()
                                )
                            )
                            category = ""
                            amountText = ""
                            note = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("finance_request_approval_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Review & Approve Entry")
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { viewModel.generateLedgerInsights(filteredTx) }) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isAnalyzing) "Analyzing…" else "AI P&L Insights")
                        }
                        OutlinedButton(
                            onClick = { csvExportLauncher.launch("aitrendpilot_ledger_${selectedAccount.lowercase()}.csv") },
                            enabled = filteredTx.isNotEmpty()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV")
                        }
                        OutlinedButton(
                            onClick = { pdfExportLauncher.launch("aitrendpilot_report_${selectedAccount.lowercase()}.pdf") },
                            enabled = filteredTx.isNotEmpty()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF")
                        }
                    }
                }
            }
        }

        if (aiAdvice != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, OnePlusRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("AI Finance Advisor (Verified Ledger Only)", style = MaterialTheme.typography.titleMedium, color = OnePlusRed)
                        Spacer(Modifier.height(6.dp))
                        Text(aiAdvice.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (filteredTx.isEmpty()) {
            item {
                Text(
                    text = "No approved transactions in $selectedAccount account yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(filteredTx, key = { it.id }) { tx ->
                TransactionRowCard(tx = tx, onDelete = { viewModel.deleteTransaction(tx.id) })
            }
        }
    }
}

@Composable
private fun FinanceMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent)
        }
    }
}

@Composable
private fun TransactionRowCard(tx: FinanceTransaction, onDelete: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${tx.accountType} • ${tx.category}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${tx.entryDate}${if (tx.note.isNotBlank()) " • ${tx.note}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${if (tx.txType == "INCOME") "+" else "-"}₹${String.format(Locale.US, "%.2f", tx.amount)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (tx.txType == "INCOME") EmeraldSuccess else OnePlusRed
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete transaction")
            }
        }
    }
}

@Composable
private fun AutomationTeamPane(viewModel: AutomationViewModel) {
    val context = LocalContext.current
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val isPlanning by viewModel.isPlanning.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var aiCommand by remember { mutableStateOf("") }
    var manualTitle by remember { mutableStateOf("") }
    var delayMin by remember { mutableStateOf("15") }
    var repeatDaily by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Automation Team",
                subtitle = "Low-battery scheduled jobs & notifications"
            )
        }

        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, OnePlusRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Notification Permission", style = MaterialTheme.typography.titleMedium)
                            Text("Required on Android 13+ so scheduled automation alerts appear.", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White)
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }

        if (message != null) {
            item {
                ErrorBannerCard(message = message.orEmpty(), onDismiss = { viewModel.clearMessage() })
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
                    Text("AI Natural-Language Scheduler", style = MaterialTheme.typography.titleMedium, color = OnePlusRed)
                    OutlinedTextField(
                        value = aiCommand,
                        onValueChange = { aiCommand = it },
                        label = { Text("Describe reminder (Hindi/English)") },
                        placeholder = { Text("e.g., Remind me in 30 minutes to upload Instagram Reel") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            viewModel.planAndScheduleWithAi(context, aiCommand)
                            aiCommand = ""
                        },
                        enabled = aiCommand.isNotBlank() && !isPlanning,
                        colors = ButtonDefaults.buttonColors(containerColor = OnePlusRed, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isPlanning) "Scheduling…" else "Plan & Schedule with AI")
                    }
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
                    Text("Manual Low-Battery Task", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = manualTitle,
                        onValueChange = { manualTitle = it },
                        label = { Text("Task Title") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("automation_title_input")
                    )
                    OutlinedTextField(
                        value = delayMin,
                        onValueChange = { delayMin = it },
                        label = { Text("Trigger After (Minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Repeat Daily", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = repeatDaily, onCheckedChange = { repeatDaily = it })
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.scheduleManualTask(
                                context = context,
                                title = manualTitle,
                                description = "Scheduled from AITrendPilot Automation Team",
                                delayMinutes = delayMin.toLongOrNull() ?: 15L,
                                repeatDaily = repeatDaily
                            )
                            manualTitle = ""
                        },
                        enabled = manualTitle.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("automation_schedule_button")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Schedule Notification")
                    }
                }
            }
        }

        val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
        if (tasks.isEmpty()) {
            item {
                Text(
                    text = "No scheduled automation tasks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(tasks, key = { it.id }) { task ->
                AutomationTaskCard(
                    task = task,
                    onToggle = { enabled -> viewModel.toggleTask(context, task, enabled) },
                    onDelete = { viewModel.deleteTask(context, task.id) }
                )
            }
        }
    }
}

@Composable
private fun AutomationTaskCard(
    task: AutomationTask,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val formatted = remember(task.scheduledEpochMs) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(task.scheduledEpochMs))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "$formatted • ${if (task.repeatDaily) "Daily" else "One-time"} • ${task.lastStatus}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = task.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete task")
            }
        }
    }
}
