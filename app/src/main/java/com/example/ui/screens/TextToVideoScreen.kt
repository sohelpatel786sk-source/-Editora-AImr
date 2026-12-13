package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AspectRatioOption
import com.example.data.model.CreditCosts
import com.example.data.model.MusicMoodOption
import com.example.data.model.StudioProject
import com.example.data.model.VisualStyleOption
import com.example.data.model.VoiceStyleOption
import com.example.ui.components.StudioCreditPill
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingCard
import com.example.ui.components.StudioVideoPlayer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ScenePreview
import com.example.ui.viewmodel.TextToVideoUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextToVideoScreen(
    uiState: TextToVideoUiState,
    creditsRemaining: Long,
    isPro: Boolean,
    savedProjects: List<StudioProject>,
    onBack: () -> Unit,
    onOpenPricing: () -> Unit,
    onPromptChange: (String) -> Unit,
    onCharacterChange: (String) -> Unit,
    onStyleChange: (VisualStyleOption) -> Unit,
    onDurationChange: (Int) -> Unit,
    onAspectChange: (AspectRatioOption) -> Unit,
    onQualityChange: (String) -> Unit,
    onVoiceoverToggle: (Boolean) -> Unit,
    onVoiceStyleChange: (VoiceStyleOption) -> Unit,
    onMusicMoodChange: (MusicMoodOption) -> Unit,
    onGenerate: () -> Unit,
    onRegenerateScene: (Int) -> Unit,
    onExportToDevice: () -> Unit,
    onShare: () -> Unit,
    onOpenInEditor: (StudioProject) -> Unit,
    onScheduleProject: (StudioProject) -> Unit,
    onDismissMessages: () -> Unit
) {
    val estimatedCost = CreditCosts.forVideo(uiState.durationSeconds, uiState.quality)

    Scaffold(
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                title = { Text("Text to Video", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("t2v_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    StudioCreditPill(
                        credits = creditsRemaining,
                        isPro = isPro,
                        onClick = onOpenPricing,
                        modifier = Modifier.padding(end = 12.dp)
                    )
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
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = ElectricViolet.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.4f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Multi-Scene AI Director: Gemini generates your storyboard & consistent character keyframes, synthesized with voiceover & Media3 MP4 rendering.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.prompt,
                    onValueChange = onPromptChange,
                    label = { Text("Describe your video story & scenes") },
                    placeholder = { Text("e.g. An astronaut discovering glowing crystal waterfalls on a misty alien moon...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("t2v_prompt_input")
                )

                OutlinedTextField(
                    value = uiState.characterSheet,
                    onValueChange = onCharacterChange,
                    leadingIcon = { Icon(Icons.Default.Face, null, tint = NeonCyan) },
                    label = { Text("Character Consistency Lock (Optional)") },
                    placeholder = { Text("e.g. Young woman in silver jacket, short blue hair") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("t2v_character_input")
                )

                // Duration & Aspect Ratio
                Text("Duration", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 20).forEach { sec ->
                        FilterChip(
                            selected = uiState.durationSeconds == sec,
                            onClick = { onDurationChange(sec) },
                            label = { Text("${sec}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("t2v_duration_${sec}s")
                        )
                    }
                }

                Text("Aspect Ratio & Quality", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        AspectRatioOption.RATIO_9_16,
                        AspectRatioOption.RATIO_16_9,
                        AspectRatioOption.RATIO_1_1
                    ).forEach { ratio ->
                        FilterChip(
                            selected = uiState.aspectRatio == ratio,
                            onClick = { onAspectChange(ratio) },
                            label = { Text(ratio.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.25f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("t2v_aspect_${ratio.wire}")
                        )
                    }
                    listOf("720p", "1080p", "4K").forEach { q ->
                        FilterChip(
                            selected = uiState.quality == q,
                            onClick = { onQualityChange(q) },
                            label = { Text(q) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet.copy(alpha = 0.3f),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("t2v_quality_$q")
                        )
                    }
                }

                Text("Visual Style", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualStyleOption.entries.forEach { style ->
                        FilterChip(
                            selected = uiState.style == style,
                            onClick = { onStyleChange(style) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("t2v_style_${style.name}")
                        )
                    }
                }

                // Voiceover & Music Settings
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("AI Voiceover & Captions", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text("Auto-narrates each scene with synchronized captions", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = uiState.includeVoiceover,
                                onCheckedChange = onVoiceoverToggle,
                                modifier = Modifier.testTag("t2v_voiceover_switch")
                            )
                        }
                        if (uiState.includeVoiceover) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VoiceStyleOption.entries.forEach { vs ->
                                    FilterChip(
                                        selected = uiState.voiceStyle == vs,
                                        onClick = { onVoiceStyleChange(vs) },
                                        label = { Text(vs.label) }
                                    )
                                }
                            }
                        }
                        Text("Background Music Stem", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MusicMoodOption.entries.forEach { mood ->
                                FilterChip(
                                    selected = uiState.musicMood == mood,
                                    onClick = { onMusicMoodChange(mood) },
                                    label = { Text(mood.label) }
                                )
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
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldMint.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldMint,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Cost Preview & Generate CTA
                Button(
                    onClick = onGenerate,
                    enabled = !uiState.isGenerating,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("t2v_generate_button")
                ) {
                    Icon(Icons.Default.MovieCreation, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isGenerating) "Generating Video..." else "Generate Video",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(color = Color.Black.copy(alpha = 0.3f), shape = RoundedCornerShape(50)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.Bolt, null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                            Text("$estimatedCost", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                        }
                    }
                }

                if (uiState.isGenerating) {
                    StudioLoadingCard(
                        title = uiState.progressLabel.ifBlank { "Generating AI Video..." },
                        progressPercent = uiState.progressPercent
                    )
                }

                // Video Result Preview & Actions
                uiState.renderedVideoFile?.let { mp4File ->
                    Text("Generated Video Preview", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    StudioVideoPlayer(
                        videoUri = Uri.fromFile(mp4File),
                        aspectRatio = uiState.aspectRatio.ratioFloat,
                        captionText = uiState.scenes.firstOrNull()?.narrationLine.orEmpty()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportToDevice,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).testTag("t2v_export_button")
                        ) {
                            Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save MP4")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.weight(1f).testTag("t2v_share_button")
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    val matchedProject = savedProjects.firstOrNull { it.id == uiState.savedProjectId }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onGenerate,
                            enabled = !uiState.isGenerating,
                            modifier = Modifier.weight(1f).testTag("t2v_regenerate_button")
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerate")
                        }
                        if (matchedProject != null) {
                            Button(
                                onClick = { onOpenInEditor(matchedProject) },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceElevated),
                                modifier = Modifier.weight(1f).testTag("t2v_open_editor_button")
                            ) {
                                Icon(Icons.Default.Tune, null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Edit Timeline")
                            }
                        }
                    }
                    if (matchedProject != null) {
                        Button(
                            onClick = { onScheduleProject(matchedProject) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().testTag("t2v_schedule_post_button")
                        ) {
                            Icon(Icons.Default.ScheduleSend, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Schedule Auto-Post to Instagram, TikTok & YouTube", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Scene-by-scene Storyboard Breakdown
                if (uiState.scenes.isNotEmpty()) {
                    Text(
                        text = "Scene-by-Scene Breakdown (${uiState.scenes.size} Scenes)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    uiState.scenes.forEach { scene ->
                        SceneBreakdownCard(
                            scene = scene,
                            isGenerating = uiState.isGenerating,
                            onRegenerate = { onRegenerateScene(scene.sceneNumber) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SceneBreakdownCard(
    scene: ScenePreview,
    isGenerating: Boolean,
    onRegenerate: () -> Unit
) {
    val bmp = remember(scene.imageFile?.absolutePath) {
        scene.imageFile?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Scene ${scene.sceneNumber}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Scene ${scene.sceneNumber} • ${scene.durationSeconds}s • ${scene.cameraMotion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )
                Text(
                    text = scene.narrationLine.ifBlank { scene.visualPrompt },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 2
                )
                Text(
                    text = "SFX: ${scene.soundEffectCue}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            TextButton(
                onClick = onRegenerate,
                enabled = !isGenerating,
                modifier = Modifier.testTag("t2v_regen_scene_${scene.sceneNumber}")
            ) {
                Text("Redo\n(1 cr)", style = MaterialTheme.typography.labelSmall, color = ElectricViolet)
            }
        }
    }
}
