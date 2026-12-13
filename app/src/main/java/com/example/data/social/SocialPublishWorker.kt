package com.example.data.social

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.model.ScheduledPost
import com.example.data.model.SocialPlatform
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val TAG = "SocialPublishWorker"
private const val CHANNEL_ID = "ai_studio_social_publish"

class SocialPublishWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val postId = inputData.getString(KEY_POST_ID).orEmpty()
        val expectedUid = inputData.getString(KEY_USER_ID).orEmpty()
        if (postId.isBlank() || expectedUid.isBlank()) {
            return@withContext Result.failure()
        }

        val currentUser = Firebase.auth.currentUser
        if (currentUser == null || currentUser.uid != expectedUid) {
            Log.w(TAG, "User signed out or UID mismatch before scheduled publish ran.")
            return@withContext Result.retry()
        }

        val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        val docRef = db.collection("users").document(expectedUid).collection("scheduledPosts").document(postId)

        val post = try {
            val snap = docRef.get().await()
            if (!snap.exists()) return@withContext Result.success()
            snap.toObject(ScheduledPost::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load scheduled post", e)
            return@withContext Result.retry()
        } ?: return@withContext Result.failure()

        if (post.status == "cancelled" || post.status == "published") {
            return@withContext Result.success()
        }

        try {
            docRef.update(
                mapOf(
                    "status" to "publishing",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }

        val videoFile = File(post.localMediaPath)
        val client = SocialPlatformClient(applicationContext)
        val resultsJson = JSONObject()
        var successCount = 0

        for (platformWire in post.platforms) {
            val platform = SocialPlatform.fromWire(platformWire)
            val outcome = client.publishVideoToPlatform(
                userId = expectedUid,
                platform = platform,
                videoFile = videoFile,
                title = post.videoTitle,
                caption = post.caption,
                hashtags = post.hashtags,
                visibility = post.visibility
            )
            if (outcome.success) successCount++
            resultsJson.put(platformWire, outcome.message)
        }

        val finalStatus = when {
            successCount == post.platforms.size && post.platforms.isNotEmpty() -> "published"
            successCount > 0 -> "partial"
            else -> "failed"
        }

        try {
            docRef.update(
                mapOf(
                    "status" to finalStatus,
                    "publishResultsJson" to resultsJson.toString().take(4000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update scheduled post outcome", e)
        }

        postCompletionNotification(post.videoTitle, finalStatus, successCount, post.platforms.size)
        if (finalStatus == "published" || finalStatus == "partial") Result.success() else Result.failure()
    }

    private fun postCompletionNotification(title: String, status: String, okCount: Int, totalCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Social Publishing",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            mgr.createNotificationChannel(channel)
        }

        val summary = when (status) {
            "published" -> "Auto-published \"$title\" to all $totalCount platform(s)."
            "partial" -> "Published \"$title\" to $okCount of $totalCount platforms. Open Scheduler for details."
            else -> "Could not auto-publish \"$title\". Check platform connection in Social Scheduler."
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AI Studio Social Scheduler")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(title.hashCode(), notification)
    }

    companion object {
        const val KEY_POST_ID = "scheduled_post_id"
        const val KEY_USER_ID = "scheduled_user_id"
    }
}
