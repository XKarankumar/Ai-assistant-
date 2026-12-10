package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.security.OperationType
import com.example.data.security.handleFirestoreError
import com.example.domain.model.AssistantMessage
import com.example.domain.model.AutomationTask
import com.example.domain.model.ContentCalendarItem
import com.example.domain.model.FinanceTransaction
import com.example.domain.model.ResearchReport
import com.example.domain.model.VideoJob
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TeamWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> observeSubcollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
        orderField: String = "createdAt",
        descending: Boolean = true
    ): Flow<List<T>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val direction = if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
        val query = db.collection("users").document(userId)
            .collection(collectionName)
            .orderBy(orderField, direction)
            .limit(100)
        emitAll(
            query.snapshots()
                .map { it.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/$collectionName")
                    }
                    throw error
                }
        )
    }

    // --- Personal Assistant ---
    fun observeAssistantMessages(userId: String): Flow<List<AssistantMessage>> =
        observeSubcollection(userId, "assistant_messages", AssistantMessage::class.java, "createdAt", descending = false)

    suspend fun addAssistantMessage(role: String, text: String, language: String): Result<Unit> {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty"))
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("assistant_messages").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "role" to if (role == "MODEL") "MODEL" else "USER",
                    "text" to cleanText.take(12000),
                    "language" to language.take(16).ifBlank { "hi-IN" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/assistant_messages")
            Result.failure(e)
        }
    }

    suspend fun clearAssistantHistory(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid).collection("assistant_messages").get().await()
            for (chunk in snap.documents.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/assistant_messages")
            Result.failure(e)
        }
    }

    // --- AI Video Jobs ---
    fun observeVideoJobs(userId: String): Flow<List<VideoJob>> =
        observeSubcollection(userId, "video_jobs", VideoJob::class.java)

    suspend fun createVideoJob(job: VideoJob): Result<String> {
        val cleanPrompt = job.prompt.trim()
        if (cleanPrompt.length < 3) {
            return Result.failure(IllegalArgumentException("Prompt must be at least 3 characters."))
        }
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("video_jobs").document()
            val allowedDuration = if (job.durationSec in listOf(7L, 15L, 30L, 60L)) job.durationSec else 15L
            val allowedRes = if (job.resolution == "4K") "4K" else "1080p"
            val allowedMode = if (job.mode == "REVIEW") "REVIEW" else "AUTO"
            val payload = mapOf(
                "userId" to uid,
                "batchId" to job.batchId.take(128).ifBlank { "batch_${System.currentTimeMillis()}" },
                "prompt" to cleanPrompt.take(2000),
                "aspectRatio" to "9:16",
                "durationSec" to allowedDuration,
                "resolution" to allowedRes,
                "mode" to allowedMode,
                "status" to job.status,
                "hindiScript" to job.hindiScript.take(10000),
                "scenesSummary" to job.scenesSummary.take(10000),
                "audioCue" to job.audioCue.take(2000),
                "videoUrl" to job.videoUrl.take(1000),
                "errorMessage" to job.errorMessage.take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/video_jobs")
            Result.failure(e)
        }
    }

    suspend fun updateVideoJob(
        jobId: String,
        status: String,
        hindiScript: String? = null,
        scenesSummary: String? = null,
        audioCue: String? = null,
        videoUrl: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("video_jobs").document(jobId)
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hindiScript != null) updates["hindiScript"] = hindiScript.take(10000)
            if (scenesSummary != null) updates["scenesSummary"] = scenesSummary.take(10000)
            if (audioCue != null) updates["audioCue"] = audioCue.take(2000)
            if (videoUrl != null) updates["videoUrl"] = videoUrl.take(1000)
            if (errorMessage != null) updates["errorMessage"] = errorMessage.take(2000)
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}/video_jobs/$jobId")
            Result.failure(e)
        }
    }

    // --- Instagram Content Calendar ---
    fun observeContentCalendar(userId: String): Flow<List<ContentCalendarItem>> =
        observeSubcollection(userId, "content_calendar", ContentCalendarItem::class.java)

    suspend fun addCalendarItem(item: ContentCalendarItem): Result<String> {
        val cleanTitle = item.title.trim()
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Title required"))
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("content_calendar").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle.take(200),
                    "hook" to item.hook.take(1000),
                    "script" to item.script.take(8000),
                    "caption" to item.caption.take(4000),
                    "hashtags" to item.hashtags.take(1500),
                    "scheduledIso" to item.scheduledIso.take(64).ifBlank { java.time.LocalDate.now().toString() },
                    "status" to item.status,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/content_calendar")
            Result.failure(e)
        }
    }

    suspend fun updateCalendarStatus(itemId: String, status: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("content_calendar").document(itemId)
                .update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}/content_calendar/$itemId")
            Result.failure(e)
        }
    }

    suspend fun deleteCalendarItem(itemId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("content_calendar").document(itemId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/content_calendar/$itemId")
            Result.failure(e)
        }
    }

    // --- Research Reports ---
    fun observeResearchReports(userId: String): Flow<List<ResearchReport>> =
        observeSubcollection(userId, "research_reports", ResearchReport::class.java)

    suspend fun addResearchReport(report: ResearchReport): Result<String> {
        if (report.topic.trim().length < 2) return Result.failure(IllegalArgumentException("Topic too short"))
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("research_reports").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "topic" to report.topic.trim().take(500),
                    "executiveSummary" to report.executiveSummary.take(6000).ifBlank { "-" },
                    "findings" to report.findings.take(12000).ifBlank { "-" },
                    "actionPlan" to report.actionPlan.take(8000).ifBlank { "-" },
                    "citations" to report.citations.take(6000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/research_reports")
            Result.failure(e)
        }
    }

    // --- Finance Ledger (Approval-Gated) ---
    fun observeFinanceTransactions(userId: String): Flow<List<FinanceTransaction>> =
        observeSubcollection(userId, "finance_transactions", FinanceTransaction::class.java)

    suspend fun addApprovedTransaction(tx: FinanceTransaction): Result<String> {
        if (!tx.approvedByUser) {
            return Result.failure(IllegalStateException("Financial transactions require explicit user approval."))
        }
        if (tx.amount <= 0.0 || tx.amount > 1_000_000_000.0) {
            return Result.failure(IllegalArgumentException("Amount must be between 0.01 and 1,000,000,000."))
        }
        if (tx.category.isBlank()) {
            return Result.failure(IllegalArgumentException("Category is required."))
        }
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("finance_transactions").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "accountType" to if (tx.accountType == "PERSONAL") "PERSONAL" else "BUSINESS",
                    "txType" to if (tx.txType == "INCOME") "INCOME" else "EXPENSE",
                    "category" to tx.category.trim().take(80),
                    "amount" to tx.amount,
                    "note" to tx.note.trim().take(500),
                    "entryDate" to tx.entryDate.take(32).ifBlank { java.time.LocalDate.now().toString() },
                    "approvedByUser" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/finance_transactions")
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(txId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("finance_transactions").document(txId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/finance_transactions/$txId")
            Result.failure(e)
        }
    }

    // --- Automation Tasks ---
    fun observeAutomationTasks(userId: String): Flow<List<AutomationTask>> =
        observeSubcollection(userId, "automation_tasks", AutomationTask::class.java)

    suspend fun addAutomationTask(task: AutomationTask): Result<String> {
        if (task.title.isBlank()) return Result.failure(IllegalArgumentException("Task title required"))
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("automation_tasks").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to task.title.trim().take(200),
                    "description" to task.description.trim().take(1000),
                    "scheduledEpochMs" to task.scheduledEpochMs.coerceAtLeast(0L),
                    "repeatDaily" to task.repeatDaily,
                    "enabled" to task.enabled,
                    "lastStatus" to task.lastStatus.take(200).ifBlank { "SCHEDULED" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/automation_tasks")
            Result.failure(e)
        }
    }

    suspend fun toggleAutomationTask(taskId: String, enabled: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("automation_tasks").document(taskId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "lastStatus" to if (enabled) "SCHEDULED" else "PAUSED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}/automation_tasks/$taskId")
            Result.failure(e)
        }
    }

    suspend fun deleteAutomationTask(taskId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("automation_tasks").document(taskId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/automation_tasks/$taskId")
            Result.failure(e)
        }
    }
}
