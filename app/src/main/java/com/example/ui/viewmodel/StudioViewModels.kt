package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAiService
import com.example.data.ai.InstagramDraft
import com.example.data.remote.BackendResult
import com.example.data.remote.InstagramPublishRequestDto
import com.example.data.remote.InstagramStatusDto
import com.example.data.remote.RemoteBackendManager
import com.example.data.remote.VideoRenderRequestDto
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.UserSecurityRepository
import com.example.domain.model.ContentCalendarItem
import com.example.domain.model.UiState
import com.example.domain.model.VideoJob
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

private const val TAG_VID = "VideoTeamViewModel"
private const val TAG_IG = "InstagramViewModel"

class VideoTeamViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val remoteBackend: RemoteBackendManager,
    private val currentUserId: String
) : ViewModel() {

    val jobsState: StateFlow<UiState<List<VideoJob>>> =
        workspaceRepo.observeVideoJobs(currentUserId)
            .map<List<VideoJob>, UiState<List<VideoJob>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to observe video jobs"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _storyboardBitmap = MutableStateFlow<Bitmap?>(null)
    val storyboardBitmap: StateFlow<Bitmap?> = _storyboardBitmap.asStateFlow()

    private val _storyboardLoading = MutableStateFlow(false)
    val storyboardLoading: StateFlow<Boolean> = _storyboardLoading.asStateFlow()

    private val _storyboardError = MutableStateFlow<String?>(null)
    val storyboardError: StateFlow<String?> = _storyboardError.asStateFlow()

    fun dismissError() {
        _errorMessage.value = null
        _storyboardError.value = null
    }

    fun startProductionBatch(
        prompt: String,
        durationSec: Long,
        resolution: String,
        supports4k: Boolean,
        mode: String,
        batchCount: Int,
        backendUrl: String
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.length < 3 || _isProcessing.value) {
            _errorMessage.value = "Enter a detailed Reel prompt (minimum 3 characters)."
            return
        }
        val safeResolution = if (resolution == "4K" && supports4k) "4K" else "1080p"
        val safeBatch = batchCount.coerceIn(1, 5)
        val batchId = "batch_${System.currentTimeMillis()}"

        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null
            try {
                for (index in 1..safeBatch) {
                    val itemPrompt = if (safeBatch == 1) cleanPrompt else "$cleanPrompt (Batch variation #$index)"
                    val createRes = workspaceRepo.createVideoJob(
                        VideoJob(
                            userId = currentUserId,
                            batchId = batchId,
                            prompt = itemPrompt,
                            aspectRatio = "9:16",
                            durationSec = durationSec,
                            resolution = safeResolution,
                            mode = mode,
                            status = "ANALYZING"
                        )
                    )
                    val jobId = createRes.getOrThrow()

                    try {
                        val blueprint = aiService.generateVideoBlueprint(itemPrompt, durationSec, safeResolution)
                        val scenesText = buildString {
                            appendLine("Analysis: ${blueprint.promptAnalysis}")
                            appendLine(blueprint.scenesSummary)
                            appendLine("QC: ${blueprint.qualityChecklist}")
                        }.trim()

                        if (mode == "REVIEW") {
                            workspaceRepo.updateVideoJob(
                                jobId = jobId,
                                status = "REVIEW_PENDING",
                                hindiScript = blueprint.hindiScript,
                                scenesSummary = scenesText,
                                audioCue = blueprint.audioCue
                            )
                        } else {
                            dispatchRenderStep(
                                jobId = jobId,
                                prompt = itemPrompt,
                                hindiScript = blueprint.hindiScript,
                                scenesSummary = scenesText,
                                audioCue = blueprint.audioCue,
                                durationSec = durationSec,
                                resolution = safeResolution,
                                backendUrl = backendUrl
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        workspaceRepo.updateVideoJob(
                            jobId = jobId,
                            status = "FAILED",
                            errorMessage = "Script & scene analysis timed out. Tap Retry."
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG_VID, "Blueprint generation failed", e)
                        workspaceRepo.updateVideoJob(
                            jobId = jobId,
                            status = "FAILED",
                            errorMessage = e.localizedMessage ?: "Blueprint generation failed"
                        )
                    }
                }
                userRepo.logAudit(
                    "VIDEO_BATCH_CREATED",
                    "AI Video Team",
                    "Batch=$batchId, count=$safeBatch, ${durationSec}s, $safeResolution, mode=$mode"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Failed to create video batch"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun approveReviewAndDispatch(
        job: VideoJob,
        editedHindiScript: String,
        editedScenes: String,
        backendUrl: String
    ) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                dispatchRenderStep(
                    jobId = job.id,
                    prompt = job.prompt,
                    hindiScript = editedHindiScript.ifBlank { job.hindiScript },
                    scenesSummary = editedScenes.ifBlank { job.scenesSummary },
                    audioCue = job.audioCue,
                    durationSec = job.durationSec,
                    resolution = job.resolution,
                    backendUrl = backendUrl
                )
                userRepo.logAudit("VIDEO_REVIEW_APPROVED", "AI Video Team", "Job=${job.id}")
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun retryJobRender(job: VideoJob, backendUrl: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                if (job.hindiScript.isBlank()) {
                    val blueprint = aiService.generateVideoBlueprint(job.prompt, job.durationSec, job.resolution)
                    dispatchRenderStep(
                        jobId = job.id,
                        prompt = job.prompt,
                        hindiScript = blueprint.hindiScript,
                        scenesSummary = blueprint.scenesSummary,
                        audioCue = blueprint.audioCue,
                        durationSec = job.durationSec,
                        resolution = job.resolution,
                        backendUrl = backendUrl
                    )
                } else {
                    dispatchRenderStep(
                        jobId = job.id,
                        prompt = job.prompt,
                        hindiScript = job.hindiScript,
                        scenesSummary = job.scenesSummary,
                        audioCue = job.audioCue,
                        durationSec = job.durationSec,
                        resolution = job.resolution,
                        backendUrl = backendUrl
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                workspaceRepo.updateVideoJob(
                    jobId = job.id,
                    status = "FAILED",
                    errorMessage = e.localizedMessage ?: "Retry failed"
                )
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun refreshRemoteStatus(job: VideoJob, backendUrl: String) {
        viewModelScope.launch {
            when (val res = remoteBackend.refreshVideoJobStatus(backendUrl, job.id)) {
                is BackendResult.Available -> {
                    val dto = res.data
                    workspaceRepo.updateVideoJob(
                        jobId = job.id,
                        status = dto.status.ifBlank { "DISPATCHED" },
                        videoUrl = dto.videoUrl,
                        errorMessage = dto.errorMessage
                    )
                }
                is BackendResult.Unavailable -> {
                    _errorMessage.value = res.reason
                }
            }
        }
    }

    fun generateStoryboardPreview(scenePrompt: String) {
        if (_storyboardLoading.value) return
        viewModelScope.launch {
            _storyboardLoading.value = true
            _storyboardError.value = null
            try {
                val bmp = aiService.generateStoryboardFrame(scenePrompt)
                _storyboardBitmap.value = bmp
            } catch (e: TimeoutCancellationException) {
                _storyboardError.value = "Storyboard image timed out after 60s."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VID, "Storyboard image generation failed", e)
                _storyboardError.value = e.localizedMessage ?: "Storyboard generation failed."
            } finally {
                _storyboardLoading.value = false
            }
        }
    }

    private suspend fun dispatchRenderStep(
        jobId: String,
        prompt: String,
        hindiScript: String,
        scenesSummary: String,
        audioCue: String,
        durationSec: Long,
        resolution: String,
        backendUrl: String
    ) {
        val result = remoteBackend.dispatchVideoRender(
            configuredUrl = backendUrl,
            request = VideoRenderRequestDto(
                jobId = jobId,
                prompt = prompt,
                hindiScript = hindiScript,
                scenesSummary = scenesSummary,
                audioCue = audioCue,
                aspectRatio = "9:16",
                durationSec = durationSec,
                resolution = resolution
            )
        )
        when (result) {
            is BackendResult.Available -> {
                val dto = result.data
                workspaceRepo.updateVideoJob(
                    jobId = jobId,
                    status = dto.status.ifBlank { "DISPATCHED" },
                    hindiScript = hindiScript,
                    scenesSummary = scenesSummary,
                    audioCue = audioCue,
                    videoUrl = dto.videoUrl,
                    errorMessage = dto.errorMessage
                )
            }
            is BackendResult.Unavailable -> {
                workspaceRepo.updateVideoJob(
                    jobId = jobId,
                    status = "PROVIDER_UNAVAILABLE",
                    hindiScript = hindiScript,
                    scenesSummary = scenesSummary,
                    audioCue = audioCue,
                    errorMessage = result.reason
                )
            }
        }
    }
}

class InstagramViewModel(
    private val workspaceRepo: TeamWorkspaceRepository,
    private val userRepo: UserSecurityRepository,
    private val aiService: GeminiAiService,
    private val remoteBackend: RemoteBackendManager,
    private val currentUserId: String
) : ViewModel() {

    val calendarState: StateFlow<UiState<List<ContentCalendarItem>>> =
        workspaceRepo.observeContentCalendar(currentUserId)
            .map<List<ContentCalendarItem>, UiState<List<ContentCalendarItem>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load calendar"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _latestDraft = MutableStateFlow<InstagramDraft?>(null)
    val latestDraft: StateFlow<InstagramDraft?> = _latestDraft.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _apiStatus = MutableStateFlow<InstagramStatusDto?>(null)
    val apiStatus: StateFlow<InstagramStatusDto?> = _apiStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun generateHooksAndCaption(topic: String, niche: String) {
        if (topic.isBlank() || _isGenerating.value) return
        viewModelScope.launch {
            _isGenerating.value = true
            _statusMessage.value = null
            try {
                val draft = aiService.generateInstagramPackage(topic.trim(), niche.trim().ifBlank { "Tech & Creators India" })
                _latestDraft.value = draft
                userRepo.logAudit("INSTAGRAM_DRAFT_GENERATED", "Instagram Team", "Topic=${topic.take(80)}")
            } catch (e: TimeoutCancellationException) {
                _statusMessage.value = "Generation timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_IG, "Instagram draft generation failed", e)
                _statusMessage.value = e.localizedMessage ?: "Failed to generate draft"
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun saveDraftToCalendar(draft: InstagramDraft, scheduledIso: String) {
        viewModelScope.launch {
            val res = workspaceRepo.addCalendarItem(
                ContentCalendarItem(
                    userId = currentUserId,
                    title = draft.title,
                    hook = draft.hooks.firstOrNull().orEmpty(),
                    script = draft.script,
                    caption = draft.caption,
                    hashtags = draft.hashtags,
                    scheduledIso = scheduledIso.ifBlank { java.time.LocalDate.now().plusDays(1).toString() },
                    status = "SCHEDULED"
                )
            )
            res.onSuccess {
                _statusMessage.value = "Saved to Content Calendar."
                userRepo.logAudit("CALENDAR_ITEM_ADDED", "Instagram Team", draft.title)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save calendar item"
            }
        }
    }

    fun checkOfficialInstagramApi(backendUrl: String) {
        viewModelScope.launch {
            when (val res = remoteBackend.fetchInstagramStatus(backendUrl)) {
                is BackendResult.Available -> {
                    _apiStatus.value = res.data
                    userRepo.updateInstagramStatus(res.data.handle, res.data.connected)
                    _statusMessage.value = res.data.message.ifBlank { "Instagram API status updated." }
                }
                is BackendResult.Unavailable -> {
                    _apiStatus.value = InstagramStatusDto(connected = false, message = res.reason)
                    _statusMessage.value = res.reason
                }
            }
        }
    }

    fun publishCalendarItem(item: ContentCalendarItem, backendUrl: String) {
        viewModelScope.launch {
            when (val res = remoteBackend.publishInstagramPost(
                backendUrl,
                InstagramPublishRequestDto(
                    title = item.title,
                    caption = item.caption,
                    hashtags = item.hashtags
                )
            )) {
                is BackendResult.Available -> {
                    val newStatus = if (res.data.published) "PUBLISHED" else "API_UNAVAILABLE"
                    workspaceRepo.updateCalendarStatus(item.id, newStatus)
                    userRepo.logAudit("INSTAGRAM_PUBLISH_ATTEMPT", "Instagram Team", "Item=${item.id}, status=$newStatus")
                    _statusMessage.value = res.data.message.ifBlank { "Status: $newStatus" }
                }
                is BackendResult.Unavailable -> {
                    workspaceRepo.updateCalendarStatus(item.id, "API_UNAVAILABLE")
                    _statusMessage.value = res.reason
                }
            }
        }
    }

    fun deleteCalendarItem(itemId: String) {
        viewModelScope.launch {
            workspaceRepo.deleteCalendarItem(itemId)
        }
    }
}
