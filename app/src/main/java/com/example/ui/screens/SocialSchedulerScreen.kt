package com.example.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.OptimalTimeSlot
import com.example.data.model.ScheduledPost
import com.example.data.model.SocialAccount
import com.example.data.model.SocialPlatform
import com.example.data.model.StudioProject
import com.example.ui.components.StudioErrorBanner
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MagentaPulse
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataState
import com.example.ui.viewmodel.SocialComposerUiState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialSchedulerScreen(
    composerState: SocialComposerUiState,
    accountsState: DataState<List<SocialAccount>>,
    postsState: DataState<List<ScheduledPost>>,
    readyVideoProjects: List<StudioProject>,
    isPlatformConfigured: (SocialPlatform) -> Boolean,
    redirectUriFor: (SocialPlatform) -> String,
    onConnectAccount: (SocialPlatform) -> Unit,
    onDisconnectAccount: (SocialPlatform) -> Unit,
    onSelectProjectVideo: (StudioProject) -> Unit,
    onPickDeviceVideo: (Uri) -> Unit,
    onTogglePlatform: (SocialPlatform) -> Unit,
    onTitleChange: (String) -> Unit,
    onCaptionChange: (String) -> Unit,
    onHashtagsChange: (String) -> Unit,
    onVisibilityChange: (String) -> Unit,
    onApplyOptimalSlot: (OptimalTimeSlot) -> Unit,
    onCustomTimeSelected: (Long) -> Unit,
    onGenerateAiCaptionsAndTimes: () -> Unit,
    onScheduleOrPublishNow: (Boolean) -> Unit,
    onCancelPost: (ScheduledPost) -> Unit,
    onDeletePost: (ScheduledPost) -> Unit,
    onDismissMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingPublishNow by remember { mutableStateOf<Boolean?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickDeviceVideo(uri)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val action = pendingPublishNow
        pendingPublishNow = null
        if (action != null) onScheduleOrPublishNow(action)
    }

    fun triggerScheduleWithPermissionCheck(publishNow: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingPublishNow = publishNow
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onScheduleOrPublishNow(publishNow)
    }

    val accounts = (accountsState as? DataState.Success)?.data.orEmpty().associateBy { it.platform }
    val posts = (postsState as? DataState.Success)?.data.orEmpty()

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text("Social Auto-Publisher", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    text = "Connect Instagram, TikTok & YouTube • AI captions, peak timing & background WorkManager publish",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            if (composerState.errorMessage != null) {
                StudioErrorBanner(message = composerState.errorMessage, onDismiss = onDismissMessages)
            }
            if (composerState.statusMessage != null) {
                Surface(
                    color = EmeraldMint.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, EmeraldMint.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = composerState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldMint,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 1. Connected Social Accounts
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Connected Social Accounts", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    SocialPlatform.entries.forEach { platform ->
                        val account = accounts[platform.wire]
                        val isConnected = account?.connected == true
                        val configured = isPlatformConfigured(platform)
                        val isConnecting = composerState.connectingPlatform == platform
                        val accent = when (platform) {
                            SocialPlatform.INSTAGRAM -> MagentaPulse
                            SocialPlatform.TIKTOK -> NeonCyan
                            SocialPlatform.YOUTUBE -> CoralError
                        }

                        Surface(
                            color = Color(0xFF141728),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (isConnected) EmeraldMint.copy(alpha = 0.45f) else StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = platform.displayName.take(2).uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(platform.displayName, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        if (isConnected) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(Icons.Default.CheckCircle, "Connected", tint = EmeraldMint, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isConnected -> "${account?.handle} • ${platform.formatTag}"
                                            !configured -> "OAuth key missing in Secrets panel • Redirect: ${redirectUriFor(platform)}"
                                            else -> "Best windows: ${platform.defaultBestWindow}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isConnected) EmeraldMint else TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isConnecting) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = NeonCyan)
                                } else if (isConnected) {
                                    IconButton(
                                        onClick = { onDisconnectAccount(platform) },
                                        modifier = Modifier.testTag("disconnect_${platform.wire}_btn")
                                    ) {
                                        Icon(Icons.Default.LinkOff, "Disconnect ${platform.displayName}", tint = CoralError)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onConnectAccount(platform) },
                                        modifier = Modifier.testTag("connect_${platform.wire}_btn")
                                    ) {
                                        Icon(Icons.Default.Link, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Connect")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Compose & Schedule Video Post
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Schedule New Video Post", style = MaterialTheme.typography.titleMedium, color = Color.White)

                    // Video source selector
                    Text("1. Select Finalized AI Studio Video", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                    if (readyVideoProjects.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            readyVideoProjects.forEach { proj ->
                                val selected = composerState.selectedProjectId == proj.id ||
                                    (composerState.selectedMediaPath.isNotBlank() && composerState.selectedMediaPath == proj.localMediaPath)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectProjectVideo(proj) },
                                    leadingIcon = { Icon(Icons.Default.Movie, null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(proj.title.take(22), maxLines = 1) },
                                    modifier = Modifier.testTag("select_sched_project_${proj.id}")
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val fileName = composerState.selectedMediaPath.takeIf { it.isNotBlank() }?.let { File(it).name }
                            ?: "No video selected yet"
                        Text(
                            text = "File: $fileName",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (composerState.selectedMediaPath.isNotBlank()) EmeraldMint else TextSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(
                            onClick = {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            modifier = Modifier.testTag("scheduler_pick_video_btn")
                        ) {
                            Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Video")
                        }
                    }

                    // Target Platforms
                    Text("2. Destination Platforms", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SocialPlatform.entries.forEach { platform ->
                            val selected = platform in composerState.selectedPlatforms
                            FilterChip(
                                selected = selected,
                                onClick = { onTogglePlatform(platform) },
                                label = { Text(platform.displayName) },
                                modifier = Modifier.testTag("target_platform_${platform.wire}")
                            )
                        }
                    }

                    // AI Caption & Optimal Time Generator
                    Button(
                        onClick = onGenerateAiCaptionsAndTimes,
                        enabled = !composerState.isGeneratingAi,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet.copy(alpha = 0.25f), contentColor = Color.White),
                        border = BorderStroke(1.dp, ElectricViolet),
                        modifier = Modifier.fillMaxWidth().testTag("ai_generate_caption_time_btn")
                    ) {
                        if (composerState.isGeneratingAi) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NeonCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Gemini is crafting captions & peak times...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("AI Write Caption, Hashtags & Peak Posting Times")
                        }
                    }

                    OutlinedTextField(
                        value = composerState.videoTitle,
                        onValueChange = onTitleChange,
                        label = { Text("Video Title (YouTube & Queue)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scheduler_title_input")
                    )

                    OutlinedTextField(
                        value = composerState.caption,
                        onValueChange = onCaptionChange,
                        label = { Text("Post Caption / Description") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("scheduler_caption_input")
                    )

                    OutlinedTextField(
                        value = composerState.hashtags,
                        onValueChange = onHashtagsChange,
                        label = { Text("Hashtags") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scheduler_hashtags_input")
                    )

                    // Visibility
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { (key, label) ->
                            FilterChip(
                                selected = composerState.visibility == key,
                                onClick = { onVisibilityChange(key) },
                                label = { Text(label) }
                            )
                        }
                    }

                    // Optimal Posting Times
                    Text("3. Optimal Posting Time", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                    if (composerState.aiSlots.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            composerState.aiSlots.forEachIndexed { idx, slot ->
                                Surface(
                                    color = Color(0xFF141728),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (composerState.optimalSlotLabel.startsWith(slot.label)) NeonCyan else StudioBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onApplyOptimalSlot(slot) }
                                        .testTag("optimal_slot_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Schedule, null, tint = AmberGold, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(slot.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                            Text(slot.rationale, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        }
                                        Surface(
                                            color = EmeraldMint.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "${slot.engagementScore}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldMint,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val fmt = remember { SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()) }
                    Surface(
                        color = Color(0xFF141728),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fmt.format(Date(composerState.scheduledAtEpochMs)),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = composerState.optimalSlotLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeonCyan
                                )
                            }
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.testTag("pick_custom_datetime_btn")
                            ) {
                                Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Change")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { triggerScheduleWithPermissionCheck(publishNow = false) },
                            enabled = !composerState.isScheduling,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("schedule_auto_publish_btn")
                        ) {
                            Icon(Icons.Default.ScheduleSend, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Schedule Auto-Post", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { triggerScheduleWithPermissionCheck(publishNow = true) },
                            enabled = !composerState.isScheduling,
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("publish_now_btn")
                        ) {
                            Icon(Icons.Default.RocketLaunch, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Post Now")
                        }
                    }
                }
            }

            // 3. Scheduled & Published Queue
            Text("Scheduled & Published Queue (${posts.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)

            if (posts.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.PlayCircle, null, tint = NeonCyan, modifier = Modifier.size(34.dp))
                        Text("No Scheduled Posts Yet", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(
                            text = "Select a rendered video above, pick an AI optimal slot, and schedule automatic publishing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                val queueFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
                posts.forEach { post ->
                    ScheduledPostCard(
                        post = post,
                        formattedTime = queueFmt.format(Date(post.scheduledAtEpochMs)),
                        onCancel = { onCancelPost(post) },
                        onDelete = { onDeletePost(post) }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = composerState.scheduledAtEpochMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                        val pickedDateMs = dateState.selectedDateMillis ?: composerState.scheduledAtEpochMs
                        val cal = Calendar.getInstance().apply { timeInMillis = composerState.scheduledAtEpochMs }
                        TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                                    timeInMillis = pickedDateMs
                                }
                                val localCal = Calendar.getInstance().apply {
                                    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                }
                                onCustomTimeSelected(localCal.timeInMillis)
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                        ).show()
                    }
                ) {
                    Text("Pick Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }
}

@Composable
private fun ScheduledPostCard(
    post: ScheduledPost,
    formattedTime: String,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (post.status) {
        "published" -> EmeraldMint
        "publishing" -> NeonCyan
        "scheduled" -> ElectricViolet
        "partial" -> AmberGold
        else -> CoralError
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth().testTag("scheduled_post_${post.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(post.videoTitle, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "$formattedTime • ${post.platforms.joinToString(" + ") { it.replaceFirstChar { c -> c.uppercase() } }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = post.status.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (post.caption.isNotBlank()) {
                Text(
                    text = post.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (post.publishResultsJson.isNotBlank() && post.publishResultsJson != "{}") {
                Text(
                    text = "Result: ${post.publishResultsJson}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (post.status == "published") EmeraldMint else AmberGold
                )
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (post.status == "scheduled") {
                    TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_post_${post.id}")) {
                        Icon(Icons.Default.Cancel, null, tint = AmberGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel", color = AmberGold)
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_post_${post.id}")) {
                    Icon(Icons.Default.Delete, "Delete scheduled post", tint = CoralError)
                }
            }
        }
    }
}
