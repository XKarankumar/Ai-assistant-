package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.AutomationScheduler
import com.example.data.ai.GeminiAiService
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.UserSecurityRepository
import com.example.domain.model.AutomationTask
import com.example.domain.model.FinanceTransaction
import com.example.domain.model.ResearchReport
import com.example.domain.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResearchViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    val reportsState: StateFlow<UiState<List<ResearchReport>>> =
        workspaceRepo.observeResearchReports(currentUserId)
            .map<List<ResearchReport>, UiState<List<ResearchReport>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to observe reports"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _isResearching = MutableStateFlow(false)
    val isResearching: StateFlow<Boolean> = _isResearching.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun dismissError() {
        _errorMessage.value = null
    }

    fun runResearch(topic: String) {
        val clean = topic.trim()
        if (clean.length < 2 || _isResearching.value) return
        viewModelScope.launch {
            _isResearching.value = true
            _errorMessage.value = null
            try {
                val draft = aiService.generateResearchReport(clean)
                val saveRes = workspaceRepo.addResearchReport(
                    ResearchReport(
                        userId = currentUserId,
                        topic = clean,
                        executiveSummary = draft.executiveSummary,
                        findings = draft.findings,
                        actionPlan = draft.actionPlan,
                        citations = draft.citations
                    )
                )
                saveRes.onSuccess {
                    userRepo.logAudit("RESEARCH_REPORT_CREATED", "Research Team", clean.take(100))
                }.onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Failed to save report"
                }
            } catch (e: TimeoutCancellationException) {
                _errorMessage.value = "Research timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ResearchVM", "Research failed", e)
                _errorMessage.value = e.localizedMessage ?: "Research generation failed"
            } finally {
                _isResearching.value = false
            }
        }
    }
}

data class PendingTransactionDraft(
    val accountType: String,
    val txType: String,
    val category: String,
    val amount: Double,
    val note: String,
    val entryDate: String
)

class FinanceViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    val transactionsState: StateFlow<UiState<List<FinanceTransaction>>> =
        workspaceRepo.observeFinanceTransactions(currentUserId)
            .map<List<FinanceTransaction>, UiState<List<FinanceTransaction>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load transactions"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedAccount = MutableStateFlow("BUSINESS")
    val selectedAccount: StateFlow<String> = _selectedAccount.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingTransactionDraft?>(null)
    val pendingApproval: StateFlow<PendingTransactionDraft?> = _pendingApproval.asStateFlow()

    private val _aiAdvice = MutableStateFlow<String?>(null)
    val aiAdvice: StateFlow<String?> = _aiAdvice.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setAccountFilter(accountType: String) {
        _selectedAccount.value = accountType
    }

    fun clearMessage() {
        _message.value = null
    }

    fun requestApprovalForTransaction(draft: PendingTransactionDraft) {
        if (draft.amount <= 0.0) {
            _message.value = "Amount must be greater than zero."
            return
        }
        if (draft.category.isBlank()) {
            _message.value = "Category is required."
            return
        }
        _pendingApproval.value = draft
    }

    fun cancelPendingApproval() {
        _pendingApproval.value = null
    }

    fun confirmAndSaveTransaction() {
        val draft = _pendingApproval.value ?: return
        _pendingApproval.value = null
        viewModelScope.launch {
            val res = workspaceRepo.addApprovedTransaction(
                FinanceTransaction(
                    userId = currentUserId,
                    accountType = draft.accountType,
                    txType = draft.txType,
                    category = draft.category,
                    amount = draft.amount,
                    note = draft.note,
                    entryDate = draft.entryDate,
                    approvedByUser = true
                )
            )
            res.onSuccess {
                userRepo.logAudit(
                    "FINANCE_TX_APPROVED",
                    "Finance Team",
                    "${draft.accountType} ${draft.txType} INR ${draft.amount} (${draft.category})"
                )
                _message.value = "Approved transaction recorded."
            }.onFailure { err ->
                _message.value = err.localizedMessage ?: "Failed to record transaction"
            }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            workspaceRepo.deleteTransaction(txId).onSuccess {
                userRepo.logAudit("FINANCE_TX_DELETED", "Finance Team", "Deleted tx=$txId")
            }
        }
    }

    fun generateLedgerInsights(filteredList: List<FinanceTransaction>) {
        if (_isAnalyzing.value) return
        viewModelScope.launch {
            _isAnalyzing.value = true
            try {
                _aiAdvice.value = aiService.analyzeRealFinanceLedger(_selectedAccount.value, filteredList)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.localizedMessage ?: "Analysis failed"
            } finally {
                _isAnalyzing.value = false
            }
        }
    }
}

class AutomationViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    val tasksState: StateFlow<UiState<List<AutomationTask>>> =
        workspaceRepo.observeAutomationTasks(currentUserId)
            .map<List<AutomationTask>, UiState<List<AutomationTask>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load tasks"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _isPlanning = MutableStateFlow(false)
    val isPlanning: StateFlow<Boolean> = _isPlanning.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun scheduleManualTask(
        context: Context,
        title: String,
        description: String,
        delayMinutes: Long,
        repeatDaily: Boolean
    ) {
        if (title.isBlank()) {
            _message.value = "Task title is required."
            return
        }
        val triggerEpoch = System.currentTimeMillis() + (delayMinutes.coerceAtLeast(1L) * 60_000L)
        viewModelScope.launch {
            val res = workspaceRepo.addAutomationTask(
                AutomationTask(
                    userId = currentUserId,
                    title = title.trim(),
                    description = description.trim(),
                    scheduledEpochMs = triggerEpoch,
                    repeatDaily = repeatDaily,
                    enabled = true,
                    lastStatus = "SCHEDULED"
                )
            )
            res.onSuccess { taskId ->
                AutomationScheduler.scheduleTask(
                    context = context.applicationContext,
                    taskId = taskId,
                    title = title.trim(),
                    description = description.trim(),
                    triggerAtEpochMs = triggerEpoch,
                    repeatDaily = repeatDaily
                )
                userRepo.logAudit("AUTOMATION_SCHEDULED", "Automation Team", "Task=${title.take(80)}, delayMin=$delayMinutes")
                _message.value = "Task scheduled for ${delayMinutes}m from now."
            }.onFailure { err ->
                _message.value = err.localizedMessage ?: "Failed to schedule task"
            }
        }
    }

    fun planAndScheduleWithAi(context: Context, naturalCommand: String) {
        if (naturalCommand.isBlank() || _isPlanning.value) return
        viewModelScope.launch {
            _isPlanning.value = true
            try {
                val plan = aiService.parseAutomationCommand(naturalCommand.trim())
                scheduleManualTask(
                    context = context,
                    title = plan.title,
                    description = plan.description,
                    delayMinutes = plan.delayMinutes,
                    repeatDaily = plan.repeatDaily
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.localizedMessage ?: "AI automation planning failed"
            } finally {
                _isPlanning.value = false
            }
        }
    }

    fun toggleTask(context: Context, task: AutomationTask, enabled: Boolean) {
        viewModelScope.launch {
            workspaceRepo.toggleAutomationTask(task.id, enabled).onSuccess {
                if (enabled) {
                    AutomationScheduler.scheduleTask(
                        context = context.applicationContext,
                        taskId = task.id,
                        title = task.title,
                        description = task.description,
                        triggerAtEpochMs = task.scheduledEpochMs,
                        repeatDaily = task.repeatDaily
                    )
                } else {
                    AutomationScheduler.cancelTask(context.applicationContext, task.id)
                }
            }
        }
    }

    fun deleteTask(context: Context, taskId: String) {
        viewModelScope.launch {
            AutomationScheduler.cancelTask(context.applicationContext, taskId)
            workspaceRepo.deleteAutomationTask(taskId)
        }
    }
}
