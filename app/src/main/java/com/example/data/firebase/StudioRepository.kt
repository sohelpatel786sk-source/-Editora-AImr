package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.CreditCosts
import com.example.data.model.DownloadRecord
import com.example.data.model.ScheduledPost
import com.example.data.model.SocialAccount
import com.example.data.model.StudioProject
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File

class StudioRepository(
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

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val displayName = user.displayName?.takeIf { it.isNotBlank() }?.take(60) ?: "Creator"
                val email = user.email.orEmpty().take(120)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "planTier" to "free",
                    "creditsRemaining" to CreditCosts.FREE_TIER_CREDITS.toLong(),
                    "monthlyCreditLimit" to CreditCosts.FREE_TIER_CREDITS.toLong(),
                    "totalGenerations" to 0L,
                    "preferredLanguage" to "en",
                    "cloudBackupEnabled" to true,
                    "analyticsEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeProjects(userId: String): Flow<List<StudioProject>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(StudioProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDownloads(userId: String): Flow<List<DownloadRecord>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/downloads"
        emitAll(
            db.collection("users").document(userId).collection("downloads")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DownloadRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: StudioProject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document()
            path = docRef.path
            val safeTitle = project.title.trim().ifBlank { "AI Studio Project" }.take(100)
            val safePrompt = project.prompt.take(2000)
            val safeStyle = project.style.take(60)
            val safeEditorJson = project.editorStateJson.take(40000)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "projectType" to project.projectType,
                "prompt" to safePrompt,
                "style" to safeStyle,
                "aspectRatio" to project.aspectRatio,
                "durationSeconds" to project.durationSeconds.coerceIn(0L, 600L),
                "resolution" to project.resolution.ifBlank { "1080p" }.take(20),
                "status" to project.status,
                "localMediaPath" to project.localMediaPath.take(500),
                "thumbnailPath" to project.thumbnailPath.take(500),
                "editorStateJson" to safeEditorJson,
                "creditsUsed" to project.creditsUsed.coerceIn(0L, 1000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(projectId: String, updates: Map<String, Any>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = docRef.path
            val payload = updates.toMutableMap().apply {
                remove("id")
                remove("userId")
                remove("projectType")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDownload(record: DownloadRecord): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("downloads").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to record.projectId.take(128),
                "title" to record.title.trim().ifBlank { "Export" }.take(100),
                "mediaType" to record.mediaType,
                "format" to record.format,
                "resolution" to record.resolution.ifBlank { "1080p" }.take(20),
                "filePath" to record.filePath.take(500),
                "fileSizeBytes" to record.fileSizeBytes.coerceAtLeast(0L),
                "watermarked" to record.watermarked,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDownload(downloadId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads/$downloadId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("downloads").document(downloadId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deductCredits(cost: Int, currentCredits: Long, currentGenerations: Long): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val updatedCredits = (currentCredits - cost).coerceAtLeast(0L)
            docRef.update(
                mapOf(
                    "creditsRemaining" to updatedCredits,
                    "totalGenerations" to (currentGenerations + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        displayName: String,
        preferredLanguage: String,
        cloudBackupEnabled: Boolean,
        analyticsEnabled: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "displayName" to displayName.trim().ifBlank { "Creator" }.take(60),
                    "preferredLanguage" to preferredLanguage.take(10),
                    "cloudBackupEnabled" to cloudBackupEnabled,
                    "analyticsEnabled" to analyticsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun switchPlanTier(toPro: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val targetTier = if (toPro) "pro" else "free"
            val targetCredits = if (toPro) CreditCosts.PRO_TIER_CREDITS.toLong() else CreditCosts.FREE_TIER_CREDITS.toLong()
            docRef.update(
                mapOf(
                    "planTier" to targetTier,
                    "creditsRemaining" to targetCredits,
                    "monthlyCreditLimit" to targetCredits,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SOCIAL ACCOUNTS & SCHEDULED POSTS ---

    fun observeSocialAccounts(userId: String): Flow<List<SocialAccount>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/socialAccounts"
        emitAll(
            db.collection("users").document(userId).collection("socialAccounts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SocialAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertSocialAccount(account: SocialAccount): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/socialAccounts/${account.platform}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("socialAccounts").document(account.platform)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "handle" to account.handle.ifBlank { "@creator" }.take(80),
                        "displayName" to account.displayName.ifBlank { account.platform }.take(100),
                        "externalAccountId" to account.externalAccountId.take(128),
                        "connected" to account.connected,
                        "scopes" to account.scopes.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "platform" to account.platform,
                        "handle" to account.handle.ifBlank { "@creator" }.take(80),
                        "displayName" to account.displayName.ifBlank { account.platform }.take(100),
                        "externalAccountId" to account.externalAccountId.take(128),
                        "connected" to account.connected,
                        "scopes" to account.scopes.take(300),
                        "connectedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun disconnectSocialAccount(platformWire: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/socialAccounts/$platformWire"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("socialAccounts").document(platformWire)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeScheduledPosts(userId: String): Flow<List<ScheduledPost>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/scheduledPosts"
        emitAll(
            db.collection("users").document(userId).collection("scheduledPosts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ScheduledPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.scheduledAtEpochMs }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createScheduledPost(post: ScheduledPost): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scheduledPosts"
        return try {
            val uid = requireUserId()
            val docRef = if (post.id.isNotBlank()) {
                db.collection("users").document(uid).collection("scheduledPosts").document(post.id)
            } else {
                db.collection("users").document(uid).collection("scheduledPosts").document()
            }
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to post.projectId.take(128),
                "videoTitle" to post.videoTitle.trim().ifBlank { "AI Studio Video" }.take(120),
                "caption" to post.caption.take(2200),
                "hashtags" to post.hashtags.take(500),
                "localMediaPath" to post.localMediaPath.take(500),
                "thumbnailPath" to post.thumbnailPath.take(500),
                "platforms" to post.platforms.distinct().take(3),
                "visibility" to post.visibility,
                "scheduledAtEpochMs" to post.scheduledAtEpochMs.coerceIn(0L, 4102444800000L),
                "timezoneId" to post.timezoneId.ifBlank { "UTC" }.take(64),
                "optimalTimeSlotLabel" to post.optimalTimeSlotLabel.take(120),
                "status" to post.status,
                "publishResultsJson" to post.publishResultsJson.take(4000),
                "workRequestId" to post.workRequestId.take(64),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScheduledPost(postId: String, updates: Map<String, Any>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scheduledPosts/$postId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("scheduledPosts").document(postId)
            path = docRef.path
            val payload = updates.toMutableMap().apply {
                remove("id")
                remove("userId")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduledPost(postId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scheduledPosts/$postId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("scheduledPosts").document(postId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(localMediaDir: File): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            path = userDoc.path

            val projectsSnap = userDoc.collection("projects").get().await()
            for (doc in projectsSnap.documents) {
                doc.reference.delete().await()
            }
            val downloadsSnap = userDoc.collection("downloads").get().await()
            for (doc in downloadsSnap.documents) {
                doc.reference.delete().await()
            }
            val accountsSnap = userDoc.collection("socialAccounts").get().await()
            for (doc in accountsSnap.documents) {
                doc.reference.delete().await()
            }
            val postsSnap = userDoc.collection("scheduledPosts").get().await()
            for (doc in postsSnap.documents) {
                doc.reference.delete().await()
            }
            userDoc.delete().await()

            if (localMediaDir.exists()) {
                localMediaDir.deleteRecursively()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
