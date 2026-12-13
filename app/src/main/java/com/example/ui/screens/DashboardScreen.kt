package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioProject
import com.example.data.model.UserProfile
import com.example.ui.components.StudioCreditPill
import com.example.ui.i18n.LocalizedLabels
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MagentaPulse
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataState
import java.io.File

@Composable
fun DashboardScreen(
    labels: LocalizedLabels,
    userProfile: UserProfile?,
    projectsState: DataState<List<StudioProject>>,
    selectedLanguage: StudioLanguage,
    onOpenTextToVideo: () -> Unit,
    onOpenTextToImage: () -> Unit,
    onOpenVideoEditor: () -> Unit,
    onOpenAutoEditor: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPricing: () -> Unit,
    onOpenProjectInEditor: (StudioProject) -> Unit,
    modifier: Modifier = Modifier
) {
    val projects = (projectsState as? DataState.Success)?.data.orEmpty()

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
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_icon_fg_1796560465995),
                        contentDescription = "AI Studio Logo",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = labels.appTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Hi, ${userProfile?.displayName ?: "Creator"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioCreditPill(
                        credits = userProfile?.creditsRemaining ?: 50L,
                        isPro = userProfile?.isPro == true,
                        onClick = onOpenPricing
                    )
                    Surface(
                        shape = CircleShape,
                        color = StudioSurfaceElevated,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSettings)
                            .testTag("dashboard_settings_avatar")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (userProfile?.displayName?.firstOrNull() ?: 'A').uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = NeonCyan
                            )
                        }
                    }
                }
            }

            // Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenAutoEditor)
                    .testTag("dashboard_hero_banner")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_studio_1796560466377),
                    contentDescription = "AI Studio Hero",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(StudioObsidian.copy(alpha = 0.88f), StudioObsidian.copy(alpha = 0.35f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = ElectricViolet.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = if (userProfile?.isPro == true) "PRO STUDIO ACTIVE" else "FREE TIER • 50 CREDITS/MO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Turn Ideas Into Cinema in Seconds",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Tap to launch AI Auto Editor or pick a studio tool below",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // 4 Large Studio Action Cards (2x2 Grid)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrimaryStudioTile(
                        title = labels.textToVideoTitle,
                        subtitle = labels.textToVideoDesc,
                        badge = "10s–20s • 4K",
                        icon = Icons.Default.MovieCreation,
                        gradient = listOf(Color(0xFF5B21B6), Color(0xFF1E1B4B)),
                        accent = Color(0xFFC4B5FD),
                        testTag = "card_text_to_video",
                        onClick = onOpenTextToVideo,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryStudioTile(
                        title = labels.textToImageTitle,
                        subtitle = labels.textToImageDesc,
                        badge = "Nano Banana 2.1",
                        icon = Icons.Default.Palette,
                        gradient = listOf(Color(0xFF0E7490), Color(0xFF0F172A)),
                        accent = Color(0xFF67E8F9),
                        testTag = "card_text_to_image",
                        onClick = onOpenTextToImage,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrimaryStudioTile(
                        title = labels.videoEditorTitle,
                        subtitle = labels.videoEditorDesc,
                        badge = "Multi-Track",
                        icon = Icons.Default.Tune,
                        gradient = listOf(Color(0xFF9D174D), Color(0xFF1F122B)),
                        accent = Color(0xFFF9A8D4),
                        testTag = "card_video_editor",
                        onClick = onOpenVideoEditor,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryStudioTile(
                        title = labels.autoEditorTitle,
                        subtitle = labels.autoEditorDesc,
                        badge = "1-Prompt AI",
                        icon = Icons.Default.AutoAwesome,
                        gradient = listOf(Color(0xFF065F46), Color(0xFF0B1F24)),
                        accent = Color(0xFF6EE7B7),
                        testTag = "card_auto_editor",
                        onClick = onOpenAutoEditor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Recent Generations
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = labels.recentGenerations,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = "See all (${projects.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenProjects)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("dashboard_see_all_projects")
                )
            }

            if (projects.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_projects_1796560466789),
                            contentDescription = "Empty projects preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No creations yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Generate an AI video, artwork, or import a clip into the multi-track editor to start.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(projects.take(8), key = { it.id }) { proj ->
                        RecentProjectCard(
                            project = proj,
                            onClick = { onOpenProjectInEditor(proj) }
                        )
                    }
                }
            }

            // Quick Utility Bar (My Projects, Downloads, Language, Help)
            Text(
                text = "Studio Workspace",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            QuickActionPill(
                icon = Icons.Default.ScheduleSend,
                label = "Social Auto-Publish & Scheduler (Instagram, TikTok, YouTube)",
                accent = MagentaPulse,
                onClick = onOpenSchedule,
                testTag = "quick_social_scheduler",
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionPill(
                    icon = Icons.Default.FolderOpen,
                    label = labels.myProjects,
                    accent = ElectricViolet,
                    onClick = onOpenProjects,
                    testTag = "quick_my_projects",
                    modifier = Modifier.weight(1f)
                )
                QuickActionPill(
                    icon = Icons.Default.Download,
                    label = labels.downloadHistory,
                    accent = NeonCyan,
                    onClick = onOpenDownloads,
                    testTag = "quick_downloads",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionPill(
                    icon = Icons.Default.Language,
                    label = selectedLanguage.displayName.substringBefore(" "),
                    accent = EmeraldMint,
                    onClick = onOpenSettings,
                    testTag = "quick_language",
                    modifier = Modifier.weight(1f)
                )
                QuickActionPill(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    label = "Help & Support",
                    accent = MagentaPulse,
                    onClick = onOpenSettings,
                    testTag = "quick_help",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PrimaryStudioTile(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    gradient: List<Color>,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .height(164.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(gradient))
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentProjectCard(
    project: StudioProject,
    onClick: () -> Unit
) {
    val thumbBmp = remember(project.thumbnailPath) {
        val f = File(project.thumbnailPath)
        if (project.thumbnailPath.isNotBlank() && f.exists()) {
            BitmapFactory.decodeFile(f.absolutePath)
        } else null
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("recent_project_${project.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(Color(0xFF151829)),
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
                        modifier = Modifier.size(34.dp)
                    )
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (project.durationSeconds > 0) "${project.durationSeconds}s" else project.resolution,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = project.projectType.replace("_", " ").uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
