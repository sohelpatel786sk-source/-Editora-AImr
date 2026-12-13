package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAiService
import com.example.data.firebase.StudioRepository
import com.example.data.media.StudioMediaEngine
import com.example.data.model.AspectRatioOption
import com.example.data.model.AutoEditPlan
import com.example.data.model.CaptionSegment
import com.example.data.model.CreditCosts
import com.example.data.model.DownloadRecord
import com.example.data.model.MusicMoodOption
import com.example.data.model.StickerOverlayItem
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioProject
import com.example.data.model.TextOverlayItem
import com.example.data.model.TimelineClip
import com.example.data.model.TransitionPreset
import com.example.data.model.UserProfile
import com.example.data.model.VideoEditorState
import com.example.data.model.VideoFilterPreset
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualStyleOption
import com.example.data.model.VoiceStyleOption
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "StudioViewModel"
private val Context.studioPrefsDataStore by preferencesDataStore(name = "studio_settings")
private val KEY_LANGUAGE = stringPreferencesKey("preferred_language")

sealed interface DataState<out T> {
    data object Loading : DataState<Nothing>
    data class Success<T>(val data: T) : DataState<T>
    data class Error(val message: String) : DataState<Nothing>
}

data class TextToImageUiState(
    val prompt: String = "",
    val style: VisualStyleOption = VisualStyleOption.CINEMATIC,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_1_1,
    val resolution: String = "1K",
    val editInstruction: String = "",
    val isGenerating: Boolean = false,
    val generatedBitmap: Bitmap? = null,
    val savedFilePath: String = "",
    val savedProjectId: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class ScenePreview(
    val sceneNumber: Int,
    val durationSeconds: Int,
    val visualPrompt: String,
    val cameraMotion: String,
    val narrationLine: String,
    val soundEffectCue: String,
    val imageFile: File?
)

data class TextToVideoUiState(
    val prompt: String = "",
    val characterSheet: String = "",
    val style: VisualStyleOption = VisualStyleOption.CINEMATIC,
    val durationSeconds: Int = 10,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_9_16,
    val quality: String = "1080p",
    val includeVoiceover: Boolean = true,
    val voiceStyle: VoiceStyleOption = VoiceStyleOption.NARRATOR,
    val musicMood: MusicMoodOption = MusicMoodOption.CINEMATIC_PULSE,
    val isGenerating: Boolean = false,
    val progressPercent: Int = 0,
    val progressLabel: String = "",
    val storyboard: VideoStoryboard? = null,
    val scenes: List<ScenePreview> = emptyList(),
    val renderedVideoFile: File? = null,
    val savedProjectId: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class VideoEditorUiState(
    val projectId: String = "",
    val title: String = "Studio Timeline",
    val editorState: VideoEditorState = VideoEditorState(),
    val selectedClipIndex: Int = 0,
    val playheadMs: Long = 0L,
    val isGeneratingVoice: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Int = 0,
    val exportedFile: File? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class AutoEditorUiState(
    val sourceUri: Uri? = null,
    val sourceDurationMs: Long = 0L,
    val thumbnailBitmap: Bitmap? = null,
    val instruction: String = "",
    val isProcessing: Boolean = false,
    val progressLabel: String = "",
    val progressPercent: Int = 0,
    val plan: AutoEditPlan? = null,
    val resultEditorState: VideoEditorState? = null,
    val renderedPreviewFile: File? = null,
    val savedProjectId: String = "",
    val errorMessage: String? = null
)

class StudioViewModel(
    private val appContext: Context,
    private val repository: StudioRepository,
    private val aiService: GeminiAiService,
    private val mediaEngine: StudioMediaEngine,
    private val currentUserId: String
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    val userProfileState: StateFlow<DataState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, DataState<UserProfile?>> { DataState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Profile observation failed", root)
            emit(DataState.Error(root.localizedMessage ?: "Failed to load user profile."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataState.Loading
        )

    val projectsState: StateFlow<DataState<List<StudioProject>>> = repository.observeProjects(currentUserId)
        .map<List<StudioProject>, DataState<List<StudioProject>>> { DataState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Projects observation failed", root)
            emit(DataState.Error(root.localizedMessage ?: "Failed to load projects."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataState.Loading
        )

    val downloadsState: StateFlow<DataState<List<DownloadRecord>>> = repository.observeDownloads(currentUserId)
        .map<List<DownloadRecord>, DataState<List<DownloadRecord>>> { DataState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Downloads observation failed", root)
            emit(DataState.Error(root.localizedMessage ?: "Failed to load download history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataState.Loading
        )

    val selectedLanguage: StateFlow<StudioLanguage> = appContext.studioPrefsDataStore.data
        .map { prefs -> StudioLanguage.fromCode(prefs[KEY_LANGUAGE] ?: "en") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StudioLanguage.ENGLISH
        )

    private val _imageState = MutableStateFlow(TextToImageUiState())
    val imageState: StateFlow<TextToImageUiState> = _imageState.asStateFlow()

    private val _videoState = MutableStateFlow(TextToVideoUiState())
    val videoState: StateFlow<TextToVideoUiState> = _videoState.asStateFlow()

    private val _editorState = MutableStateFlow(VideoEditorUiState())
    val editorState: StateFlow<VideoEditorUiState> = _editorState.asStateFlow()

    private val _autoEditorState = MutableStateFlow(AutoEditorUiState())
    val autoEditorState: StateFlow<AutoEditorUiState> = _autoEditorState.asStateFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                repository.ensureUserProfile(user)
            }
        }
    }

    private fun currentProfileOrNull(): UserProfile? =
        (userProfileState.value as? DataState.Success)?.data

    private fun checkCreditsAndSpend(cost: Int): Boolean {
        val profile = currentProfileOrNull()
        val remaining = profile?.creditsRemaining ?: CreditCosts.FREE_TIER_CREDITS.toLong()
        return remaining >= cost
    }

    private suspend fun deductCreditsAfterSuccess(cost: Int) {
        val profile = currentProfileOrNull() ?: return
        repository.deductCredits(cost, profile.creditsRemaining, profile.totalGenerations)
    }

    // --- TEXT TO IMAGE ---

    fun updateImagePrompt(value: String) = _imageState.update { it.copy(prompt = value, errorMessage = null) }
    fun updateImageStyle(style: VisualStyleOption) = _imageState.update { it.copy(style = style) }
    fun updateImageAspect(ratio: AspectRatioOption) = _imageState.update { it.copy(aspectRatio = ratio) }
    fun updateImageResolution(res: String) = _imageState.update { it.copy(resolution = res) }
    fun updateImageEditInstruction(value: String) = _imageState.update { it.copy(editInstruction = value, errorMessage = null) }
    fun clearImageMessages() = _imageState.update { it.copy(statusMessage = null, errorMessage = null) }

    fun generateImage() {
        val state = _imageState.value
        if (state.prompt.isBlank()) {
            _imageState.update { it.copy(errorMessage = "Please describe the image you want to create.") }
            return
        }
        val cost = CreditCosts.forImage(state.resolution)
        if (!checkCreditsAndSpend(cost)) {
            _imageState.update { it.copy(errorMessage = "Not enough credits ($cost required). View Plans in Settings.") }
            return
        }

        viewModelScope.launch {
            _imageState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            try {
                val bitmap = aiService.generateImage(
                    prompt = state.prompt,
                    style = state.style,
                    aspectRatio = state.aspectRatio,
                    resolution = state.resolution
                )
                val file = mediaEngine.saveBitmapToFile(bitmap, "ai_img")
                val project = StudioProject(
                    title = state.prompt.take(40).ifBlank { "AI Artwork" },
                    projectType = "text_to_image",
                    prompt = state.prompt,
                    style = state.style.label,
                    aspectRatio = state.aspectRatio.wire,
                    durationSeconds = 0L,
                    resolution = state.resolution,
                    status = "ready",
                    localMediaPath = file.absolutePath,
                    thumbnailPath = file.absolutePath,
                    editorStateJson = "{}",
                    creditsUsed = cost.toLong()
                )
                val projectId = repository.createProject(project).getOrDefault("")
                deductCreditsAfterSuccess(cost)
                _imageState.update {
                    it.copy(
                        isGenerating = false,
                        generatedBitmap = bitmap,
                        savedFilePath = file.absolutePath,
                        savedProjectId = projectId,
                        statusMessage = "Image generated and saved to My Projects."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _imageState.update { it.copy(isGenerating = false, errorMessage = "Image generation timed out. Please try again.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation error", e)
                _imageState.update { it.copy(isGenerating = false, errorMessage = e.localizedMessage ?: "Image generation failed.") }
            }
        }
    }

    fun editGeneratedImage() {
        val state = _imageState.value
        val source = state.generatedBitmap
        if (source == null) {
            _imageState.update { it.copy(errorMessage = "Generate an image first before editing.") }
            return
        }
        if (state.editInstruction.isBlank()) {
            _imageState.update { it.copy(errorMessage = "Describe what you want to change in the image.") }
            return
        }
        val cost = CreditCosts.IMAGE_1K
        if (!checkCreditsAndSpend(cost)) {
            _imageState.update { it.copy(errorMessage = "Not enough credits ($cost required).") }
            return
        }

        viewModelScope.launch {
            _imageState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            try {
                val edited = aiService.editImage(source, state.editInstruction)
                val file = mediaEngine.saveBitmapToFile(edited, "ai_img_edit")
                if (state.savedProjectId.isNotBlank()) {
                    repository.updateProject(
                        state.savedProjectId,
                        mapOf(
                            "localMediaPath" to file.absolutePath,
                            "thumbnailPath" to file.absolutePath,
                            "prompt" to "${state.prompt} | Edit: ${state.editInstruction}".take(2000)
                        )
                    )
                }
                deductCreditsAfterSuccess(cost)
                _imageState.update {
                    it.copy(
                        isGenerating = false,
                        generatedBitmap = edited,
                        savedFilePath = file.absolutePath,
                        editInstruction = "",
                        statusMessage = "Image edited and updated in gallery."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image edit error", e)
                _imageState.update { it.copy(isGenerating = false, errorMessage = e.localizedMessage ?: "Image edit failed.") }
            }
        }
    }

    fun exportGeneratedImageToDevice() {
        val state = _imageState.value
        val bitmap = state.generatedBitmap ?: return
        viewModelScope.launch {
            try {
                val uri = mediaEngine.saveImageToGallery(bitmap, state.prompt.take(30).ifBlank { "AI_Image" })
                val fileSize = File(state.savedFilePath).takeIf { it.exists() }?.length() ?: 0L
                repository.recordDownload(
                    DownloadRecord(
                        projectId = state.savedProjectId,
                        title = state.prompt.take(40).ifBlank { "AI Artwork" },
                        mediaType = "image",
                        format = "PNG",
                        resolution = state.resolution,
                        filePath = uri.toString(),
                        fileSizeBytes = fileSize,
                        watermarked = false
                    )
                )
                _imageState.update { it.copy(statusMessage = "Saved PNG to Pictures/AI Studio!") }
            } catch (e: Exception) {
                _imageState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save image to gallery.") }
            }
        }
    }

    fun shareGeneratedImage() {
        val path = _imageState.value.savedFilePath
        if (path.isBlank()) return
        val file = File(path)
        if (file.exists()) {
            mediaEngine.shareFile(file, "image/png", "Share AI Studio Artwork")
        }
    }

    // --- TEXT TO VIDEO ---

    fun updateVideoPrompt(value: String) = _videoState.update { it.copy(prompt = value, errorMessage = null) }
    fun updateVideoCharacter(value: String) = _videoState.update { it.copy(characterSheet = value) }
    fun updateVideoStyle(style: VisualStyleOption) = _videoState.update { it.copy(style = style) }
    fun updateVideoDuration(sec: Int) = _videoState.update { it.copy(durationSeconds = sec) }
    fun updateVideoAspect(ratio: AspectRatioOption) = _videoState.update { it.copy(aspectRatio = ratio) }
    fun updateVideoQuality(quality: String) = _videoState.update { it.copy(quality = quality) }
    fun updateVideoVoiceoverEnabled(enabled: Boolean) = _videoState.update { it.copy(includeVoiceover = enabled) }
    fun updateVideoVoiceStyle(style: VoiceStyleOption) = _videoState.update { it.copy(voiceStyle = style) }
    fun updateVideoMusicMood(mood: MusicMoodOption) = _videoState.update { it.copy(musicMood = mood) }
    fun clearVideoMessages() = _videoState.update { it.copy(statusMessage = null, errorMessage = null) }

    fun generateTextToVideo() {
        val state = _videoState.value
        if (state.prompt.isBlank()) {
            _videoState.update { it.copy(errorMessage = "Please enter a prompt to generate your video.") }
            return
        }
        val cost = CreditCosts.forVideo(state.durationSeconds, state.quality)
        if (!checkCreditsAndSpend(cost)) {
            _videoState.update { it.copy(errorMessage = "Not enough credits ($cost required). View Plans in Settings.") }
            return
        }

        viewModelScope.launch {
            _videoState.update {
                it.copy(
                    isGenerating = true,
                    progressPercent = 5,
                    progressLabel = "Planning scene-by-scene storyboard with Gemini...",
                    errorMessage = null,
                    statusMessage = null
                )
            }
            try {
                val lang = selectedLanguage.value
                val storyboard = aiService.generateVideoStoryboard(
                    prompt = state.prompt,
                    style = state.style,
                    durationSeconds = state.durationSeconds,
                    aspectRatio = state.aspectRatio,
                    characterSheet = state.characterSheet,
                    language = lang
                )
                _videoState.update {
                    it.copy(
                        storyboard = storyboard,
                        progressPercent = 20,
                        progressLabel = "Synthesizing ${storyboard.scenes.size} consistent scene keyframes..."
                    )
                }

                val scenePreviews = mutableListOf<ScenePreview>()
                val sceneMediaPairs = mutableListOf<Pair<File, com.example.data.model.StoryboardScene>>()

                storyboard.scenes.forEachIndexed { idx, scene ->
                    val pct = 20 + ((idx + 1) * 45 / storyboard.scenes.size.coerceAtLeast(1))
                    _videoState.update {
                        it.copy(
                            progressPercent = pct,
                            progressLabel = "Rendering scene ${idx + 1} of ${storyboard.scenes.size}..."
                        )
                    }
                    val charPrefix = if (state.characterSheet.isNotBlank()) {
                        "Character consistency lock (${state.characterSheet}): "
                    } else ""
                    val bmp = aiService.generateImage(
                        prompt = "$charPrefix${scene.visualPrompt}",
                        style = state.style,
                        aspectRatio = state.aspectRatio,
                        resolution = "1K"
                    )
                    val file = mediaEngine.saveBitmapToFile(bmp, "scene_${idx + 1}")
                    scenePreviews.add(
                        ScenePreview(
                            sceneNumber = scene.sceneNumber,
                            durationSeconds = scene.durationSeconds,
                            visualPrompt = scene.visualPrompt,
                            cameraMotion = scene.cameraMotion,
                            narrationLine = scene.narrationLine,
                            soundEffectCue = scene.soundEffectCue,
                            imageFile = file
                        )
                    )
                    sceneMediaPairs.add(file to scene)
                }

                _videoState.update {
                    it.copy(
                        scenes = scenePreviews,
                        progressPercent = 70,
                        progressLabel = "Generating voiceover & ambient soundtrack..."
                    )
                }

                var audioFile: File? = null
                val fullNarration = storyboard.scenes.joinToString(" ") { it.narrationLine }.trim()
                if (state.includeVoiceover && fullNarration.isNotBlank()) {
                    audioFile = try {
                        mediaEngine.synthesizeVoiceoverWav(fullNarration, lang, state.voiceStyle)
                    } catch (e: Exception) {
                        Log.w(TAG, "TTS fallback to ambient music", e)
                        null
                    }
                }
                if (audioFile == null && state.musicMood != MusicMoodOption.NONE) {
                    audioFile = mediaEngine.generateAmbientMusicWav(state.musicMood, state.durationSeconds)
                }

                val isWatermarked = currentProfileOrNull()?.isPro != true
                _videoState.update {
                    it.copy(
                        progressPercent = 78,
                        progressLabel = "Encoding ${state.quality} MP4 with Media3 Transformer..."
                    )
                }
                val mp4File = mediaEngine.compileStoryboardToMp4(
                    sceneImages = sceneMediaPairs,
                    audioFile = audioFile,
                    aspectRatio = state.aspectRatio,
                    resolution = state.quality,
                    watermarked = isWatermarked,
                    onProgress = { encodePct ->
                        val total = 78 + (encodePct * 22 / 100)
                        _videoState.update { st -> st.copy(progressPercent = total.coerceIn(78, 99)) }
                    }
                )

                val thumbPath = scenePreviews.firstOrNull()?.imageFile?.absolutePath.orEmpty()
                val clips = scenePreviews.map { sc ->
                    val durMs = sc.durationSeconds * 1000L
                    TimelineClip(
                        uriString = Uri.fromFile(sc.imageFile!!).toString(),
                        label = "Scene ${sc.sceneNumber}",
                        isImage = true,
                        originalDurationMs = durMs,
                        trimStartMs = 0L,
                        trimEndMs = durMs
                    )
                }
                var cursorMs = 0L
                val captions = scenePreviews.mapNotNull { sc ->
                    val durMs = sc.durationSeconds * 1000L
                    val line = sc.narrationLine.trim()
                    val seg = if (line.isNotBlank()) CaptionSegment(text = line, startMs = cursorMs, endMs = cursorMs + durMs) else null
                    cursorMs += durMs
                    seg
                }
                val initialEditorState = VideoEditorState(
                    clips = clips,
                    captions = captions,
                    aspectRatio = state.aspectRatio.wire,
                    filterPreset = if (state.style == VisualStyleOption.CINEMATIC) VideoFilterPreset.CINEMATIC.name else VideoFilterPreset.ORIGINAL.name,
                    musicMood = state.musicMood.name,
                    voiceoverScript = fullNarration,
                    voiceoverLanguageCode = lang.code,
                    voiceStyle = state.voiceStyle.name
                )

                val project = StudioProject(
                    title = storyboard.title.take(100),
                    projectType = "text_to_video",
                    prompt = state.prompt,
                    style = state.style.label,
                    aspectRatio = state.aspectRatio.wire,
                    durationSeconds = state.durationSeconds.toLong(),
                    resolution = state.quality,
                    status = "ready",
                    localMediaPath = mp4File.absolutePath,
                    thumbnailPath = thumbPath,
                    editorStateJson = json.encodeToString(initialEditorState),
                    creditsUsed = cost.toLong()
                )
                val projectId = repository.createProject(project).getOrDefault("")
                deductCreditsAfterSuccess(cost)

                _videoState.update {
                    it.copy(
                        isGenerating = false,
                        progressPercent = 100,
                        progressLabel = "Video ready!",
                        renderedVideoFile = mp4File,
                        savedProjectId = projectId,
                        statusMessage = "AI Video compiled and saved to My Projects."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _videoState.update { it.copy(isGenerating = false, errorMessage = "Generation timed out. Please retry.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text to video failed", e)
                _videoState.update { it.copy(isGenerating = false, errorMessage = e.localizedMessage ?: "Video generation failed.") }
            }
        }
    }

    fun regenerateSingleScene(sceneNumber: Int) {
        val state = _videoState.value
        val target = state.scenes.firstOrNull { it.sceneNumber == sceneNumber } ?: return
        val cost = CreditCosts.IMAGE_1K
        if (!checkCreditsAndSpend(cost)) {
            _videoState.update { it.copy(errorMessage = "Need $cost credit to regenerate a scene.") }
            return
        }
        viewModelScope.launch {
            _videoState.update { it.copy(isGenerating = true, progressLabel = "Regenerating Scene $sceneNumber...", errorMessage = null) }
            try {
                val bmp = aiService.generateImage(target.visualPrompt, state.style, state.aspectRatio, "1K")
                val file = mediaEngine.saveBitmapToFile(bmp, "scene_${sceneNumber}_regen")
                val updatedScenes = state.scenes.map { sc ->
                    if (sc.sceneNumber == sceneNumber) sc.copy(imageFile = file) else sc
                }
                val pairs = updatedScenes.mapNotNull { sc ->
                    val img = sc.imageFile ?: return@mapNotNull null
                    img to com.example.data.model.StoryboardScene(
                        sceneNumber = sc.sceneNumber,
                        durationSeconds = sc.durationSeconds,
                        visualPrompt = sc.visualPrompt,
                        cameraMotion = sc.cameraMotion,
                        narrationLine = sc.narrationLine,
                        soundEffectCue = sc.soundEffectCue
                    )
                }
                val mp4 = mediaEngine.compileStoryboardToMp4(
                    sceneImages = pairs,
                    audioFile = null,
                    aspectRatio = state.aspectRatio,
                    resolution = state.quality,
                    watermarked = currentProfileOrNull()?.isPro != true,
                    onProgress = { pct -> _videoState.update { it.copy(progressPercent = pct) } }
                )
                deductCreditsAfterSuccess(cost)
                _videoState.update {
                    it.copy(
                        isGenerating = false,
                        scenes = updatedScenes,
                        renderedVideoFile = mp4,
                        statusMessage = "Scene $sceneNumber regenerated!"
                    )
                }
            } catch (e: Exception) {
                _videoState.update { it.copy(isGenerating = false, errorMessage = e.localizedMessage ?: "Scene regeneration failed.") }
            }
        }
    }

    fun exportGeneratedVideoToDevice() {
        val state = _videoState.value
        val file = state.renderedVideoFile ?: return
        viewModelScope.launch {
            try {
                val uri = mediaEngine.saveVideoFileToGallery(file, state.storyboard?.title ?: "AI_Video")
                repository.recordDownload(
                    DownloadRecord(
                        projectId = state.savedProjectId,
                        title = state.storyboard?.title ?: state.prompt.take(40).ifBlank { "AI Video" },
                        mediaType = "video",
                        format = "MP4",
                        resolution = state.quality,
                        filePath = uri.toString(),
                        fileSizeBytes = file.length(),
                        watermarked = currentProfileOrNull()?.isPro != true
                    )
                )
                _videoState.update { it.copy(statusMessage = "Exported MP4 to Movies/AI Studio!") }
            } catch (e: Exception) {
                _videoState.update { it.copy(errorMessage = e.localizedMessage ?: "Export failed.") }
            }
        }
    }

    fun shareGeneratedVideo() {
        val file = _videoState.value.renderedVideoFile ?: return
        if (file.exists()) {
            mediaEngine.shareFile(file, "video/mp4", "Share AI Video")
        }
    }

    // --- AI VIDEO EDITOR ---

    fun addMediaClipToEditor(uri: Uri, isImage: Boolean) {
        viewModelScope.launch {
            try {
                val durationMs = if (isImage) 4000L else mediaEngine.extractVideoInfoAndFrames(uri).first.coerceAtLeast(1000L)
                val newClip = TimelineClip(
                    uriString = uri.toString(),
                    label = if (isImage) "Photo ${_editorState.value.editorState.clips.size + 1}" else "Clip ${_editorState.value.editorState.clips.size + 1}",
                    isImage = isImage,
                    originalDurationMs = durationMs,
                    trimStartMs = 0L,
                    trimEndMs = durationMs
                )
                _editorState.update { state ->
                    val updated = state.editorState.copy(clips = state.editorState.clips + newClip)
                    state.copy(
                        editorState = updated,
                        selectedClipIndex = updated.clips.lastIndex,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _editorState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to load media clip.") }
            }
        }
    }

    fun selectClip(index: Int) = _editorState.update { it.copy(selectedClipIndex = index) }

    fun updateClipTrim(index: Int, startMs: Long, endMs: Long) {
        _editorState.update { state ->
            val clips = state.editorState.clips.mapIndexed { i, c ->
                if (i == index) c.copy(trimStartMs = startMs.coerceAtLeast(0L), trimEndMs = endMs.coerceAtLeast(startMs + 500L)) else c
            }
            state.copy(editorState = state.editorState.copy(clips = clips))
        }
    }

    fun updateClipSpeed(index: Int, speed: Float) {
        _editorState.update { state ->
            val clips = state.editorState.clips.mapIndexed { i, c ->
                if (i == index) c.copy(speed = speed.coerceIn(0.25f, 4.0f)) else c
            }
            state.copy(editorState = state.editorState.copy(clips = clips))
        }
    }

    fun splitSelectedClipAtMidpoint() {
        _editorState.update { state ->
            val idx = state.selectedClipIndex
            val target = state.editorState.clips.getOrNull(idx) ?: return@update state
            val span = target.trimEndMs - target.trimStartMs
            if (span < 1200L) return@update state.copy(errorMessage = "Clip is too short to split.")
            val mid = target.trimStartMs + span / 2L
            val partA = target.copy(label = "${target.label} (A)", trimEndMs = mid)
            val partB = target.copy(id = java.util.UUID.randomUUID().toString(), label = "${target.label} (B)", trimStartMs = mid)
            val updated = state.editorState.clips.toMutableList().apply {
                removeAt(idx)
                add(idx, partB)
                add(idx, partA)
            }
            state.copy(
                editorState = state.editorState.copy(clips = updated),
                statusMessage = "Clip split into two segments.",
                errorMessage = null
            )
        }
    }

    fun removeClip(index: Int) {
        _editorState.update { state ->
            val updated = state.editorState.clips.filterIndexed { i, _ -> i != index }
            state.copy(
                editorState = state.editorState.copy(clips = updated),
                selectedClipIndex = (index - 1).coerceAtLeast(0)
            )
        }
    }

    fun updateFilterPreset(preset: VideoFilterPreset) {
        _editorState.update {
            it.copy(
                editorState = it.editorState.copy(
                    filterPreset = preset.name,
                    brightnessOffset = 0f,
                    contrastOffset = 0f,
                    saturationScale = 1f
                )
            )
        }
    }

    fun updateColorCorrection(brightness: Float, contrast: Float, saturation: Float) {
        _editorState.update {
            it.copy(
                editorState = it.editorState.copy(
                    brightnessOffset = brightness,
                    contrastOffset = contrast,
                    saturationScale = saturation
                )
            )
        }
    }

    fun updateTransition(transition: TransitionPreset) {
        _editorState.update { it.copy(editorState = it.editorState.copy(transitionPreset = transition.name)) }
    }

    fun rotateVideo90() {
        _editorState.update {
            val next = (it.editorState.rotationDegrees + 90) % 360
            it.copy(editorState = it.editorState.copy(rotationDegrees = next))
        }
    }

    fun updateEditorAspect(aspect: AspectRatioOption) {
        _editorState.update { it.copy(editorState = it.editorState.copy(aspectRatio = aspect.wire)) }
    }

    fun toggleBackgroundRemoval(enabled: Boolean, backdrop: String) {
        _editorState.update {
            it.copy(
                editorState = it.editorState.copy(
                    backgroundRemovalEnabled = enabled,
                    backgroundBackdropName = backdrop
                )
            )
        }
    }

    fun addTextOverlay(text: String, colorHex: Long, animation: String) {
        if (text.isBlank()) return
        _editorState.update {
            val overlay = TextOverlayItem(text = text.trim(), colorHex = colorHex, animation = animation)
            it.copy(editorState = it.editorState.copy(textOverlays = it.editorState.textOverlays + overlay))
        }
    }

    fun removeTextOverlay(id: String) {
        _editorState.update {
            it.copy(editorState = it.editorState.copy(textOverlays = it.editorState.textOverlays.filterNot { o -> o.id == id }))
        }
    }

    fun addSticker(emoji: String, label: String) {
        _editorState.update {
            val sticker = StickerOverlayItem(emoji = emoji, label = label)
            it.copy(editorState = it.editorState.copy(stickers = it.editorState.stickers + sticker))
        }
    }

    fun removeSticker(id: String) {
        _editorState.update {
            it.copy(editorState = it.editorState.copy(stickers = it.editorState.stickers.filterNot { s -> s.id == id }))
        }
    }

    fun addOrUpdateCaption(caption: CaptionSegment) {
        _editorState.update { state ->
            val exists = state.editorState.captions.any { it.id == caption.id }
            val updated = if (exists) {
                state.editorState.captions.map { if (it.id == caption.id) caption else it }
            } else {
                state.editorState.captions + caption
            }
            state.copy(editorState = state.editorState.copy(captions = updated))
        }
    }

    fun removeCaption(id: String) {
        _editorState.update {
            it.copy(editorState = it.editorState.copy(captions = it.editorState.captions.filterNot { c -> c.id == id }))
        }
    }

    fun updateAudioSettings(
        musicMood: MusicMoodOption? = null,
        customMusicUri: String? = null,
        musicVol: Float? = null,
        voiceVol: Float? = null,
        muteOriginal: Boolean? = null
    ) {
        _editorState.update { state ->
            val ed = state.editorState
            state.copy(
                editorState = ed.copy(
                    musicMood = musicMood?.name ?: ed.musicMood,
                    customMusicUri = customMusicUri ?: ed.customMusicUri,
                    musicVolume = musicVol ?: ed.musicVolume,
                    voiceVolume = voiceVol ?: ed.voiceVolume,
                    clipAudioMuted = muteOriginal ?: ed.clipAudioMuted
                )
            )
        }
    }

    fun generateAiVoiceoverAndCaptions(
        topicOrScript: String,
        language: StudioLanguage,
        style: VoiceStyleOption,
        useTopicAsExactScript: Boolean
    ) {
        if (topicOrScript.isBlank()) {
            _editorState.update { it.copy(errorMessage = "Enter a topic or narration text first.") }
            return
        }
        val cost = CreditCosts.VOICEOVER
        if (!checkCreditsAndSpend(cost)) {
            _editorState.update { it.copy(errorMessage = "Need $cost credit for AI voiceover.") }
            return
        }
        viewModelScope.launch {
            _editorState.update { it.copy(isGeneratingVoice = true, errorMessage = null) }
            try {
                val totalDurMs = _editorState.value.editorState.clips.sumOf { it.effectiveDurationMs }.coerceAtLeast(5000L)
                val (script, captions) = if (useTopicAsExactScript) {
                    val words = topicOrScript.trim().split(Regex("\\s+"))
                    val chunkDur = (totalDurMs / 3L).coerceAtLeast(1000L)
                    val segs = words.chunked((words.size / 3).coerceAtLeast(3)).mapIndexed { idx, list ->
                        CaptionSegment(text = list.joinToString(" "), startMs = idx * chunkDur, endMs = (idx + 1) * chunkDur)
                    }
                    topicOrScript.trim() to segs
                } else {
                    aiService.generateVoiceoverAndCaptions(topicOrScript, language, style, totalDurMs)
                }

                val wavFile = mediaEngine.synthesizeVoiceoverWav(script, language, style)
                deductCreditsAfterSuccess(cost)
                _editorState.update { state ->
                    state.copy(
                        isGeneratingVoice = false,
                        editorState = state.editorState.copy(
                            voiceoverScript = script,
                            voiceoverLanguageCode = language.code,
                            voiceStyle = style.name,
                            voiceoverAudioPath = wavFile.absolutePath,
                            captions = if (captions.isNotEmpty()) captions else state.editorState.captions
                        ),
                        statusMessage = "AI Voice-over (${language.displayName}) & captions added!"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Voiceover generation failed", e)
                _editorState.update { it.copy(isGeneratingVoice = false, errorMessage = e.localizedMessage ?: "Voiceover failed.") }
            }
        }
    }

    fun updateEditorTitle(title: String) = _editorState.update { it.copy(title = title) }
    fun clearEditorMessages() = _editorState.update { it.copy(statusMessage = null, errorMessage = null) }

    fun saveEditorProjectProgress() {
        val state = _editorState.value
        if (state.editorState.clips.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "Add at least one clip before saving.") }
            return
        }
        viewModelScope.launch {
            val encoded = json.encodeToString(state.editorState).take(40000)
            val totalSec = (state.editorState.clips.sumOf { it.effectiveDurationMs } / 1000L).coerceAtLeast(1L)
            if (state.projectId.isNotBlank()) {
                val res = repository.updateProject(
                    state.projectId,
                    mapOf(
                        "title" to state.title.ifBlank { "Studio Edit" }.take(100),
                        "aspectRatio" to state.editorState.aspectRatio,
                        "durationSeconds" to totalSec,
                        "editorStateJson" to encoded
                    )
                )
                if (res.isSuccess) {
                    _editorState.update { it.copy(statusMessage = "Editing progress synced to cloud.") }
                } else {
                    _editorState.update { it.copy(errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Cloud save failed.") }
                }
            } else {
                val res = repository.createProject(
                    StudioProject(
                        title = state.title.ifBlank { "Studio Edit" },
                        projectType = "video_edit",
                        prompt = state.editorState.voiceoverScript.take(200),
                        style = state.editorState.filterPreset,
                        aspectRatio = state.editorState.aspectRatio,
                        durationSeconds = totalSec,
                        resolution = "1080p",
                        status = "draft",
                        localMediaPath = state.editorState.clips.firstOrNull()?.uriString.orEmpty().take(500),
                        thumbnailPath = "",
                        editorStateJson = encoded,
                        creditsUsed = 0L
                    )
                )
                if (res.isSuccess) {
                    _editorState.update {
                        it.copy(
                            projectId = res.getOrDefault(""),
                            statusMessage = "Project created & saved to cloud."
                        )
                    }
                } else {
                    _editorState.update { it.copy(errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Save failed.") }
                }
            }
        }
    }

    fun exportEditorVideo(resolution: String, includeWatermark: Boolean) {
        val state = _editorState.value
        if (state.editorState.clips.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "Add at least one clip before exporting.") }
            return
        }
        viewModelScope.launch {
            _editorState.update { it.copy(isExporting = true, exportProgress = 0, errorMessage = null, statusMessage = null) }
            try {
                val mp4File = mediaEngine.exportEditedProjectToMp4(
                    editorState = state.editorState,
                    resolution = resolution,
                    watermarked = includeWatermark,
                    onProgress = { pct -> _editorState.update { it.copy(exportProgress = pct) } }
                )
                val galleryUri = mediaEngine.saveVideoFileToGallery(mp4File, state.title.ifBlank { "AI_Studio_Edit" })
                val encoded = json.encodeToString(state.editorState).take(40000)
                var projId = state.projectId
                if (projId.isNotBlank()) {
                    repository.updateProject(
                        projId,
                        mapOf(
                            "status" to "exported",
                            "resolution" to resolution,
                            "localMediaPath" to mp4File.absolutePath,
                            "editorStateJson" to encoded
                        )
                    )
                } else {
                    projId = repository.createProject(
                        StudioProject(
                            title = state.title.ifBlank { "Studio Export" },
                            projectType = "video_edit",
                            prompt = "",
                            style = state.editorState.filterPreset,
                            aspectRatio = state.editorState.aspectRatio,
                            durationSeconds = (state.editorState.clips.sumOf { it.effectiveDurationMs } / 1000L).coerceAtLeast(1L),
                            resolution = resolution,
                            status = "exported",
                            localMediaPath = mp4File.absolutePath,
                            thumbnailPath = "",
                            editorStateJson = encoded,
                            creditsUsed = 0L
                        )
                    ).getOrDefault("")
                }
                repository.recordDownload(
                    DownloadRecord(
                        projectId = projId,
                        title = state.title.ifBlank { "AI Studio Video" },
                        mediaType = "video",
                        format = "MP4",
                        resolution = resolution,
                        filePath = galleryUri.toString(),
                        fileSizeBytes = mp4File.length(),
                        watermarked = includeWatermark
                    )
                )
                _editorState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 100,
                        projectId = projId,
                        exportedFile = mp4File,
                        statusMessage = "Exported $resolution MP4 to Movies/AI Studio!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Editor export failed", e)
                _editorState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Export failed. Try 720p/1080p for device compatibility."
                    )
                }
            }
        }
    }

    fun shareExportedEditorVideo() {
        val file = _editorState.value.exportedFile ?: return
        if (file.exists()) {
            mediaEngine.shareFile(file, "video/mp4", "Share Edited Video")
        }
    }

    fun openProjectInEditor(project: StudioProject) {
        val parsedState = try {
            if (project.editorStateJson.isNotBlank() && project.editorStateJson != "{}") {
                json.decodeFromString<VideoEditorState>(project.editorStateJson)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
        val finalState = parsedState ?: if (project.localMediaPath.isNotBlank()) {
            val uriStr = if (project.localMediaPath.startsWith("/")) {
                Uri.fromFile(File(project.localMediaPath)).toString()
            } else {
                project.localMediaPath
            }
            val isImg = project.projectType == "text_to_image"
            val durMs = if (isImg) 5000L else (project.durationSeconds * 1000L).coerceAtLeast(3000L)
            VideoEditorState(
                clips = listOf(
                    TimelineClip(
                        uriString = uriStr,
                        label = project.title.take(20),
                        isImage = isImg,
                        originalDurationMs = durMs,
                        trimStartMs = 0L,
                        trimEndMs = durMs
                    )
                ),
                aspectRatio = project.aspectRatio
            )
        } else {
            VideoEditorState()
        }
        _editorState.value = VideoEditorUiState(
            projectId = project.id,
            title = project.title,
            editorState = finalState,
            selectedClipIndex = 0
        )
    }

    // --- AI AUTO EDITOR ---

    fun setAutoEditorVideo(uri: Uri) {
        viewModelScope.launch {
            try {
                val (durationMs, frames) = mediaEngine.extractVideoInfoAndFrames(uri)
                _autoEditorState.update {
                    it.copy(
                        sourceUri = uri,
                        sourceDurationMs = durationMs,
                        thumbnailBitmap = frames.firstOrNull(),
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _autoEditorState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to inspect selected video.") }
            }
        }
    }

    fun updateAutoEditorInstruction(value: String) = _autoEditorState.update { it.copy(instruction = value, errorMessage = null) }

    fun runAiAutoEditor() {
        val state = _autoEditorState.value
        val uri = state.sourceUri
        if (uri == null) {
            _autoEditorState.update { it.copy(errorMessage = "Please upload a video first.") }
            return
        }
        if (state.instruction.isBlank()) {
            _autoEditorState.update { it.copy(errorMessage = "Enter an editing instruction (e.g. Cinematic with Hindi voice-over).") }
            return
        }
        val cost = CreditCosts.AUTO_EDIT
        if (!checkCreditsAndSpend(cost)) {
            _autoEditorState.update { it.copy(errorMessage = "Not enough credits ($cost required).") }
            return
        }

        viewModelScope.launch {
            _autoEditorState.update {
                it.copy(
                    isProcessing = true,
                    progressPercent = 10,
                    progressLabel = "Extracting keyframes from your video...",
                    errorMessage = null
                )
            }
            try {
                val (durationMs, frames) = mediaEngine.extractVideoInfoAndFrames(uri)
                _autoEditorState.update {
                    it.copy(progressPercent = 30, progressLabel = "Gemini AI is analyzing video & planning edits...")
                }
                val plan = aiService.analyzeAndPlanAutoEdit(
                    sampleFrames = frames,
                    videoDurationMs = durationMs,
                    instruction = state.instruction,
                    defaultLanguage = selectedLanguage.value
                )

                var voicePath = ""
                if (plan.voiceoverScript.isNotBlank()) {
                    _autoEditorState.update {
                        it.copy(progressPercent = 55, progressLabel = "Generating ${StudioLanguage.fromCode(plan.voiceoverLanguageCode).displayName} voice-over...")
                    }
                    voicePath = try {
                        val voFile = mediaEngine.synthesizeVoiceoverWav(
                            script = plan.voiceoverScript,
                            language = StudioLanguage.fromCode(plan.voiceoverLanguageCode),
                            style = VoiceStyleOption.entries.firstOrNull { it.name == plan.voiceStyle } ?: VoiceStyleOption.NARRATOR
                        )
                        voFile.absolutePath
                    } catch (e: Exception) {
                        Log.w(TAG, "Auto Editor TTS skipped", e)
                        ""
                    }
                }

                val builtEditorState = VideoEditorState(
                    clips = listOf(
                        TimelineClip(
                            uriString = uri.toString(),
                            label = "Source Video",
                            isImage = false,
                            originalDurationMs = durationMs,
                            trimStartMs = 0L,
                            trimEndMs = durationMs,
                            speed = plan.speedMultiplier
                        )
                    ),
                    textOverlays = if (plan.titleOverlay.isNotBlank()) {
                        listOf(TextOverlayItem(text = plan.titleOverlay, animation = "Pop"))
                    } else emptyList(),
                    captions = plan.captions,
                    filterPreset = VideoFilterPreset.fromName(plan.filterPreset).name,
                    brightnessOffset = plan.brightnessOffset,
                    contrastOffset = plan.contrastOffset,
                    saturationScale = plan.saturationScale,
                    transitionPreset = TransitionPreset.fromName(plan.transitionPreset).name,
                    backgroundRemovalEnabled = plan.backgroundRemovalRecommended,
                    voiceoverScript = plan.voiceoverScript,
                    voiceoverLanguageCode = plan.voiceoverLanguageCode,
                    voiceStyle = plan.voiceStyle,
                    voiceoverAudioPath = voicePath,
                    musicMood = plan.musicMood
                )

                _autoEditorState.update {
                    it.copy(progressPercent = 70, progressLabel = "Rendering edited preview with Media3 Transformer...")
                }
                val previewFile = mediaEngine.exportEditedProjectToMp4(
                    editorState = builtEditorState,
                    resolution = "720p",
                    watermarked = currentProfileOrNull()?.isPro != true,
                    onProgress = { pct ->
                        _autoEditorState.update { st -> st.copy(progressPercent = 70 + (pct * 30 / 100)) }
                    }
                )

                val thumbPath = frames.firstOrNull()?.let { bmp ->
                    mediaEngine.saveBitmapToFile(bmp, "auto_thumb").absolutePath
                }.orEmpty()

                val projectId = repository.createProject(
                    StudioProject(
                        title = plan.titleOverlay.ifBlank { "AI Auto Edit" }.take(100),
                        projectType = "auto_edit",
                        prompt = state.instruction,
                        style = plan.filterPreset,
                        aspectRatio = "9:16",
                        durationSeconds = (durationMs / 1000L).coerceAtLeast(1L),
                        resolution = "720p",
                        status = "ready",
                        localMediaPath = previewFile.absolutePath,
                        thumbnailPath = thumbPath,
                        editorStateJson = json.encodeToString(builtEditorState).take(40000),
                        creditsUsed = cost.toLong()
                    )
                ).getOrDefault("")
                deductCreditsAfterSuccess(cost)

                _autoEditorState.update {
                    it.copy(
                        isProcessing = false,
                        progressPercent = 100,
                        progressLabel = "Auto Edit complete!",
                        plan = plan,
                        resultEditorState = builtEditorState,
                        renderedPreviewFile = previewFile,
                        savedProjectId = projectId
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _autoEditorState.update { it.copy(isProcessing = false, errorMessage = "AI Auto Edit timed out. Please try again.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto Edit failed", e)
                _autoEditorState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "AI Auto Edit failed.") }
            }
        }
    }

    fun sendAutoEditToProEditor() {
        val state = _autoEditorState.value
        val edState = state.resultEditorState ?: return
        _editorState.value = VideoEditorUiState(
            projectId = state.savedProjectId,
            title = state.plan?.titleOverlay?.ifBlank { "AI Auto Edit" } ?: "AI Auto Edit",
            editorState = edState,
            selectedClipIndex = 0
        )
    }

    // --- PROJECTS, DOWNLOADS, SETTINGS & ACCOUNT ---

    fun deleteProject(projectId: String) {
        viewModelScope.launch { repository.deleteProject(projectId) }
    }

    fun deleteDownload(downloadId: String) {
        viewModelScope.launch { repository.deleteDownload(downloadId) }
    }

    fun setPreferredLanguage(lang: StudioLanguage) {
        viewModelScope.launch {
            appContext.studioPrefsDataStore.edit { prefs -> prefs[KEY_LANGUAGE] = lang.code }
            val profile = currentProfileOrNull()
            if (profile != null) {
                repository.updatePreferences(
                    displayName = profile.displayName,
                    preferredLanguage = lang.code,
                    cloudBackupEnabled = profile.cloudBackupEnabled,
                    analyticsEnabled = profile.analyticsEnabled
                )
            }
        }
    }

    fun updatePrivacyAndProfile(
        displayName: String,
        cloudBackupEnabled: Boolean,
        analyticsEnabled: Boolean
    ) {
        viewModelScope.launch {
            val lang = selectedLanguage.value.code
            repository.updatePreferences(displayName, lang, cloudBackupEnabled, analyticsEnabled)
        }
    }

    fun switchPlanTier(toPro: Boolean) {
        viewModelScope.launch {
            repository.switchPlanTier(toPro)
        }
    }

    suspend fun deleteAccountAndData(): Result<Unit> {
        return try {
            androidx.work.WorkManager.getInstance(appContext).cancelAllWorkByTag("ai_studio_social_publish")
            com.example.data.social.SocialTokenStore(appContext).clearAllForUser(currentUserId)
            repository.deleteAllUserData(mediaEngine.mediaRootDir()).getOrThrow()
            Firebase.auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Account deletion failed", e)
            Result.failure(e)
        }
    }

    fun shareExistingFile(pathOrUri: String, mimeType: String) {
        val file = File(pathOrUri)
        if (file.exists()) {
            mediaEngine.shareFile(file, mimeType, "Share from AI Studio")
        } else if (pathOrUri.startsWith("content://")) {
            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(android.content.Intent.EXTRA_STREAM, Uri.parse(pathOrUri))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = android.content.Intent.createChooser(shareIntent, "Share from AI Studio").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }
    }

    fun loadBitmapPreview(path: String): Bitmap? {
        val f = File(path)
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }
}
