package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.model.AspectRatioOption
import com.example.data.model.MusicMoodOption
import com.example.data.model.StoryboardScene
import com.example.data.model.StudioLanguage
import com.example.data.model.TransitionPreset
import com.example.data.model.VideoEditorState
import com.example.data.model.VideoFilterPreset
import com.example.data.model.VoiceStyleOption
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

private const val TAG = "StudioMediaEngine"

class StudioMediaEngine(private val context: Context) {

    fun mediaRootDir(): File = File(context.filesDir, "studio_media").apply { mkdirs() }

    suspend fun saveBitmapToFile(bitmap: Bitmap, prefix: String): File = withContext(Dispatchers.IO) {
        val file = File(mediaRootDir(), "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file
    }

    suspend fun saveImageToGallery(bitmap: Bitmap, title: String): Uri = withContext(Dispatchers.IO) {
        val filename = "${title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AI Studio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create MediaStore entry for image.")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: throw IllegalStateException("Could not open image output stream.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    suspend fun saveVideoFileToGallery(sourceMp4: File, title: String): Uri = withContext(Dispatchers.IO) {
        val filename = "${title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, filename)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AI Studio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create MediaStore entry for video.")
        resolver.openOutputStream(uri)?.use { out ->
            sourceMp4.inputStream().use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("Could not write video to MediaStore.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    fun shareFile(file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun extractVideoInfoAndFrames(uri: Uri): Pair<Long, List<Bitmap>> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 5000L
            val timestampsUs = listOf(
                0L,
                (durationMs * 1000L) / 2L,
                (durationMs * 1000L * 8L / 10L)
            )
            val frames = timestampsUs.mapNotNull { timeUs ->
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                    scaleDownBitmap(bmp, 640)
                }
            }
            durationMs to frames
        } finally {
            retriever.release()
        }
    }

    private fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val ratio = min(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
        if (ratio >= 1f) return source
        return Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    suspend fun synthesizeVoiceoverWav(
        script: String,
        language: StudioLanguage,
        style: VoiceStyleOption
    ): File = withContext(Dispatchers.Main) {
        val outFile = File(mediaRootDir(), "voice_${System.currentTimeMillis()}.wav")
        suspendCancellableCoroutine { cont ->
            var ttsRef: TextToSpeech? = null
            ttsRef = TextToSpeech(context.applicationContext) { status ->
                val tts = ttsRef
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    tts?.shutdown()
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("Text-to-Speech engine unavailable on this device."))
                    return@TextToSpeech
                }
                val locale = Locale.forLanguageTag(language.bcp47)
                tts.language = locale
                tts.setPitch(style.pitch)
                tts.setSpeechRate(style.speechRate)

                val utteranceId = UUID.randomUUID().toString()
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        tts.shutdown()
                        if (cont.isActive) cont.resume(outFile)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        tts.shutdown()
                        if (cont.isActive) cont.resumeWithException(IllegalStateException("Voice-over synthesis failed."))
                    }
                    override fun onError(id: String?, errorCode: Int) {
                        tts.shutdown()
                        if (cont.isActive) cont.resumeWithException(IllegalStateException("Voice-over synthesis error ($errorCode)."))
                    }
                })
                val result = tts.synthesizeToFile(script, null, outFile, utteranceId)
                if (result != TextToSpeech.SUCCESS) {
                    tts.shutdown()
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("Could not synthesize voice-over audio."))
                }
            }
            cont.invokeOnCancellation {
                ttsRef?.stop()
                ttsRef?.shutdown()
            }
        }
    }

    suspend fun generateAmbientMusicWav(mood: MusicMoodOption, durationSeconds: Int): File? = withContext(Dispatchers.IO) {
        if (mood == MusicMoodOption.NONE) return@withContext null
        val file = File(mediaRootDir(), "music_${mood.name.lowercase()}_${durationSeconds}s.wav")
        val sampleRate = 22050
        val totalSamples = sampleRate * durationSeconds.coerceIn(4, 30)
        val pcmBytes = ByteArray(totalSamples * 2)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        val base = mood.baseFreqHz
        val fifth = base * 1.498
        val octave = base * 2.0
        val beatHz = (mood.tempoBpm / 60.0).coerceAtLeast(1.0)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val envelope = 0.65 + 0.35 * sin(2.0 * PI * (beatHz / 2.0) * t)
            val pad = (
                sin(2.0 * PI * base * t) * 0.45 +
                    sin(2.0 * PI * fifth * t) * 0.30 +
                    sin(2.0 * PI * octave * t) * 0.15
                ) * envelope * 0.25
            val sample = (pad * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            bb.putShort(sample)
        }

        FileOutputStream(file).use { out ->
            writeWavHeader(out, pcmBytes.size, sampleRate, 1, 16)
            out.write(pcmBytes)
        }
        file
    }

    private fun writeWavHeader(
        out: FileOutputStream,
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val totalDataLen = pcmDataSize + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray())
        header.putInt(pcmDataSize)
        out.write(header.array())
    }

    // --- MEDIA3 TRANSFORMER: STORYBOARD TO MP4 ---

    @OptIn(UnstableApi::class)
    suspend fun compileStoryboardToMp4(
        sceneImages: List<Pair<File, StoryboardScene>>,
        audioFile: File?,
        aspectRatio: AspectRatioOption,
        resolution: String,
        watermarked: Boolean,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.Main) {
        val outputFile = File(mediaRootDir(), "ai_video_${System.currentTimeMillis()}.mp4")
        val targetHeight = when (resolution) {
            "4K" -> 2160
            "1080p" -> 1080
            else -> 720
        }

        val videoItems = sceneImages.mapIndexed { idx, (imgFile, scene) ->
            val durationMs = scene.durationSeconds.coerceIn(2, 10) * 1000L
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(imgFile))
                .setImageDurationMs(durationMs)
                .build()

            val kenBurnsZoom = MatrixTransformation { presentationTimeUs ->
                val progress = (presentationTimeUs.toFloat() / (durationMs * 1000f)).coerceIn(0f, 1f)
                val scale = if (idx % 2 == 0) 1.0f + 0.12f * progress else 1.12f - 0.10f * progress
                Matrix().apply { postScale(scale, scale) }
            }

            val effectsList = mutableListOf<Effect>(
                kenBurnsZoom,
                Presentation.createForHeight(targetHeight)
            )
            if (scene.narrationLine.isNotBlank() || watermarked) {
                val captionText = scene.narrationLine.take(70)
                val overlayList = ImmutableList.Builder<androidx.media3.effect.TextureOverlay>()
                if (captionText.isNotBlank()) {
                    val span = SpannableString(captionText).apply {
                        setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    val settings = StaticOverlaySettings.Builder()
                        .setBackgroundFrameAnchor(0f, -0.72f)
                        .build()
                    overlayList.add(TextOverlay.createStaticTextOverlay(span, settings))
                }
                if (watermarked) {
                    val wm = SpannableString("AI STUDIO").apply {
                        setSpan(ForegroundColorSpan(Color.argb(180, 220, 220, 255)), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    val wmSettings = StaticOverlaySettings.Builder()
                        .setBackgroundFrameAnchor(0.72f, 0.82f)
                        .setScale(0.65f, 0.65f)
                        .build()
                    overlayList.add(TextOverlay.createStaticTextOverlay(wm, wmSettings))
                }
                effectsList.add(OverlayEffect(overlayList.build()))
            }

            EditedMediaItem.Builder(mediaItem)
                .setFrameRate(30)
                .setEffects(androidx.media3.transformer.Effects(emptyList(), effectsList))
                .build()
        }

        val videoSequence = EditedMediaItemSequence.withVideoFrom(videoItems)
        val sequences = mutableListOf(videoSequence)
        if (audioFile != null && audioFile.exists() && audioFile.length() > 44) {
            val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
            val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
                .buildUpon()
                .setIsLooping(true)
                .build()
            sequences.add(audioSequence)
        }

        val composition = Composition.Builder(sequences).build()
        runTransformerComposition(composition, outputFile, onProgress)
        outputFile
    }

    // --- MEDIA3 TRANSFORMER: FULL VIDEO EDITOR EXPORT ---

    @OptIn(UnstableApi::class)
    suspend fun exportEditedProjectToMp4(
        editorState: VideoEditorState,
        resolution: String,
        watermarked: Boolean,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.Main) {
        require(editorState.clips.isNotEmpty()) { "Add at least one video or image clip before exporting." }
        val outputFile = File(mediaRootDir(), "edited_${System.currentTimeMillis()}.mp4")
        val targetHeight = when (resolution) {
            "4K" -> 2160
            "1080p" -> 1080
            else -> 720
        }

        val filter = VideoFilterPreset.fromName(editorState.filterPreset)
        val transition = TransitionPreset.fromName(editorState.transitionPreset)

        val editedClips = editorState.clips.mapIndexed { idx, clip ->
            val uri = Uri.parse(clip.uriString)
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (clip.isImage) {
                mediaItemBuilder.setImageDurationMs((clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1500L))
            } else {
                mediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 500L))
                        .build()
                )
            }

            val videoEffects = mutableListOf<Effect>()

            // Rotation
            if (editorState.rotationDegrees != 0) {
                videoEffects.add(
                    ScaleAndRotateTransformation.Builder()
                        .setRotationDegrees(editorState.rotationDegrees.toFloat())
                        .build()
                )
            }

            // Transition animation at start of clip
            if (transition == TransitionPreset.ZOOM_IN && idx >= 0) {
                videoEffects.add(MatrixTransformation { timeUs ->
                    val p = (timeUs / 600_000f).coerceIn(0f, 1f)
                    val s = 0.88f + 0.12f * p
                    Matrix().apply { postScale(s, s) }
                })
            }

            // Color Correction & Filters
            val totalBrightness = (filter.brightness + editorState.brightnessOffset).coerceIn(-0.8f, 0.8f)
            val totalContrast = (filter.contrast + editorState.contrastOffset).coerceIn(-0.8f, 0.8f)
            val totalSat = (filter.saturation * editorState.saturationScale).coerceIn(0f, 2f)

            if (totalBrightness != 0f) {
                videoEffects.add(Brightness(totalBrightness))
            }
            if (totalContrast != 0f) {
                videoEffects.add(Contrast(totalContrast))
            }
            if (filter == VideoFilterPreset.NOIR || totalSat == 0f) {
                videoEffects.add(RgbFilter.createGrayscaleFilter())
            } else {
                if (totalSat != 1f) {
                    val hslDelta = ((totalSat - 1f) * 100f).coerceIn(-100f, 100f)
                    videoEffects.add(HslAdjustment.Builder().adjustSaturation(hslDelta).build())
                }
                if (filter.redScale != 1f || filter.greenScale != 1f || filter.blueScale != 1f) {
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(filter.redScale)
                            .setGreenScale(filter.greenScale)
                            .setBlueScale(filter.blueScale)
                            .build()
                    )
                }
            }

            // Target export resolution
            videoEffects.add(Presentation.createForHeight(targetHeight))

            // Text overlays, captions, stickers & optional watermark
            val overlayBuilders = ImmutableList.Builder<androidx.media3.effect.TextureOverlay>()
            var hasOverlay = false
            editorState.textOverlays.firstOrNull()?.let { title ->
                val span = SpannableString(title.text).apply {
                    setSpan(ForegroundColorSpan(title.colorHex.toInt()), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                overlayBuilders.add(
                    TextOverlay.createStaticTextOverlay(
                        span,
                        StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f, 0.65f).build()
                    )
                )
                hasOverlay = true
            }
            editorState.captions.firstOrNull()?.let { cap ->
                val span = SpannableString(cap.text).apply {
                    setSpan(ForegroundColorSpan(Color.YELLOW), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                overlayBuilders.add(
                    TextOverlay.createStaticTextOverlay(
                        span,
                        StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f, -0.72f).build()
                    )
                )
                hasOverlay = true
            }
            editorState.stickers.firstOrNull()?.let { sticker ->
                val span = SpannableString(sticker.emoji)
                overlayBuilders.add(
                    TextOverlay.createStaticTextOverlay(
                        span,
                        StaticOverlaySettings.Builder().setBackgroundFrameAnchor(-0.72f, 0.65f).build()
                    )
                )
                hasOverlay = true
            }
            if (watermarked) {
                val wm = SpannableString("AI STUDIO").apply {
                    setSpan(ForegroundColorSpan(Color.argb(180, 255, 255, 255)), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                overlayBuilders.add(
                    TextOverlay.createStaticTextOverlay(
                        wm,
                        StaticOverlaySettings.Builder()
                            .setBackgroundFrameAnchor(0.72f, 0.82f)
                            .setScale(0.65f, 0.65f)
                            .build()
                    )
                )
                hasOverlay = true
            }
            if (hasOverlay) {
                videoEffects.add(OverlayEffect(overlayBuilders.build()))
            }

            val builder = EditedMediaItem.Builder(mediaItemBuilder.build())
                .setEffects(androidx.media3.transformer.Effects(emptyList(), videoEffects))
                .setRemoveAudio(editorState.clipAudioMuted || clip.isImage)
            if (clip.isImage) {
                builder.setFrameRate(30)
            }
            builder.build()
        }

        val hasAnyVideoAudio = editedClips.any { !it.removeAudio }
        val mainSequence = if (hasAnyVideoAudio) {
            EditedMediaItemSequence.withAudioAndVideoFrom(editedClips)
        } else {
            EditedMediaItemSequence.withVideoFrom(editedClips)
        }
        val sequences = mutableListOf(mainSequence)

        // Optional Voiceover Track
        if (editorState.voiceoverAudioPath.isNotBlank()) {
            val voFile = File(editorState.voiceoverAudioPath)
            if (voFile.exists() && voFile.length() > 44) {
                val voItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(voFile))).build()
                sequences.add(EditedMediaItemSequence.withAudioFrom(listOf(voItem)))
            }
        }

        // Optional Music Track
        val mood = MusicMoodOption.entries.firstOrNull { it.name == editorState.musicMood } ?: MusicMoodOption.NONE
        if (editorState.customMusicUri.isNotBlank()) {
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(editorState.customMusicUri))).build()
            sequences.add(
                EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                    .buildUpon()
                    .setIsLooping(true)
                    .build()
            )
        } else if (mood != MusicMoodOption.NONE) {
            val totalSec = ((editorState.clips.sumOf { it.effectiveDurationMs } / 1000L).toInt()).coerceIn(4, 30)
            val stem = generateAmbientMusicWav(mood, totalSec)
            if (stem != null) {
                val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(stem))).build()
                sequences.add(
                    EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                        .buildUpon()
                        .setIsLooping(true)
                        .build()
                )
            }
        }

        val composition = Composition.Builder(sequences).build()
        runTransformerComposition(composition, outputFile, onProgress)
        outputFile
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerComposition(
        composition: Composition,
        outputFile: File,
        onProgress: (Int) -> Unit
    ): ExportResult = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        var finished = false
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(comp: Composition, exportResult: ExportResult) {
                    finished = true
                    onProgress(100)
                    if (cont.isActive) cont.resume(exportResult)
                }

                override fun onError(comp: Composition, exportResult: ExportResult, exception: ExportException) {
                    finished = true
                    Log.e(TAG, "Media3 Transformer export failed", exception)
                    if (cont.isActive) cont.resumeWithException(exception)
                }
            })
            .build()

        transformer.start(composition, outputFile.absolutePath)

        val progressHolder = ProgressHolder()
        val poller = object : Runnable {
            override fun run() {
                if (finished || !cont.isActive) return
                val state = transformer.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progressHolder.progress.coerceIn(0, 99))
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 350L)
                }
            }
        }
        mainHandler.postDelayed(poller, 350L)

        cont.invokeOnCancellation {
            finished = true
            mainHandler.removeCallbacks(poller)
            mainHandler.post { transformer.cancel() }
        }
    }
}
