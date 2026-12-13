package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.AutoEditPlan
import com.example.data.model.CaptionSegment
import com.example.data.model.MusicMoodOption
import com.example.data.model.OptimalTimeSlot
import com.example.data.model.SocialCaptionPlan
import com.example.data.model.SocialPlatform
import com.example.data.model.StoryboardScene
import com.example.data.model.StudioLanguage
import com.example.data.model.TransitionPreset
import com.example.data.model.VideoFilterPreset
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualStyleOption
import com.example.data.model.VoiceStyleOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- STRUCTURED SCHEMAS ---

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short catchy video title"),
            "mood" to Schema.string(description = "Overall emotional tone"),
            "musicSuggestion" to Schema.enumeration(
                values = MusicMoodOption.entries.filter { it != MusicMoodOption.NONE }.map { it.name },
                description = "Recommended background soundtrack mood"
            ),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(),
                        "durationSeconds" to Schema.integer(),
                        "visualPrompt" to Schema.string(description = "Rich single-frame image generation prompt preserving character appearance"),
                        "cameraMotion" to Schema.string(description = "e.g. Slow zoom in, Pan right, Handheld drift"),
                        "narrationLine" to Schema.string(description = "Voiceover line for this scene"),
                        "soundEffectCue" to Schema.string(description = "Ambient or SFX cue")
                    )
                )
            )
        )
    )

    private val autoEditSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise explanation of edits applied"),
            "detectedMood" to Schema.string(description = "Visual mood detected from frames"),
            "filterPreset" to Schema.enumeration(
                values = VideoFilterPreset.entries.map { it.name },
                description = "Best matching color grade preset"
            ),
            "transitionPreset" to Schema.enumeration(
                values = TransitionPreset.entries.map { it.name },
                description = "Recommended transition style"
            ),
            "speedMultiplier" to Schema.double(description = "Playback speed between 0.5 and 2.0"),
            "brightnessOffset" to Schema.double(description = "Brightness adjustment between -0.25 and 0.25"),
            "contrastOffset" to Schema.double(description = "Contrast adjustment between -0.25 and 0.35"),
            "saturationScale" to Schema.double(description = "Saturation multiplier between 0.0 and 1.5"),
            "backgroundRemovalRecommended" to Schema.boolean(),
            "voiceoverLanguageCode" to Schema.enumeration(
                values = StudioLanguage.entries.map { it.code },
                description = "ISO language code for requested voiceover"
            ),
            "voiceStyle" to Schema.enumeration(
                values = VoiceStyleOption.entries.map { it.name },
                description = "Voice delivery style"
            ),
            "voiceoverScript" to Schema.string(description = "Complete localized narration script in requested language, or empty if not requested"),
            "musicMood" to Schema.enumeration(
                values = MusicMoodOption.entries.map { it.name },
                description = "Recommended background music mood"
            ),
            "titleOverlay" to Schema.string(description = "Attractive opening title overlay text"),
            "captions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string(),
                        "startMs" to Schema.integer(),
                        "endMs" to Schema.integer()
                    )
                )
            )
        )
    )

    private val captionsScriptSchema = Schema.obj(
        properties = mapOf(
            "voiceoverScript" to Schema.string(),
            "captions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string(),
                        "startMs" to Schema.integer(),
                        "endMs" to Schema.integer()
                    )
                )
            )
        )
    )

    private val socialPlanSchema = Schema.obj(
        properties = mapOf(
            "videoTitle" to Schema.string(description = "Catchy YouTube/short-form video title under 90 chars"),
            "caption" to Schema.string(description = "Engaging hook + body caption tailored to selected social platforms"),
            "hashtags" to Schema.string(description = "Space-separated high-reach hashtags starting with #"),
            "recommendedSlots" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Human-friendly slot label e.g. Today 7:30 PM"),
                        "offsetHoursFromNow" to Schema.integer(description = "Hours from now between 1 and 72"),
                        "targetHour24" to Schema.integer(description = "Local hour 0-23"),
                        "targetMinute" to Schema.integer(description = "Minute 0, 15, 30, or 45"),
                        "engagementScore" to Schema.integer(description = "Predicted engagement score 75-99"),
                        "rationale" to Schema.string(description = "Short reason why this window peaks")
                    )
                )
            )
        )
    )

    private fun storyboardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun autoEditConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = autoEditSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun captionsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionsScriptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun socialPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = socialPlanSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = storyboardConfig(ThinkingLevel.LOW))
    }
    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = storyboardConfig(ThinkingLevel.MINIMAL))
    }

    private val primaryAutoEditModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = autoEditConfig(ThinkingLevel.LOW))
    }
    private val fallbackAutoEditModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = autoEditConfig(ThinkingLevel.MINIMAL))
    }

    private val primaryCaptionsModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = captionsConfig(ThinkingLevel.LOW))
    }
    private val fallbackCaptionsModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = captionsConfig(ThinkingLevel.MINIMAL))
    }

    private val primarySocialModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = socialPlanConfig(ThinkingLevel.LOW))
    }
    private val fallbackSocialModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = socialPlanConfig(ThinkingLevel.MINIMAL))
    }

    private fun createImageModel(aspectRatio: AspectRatioOption, resolution: String): GenerativeModel {
        val sdkAspect = when (aspectRatio) {
            AspectRatioOption.RATIO_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioOption.RATIO_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioOption.RATIO_4_3 -> AspectRatio.LANDSCAPE_4x3
            AspectRatioOption.RATIO_3_4 -> AspectRatio.PORTRAIT_3x4
            AspectRatioOption.RATIO_1_1 -> AspectRatio.SQUARE_1x1
        }
        val sdkSize = when (resolution) {
            "4K" -> ImageSize.SIZE_4K
            "2K" -> ImageSize.SIZE_2K
            else -> ImageSize.SIZE_1K
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(sdkAspect)
                .setImageSize(sdkSize)
                .build()
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
    }

    private val defaultImageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    // --- PUBLIC AI OPERATIONS ---

    suspend fun generateImage(
        prompt: String,
        style: VisualStyleOption,
        aspectRatio: AspectRatioOption,
        resolution: String
    ): Bitmap {
        val fullPrompt = "${prompt.trim()}. Visual style: ${style.promptModifier}. High clarity, balanced composition, no text artifacts."
        val model = createImageModel(aspectRatio, resolution)
        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            model.generateContent(fullPrompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("The AI model did not return an image. Please refine your prompt and try again.")
    }

    suspend fun editImage(
        sourceBitmap: Bitmap,
        editInstruction: String
    ): Bitmap {
        val inputContent = content {
            image(sourceBitmap)
            text("Edit this image according to the user's instruction while keeping coherent composition and lighting: $editInstruction")
        }
        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            defaultImageEditModel.generateContent(inputContent)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Image editing did not produce an updated frame. Try a clearer instruction.")
    }

    suspend fun generateVideoStoryboard(
        prompt: String,
        style: VisualStyleOption,
        durationSeconds: Int,
        aspectRatio: AspectRatioOption,
        characterSheet: String,
        language: StudioLanguage
    ): VideoStoryboard {
        val sceneCount = when {
            durationSeconds >= 20 -> 4
            durationSeconds >= 15 -> 3
            else -> 3
        }
        val perSceneSec = (durationSeconds / sceneCount).coerceAtLeast(3)
        val charGuide = if (characterSheet.isNotBlank()) {
            "Consistent recurring character specification to include in EVERY scene's visualPrompt: $characterSheet."
        } else {
            "Maintain consistent subjects, wardrobe, and environment across every scene."
        }

        val instruction = """
            You are an expert AI Video Director. Create a cohesive $sceneCount-scene storyboard for a $durationSeconds-second ${aspectRatio.wire} video.
            Prompt: $prompt
            Style: ${style.label} (${style.promptModifier})
            $charGuide
            Narration language: ${language.displayName} (code: ${language.code}).
            Each scene should be ~$perSceneSec seconds so total duration sums to $durationSeconds seconds.
            Make visualPrompt vivid and self-contained for AI image keyframe generation.
        """.trimIndent()

        val jsonStr = runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Storyboard generator returned an empty response.")

        val obj = JSONObject(jsonStr)
        val scenesArr = obj.getJSONArray("scenes")
        val scenes = (0 until scenesArr.length()).map { idx ->
            val s = scenesArr.getJSONObject(idx)
            StoryboardScene(
                sceneNumber = s.optInt("sceneNumber", idx + 1),
                durationSeconds = s.optInt("durationSeconds", perSceneSec).coerceIn(2, 10),
                visualPrompt = s.getString("visualPrompt"),
                cameraMotion = s.optString("cameraMotion", "Slow Zoom In"),
                narrationLine = s.optString("narrationLine", ""),
                soundEffectCue = s.optString("soundEffectCue", "Ambient shimmer")
            )
        }
        return VideoStoryboard(
            title = obj.optString("title", "AI Studio Video").ifBlank { "AI Studio Video" },
            mood = obj.optString("mood", "Cinematic"),
            musicSuggestion = obj.optString("musicSuggestion", MusicMoodOption.CINEMATIC_PULSE.name),
            scenes = scenes
        )
    }

    suspend fun analyzeAndPlanAutoEdit(
        sampleFrames: List<Bitmap>,
        videoDurationMs: Long,
        instruction: String,
        defaultLanguage: StudioLanguage
    ): AutoEditPlan {
        val durationSafeMs = videoDurationMs.coerceAtLeast(3000L)
        val multimodalPrompt: Content = content {
            sampleFrames.take(3).forEach { frame ->
                image(frame)
            }
            text(
                """
                Analyze the attached video frame(s) (total video duration: ${durationSafeMs}ms) and the user's editing instruction:
                "$instruction"
                Default language if unspecified: ${defaultLanguage.displayName} (${defaultLanguage.code}).
                Produce a complete edit plan:
                - Choose the best filterPreset, transitionPreset, speedMultiplier (0.5-2.0), brightness/contrast/saturation adjustments.
                - If the user asks for voice-over in a specific language (e.g. Hindi -> hi, Spanish -> es, French -> fr, Japanese -> ja), set voiceoverLanguageCode to that code and write a natural engaging voiceoverScript in that exact language.
                - Generate 3 to 5 timed captions spanning 0 to $durationSafeMs ms matching the requested style and language.
                - Provide a punchy titleOverlay and appropriate musicMood.
                """.trimIndent()
            )
        }

        val jsonStr = runWithFallback(primaryAutoEditModel, fallbackAutoEditModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("AI Auto Editor returned an empty plan.")

        val obj = JSONObject(jsonStr)
        val captionsArr = obj.optJSONArray("captions")
        val captions = if (captionsArr != null) {
            (0 until captionsArr.length()).map { idx ->
                val c = captionsArr.getJSONObject(idx)
                val start = c.optLong("startMs", idx * (durationSafeMs / 4))
                val end = c.optLong("endMs", (start + 2200L).coerceAtMost(durationSafeMs))
                CaptionSegment(
                    text = c.optString("text", ""),
                    startMs = start.coerceAtLeast(0L),
                    endMs = end.coerceAtLeast(start + 400L)
                )
            }.filter { it.text.isNotBlank() }
        } else {
            emptyList()
        }

        return AutoEditPlan(
            summary = obj.optString("summary", "Applied cinematic color, captions, and pacing."),
            detectedMood = obj.optString("detectedMood", "Dynamic"),
            filterPreset = obj.optString("filterPreset", VideoFilterPreset.CINEMATIC.name),
            transitionPreset = obj.optString("transitionPreset", TransitionPreset.CROSSFADE.name),
            speedMultiplier = obj.optDouble("speedMultiplier", 1.0).toFloat().coerceIn(0.5f, 2.0f),
            brightnessOffset = obj.optDouble("brightnessOffset", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            contrastOffset = obj.optDouble("contrastOffset", 0.15).toFloat().coerceIn(-0.25f, 0.35f),
            saturationScale = obj.optDouble("saturationScale", 1.15).toFloat().coerceIn(0.0f, 1.5f),
            backgroundRemovalRecommended = obj.optBoolean("backgroundRemovalRecommended", false),
            voiceoverLanguageCode = obj.optString("voiceoverLanguageCode", defaultLanguage.code),
            voiceStyle = obj.optString("voiceStyle", VoiceStyleOption.NARRATOR.name),
            voiceoverScript = obj.optString("voiceoverScript", ""),
            musicMood = obj.optString("musicMood", MusicMoodOption.CINEMATIC_PULSE.name),
            captions = captions,
            titleOverlay = obj.optString("titleOverlay", "")
        )
    }

    suspend fun generateVoiceoverAndCaptions(
        topicOrContext: String,
        language: StudioLanguage,
        style: VoiceStyleOption,
        durationMs: Long
    ): Pair<String, List<CaptionSegment>> {
        val prompt = """
            Write a concise voice-over script in ${language.displayName} (code: ${language.code}) for a ${(durationMs / 1000L).coerceAtLeast(3L)}-second video.
            Topic/context: $topicOrContext
            Delivery tone: ${style.label}.
            Also break the script into 3 to 5 timed subtitle captions spanning 0 to ${durationMs.coerceAtLeast(3000L)} ms.
        """.trimIndent()

        val jsonStr = runWithFallback(primaryCaptionsModel, fallbackCaptionsModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Script generation returned an empty response.")

        val obj = JSONObject(jsonStr)
        val script = obj.optString("voiceoverScript", "")
        val captionsArr = obj.optJSONArray("captions")
        val captions = if (captionsArr != null) {
            (0 until captionsArr.length()).map { idx ->
                val c = captionsArr.getJSONObject(idx)
                val start = c.optLong("startMs", idx * 2000L)
                val end = c.optLong("endMs", start + 2000L)
                CaptionSegment(
                    text = c.optString("text", ""),
                    startMs = start.coerceAtLeast(0L),
                    endMs = end.coerceAtLeast(start + 400L)
                )
            }.filter { it.text.isNotBlank() }
        } else {
            emptyList()
        }
        return script to captions
    }

    suspend fun generateSocialScheduleSuggestion(
        videoTitle: String,
        topicOrPrompt: String,
        platforms: List<SocialPlatform>,
        language: StudioLanguage,
        timezoneId: String
    ): SocialCaptionPlan {
        val platformNames = platforms.ifEmpty { listOf(SocialPlatform.YOUTUBE, SocialPlatform.INSTAGRAM) }
            .joinToString(", ") { "${it.displayName} (${it.formatTag})" }

        val instruction = """
            You are an expert Social Media Strategist.
            Video title: ${videoTitle.ifBlank { "AI Studio Creation" }}
            Video context/prompt: ${topicOrPrompt.ifBlank { "Short-form AI cinematic video" }}
            Target platforms: $platformNames
            Language: ${language.displayName} (${language.code})
            Creator timezone: $timezoneId

            Generate:
            1) A punchy, scroll-stopping title under 90 characters.
            2) A high-converting social caption with a strong opening hook and call-to-action in ${language.displayName}.
            3) 6 to 8 relevant trending hashtags.
            4) Exactly 3 optimal posting time slots within the next 48 hours tailored to the selected platforms and timezone.
        """.trimIndent()

        val jsonStr = runWithFallback(primarySocialModel, fallbackSocialModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Social AI strategist returned an empty response.")

        val obj = JSONObject(jsonStr)
        val slotsArr = obj.optJSONArray("recommendedSlots")
        val slots = if (slotsArr != null) {
            (0 until slotsArr.length()).map { idx ->
                val s = slotsArr.getJSONObject(idx)
                OptimalTimeSlot(
                    label = s.optString("label", "Prime Evening Window"),
                    offsetHoursFromNow = s.optInt("offsetHoursFromNow", (idx + 1) * 6).coerceIn(1, 72),
                    targetHour24 = s.optInt("targetHour24", 19).coerceIn(0, 23),
                    targetMinute = s.optInt("targetMinute", 30).coerceIn(0, 59),
                    engagementScore = s.optInt("engagementScore", 90).coerceIn(60, 99),
                    rationale = s.optString("rationale", "High audience watch-time & shares.")
                )
            }
        } else {
            emptyList()
        }

        return SocialCaptionPlan(
            videoTitle = obj.optString("videoTitle", videoTitle.ifBlank { "AI Studio Video" }).take(100),
            caption = obj.optString("caption", ""),
            hashtags = obj.optString("hashtags", "#AIStudio #Shorts #Reels"),
            recommendedSlots = slots
        )
    }
}
