package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AspectRatioOption
import com.example.data.model.CaptionSegment
import com.example.data.model.MusicMoodOption
import com.example.data.model.StudioLanguage
import com.example.data.model.TransitionPreset
import com.example.data.model.VideoFilterPreset
import com.example.data.model.VoiceStyleOption
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioVideoPlayer
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MagentaPulse
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.VideoEditorUiState
import java.io.File

private enum class EditorToolTab(val label: String, val icon: ImageVector) {
    CLIPS("Clips & Trim", Icons.Default.ContentCut),
    FILTERS("Filters", Icons.Default.FilterVintage),
    TRANSFORM("Crop & FX", Icons.Default.Crop),
    TEXT("Text & Stickers", Icons.Default.TextFields),
    VOICE("AI Voice & CC", Icons.Default.RecordVoiceOver),
    MUSIC("Music & Mix", Icons.Default.MusicNote)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    uiState: VideoEditorUiState,
    isPro: Boolean,
    defaultLanguage: StudioLanguage,
    onBack: () -> Unit,
    onAddClip: (Uri, Boolean) -> Unit,
    onSelectClip: (Int) -> Unit,
    onUpdateTrim: (Int, Long, Long) -> Unit,
    onUpdateSpeed: (Int, Float) -> Unit,
    onSplitClip: () -> Unit,
    onRemoveClip: (Int) -> Unit,
    onFilterChange: (VideoFilterPreset) -> Unit,
    onColorAdjust: (Float, Float, Float) -> Unit,
    onTransitionChange: (TransitionPreset) -> Unit,
    onRotate90: () -> Unit,
    onAspectChange: (AspectRatioOption) -> Unit,
    onToggleBgRemoval: (Boolean, String) -> Unit,
    onAddTextOverlay: (String, Long, String) -> Unit,
    onRemoveTextOverlay: (String) -> Unit,
    onAddSticker: (String, String) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onGenerateVoiceover: (String, StudioLanguage, VoiceStyleOption, Boolean) -> Unit,
    onAddOrUpdateCaption: (CaptionSegment) -> Unit,
    onRemoveCaption: (String) -> Unit,
    onAudioUpdate: (MusicMoodOption?, String?, Float?, Float?, Boolean?) -> Unit,
    onTitleChange: (String) -> Unit,
    onSaveCloud: () -> Unit,
    onExportVideo: (String, Boolean) -> Unit,
    onShareExported: (File) -> Unit,
    onScheduleExported: (File) -> Unit,
    onDismissMessages: () -> Unit
) {
    var activeTab by remember { mutableStateOf(EditorToolTab.CLIPS) }
    var showExportSheet by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAddClip(uri, false)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAddClip(uri, true)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAudioUpdate(null, uri.toString(), null, null, null)
    }

    val selectedClip = uiState.editorState.clips.getOrNull(uiState.selectedClipIndex)
    val filterPreset = VideoFilterPreset.fromName(uiState.editorState.filterPreset)
    val tintOverlay = when (filterPreset) {
        VideoFilterPreset.CINEMATIC -> Color(0x2606B6D4)
        VideoFilterPreset.WARM_VINTAGE -> Color(0x2EF59E0B)
        VideoFilterPreset.CYBER_NEON -> Color(0x2E8B5CF6)
        VideoFilterPreset.NOIR -> Color(0x55111111)
        VideoFilterPreset.VIBRANT -> Color(0x18EC4899)
        else -> Color.Transparent
    }

    Scaffold(
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onSaveCloud, modifier = Modifier.testTag("editor_cloud_save_button")) {
                        Icon(Icons.Default.CloudDone, "Save progress to cloud", tint = NeonCyan)
                    }
                    Button(
                        onClick = { showExportSheet = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 10.dp).testTag("editor_open_export_button")
                    ) {
                        Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export", style = MaterialTheme.typography.labelLarge)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = StudioSurface,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Stage / Preview Area
                if (selectedClip != null && !selectedClip.isImage) {
                    StudioVideoPlayer(
                        videoUri = Uri.parse(selectedClip.uriString),
                        aspectRatio = AspectRatioOption.fromWire(uiState.editorState.aspectRatio).ratioFloat,
                        playbackSpeed = selectedClip.speed,
                        filterOverlayColor = tintOverlay,
                        titleOverlay = uiState.editorState.textOverlays.firstOrNull()?.text.orEmpty(),
                        captionText = uiState.editorState.captions.firstOrNull()?.text.orEmpty(),
                        stickerEmoji = uiState.editorState.stickers.firstOrNull()?.emoji.orEmpty(),
                        backgroundRemovalActive = uiState.editorState.backgroundRemovalEnabled
                    )
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (selectedClip != null) "Image Clip Loaded: ${selectedClip.label}" else "Import Video or Photo Clips",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Use the zero-permission Android Photo Picker to add clips to your multi-track timeline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier.testTag("editor_pick_video_button")
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Video")
                                }
                                OutlinedButton(
                                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    modifier = Modifier.testTag("editor_pick_image_button")
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Image")
                                }
                            }
                        }
                    }
                }

                if (uiState.errorMessage != null) {
                    StudioErrorBanner(message = uiState.errorMessage, onDismiss = onDismissMessages)
                }
                if (uiState.statusMessage != null) {
                    Surface(
                        color = EmeraldMint.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmeraldMint.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldMint,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                }

                // Multi-Layer Visual Timeline
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Multi-Layer Timeline", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            Text(
                                text = "${uiState.editorState.clips.sumOf { it.effectiveDurationMs } / 1000.0}s • ${uiState.editorState.aspectRatio} • ${uiState.editorState.rotationDegrees}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }

                        // Track 1: Video / Image Clips
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            uiState.editorState.clips.forEachIndexed { idx, clip ->
                                val isSel = idx == uiState.selectedClipIndex
                                Surface(
                                    color = if (isSel) ElectricViolet.copy(alpha = 0.35f) else StudioSurfaceHighest,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (isSel) NeonCyan else StudioBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectClip(idx) }
                                        .testTag("timeline_clip_$idx")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "${clip.label} (${clip.effectiveDurationMs / 1000}s • ${clip.speed}x)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                modifier = Modifier.height(34.dp).testTag("timeline_add_clip_button")
                            ) {
                                Text("+ Video", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // Track 2: Overlays & Captions summary lanes
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TimelineBadgeLane(
                                label = "Titles: ${uiState.editorState.textOverlays.size}",
                                color = MagentaPulse,
                                modifier = Modifier.weight(1f)
                            )
                            TimelineBadgeLane(
                                label = "CC: ${uiState.editorState.captions.size}",
                                color = Color(0xFFFDE047),
                                modifier = Modifier.weight(1f)
                            )
                            TimelineBadgeLane(
                                label = if (uiState.editorState.voiceoverAudioPath.isNotBlank()) "Voice: Ready" else "Voice: None",
                                color = NeonCyan,
                                modifier = Modifier.weight(1f)
                            )
                            TimelineBadgeLane(
                                label = "Music: ${uiState.editorState.musicMood.take(6)}",
                                color = EmeraldMint,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // CapCut/VN style Bottom Tool Deck Tabs
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorToolTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            leadingIcon = { Icon(tab.icon, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("editor_tab_${tab.name}")
                        )
                    }
                }

                // Active Tool Panel
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (activeTab) {
                            EditorToolTab.CLIPS -> {
                                OutlinedTextField(
                                    value = uiState.title,
                                    onValueChange = onTitleChange,
                                    label = { Text("Project Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (selectedClip != null) {
                                    val maxSec = (selectedClip.originalDurationMs / 1000f).coerceAtLeast(1f)
                                    Text(
                                        text = "Trim ${selectedClip.label}: ${selectedClip.trimStartMs / 1000f}s to ${selectedClip.trimEndMs / 1000f}s",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text("Start Trim", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Slider(
                                        value = (selectedClip.trimStartMs / 1000f).coerceIn(0f, maxSec),
                                        onValueChange = { s ->
                                            val startMs = (s * 1000L).toLong()
                                            onUpdateTrim(uiState.selectedClipIndex, startMs, selectedClip.trimEndMs.coerceAtLeast(startMs + 500L))
                                        },
                                        valueRange = 0f..maxSec
                                    )
                                    Text("End Trim", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Slider(
                                        value = (selectedClip.trimEndMs / 1000f).coerceIn(0.5f, maxSec),
                                        onValueChange = { e ->
                                            val endMs = (e * 1000L).toLong()
                                            onUpdateTrim(uiState.selectedClipIndex, selectedClip.trimStartMs.coerceAtMost(endMs - 500L), endMs)
                                        },
                                        valueRange = 0.5f..maxSec
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Speed, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Clip Speed: ${selectedClip.speed}x", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f).forEach { sp ->
                                            FilterChip(
                                                selected = selectedClip.speed == sp,
                                                onClick = { onUpdateSpeed(uiState.selectedClipIndex, sp) },
                                                label = { Text("${sp}x") },
                                                modifier = Modifier.testTag("editor_speed_$sp")
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = onSplitClip,
                                            modifier = Modifier.weight(1f).testTag("editor_split_clip_button")
                                        ) {
                                            Icon(Icons.Default.ContentCut, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Split Clip")
                                        }
                                        OutlinedButton(
                                            onClick = { onRemoveClip(uiState.selectedClipIndex) },
                                            modifier = Modifier.weight(1f).testTag("editor_delete_clip_button")
                                        ) {
                                            Icon(Icons.Default.Delete, null, tint = CoralError, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Remove", color = CoralError)
                                        }
                                    }
                                } else {
                                    Text("Select or import a clip above to trim, split, merge, or adjust speed.", color = TextSecondary)
                                }
                            }

                            EditorToolTab.FILTERS -> {
                                Text("Filters & Color Grading", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VideoFilterPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = filterPreset == preset,
                                            onClick = { onFilterChange(preset) },
                                            label = { Text(preset.label) },
                                            modifier = Modifier.testTag("editor_filter_${preset.name}")
                                        )
                                    }
                                }
                                Text("Brightness (${String.format("%.2f", uiState.editorState.brightnessOffset)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = uiState.editorState.brightnessOffset,
                                    onValueChange = { b -> onColorAdjust(b, uiState.editorState.contrastOffset, uiState.editorState.saturationScale) },
                                    valueRange = -0.4f..0.4f
                                )
                                Text("Contrast (${String.format("%.2f", uiState.editorState.contrastOffset)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = uiState.editorState.contrastOffset,
                                    onValueChange = { c -> onColorAdjust(uiState.editorState.brightnessOffset, c, uiState.editorState.saturationScale) },
                                    valueRange = -0.4f..0.5f
                                )
                                Text("Saturation (${String.format("%.2f", uiState.editorState.saturationScale)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = uiState.editorState.saturationScale,
                                    onValueChange = { s -> onColorAdjust(uiState.editorState.brightnessOffset, uiState.editorState.contrastOffset, s) },
                                    valueRange = 0f..1.8f
                                )
                            }

                            EditorToolTab.TRANSFORM -> {
                                Text("Crop, Aspect Ratio & Rotate", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AspectRatioOption.entries.forEach { ratio ->
                                        FilterChip(
                                            selected = uiState.editorState.aspectRatio == ratio.wire,
                                            onClick = { onAspectChange(ratio) },
                                            label = { Text(ratio.label) }
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onRotate90,
                                    modifier = Modifier.testTag("editor_rotate_button")
                                ) {
                                    Icon(Icons.Default.RotateRight, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Rotate 90° (Current: ${uiState.editorState.rotationDegrees}°)")
                                }
                                Text("Clip Transitions", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TransitionPreset.entries.forEach { tr ->
                                        FilterChip(
                                            selected = uiState.editorState.transitionPreset == tr.name,
                                            onClick = { onTransitionChange(tr) },
                                            label = { Text(tr.label) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.AutoFixHigh, null, tint = EmeraldMint, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("AI Background Removal", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        }
                                        Text("Isolates main subject with studio backdrop matte", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    Switch(
                                        checked = uiState.editorState.backgroundRemovalEnabled,
                                        onCheckedChange = { onToggleBgRemoval(it, uiState.editorState.backgroundBackdropName) },
                                        modifier = Modifier.testTag("editor_bg_removal_switch")
                                    )
                                }
                            }

                            EditorToolTab.TEXT -> {
                                var titleInput by remember { mutableStateOf("") }
                                var animStyle by remember { mutableStateOf("Pop") }
                                Text("Animated Titles & Overlays", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                OutlinedTextField(
                                    value = titleInput,
                                    onValueChange = { titleInput = it },
                                    label = { Text("Title or headline text") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("editor_title_overlay_input")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Fade", "Pop", "Slide").forEach { anim ->
                                        FilterChip(
                                            selected = animStyle == anim,
                                            onClick = { animStyle = anim },
                                            label = { Text(anim) }
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        onAddTextOverlay(titleInput, 0xFFFFFFFF, animStyle)
                                        titleInput = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier.testTag("editor_add_title_button")
                                ) {
                                    Text("Add Animated Title")
                                }
                                uiState.editorState.textOverlays.forEach { ov ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("• \"${ov.text}\" (${ov.animation})", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                        IconButton(onClick = { onRemoveTextOverlay(ov.id) }) {
                                            Icon(Icons.Default.Delete, "Delete title", tint = CoralError)
                                        }
                                    }
                                }
                                Text("Stickers", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("🔥" to "Fire", "✨" to "Sparkle", "🎬" to "Cinema", "🚀" to "Launch", "❤️" to "Love", "⚡" to "Energy").forEach { (emoji, lbl) ->
                                        OutlinedButton(onClick = { onAddSticker(emoji, lbl) }) {
                                            Text("$emoji $lbl")
                                        }
                                    }
                                }
                                uiState.editorState.stickers.forEach { st ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Sticker: ${st.emoji} ${st.label}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                        IconButton(onClick = { onRemoveSticker(st.id) }) {
                                            Icon(Icons.Default.Delete, "Remove sticker", tint = CoralError)
                                        }
                                    }
                                }
                            }

                            EditorToolTab.VOICE -> {
                                VoiceAndCaptionsPanel(
                                    uiState = uiState,
                                    defaultLanguage = defaultLanguage,
                                    onGenerateVoiceover = onGenerateVoiceover,
                                    onAddOrUpdateCaption = onAddOrUpdateCaption,
                                    onRemoveCaption = onRemoveCaption
                                )
                            }

                            EditorToolTab.MUSIC -> {
                                Text("Audio & Background Music", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                val currentMood = MusicMoodOption.entries.firstOrNull { it.name == uiState.editorState.musicMood } ?: MusicMoodOption.NONE
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MusicMoodOption.entries.forEach { mood ->
                                        FilterChip(
                                            selected = currentMood == mood,
                                            onClick = { onAudioUpdate(mood, "", null, null, null) },
                                            label = { Text(mood.label) }
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                    modifier = Modifier.testTag("editor_pick_audio_button")
                                ) {
                                    Icon(Icons.Default.AudioFile, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import Custom Audio Track")
                                }
                                Text("Music Volume (${(uiState.editorState.musicVolume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = uiState.editorState.musicVolume,
                                    onValueChange = { onAudioUpdate(null, null, it, null, null) }
                                )
                                Text("Voiceover Volume (${(uiState.editorState.voiceVolume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = uiState.editorState.voiceVolume,
                                    onValueChange = { onAudioUpdate(null, null, null, it, null) }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Mute Original Video Audio", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                    Switch(
                                        checked = uiState.editorState.clipAudioMuted,
                                        onCheckedChange = { onAudioUpdate(null, null, null, null, it) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showExportSheet) {
        ExportVideoSheet(
            uiState = uiState,
            isPro = isPro,
            onExport = onExportVideo,
            onShare = onShareExported,
            onScheduleExported = onScheduleExported,
            onDismiss = { showExportSheet = false }
        )
    }
}

@Composable
private fun TimelineBadgeLane(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}
