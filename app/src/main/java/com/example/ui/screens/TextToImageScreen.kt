package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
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
import com.example.data.model.AspectRatioOption
import com.example.data.model.CreditCosts
import com.example.data.model.StudioProject
import com.example.data.model.VisualStyleOption
import com.example.ui.components.StudioCreditPill
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingCard
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.viewmodel.TextToImageUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextToImageScreen(
    uiState: TextToImageUiState,
    creditsRemaining: Long,
    isPro: Boolean,
    savedProjects: List<StudioProject>,
    onBack: () -> Unit,
    onOpenPricing: () -> Unit,
    onPromptChange: (String) -> Unit,
    onStyleChange: (VisualStyleOption) -> Unit,
    onAspectChange: (AspectRatioOption) -> Unit,
    onResolutionChange: (String) -> Unit,
    onEditInstructionChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onEditImage: () -> Unit,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onOpenInEditor: (StudioProject) -> Unit,
    onDismissMessages: () -> Unit
) {
    val estimatedCost = CreditCosts.forImage(uiState.resolution)

    Scaffold(
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                title = { Text("Text to Image", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("t2i_back_button")) {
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
                OutlinedTextField(
                    value = uiState.prompt,
                    onValueChange = onPromptChange,
                    label = { Text("Describe your image") },
                    placeholder = { Text("e.g. Futuristic samurai standing under neon cherry blossoms in rain...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("t2i_prompt_input")
                )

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
                                selectedContainerColor = NeonCyan.copy(alpha = 0.25f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("t2i_style_${style.name}")
                        )
                    }
                }

                Text("Aspect Ratio & Resolution", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioOption.entries.forEach { ratio ->
                        FilterChip(
                            selected = uiState.aspectRatio == ratio,
                            onClick = { onAspectChange(ratio) },
                            label = { Text(ratio.wire) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("t2i_aspect_${ratio.wire}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1K", "2K", "4K").forEach { res ->
                        FilterChip(
                            selected = uiState.resolution == res,
                            onClick = { onResolutionChange(res) },
                            label = { Text("$res (${CreditCosts.forImage(res)} cr)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet.copy(alpha = 0.3f),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("t2i_res_$res")
                        )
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

                Button(
                    onClick = onGenerate,
                    enabled = !uiState.isGenerating,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("t2i_generate_button")
                ) {
                    Icon(Icons.Default.Palette, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isGenerating) "Synthesizing Image..." else "Generate Image",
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
                            Text("$estimatedCost", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (uiState.isGenerating) {
                    StudioLoadingCard(
                        title = "Synthesizing high-resolution artwork (up to 45s)...",
                        subtitle = "Model: Gemini Nano Banana 2.1 • ${uiState.resolution}"
                    )
                }

                uiState.generatedBitmap?.let { bmp ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(uiState.aspectRatio.ratioFloat.coerceIn(0.55f, 1.85f))
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "AI Generated Artwork",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Image-to-Image AI Edit Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("AI Image Editor (Refine Generated Image)", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                            OutlinedTextField(
                                value = uiState.editInstruction,
                                onValueChange = onEditInstructionChange,
                                label = { Text("What would you like to change?") },
                                placeholder = { Text("e.g. Add golden hour rim light and floating embers") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("t2i_edit_input")
                            )
                            Button(
                                onClick = onEditImage,
                                enabled = !uiState.isGenerating,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.fillMaxWidth().testTag("t2i_apply_edit_button")
                            ) {
                                Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Apply AI Edit (1 Credit)")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSaveToDevice,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).testTag("t2i_save_gallery_button")
                        ) {
                            Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save PNG")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.weight(1f).testTag("t2i_share_button")
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onGenerate,
                            enabled = !uiState.isGenerating,
                            modifier = Modifier.weight(1f).testTag("t2i_regenerate_button")
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerate")
                        }
                        val matchedProject = savedProjects.firstOrNull { it.id == uiState.savedProjectId }
                        if (matchedProject != null) {
                            Button(
                                onClick = { onOpenInEditor(matchedProject) },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceElevated),
                                modifier = Modifier.weight(1f).testTag("t2i_open_editor_button")
                            ) {
                                Icon(Icons.Default.Tune, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Animate in Editor")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
