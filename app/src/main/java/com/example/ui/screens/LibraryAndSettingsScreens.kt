package com.example.ui.screens

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DownloadRecord
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioProject
import com.example.data.model.UserProfile
import com.example.ui.components.StudioCreditPill
import com.example.ui.components.StudioErrorBanner
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ProjectsScreen(
    projectsState: DataState<List<StudioProject>>,
    onOpenInEditor: (StudioProject) -> Unit,
    onScheduleProject: (StudioProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onGoCreateVideo: () -> Unit,
    onGoCreateImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterType by remember { mutableStateOf("all") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text("My Projects", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "all" to "All",
                    "text_to_video" to "AI Videos",
                    "text_to_image" to "AI Images",
                    "video_edit" to "Edits",
                    "auto_edit" to "Auto Edits"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterType == key,
                        onClick = { filterType = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("projects_filter_$key")
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            when (projectsState) {
                is DataState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricViolet)
                    }
                }
                is DataState.Error -> {
                    StudioErrorBanner(message = projectsState.message, onDismiss = {})
                }
                is DataState.Success -> {
                    val filtered = if (filterType == "all") {
                        projectsState.data
                    } else {
                        projectsState.data.filter { it.projectType == filterType }
                    }
                    if (filtered.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_projects_1796560466789),
                                    contentDescription = "No projects yet",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.height(150.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                )
                                Text("Your Studio Gallery is Empty", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("Create an AI video or artwork and it will sync here automatically.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = onGoCreateVideo, colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)) {
                                        Text("Text to Video")
                                    }
                                    OutlinedButton(onClick = onGoCreateImage) {
                                        Text("Text to Image")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filtered, key = { it.id }) { proj ->
                                ProjectListCard(
                                    project = proj,
                                    onOpen = { onOpenInEditor(proj) },
                                    onSchedule = { onScheduleProject(proj) },
                                    onDelete = { onDeleteProject(proj.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectListCard(
    project: StudioProject,
    onOpen: () -> Unit,
    onSchedule: () -> Unit,
    onDelete: () -> Unit
) {
    val thumbBmp = remember(project.thumbnailPath) {
        val f = File(project.thumbnailPath)
        if (project.thumbnailPath.isNotBlank() && f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF14182B)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp.asImageBitmap(),
                        contentDescription = project.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (project.projectType == "text_to_image") Icons.Default.Palette else Icons.Default.PlayCircle,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.projectType.replace("_", " ").uppercase()} • ${project.aspectRatio} • ${project.resolution}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
                Text(
                    text = "Status: ${project.status} • ${project.creditsUsed} credits",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            if (project.projectType != "text_to_image" && project.localMediaPath.isNotBlank()) {
                IconButton(onClick = onSchedule, modifier = Modifier.testTag("schedule_project_${project.id}")) {
                    Icon(Icons.Default.ScheduleSend, "Schedule social post", tint = EmeraldMint)
                }
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.Default.Edit, "Open in Editor", tint = ElectricViolet)
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_project_${project.id}")) {
                Icon(Icons.Default.Delete, "Delete project", tint = CoralError)
            }
        }
    }
}

@Composable
fun DownloadsScreen(
    downloadsState: DataState<List<DownloadRecord>>,
    onShare: (String, String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text("Download History", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text("All exported MP4 videos and PNG artwork", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(14.dp))

            when (downloadsState) {
                is DataState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan)
                }
                is DataState.Error -> StudioErrorBanner(message = downloadsState.message, onDismiss = {})
                is DataState.Success -> {
                    if (downloadsState.data.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.DownloadDone, null, tint = NeonCyan, modifier = Modifier.size(40.dp))
                                Text("No Exports Yet", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("Exported MP4 videos and saved PNG images appear here for quick sharing.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(downloadsState.data, key = { it.id }) { dl ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(NeonCyan.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(dl.format, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dl.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
                                            Text(
                                                text = "${dl.resolution} • ${(dl.fileSizeBytes / 1024L).coerceAtLeast(1L)} KB • ${if (dl.watermarked) "Watermarked" else "Clean"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val mime = if (dl.mediaType == "image") "image/png" else "video/mp4"
                                                onShare(dl.filePath, mime)
                                            },
                                            modifier = Modifier.testTag("share_download_${dl.id}")
                                        ) {
                                            Icon(Icons.Default.Share, "Share export", tint = NeonCyan)
                                        }
                                        IconButton(
                                            onClick = { onDeleteDownload(dl.id) },
                                            modifier = Modifier.testTag("delete_download_${dl.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, "Remove from history", tint = CoralError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    selectedLanguage: StudioLanguage,
    onLanguageChange: (StudioLanguage) -> Unit,
    onUpdatePrivacy: (String, Boolean, Boolean) -> Unit,
    onOpenPricing: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend () -> Result<Unit>,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var nameInput by remember(userProfile?.displayName) { mutableStateOf(userProfile?.displayName ?: "Creator") }
    var cloudBackup by remember(userProfile?.cloudBackupEnabled) { mutableStateOf(userProfile?.cloudBackupEnabled ?: true) }
    var analyticsOptIn by remember(userProfile?.analyticsEnabled) { mutableStateOf(userProfile?.analyticsEnabled ?: false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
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
            Text("Account & Settings", style = MaterialTheme.typography.headlineMedium, color = Color.White)

            // User Account Card
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(ElectricViolet.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (userProfile?.displayName?.firstOrNull() ?: 'C').uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = NeonCyan
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(userProfile?.displayName ?: "Creator", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(userProfile?.email.orEmpty(), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        StudioCreditPill(
                            credits = userProfile?.creditsRemaining ?: 50L,
                            isPro = userProfile?.isPro == true,
                            onClick = onOpenPricing
                        )
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it; savedBanner = false },
                        label = { Text("Creator Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_name_input")
                    )

                    Button(
                        onClick = onOpenPricing,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier.fillMaxWidth().testTag("settings_manage_plan_button")
                    ) {
                        Icon(Icons.Default.WorkspacePremium, null, tint = AmberGold)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (userProfile?.isPro == true) "Pro Studio Active (500 cr/mo)" else "Free Tier (50 cr/mo) • Upgrade or View Credits",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Language Selection
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, null, tint = NeonCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Language Selection", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.displayName) },
                                modifier = Modifier.testTag("settings_lang_${lang.code}")
                            )
                        }
                    }
                }
            }

            // Privacy Controls
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PrivacyTip, null, tint = EmeraldMint)
                        Spacer(Modifier.width(8.dp))
                        Text("Cloud Storage & Privacy Controls", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cloud Project Sync", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Text("Sync timeline progress & history to Firebase Firestore", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = cloudBackup, onCheckedChange = { cloudBackup = it; savedBanner = false })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Diagnostic Telemetry", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Text("Optional anonymous render crash diagnostics", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = analyticsOptIn, onCheckedChange = { analyticsOptIn = it; savedBanner = false })
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdatePrivacy(nameInput, cloudBackup, analyticsOptIn)
                            savedBanner = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_save_preferences_button")
                    ) {
                        Text(if (savedBanner) "Preferences Saved ✓" else "Save Profile & Privacy Preferences")
                    }
                }
            }

            // Help & Support
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = NeonCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Help & Support", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Text("• AI Generation: Powered by Firebase AI Logic (Gemini 4 Hydrogen & Nano Banana 2.1) with App Check security.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("• Video Rendering: Hardware-accelerated on-device via Jetpack Media3 Transformer (MP4 H.264).", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("• Low-End Devices: Prefer 720p or 1080p export for fastest rendering and lower RAM usage.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("• Support Email: support@aistudio.app", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
            }

            if (deleteError != null) {
                StudioErrorBanner(message = deleteError!!, onDismiss = { deleteError = null })
            }

            // Sign Out & Delete Account
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }

            Button(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = CoralError.copy(alpha = 0.2f), contentColor = CoralError),
                border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_delete_account_button")
            ) {
                Icon(Icons.Default.DeleteForever, null)
                Spacer(Modifier.width(8.dp))
                Text("Delete Account & Personal Data")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteConfirm = false },
            title = { Text("Delete Account & Data?") },
            text = {
                Text("This permanently deletes your cloud projects, download history, credit profile, and local rendered files. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleting = true
                        scope.launch {
                            val res = onDeleteAccount()
                            deleting = false
                            showDeleteConfirm = false
                            if (res.isFailure) {
                                deleteError = res.exceptionOrNull()?.localizedMessage
                                    ?: "Could not delete account. Please sign out and sign back in, then retry."
                            }
                        }
                    },
                    enabled = !deleting,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError)
                ) {
                    Text(if (deleting) "Deleting..." else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }, enabled = !deleting) {
                    Text("Cancel")
                }
            }
        )
    }
}
