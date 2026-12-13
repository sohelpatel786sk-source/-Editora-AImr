package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CreditCosts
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
import com.example.ui.viewmodel.AutoEditorUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoEditorScreen(
    uiState: AutoEditorUiState,
    creditsRemaining: Long,
    isPro: Boolean,
    onBack: () -> Unit,
    onOpenPricing: () -> Unit,
    onVideoPicked: (Uri) -> Unit,
    onInstructionChange: (String) -> Unit,
    onRunAutoEdit: () -> Unit,
    onFineTuneInEditor: () -> Unit
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onVideoPicked(uri)
    }

    val quickPrompts = listOf(
        "Make my video cinematic, add Hindi voice-over, attractive captions and smooth transitions.",
        "Create an energetic travel reel with vibrant colors, upbeat music, and English captions.",
        "Apply noir film look, slow motion 0.75x, dramatic trailer voiceover, and clean subtitles."
    )

    Scaffold(
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                title = { Text("AI Auto Editor", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("auto_back_button")) {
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
                // Step 1: Upload Video
                Surface(
                    color = StudioSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, if (uiState.sourceUri != null) EmeraldMint else StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                        .testTag("auto_upload_video_box")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bmp = uiState.thumbnailBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Selected video thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(EmeraldMint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CloudUpload, null, tint = EmeraldMint, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.sourceUri != null) "Video Ready (${uiState.sourceDurationMs / 1000}s)" else "Tap to Upload Video",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = if (uiState.sourceUri != null) "Tap to change source video" else "Pick any clip from your device using Photo Picker",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // Step 2: Natural Language Instruction
                OutlinedTextField(
                    value = uiState.instruction,
                    onValueChange = onInstructionChange,
                    label = { Text("Tell AI how to edit your video") },
                    placeholder = { Text("e.g. Make my video cinematic, add Hindi voice-over, attractive captions and smooth transitions.") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("auto_instruction_input")
                )

                Text("Try an example prompt", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEachIndexed { idx, preset ->
                        AssistChip(
                            onClick = { onInstructionChange(preset) },
                            label = {
                                Text(
                                    text = when (idx) {
                                        0 -> "Cinematic + Hindi Voiceover"
                                        1 -> "Vibrant Travel Reel"
                                        else -> "Noir Slow-Mo Trailer"
                                    }
                                )
                            },
                            modifier = Modifier.testTag("auto_preset_$idx")
                        )
                    }
                }

                if (uiState.errorMessage != null) {
                    StudioErrorBanner(message = uiState.errorMessage, onDismiss = { onInstructionChange(uiState.instruction) })
                }

                Button(
                    onClick = onRunAutoEdit,
                    enabled = !uiState.isProcessing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("auto_generate_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isProcessing) "AI Editing..." else "Auto Edit My Video",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(color = Color.Black.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.Bolt, null, modifier = Modifier.size(14.dp))
                            Text("${CreditCosts.AUTO_EDIT}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (uiState.isProcessing) {
                    StudioLoadingCard(
                        title = uiState.progressLabel.ifBlank { "Analyzing video..." },
                        progressPercent = uiState.progressPercent
                    )
                }

                // Results Preview & Fine-Tune Option
                uiState.plan?.let { plan ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("AI Director Plan Applied", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                            Text(plan.summary, style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text(
                                text = "Filter: ${plan.filterPreset} • Transition: ${plan.transitionPreset} • Speed: ${plan.speedMultiplier}x • Music: ${plan.musicMood}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMint
                            )
                            if (plan.voiceoverScript.isNotBlank()) {
                                Text(
                                    text = "Voiceover (${plan.voiceoverLanguageCode.uppercase()}): \"${plan.voiceoverScript}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                uiState.renderedPreviewFile?.let { file ->
                    Text("Edited Preview", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    StudioVideoPlayer(
                        videoUri = Uri.fromFile(file),
                        titleOverlay = uiState.plan?.titleOverlay.orEmpty(),
                        captionText = uiState.plan?.captions?.firstOrNull()?.text.orEmpty()
                    )
                    Button(
                        onClick = onFineTuneInEditor,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auto_fine_tune_button")
                    ) {
                        Icon(Icons.Default.Tune, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Fine-Tune in Pro Video Editor", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
