package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable
import java.util.UUID

// --- FIRESTORE DOMAIN MODELS (1:1 PARITY WITH firestore.rules) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val email: String = "",
    val planTier: String = "free", // "free" | "pro"
    val creditsRemaining: Long = 50L,
    val monthlyCreditLimit: Long = 50L,
    val totalGenerations: Long = 0L,
    val preferredLanguage: String = "en",
    val cloudBackupEnabled: Boolean = true,
    val analyticsEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val isPro: Boolean get() = planTier == "pro"
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Project",
    val projectType: String = "text_to_video", // text_to_video | text_to_image | video_edit | auto_edit
    val prompt: String = "",
    val style: String = "Cinematic",
    val aspectRatio: String = "9:16",
    val durationSeconds: Long = 10L,
    val resolution: String = "1080p",
    val status: String = "ready", // draft | generating | ready | exported | failed
    val localMediaPath: String = "",
    val thumbnailPath: String = "",
    val editorStateJson: String = "{}",
    val creditsUsed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "AI Studio Export",
    val mediaType: String = "video", // video | image
    val format: String = "MP4", // MP4 | PNG
    val resolution: String = "1080p",
    val filePath: String = "",
    val fileSizeBytes: Long = 0L,
    val watermarked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "youtube", // instagram | tiktok | youtube
    val handle: String = "",
    val displayName: String = "",
    val externalAccountId: String = "",
    val connected: Boolean = false,
    val scopes: String = "",
    @ServerTimestamp val connectedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduledPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val videoTitle: String = "",
    val caption: String = "",
    val hashtags: String = "",
    val localMediaPath: String = "",
    val thumbnailPath: String = "",
    val platforms: List<String> = emptyList(),
    val visibility: String = "public", // public | unlisted | private
    val scheduledAtEpochMs: Long = 0L,
    val timezoneId: String = "UTC",
    val optimalTimeSlotLabel: String = "",
    val status: String = "scheduled", // scheduled | publishing | published | partial | failed | cancelled
    val publishResultsJson: String = "{}",
    val workRequestId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SocialPlatform(
    val wire: String,
    val displayName: String,
    val formatTag: String,
    val defaultBestWindow: String
) {
    INSTAGRAM("instagram", "Instagram", "Reels (9:16)", "11:00 AM & 7:30 PM"),
    TIKTOK("tiktok", "TikTok", "For You (9:16)", "2:00 PM & 8:00 PM"),
    YOUTUBE("youtube", "YouTube", "Shorts / 4K", "4:00 PM & 6:30 PM");

    companion object {
        fun fromWire(value: String): SocialPlatform =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: YOUTUBE
    }
}

@Serializable
data class OptimalTimeSlot(
    val label: String,
    val offsetHoursFromNow: Int,
    val targetHour24: Int,
    val targetMinute: Int,
    val engagementScore: Int,
    val rationale: String
)

@Serializable
data class SocialCaptionPlan(
    val videoTitle: String,
    val caption: String,
    val hashtags: String,
    val recommendedSlots: List<OptimalTimeSlot>
)

// --- CREDIT PRICING ---

object CreditCosts {
    const val FREE_TIER_CREDITS = 50
    const val PRO_TIER_CREDITS = 500
    const val IMAGE_1K = 1
    const val IMAGE_2K = 2
    const val IMAGE_4K = 3
    const val VIDEO_10S = 4
    const val VIDEO_15S = 6
    const val VIDEO_20S = 8
    const val VIDEO_4K_SURCHARGE = 2
    const val AUTO_EDIT = 2
    const val VOICEOVER = 1

    fun forImage(resolution: String): Int = when (resolution) {
        "4K" -> IMAGE_4K
        "2K" -> IMAGE_2K
        else -> IMAGE_1K
    }

    fun forVideo(durationSeconds: Int, resolution: String): Int {
        val base = when {
            durationSeconds >= 20 -> VIDEO_20S
            durationSeconds >= 15 -> VIDEO_15S
            else -> VIDEO_10S
        }
        val extra = if (resolution == "4K") VIDEO_4K_SURCHARGE else 0
        return base + extra
    }
}

// --- ENUMS & OPTIONS ---

enum class VisualStyleOption(val label: String, val promptModifier: String) {
    REALISTIC("Realistic", "photorealistic 8k cinema photography, natural lighting, shallow depth of field"),
    CINEMATIC("Cinematic", "anamorphic cinema film frame, dramatic moody rim lighting, rich color grade"),
    CARTOON_3D("3D Cartoon", "stylized Pixar-like 3D animated render, soft global illumination, expressive forms"),
    ANIME("Anime", "high-detail modern Japanese anime key visual, cel shading, vibrant atmospheric glow"),
    CYBERPUNK("Cyberpunk", "futuristic neon rain reflections, teal and magenta volumetric light"),
    ARTISTIC("Artistic", "expressive digital oil painting, rich brushwork, museum gallery composition")
}

enum class AspectRatioOption(val wire: String, val label: String, val ratioFloat: Float) {
    RATIO_9_16("9:16", "9:16 Reels", 9f / 16f),
    RATIO_16_9("16:9", "16:9 Cinema", 16f / 9f),
    RATIO_1_1("1:1", "1:1 Square", 1f),
    RATIO_4_3("4:3", "4:3 Classic", 4f / 3f),
    RATIO_3_4("3:4", "3:4 Portrait", 3f / 4f);

    companion object {
        fun fromWire(value: String): AspectRatioOption =
            entries.firstOrNull { it.wire == value } ?: RATIO_9_16
    }
}

enum class VideoFilterPreset(
    val label: String,
    val contrast: Float,
    val brightness: Float,
    val saturation: Float,
    val redScale: Float,
    val greenScale: Float,
    val blueScale: Float
) {
    ORIGINAL("Original", 0f, 0f, 1f, 1f, 1f, 1f),
    CINEMATIC("Cinematic", 0.22f, -0.03f, 1.15f, 1.08f, 1.0f, 0.92f),
    WARM_VINTAGE("Warm Film", 0.14f, 0.04f, 0.90f, 1.14f, 1.02f, 0.84f),
    NOIR("Noir B&W", 0.35f, -0.02f, 0.0f, 1.0f, 1.0f, 1.0f),
    CYBER_NEON("Cyber Neon", 0.28f, 0.0f, 1.35f, 0.96f, 0.95f, 1.18f),
    VIBRANT("Vibrant Pop", 0.18f, 0.05f, 1.30f, 1.04f, 1.04f, 1.04f);

    companion object {
        fun fromName(name: String): VideoFilterPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.label.equals(name, ignoreCase = true) }
                ?: ORIGINAL
    }
}

enum class TransitionPreset(val label: String) {
    NONE("Cut"),
    CROSSFADE("Crossfade"),
    ZOOM_IN("Zoom In"),
    SLIDE("Slide"),
    FLASH("Flash Cut");

    companion object {
        fun fromName(name: String): TransitionPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.label.equals(name, ignoreCase = true) }
                ?: CROSSFADE
    }
}

enum class VoiceStyleOption(val label: String, val pitch: Float, val speechRate: Float) {
    NARRATOR("Studio Narrator", 1.0f, 1.0f),
    ENERGETIC("Energetic Creator", 1.12f, 1.15f),
    CALM("Calm Documentary", 0.92f, 0.90f),
    TRAILER("Epic Trailer", 0.78f, 0.86f)
}

enum class MusicMoodOption(val label: String, val baseFreqHz: Double, val tempoBpm: Int) {
    NONE("No Music", 0.0, 0),
    CINEMATIC_PULSE("Cinematic Pulse", 110.0, 90),
    LOFI_CHILL("Lo-Fi Chill", 146.83, 76),
    CYBER_SYNTH("Cyber Synth", 130.81, 118),
    AMBIENT_DRIFT("Ambient Drift", 98.0, 64)
}

enum class StudioLanguage(
    val code: String,
    val displayName: String,
    val bcp47: String
) {
    ENGLISH("en", "English", "en-US"),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN"),
    SPANISH("es", "Español", "es-ES"),
    FRENCH("fr", "Français", "fr-FR"),
    JAPANESE("ja", "日本語", "ja-JP"),
    ARABIC("ar", "العربية", "ar-SA"),
    PORTUGUESE("pt", "Português", "pt-BR"),
    GERMAN("de", "Deutsch", "de-DE");

    companion object {
        fun fromCode(code: String): StudioLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) || it.displayName.contains(code, ignoreCase = true) }
                ?: ENGLISH
    }
}

// --- EDITOR TIMELINE & STORYBOARD SERIALIZABLE MODELS ---

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val label: String = "Clip",
    val isImage: Boolean = false,
    val originalDurationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val speed: Float = 1.0f
) {
    val effectiveDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(500L)) / speed.coerceIn(0.25f, 4f)).toLong()
}

@Serializable
data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val colorHex: Long = 0xFFFFFFFF,
    val animation: String = "Fade", // Fade | Pop | Slide
    val startMs: Long = 0L,
    val endMs: Long = 4000L
)

@Serializable
data class StickerOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val label: String,
    val startMs: Long = 0L,
    val endMs: Long = 4000L
)

@Serializable
data class CaptionSegment(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long,
    val endMs: Long
)

@Serializable
data class VideoEditorState(
    val clips: List<TimelineClip> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val stickers: List<StickerOverlayItem> = emptyList(),
    val captions: List<CaptionSegment> = emptyList(),
    val filterPreset: String = VideoFilterPreset.ORIGINAL.name,
    val brightnessOffset: Float = 0f,
    val contrastOffset: Float = 0f,
    val saturationScale: Float = 1f,
    val transitionPreset: String = TransitionPreset.CROSSFADE.name,
    val rotationDegrees: Int = 0,
    val aspectRatio: String = AspectRatioOption.RATIO_9_16.wire,
    val backgroundRemovalEnabled: Boolean = false,
    val backgroundBackdropName: String = "Studio Blur",
    val voiceoverScript: String = "",
    val voiceoverLanguageCode: String = "en",
    val voiceStyle: String = VoiceStyleOption.NARRATOR.name,
    val voiceoverAudioPath: String = "",
    val voiceVolume: Float = 1.0f,
    val musicMood: String = MusicMoodOption.NONE.name,
    val customMusicUri: String = "",
    val musicVolume: Float = 0.45f,
    val clipAudioMuted: Boolean = false
)

@Serializable
data class StoryboardScene(
    val sceneNumber: Int,
    val durationSeconds: Int,
    val visualPrompt: String,
    val cameraMotion: String,
    val narrationLine: String,
    val soundEffectCue: String
)

@Serializable
data class VideoStoryboard(
    val title: String,
    val mood: String,
    val musicSuggestion: String,
    val scenes: List<StoryboardScene>
)

@Serializable
data class AutoEditPlan(
    val summary: String,
    val detectedMood: String,
    val filterPreset: String,
    val transitionPreset: String,
    val speedMultiplier: Float,
    val brightnessOffset: Float,
    val contrastOffset: Float,
    val saturationScale: Float,
    val backgroundRemovalRecommended: Boolean,
    val voiceoverLanguageCode: String,
    val voiceStyle: String,
    val voiceoverScript: String,
    val musicMood: String,
    val captions: List<CaptionSegment>,
    val titleOverlay: String
)
