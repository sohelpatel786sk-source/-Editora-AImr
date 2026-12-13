package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.ai.GeminiAiService
import com.example.data.firebase.StudioRepository
import com.example.data.model.OptimalTimeSlot
import com.example.data.model.ScheduledPost
import com.example.data.model.SocialAccount
import com.example.data.model.SocialPlatform
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioProject
import com.example.data.social.SocialPlatformClient
import com.example.data.social.SocialPublishWorker
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "SocialSchedulerVM"

data class SocialComposerUiState(
    val selectedProjectId: String = "",
    val selectedMediaPath: String = "",
    val selectedThumbnailPath: String = "",
    val sourcePromptContext: String = "",
    val videoTitle: String = "",
    val caption: String = "",
    val hashtags: String = "",
    val selectedPlatforms: Set<SocialPlatform> = setOf(SocialPlatform.YOUTUBE, SocialPlatform.INSTAGRAM),
    val visibility: String = "public",
    val scheduledAtEpochMs: Long = defaultFutureEpochMs(),
    val optimalSlotLabel: String = "Today 7:30 PM • Prime Creator Window",
    val aiSlots: List<OptimalTimeSlot> = emptyList(),
    val isGeneratingAi: Boolean = false,
    val isScheduling: Boolean = false,
    val connectingPlatform: SocialPlatform? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

private fun defaultFutureEpochMs(): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.HOUR_OF_DAY, 3)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    return cal.timeInMillis
}

class SocialSchedulerViewModel(
    private val appContext: Context,
    private val repository: StudioRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    private val platformClient = SocialPlatformClient(appContext)
    private val workManager = WorkManager.getInstance(appContext)

    val socialAccountsState: StateFlow<DataState<List<SocialAccount>>> =
        repository.observeSocialAccounts(currentUserId)
            .map<List<SocialAccount>, DataState<List<SocialAccount>>> { DataState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Social accounts observation failed", root)
                emit(DataState.Error(root.localizedMessage ?: "Failed to load connected social accounts."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    val scheduledPostsState: StateFlow<DataState<List<ScheduledPost>>> =
        repository.observeScheduledPosts(currentUserId)
            .map<List<ScheduledPost>, DataState<List<ScheduledPost>>> { DataState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Scheduled posts observation failed", root)
                emit(DataState.Error(root.localizedMessage ?: "Failed to load scheduled posts."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    private val _composerState = MutableStateFlow(SocialComposerUiState())
    val composerState: StateFlow<SocialComposerUiState> = _composerState.asStateFlow()

    fun isPlatformOAuthConfigured(platform: SocialPlatform): Boolean =
        platformClient.isPlatformConfigured(platform)

    fun redirectUriFor(platform: SocialPlatform): String =
        platformClient.redirectUriFor(platform)

    fun connectSocialAccount(platform: SocialPlatform) {
        _composerState.update { it.copy(connectingPlatform = platform, errorMessage = null, statusMessage = null) }
        val launchRes = platformClient.launchOAuthConnect(platform)
        if (launchRes.isFailure) {
            _composerState.update {
                it.copy(
                    connectingPlatform = null,
                    errorMessage = launchRes.exceptionOrNull()?.localizedMessage
                        ?: "Could not start ${platform.displayName} authorization."
                )
            }
        }
    }

    fun handleOAuthCallback(uri: Uri) {
        viewModelScope.launch {
            val result = platformClient.handleOAuthRedirect(currentUserId, uri)
            if (result.isSuccess) {
                val account = result.getOrThrow()
                val saveRes = repository.upsertSocialAccount(account)
                _composerState.update {
                    it.copy(
                        connectingPlatform = null,
                        statusMessage = if (saveRes.isSuccess) {
                            "Connected ${account.platform.replaceFirstChar { c -> c.uppercase() }} (${account.handle})"
                        } else null,
                        errorMessage = saveRes.exceptionOrNull()?.localizedMessage
                    )
                }
            } else {
                _composerState.update {
                    it.copy(
                        connectingPlatform = null,
                        errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Social login failed."
                    )
                }
            }
        }
    }

    fun disconnectSocialAccount(platform: SocialPlatform) {
        viewModelScope.launch {
            platformClient.disconnectPlatform(currentUserId, platform)
            val res = repository.disconnectSocialAccount(platform.wire)
            _composerState.update {
                it.copy(
                    statusMessage = if (res.isSuccess) "Disconnected ${platform.displayName}." else null,
                    errorMessage = res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun prepareVideoFromProject(project: StudioProject) {
        _composerState.update {
            it.copy(
                selectedProjectId = project.id,
                selectedMediaPath = project.localMediaPath,
                selectedThumbnailPath = project.thumbnailPath,
                sourcePromptContext = project.prompt,
                videoTitle = project.title.ifBlank { "AI Studio Video" }.take(100),
                errorMessage = null,
                statusMessage = "Loaded \"${project.title}\" for social scheduling."
            )
        }
    }

    fun prepareVideoFromFile(file: File, title: String, promptContext: String, projectId: String = "") {
        _composerState.update {
            it.copy(
                selectedProjectId = projectId,
                selectedMediaPath = file.absolutePath,
                selectedThumbnailPath = "",
                sourcePromptContext = promptContext,
                videoTitle = title.ifBlank { "AI Studio Video" }.take(100),
                errorMessage = null,
                statusMessage = "Video ready in Social Scheduler."
            )
        }
    }

    fun importVideoFromPicker(uri: Uri) {
        viewModelScope.launch {
            try {
                val destFile = withContext(Dispatchers.IO) {
                    val dir = File(appContext.filesDir, "studio_media").apply { mkdirs() }
                    val outFile = File(dir, "sched_clip_${System.currentTimeMillis()}.mp4")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Could not read selected video.")
                    outFile
                }
                _composerState.update {
                    it.copy(
                        selectedProjectId = "",
                        selectedMediaPath = destFile.absolutePath,
                        selectedThumbnailPath = "",
                        videoTitle = it.videoTitle.ifBlank { "Studio Upload" },
                        errorMessage = null,
                        statusMessage = "Video imported (${(destFile.length() / 1024L).coerceAtLeast(1L)} KB) for scheduling."
                    )
                }
            } catch (e: Exception) {
                _composerState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to import video.") }
            }
        }
    }

    fun togglePlatform(platform: SocialPlatform) {
        _composerState.update { state ->
            val next = state.selectedPlatforms.toMutableSet()
            if (platform in next && next.size > 1) {
                next.remove(platform)
            } else {
                next.add(platform)
            }
            state.copy(selectedPlatforms = next, errorMessage = null)
        }
    }

    fun updateVideoTitle(value: String) = _composerState.update { it.copy(videoTitle = value.take(120), errorMessage = null) }
    fun updateCaption(value: String) = _composerState.update { it.copy(caption = value.take(2200), errorMessage = null) }
    fun updateHashtags(value: String) = _composerState.update { it.copy(hashtags = value.take(500)) }
    fun updateVisibility(vis: String) = _composerState.update { it.copy(visibility = vis) }
    fun clearMessages() = _composerState.update { it.copy(statusMessage = null, errorMessage = null) }

    fun updateCustomScheduleTime(epochMs: Long) {
        val safeEpoch = epochMs.coerceAtLeast(System.currentTimeMillis() + 60_000L)
        val fmt = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault())
        _composerState.update {
            it.copy(
                scheduledAtEpochMs = safeEpoch,
                optimalSlotLabel = "Custom: ${fmt.format(Date(safeEpoch))}",
                errorMessage = null
            )
        }
    }

    fun applyOptimalSlot(slot: OptimalTimeSlot) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.HOUR_OF_DAY, slot.offsetHoursFromNow.coerceIn(1, 72))
        cal.set(Calendar.HOUR_OF_DAY, slot.targetHour24.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, slot.targetMinute.coerceIn(0, 59))
        cal.set(Calendar.SECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis() + 60_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _composerState.update {
            it.copy(
                scheduledAtEpochMs = cal.timeInMillis,
                optimalSlotLabel = "${slot.label} (${slot.engagementScore}% match)",
                statusMessage = "Applied optimal time: ${slot.label}"
            )
        }
    }

    fun generateAiCaptionsAndOptimalTimes(language: StudioLanguage) {
        val state = _composerState.value
        if (state.videoTitle.isBlank() && state.sourcePromptContext.isBlank() && state.caption.isBlank()) {
            _composerState.update {
                it.copy(errorMessage = "Select a video or enter a title/topic so Gemini can craft captions and optimal times.")
            }
            return
        }
        viewModelScope.launch {
            _composerState.update { it.copy(isGeneratingAi = true, errorMessage = null, statusMessage = null) }
            try {
                val plan = aiService.generateSocialScheduleSuggestion(
                    videoTitle = state.videoTitle,
                    topicOrPrompt = state.sourcePromptContext.ifBlank { state.caption },
                    platforms = state.selectedPlatforms.toList(),
                    language = language,
                    timezoneId = TimeZone.getDefault().id
                )
                val topSlot = plan.recommendedSlots.firstOrNull()
                _composerState.update {
                    it.copy(
                        isGeneratingAi = false,
                        videoTitle = plan.videoTitle.ifBlank { it.videoTitle },
                        caption = plan.caption,
                        hashtags = plan.hashtags,
                        aiSlots = plan.recommendedSlots,
                        statusMessage = "AI captions, hashtags & optimal posting windows generated!"
                    )
                }
                if (topSlot != null) {
                    applyOptimalSlot(topSlot)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI caption/time suggestion failed", e)
                _composerState.update {
                    it.copy(
                        isGeneratingAi = false,
                        errorMessage = e.localizedMessage ?: "Could not generate AI social suggestions."
                    )
                }
            }
        }
    }

    fun schedulePost(publishNow: Boolean) {
        val state = _composerState.value
        if (state.selectedMediaPath.isBlank() || !File(state.selectedMediaPath).exists()) {
            _composerState.update {
                it.copy(errorMessage = "Select a finalized AI Studio video (or import an MP4) before scheduling.")
            }
            return
        }
        if (state.selectedPlatforms.isEmpty()) {
            _composerState.update { it.copy(errorMessage = "Choose at least one destination platform.") }
            return
        }

        val connectedMap = (socialAccountsState.value as? DataState.Success)?.data
            ?.associateBy { it.platform }.orEmpty()
        val missingPlatforms = state.selectedPlatforms.filter { p -> connectedMap[p.wire]?.connected != true }
        if (missingPlatforms.isNotEmpty()) {
            val names = missingPlatforms.joinToString(", ") { it.displayName }
            _composerState.update {
                it.copy(errorMessage = "Connect your $names account(s) first before auto-publishing.")
            }
            return
        }

        val postId = UUID.randomUUID().toString().replace("-", "").take(24)
        val now = System.currentTimeMillis()
        val targetEpoch = if (publishNow) now else state.scheduledAtEpochMs.coerceAtLeast(now + 60_000L)
        val delayMs = (targetEpoch - now).coerceAtLeast(0L)

        viewModelScope.launch {
            _composerState.update { it.copy(isScheduling = true, errorMessage = null, statusMessage = null) }
            try {
                val inputData = Data.Builder()
                    .putString(SocialPublishWorker.KEY_POST_ID, postId)
                    .putString(SocialPublishWorker.KEY_USER_ID, currentUserId)
                    .build()

                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val request = OneTimeWorkRequestBuilder<SocialPublishWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setInputData(inputData)
                    .addTag("ai_studio_social_publish")
                    .build()

                val post = ScheduledPost(
                    id = postId,
                    userId = currentUserId,
                    projectId = state.selectedProjectId,
                    videoTitle = state.videoTitle.ifBlank { "AI Studio Video" },
                    caption = state.caption,
                    hashtags = state.hashtags,
                    localMediaPath = state.selectedMediaPath,
                    thumbnailPath = state.selectedThumbnailPath,
                    platforms = state.selectedPlatforms.map { it.wire },
                    visibility = state.visibility,
                    scheduledAtEpochMs = targetEpoch,
                    timezoneId = TimeZone.getDefault().id,
                    optimalTimeSlotLabel = if (publishNow) "Immediate Auto-Publish" else state.optimalSlotLabel,
                    status = if (publishNow) "publishing" else "scheduled",
                    publishResultsJson = "{}",
                    workRequestId = request.id.toString()
                )

                repository.createScheduledPost(post).getOrThrow()
                workManager.enqueueUniqueWork(
                    uniqueWorkNameFor(postId),
                    ExistingWorkPolicy.REPLACE,
                    request
                )

                val fmt = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
                _composerState.update {
                    it.copy(
                        isScheduling = false,
                        statusMessage = if (publishNow) {
                            "Publishing now via WorkManager background uploader..."
                        } else {
                            "Scheduled for ${fmt.format(Date(targetEpoch))}!"
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule post", e)
                _composerState.update {
                    it.copy(
                        isScheduling = false,
                        errorMessage = e.localizedMessage ?: "Failed to schedule post."
                    )
                }
            }
        }
    }

    fun cancelScheduledPost(post: ScheduledPost) {
        viewModelScope.launch {
            workManager.cancelUniqueWork(uniqueWorkNameFor(post.id))
            repository.updateScheduledPost(post.id, mapOf("status" to "cancelled"))
        }
    }

    fun deleteScheduledPost(post: ScheduledPost) {
        viewModelScope.launch {
            workManager.cancelUniqueWork(uniqueWorkNameFor(post.id))
            repository.deleteScheduledPost(post.id)
        }
    }

    private fun uniqueWorkNameFor(postId: String): String = "publish_post_$postId"
}
