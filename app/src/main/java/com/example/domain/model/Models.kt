package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AiTeamType(val title: String, val subtitle: String) {
    ASSISTANT("Personal Assistant", "Hindi Voice & Text"),
    VIDEO("AI Video Team", "9:16 Reels Pipeline"),
    INSTAGRAM("Instagram Team", "Hooks, Captions & API"),
    RESEARCH("Research Team", "Reports & Citations"),
    FINANCE("Finance Team", "Personal & Business P&L"),
    AUTOMATION("Automation Team", "Jobs & Reminders")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val backendUrl: String = "",
    val instagramHandle: String = "",
    val instagramConnected: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssistantMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val text: String = "",
    val language: String = "hi-IN",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val batchId: String = "",
    val prompt: String = "",
    val aspectRatio: String = "9:16",
    val durationSec: Long = 15L,
    val resolution: String = "1080p",
    val mode: String = "AUTO",
    val status: String = "ANALYZING",
    val hindiScript: String = "",
    val scenesSummary: String = "",
    val audioCue: String = "",
    val videoUrl: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContentCalendarItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val hook: String = "",
    val script: String = "",
    val caption: String = "",
    val hashtags: String = "",
    val scheduledIso: String = "",
    val status: String = "DRAFT",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ResearchReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val topic: String = "",
    val executiveSummary: String = "",
    val findings: String = "",
    val actionPlan: String = "",
    val citations: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountType: String = "BUSINESS",
    val txType: String = "EXPENSE",
    val category: String = "",
    val amount: Double = 0.0,
    val note: String = "",
    val entryDate: String = "",
    val approvedByUser: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val scheduledEpochMs: Long = 0L,
    val repeatDaily: Boolean = false,
    val enabled: Boolean = true,
    val lastStatus: String = "SCHEDULED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val team: String = "",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class BackendHealthStatus(
    val configured: Boolean = false,
    val reachable: Boolean = false,
    val postgresConnected: Boolean = false,
    val videoProviderName: String = "",
    val videoProviderConfigured: Boolean = false,
    val supports4k: Boolean = false,
    val instagramApiConfigured: Boolean = false,
    val message: String = "External HTTPS render/Instagram backend not configured."
)
