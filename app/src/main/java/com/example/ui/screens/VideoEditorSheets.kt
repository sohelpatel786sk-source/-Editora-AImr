package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CaptionSegment
import com.example.data.model.StudioLanguage
import com.example.data.model.VoiceStyleOption
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.VideoEditorUiState
import java.io.File

@Composable
fun VoiceAndCaptionsPanel(
    uiState: VideoEditorUiState,
    defaultLanguage: StudioLanguage,
    onGenerateVoiceover: (topicOrScript: String, lang: StudioLanguage, style: VoiceStyleOption, exactScript: Boolean) -> Unit,
    onAddOrUpdateCaption: (CaptionSegment) -> Unit,
    onRemoveCaption: (String) -> Unit
) {
    val context = LocalContext.current
    var scriptInput by remember(uiState.editorState.voiceoverScript) {
        mutableStateOf(uiState.editorState.voiceoverScript)
    }
    var selectedLang by remember {
        mutableStateOf(StudioLanguage.fromCode(uiState.editorState.voiceoverLanguageCode).takeIf {
            uiState.editorState.voiceoverLanguageCode.isNotBlank()
        } ?: defaultLanguage)
    }
    var selectedVoiceStyle by remember { mutableStateOf(VoiceStyleOption.NARRATOR) }
    var exactMode by remember { mutableStateOf(false) }
    var isListeningMic by remember { mutableStateOf(false) }
    var micStatus by remember { mutableStateOf<String?>(null) }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        onDispose { speechRecognizer?.destroy() }
    }

    fun startSpeechDictation() {
        val sr = speechRecognizer ?: run {
            micStatus = "Speech recognition service is unavailable on this device."
            return
        }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListeningMic = true; micStatus = "Listening..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListeningMic = false }
            override fun onError(error: Int) { isListeningMic = false; micStatus = "Speech input ended (code $error)." }
            override fun onResults(results: Bundle?) {
                isListeningMic = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    scriptInput = if (scriptInput.isBlank()) text else "$scriptInput $text"
                    micStatus = "Transcribed!"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLang.bcp47)
        }
        sr.startListening(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startSpeechDictation()
        else micStatus = "Microphone permission denied. Type your script below instead."
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("AI Voiceover & Multilingual Captions", style = MaterialTheme.typography.titleSmall, color = Color.White)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = selectedLang == lang,
                    onClick = { selectedLang = lang },
                    label = { Text(lang.displayName) }
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceStyleOption.entries.forEach { vs ->
                FilterChip(
                    selected = selectedVoiceStyle == vs,
                    onClick = { selectedVoiceStyle = vs },
                    label = { Text(vs.label) }
                )
            }
        }

        OutlinedTextField(
            value = scriptInput,
            onValueChange = { scriptInput = it },
            label = { Text("Topic or exact voiceover script") },
            placeholder = { Text("e.g. Travel reel in Manali mountains OR paste exact narration...") },
            minLines = 2,
            maxLines = 4,
            trailingIcon = {
                IconButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) startSpeechDictation()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("editor_speech_to_text_button")
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Speech to Text",
                        tint = if (isListeningMic) CoralError else NeonCyan
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("editor_voice_script_input")
        )

        if (micStatus != null) {
            Text(micStatus!!, style = MaterialTheme.typography.bodySmall, color = NeonCyan)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Use exact text (disable AI rewrite)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Switch(checked = exactMode, onCheckedChange = { exactMode = it })
        }

        Button(
            onClick = { onGenerateVoiceover(scriptInput, selectedLang, selectedVoiceStyle, exactMode) },
            enabled = !uiState.isGeneratingVoice,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
            modifier = Modifier.fillMaxWidth().testTag("editor_generate_voice_button")
        ) {
            Icon(Icons.Default.RecordVoiceOver, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (uiState.isGeneratingVoice) "Synthesizing Voice & Captions..." else "Generate Voiceover & Captions (1 cr)")
        }

        // Subtitle Timing & Manual Editing
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitles (${uiState.editorState.captions.size})", style = MaterialTheme.typography.titleSmall, color = Color.White)
            OutlinedButton(
                onClick = {
                    val lastEnd = uiState.editorState.captions.maxOfOrNull { it.endMs } ?: 0L
                    onAddOrUpdateCaption(
                        CaptionSegment(text = "New subtitle line", startMs = lastEnd, endMs = lastEnd + 2000L)
                    )
                },
                modifier = Modifier.testTag("editor_add_caption_button")
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Caption")
            }
        }

        uiState.editorState.captions.forEach { cap ->
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cap.text,
                            onValueChange = { onAddOrUpdateCaption(cap.copy(text = it)) },
                            singleLine = true,
                            label = { Text("${cap.startMs / 1000f}s - ${cap.endMs / 1000f}s") },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onRemoveCaption(cap.id) }) {
                            Icon(Icons.Default.Delete, "Remove caption", tint = CoralError)
                        }
                    }
                    Slider(
                        value = (cap.startMs / 1000f).coerceIn(0f, 30f),
                        onValueChange = { sec ->
                            val start = (sec * 1000L).toLong()
                            val dur = (cap.endMs - cap.startMs).coerceAtLeast(800L)
                            onAddOrUpdateCaption(cap.copy(startMs = start, endMs = start + dur))
                        },
                        valueRange = 0f..30f
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportVideoSheet(
    uiState: VideoEditorUiState,
    isPro: Boolean,
    onExport: (resolution: String, watermarked: Boolean) -> Unit,
    onShare: (File) -> Unit,
    onScheduleExported: (File) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRes by remember { mutableStateOf("1080p") }
    var qualityLabel by remember { mutableStateOf("High") }
    var removeWatermark by remember(isPro) { mutableStateOf(isPro) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Export MP4 Video", style = MaterialTheme.typography.headlineSmall, color = Color.White)

            Text("Resolution", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("720p", "1080p", "4K").forEach { res ->
                    FilterChip(
                        selected = selectedRes == res,
                        onClick = { selectedRes = res },
                        label = { Text(res) },
                        modifier = Modifier.testTag("export_res_$res")
                    )
                }
            }

            Text("Export Quality Preset", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Standard", "High", "Ultra").forEach { q ->
                    FilterChip(
                        selected = qualityLabel == q,
                        onClick = { qualityLabel = q },
                        label = { Text(q) }
                    )
                }
            }

            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Watermark-Free Export", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(
                            text = if (isPro) "Pro Plan active: Clean export enabled" else "Free tier includes subtle corner mark unless Pro active",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isPro) EmeraldMint else AmberGold
                        )
                    }
                    Switch(
                        checked = removeWatermark,
                        enabled = isPro,
                        onCheckedChange = { removeWatermark = it }
                    )
                }
            }

            if (uiState.isExporting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Rendering $selectedRes ($qualityLabel) MP4... ${uiState.exportProgress}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                    LinearProgressIndicator(
                        progress = { uiState.exportProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = ElectricViolet
                    )
                }
            }

            Button(
                onClick = { onExport(selectedRes, !removeWatermark) },
                enabled = !uiState.isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("confirm_export_mp4_button")
            ) {
                Icon(Icons.Default.Download, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (uiState.isExporting) "Exporting..." else "Export $selectedRes MP4 to Device",
                    fontWeight = FontWeight.Bold
                )
            }

            uiState.exportedFile?.let { file ->
                OutlinedButton(
                    onClick = { onShare(file) },
                    modifier = Modifier.fillMaxWidth().testTag("share_exported_mp4_button")
                ) {
                    Icon(Icons.Default.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share to Instagram, YouTube & More")
                }
                Button(
                    onClick = {
                        onDismiss()
                        onScheduleExported(file)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.fillMaxWidth().testTag("schedule_exported_mp4_button")
                ) {
                    Icon(Icons.Default.ScheduleSend, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Schedule Auto-Publish")
                }
            }
        }
    }
}
