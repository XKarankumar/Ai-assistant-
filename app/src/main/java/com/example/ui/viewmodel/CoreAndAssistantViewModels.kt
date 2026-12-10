package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAiService
import com.example.data.remote.RemoteBackendManager
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.UserSecurityRepository
import com.example.domain.model.AssistantMessage
import com.example.domain.model.AuditLog
import com.example.domain.model.BackendHealthStatus
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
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

private const val TAG_CORE = "CoreViewModel"
private const val TAG_AST = "AssistantViewModel"

class CoreViewModel(
    private val userRepo: UserSecurityRepository,
    private val remoteBackend: RemoteBackendManager,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = userRepo.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> = userRepo.observeAuditLogs(currentUserId)
        .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load audit logs"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _backendHealth = MutableStateFlow(BackendHealthStatus())
    val backendHealth: StateFlow<BackendHealthStatus> = _backendHealth.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            userRepo.ensureUserProfile(
                displayName = initialDisplayName,
                email = initialEmail,
                defaultBackendUrl = ""
            )
            refreshBackendHealth()
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun refreshBackendHealth() {
        viewModelScope.launch {
            val currentUrl = (profileState.value as? UiState.Success)?.data?.backendUrl.orEmpty()
            _backendHealth.value = remoteBackend.checkHealth(currentUrl)
        }
    }

    fun saveBackendUrl(url: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = userRepo.updateBackendConfiguration(url)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "HTTPS Backend configuration saved."
                _backendHealth.value = remoteBackend.checkHealth(url)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save backend URL"
            }
        }
    }

    fun prepareUserDataExport(onReady: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = userRepo.exportAllUserDataJson(currentUserId)
            _isBusy.value = false
            result.onSuccess { json ->
                onReady(json)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Export failed"
            }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = userRepo.deleteAccountAndAllData(currentUserId)
            _isBusy.value = false
            result.onSuccess {
                onDeleted()
            }.onFailure { err ->
                Log.e(TAG_CORE, "Account deletion failed", err)
                _actionMessage.value = err.localizedMessage
                    ?: "Account deletion requires a recent sign-in. Sign out and sign back in, then retry."
            }
        }
    }
}

class AssistantViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    val messagesState: StateFlow<UiState<List<AssistantMessage>>> =
        workspaceRepo.observeAssistantMessages(currentUserId)
            .map<List<AssistantMessage>, UiState<List<AssistantMessage>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to observe chat"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lastCompletedReply = MutableStateFlow<String?>(null)
    val lastCompletedReply: StateFlow<String?> = _lastCompletedReply.asStateFlow()

    fun dismissError() {
        _errorMessage.value = null
    }

    fun consumeCompletedReply() {
        _lastCompletedReply.value = null
    }

    fun sendMessage(prompt: String, languageCode: String = "hi-IN") {
        val clean = prompt.trim()
        if (clean.isEmpty() || _isGenerating.value) return

        val history = (messagesState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _errorMessage.value = null
            _isGenerating.value = true
            _streamingReply.value = ""

            val saveUser = workspaceRepo.addAssistantMessage("USER", clean, languageCode)
            if (saveUser.isFailure) {
                _isGenerating.value = false
                _streamingReply.value = null
                _errorMessage.value = saveUser.exceptionOrNull()?.localizedMessage ?: "Failed to save message"
                return@launch
            }

            try {
                var finalReply = ""
                aiService.streamAssistantReply(history, clean).collect { partial ->
                    finalReply = partial
                    _streamingReply.value = partial
                }
                if (finalReply.isNotBlank()) {
                    workspaceRepo.addAssistantMessage("MODEL", finalReply, languageCode)
                    userRepo.logAudit("ASSISTANT_QUERY", "Personal Assistant", "Language=$languageCode, chars=${clean.length}")
                    _lastCompletedReply.value = finalReply
                } else {
                    _errorMessage.value = "Assistant returned an empty response."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_AST, "Assistant timed out", e)
                _errorMessage.value = "Response timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_AST, "Assistant generation failed", e)
                _errorMessage.value = e.localizedMessage ?: "Assistant generation failed."
            } finally {
                _streamingReply.value = null
                _isGenerating.value = false
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            workspaceRepo.clearAssistantHistory().onSuccess {
                userRepo.logAudit("ASSISTANT_CLEARED", "Personal Assistant", "Cleared conversation history")
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to clear history"
            }
        }
    }
}
