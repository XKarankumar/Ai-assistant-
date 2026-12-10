package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.security.OperationType
import com.example.data.security.handleFirestoreError
import com.example.domain.model.AuditLog
import com.example.domain.model.UserProfile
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
import org.json.JSONArray
import org.json.JSONObject

class UserSecurityRepository(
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

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        defaultBackendUrl: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val docRef = db.collection("users").document(uid)
        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "AITrendPilot User" }.take(120)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email.take(200),
                    "backendUrl" to defaultBackendUrl.take(500),
                    "instagramHandle" to "",
                    "instagramConnected" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                logAudit("SESSION_INITIALIZED", "Security", "Profile created for $safeName")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateBackendConfiguration(backendUrl: String): Result<Unit> {
        val trimmed = backendUrl.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Backend URL must use HTTPS (https://...)."))
        }
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "backendUrl" to trimmed.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit("BACKEND_URL_UPDATED", "Security", if (trimmed.isEmpty()) "Cleared backend URL" else "Updated HTTPS backend endpoint")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    suspend fun updateInstagramStatus(handle: String, connected: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "instagramHandle" to handle.trim().take(80),
                    "instagramConnected" to connected,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit("INSTAGRAM_STATUS_UPDATED", "Instagram", "Connected=$connected Handle=${handle.take(40)}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    fun observeAuditLogs(userId: String): Flow<List<AuditLog>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val col = db.collection("users").document(userId)
            .collection("audit_logs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
        emitAll(
            col.snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/audit_logs")
                    }
                    throw error
                }
        )
    }

    suspend fun logAudit(action: String, team: String, detail: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("audit_logs").document()
            val payload = mapOf(
                "userId" to uid,
                "action" to action.take(120).ifBlank { "ACTION" },
                "team" to team.take(80).ifBlank { "System" },
                "detail" to detail.take(1000).ifBlank { "-" },
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/audit_logs")
            Result.failure(e)
        }
    }

    suspend fun exportAllUserDataJson(userId: String): Result<String> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user export denied." }
            val userDoc = db.collection("users").document(uid).get().await()
            val root = JSONObject()
            root.put("exportedAtIso", java.time.Instant.now().toString())
            root.put("userId", uid)
            root.put("profile", JSONObject(userDoc.data ?: emptyMap<String, Any>()))

            val subcollections = listOf(
                "assistant_messages",
                "video_jobs",
                "content_calendar",
                "research_reports",
                "finance_transactions",
                "automation_tasks",
                "audit_logs"
            )
            for (name in subcollections) {
                val snap = db.collection("users").document(uid).collection(name).get().await()
                val arr = JSONArray()
                for (doc in snap.documents) {
                    val rawMap: Map<String, Any?> = doc.data ?: emptyMap()
                    val obj = JSONObject(rawMap)
                    obj.put("documentId", doc.id)
                    arr.put(obj)
                }
                root.put(name, arr)
            }
            logAudit("DATA_EXPORTED", "Security", "Exported full user dataset as JSON")
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountAndAllData(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user deletion denied." }
            val userRef = db.collection("users").document(uid)
            val subcollections = listOf(
                "assistant_messages",
                "video_jobs",
                "content_calendar",
                "research_reports",
                "finance_transactions",
                "automation_tasks",
                "audit_logs"
            )
            for (name in subcollections) {
                val snap = userRef.collection(name).get().await()
                val docs = snap.documents
                for (chunk in docs.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            userRef.delete().await()
            auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }
}
