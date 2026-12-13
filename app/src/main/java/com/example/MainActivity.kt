package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.GeminiAiService
import com.example.data.firebase.StudioRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.media.StudioMediaEngine
import com.example.ui.components.PricingPlansSheet
import com.example.ui.i18n.StudioStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutoEditorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SocialSchedulerScreen
import com.example.ui.screens.TextToImageScreen
import com.example.ui.screens.TextToVideoScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.AiStudioTheme
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataState
import com.example.ui.viewmodel.SocialSchedulerViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object ProjectsRoute
@Serializable data object ScheduleRoute
@Serializable data object DownloadsRoute
@Serializable data object SettingsRoute
@Serializable data object TextToVideoRoute
@Serializable data object TextToImageRoute
@Serializable data object VideoEditorRoute
@Serializable data object AutoEditorRoute

private data class TopLevelNavItem(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val pendingOAuthRedirectUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST be configured before any Firebase AI Logic / Firestore / Auth usage
        configureAppCheck(this, intent)
        captureOAuthIntent(intent)
        enableEdgeToEdge()

        setContent {
            AiStudioTheme {
                val authUser by Firebase.auth.authStateFlow()
                    .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
                val oauthUri by pendingOAuthRedirectUri.collectAsStateWithLifecycle()

                val currentUser = authUser
                if (currentUser == null) {
                    AuthScreen(onAuthSuccess = { })
                } else {
                    key(currentUser.uid) {
                        AuthenticatedStudioHost(
                            uid = currentUser.uid,
                            pendingOAuthUri = oauthUri,
                            onOAuthUriConsumed = { pendingOAuthRedirectUri.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOAuthIntent(intent)
    }

    private fun captureOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == packageName && data.host == "oauth2redirect") {
            pendingOAuthRedirectUri.value = data
        }
    }
}

@Composable
private fun AuthenticatedStudioHost(
    uid: String,
    pendingOAuthUri: Uri?,
    onOAuthUriConsumed: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val studioViewModel: StudioViewModel = viewModel(
        key = "studio_$uid",
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                StudioViewModel(
                    appContext = appContext,
                    repository = StudioRepository(db),
                    aiService = GeminiAiService(),
                    mediaEngine = StudioMediaEngine(appContext),
                    currentUserId = uid
                )
            }
        }
    )

    val socialViewModel: SocialSchedulerViewModel = viewModel(
        key = "social_$uid",
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                SocialSchedulerViewModel(
                    appContext = appContext,
                    repository = StudioRepository(db),
                    aiService = GeminiAiService(),
                    currentUserId = uid
                )
            }
        }
    )

    LaunchedEffect(pendingOAuthUri) {
        if (pendingOAuthUri != null) {
            socialViewModel.handleOAuthCallback(pendingOAuthUri)
            onOAuthUriConsumed()
        }
    }

    val profileState by studioViewModel.userProfileState.collectAsStateWithLifecycle()
    val projectsState by studioViewModel.projectsState.collectAsStateWithLifecycle()
    val downloadsState by studioViewModel.downloadsState.collectAsStateWithLifecycle()
    val selectedLanguage by studioViewModel.selectedLanguage.collectAsStateWithLifecycle()

    val imageUiState by studioViewModel.imageState.collectAsStateWithLifecycle()
    val videoUiState by studioViewModel.videoState.collectAsStateWithLifecycle()
    val editorUiState by studioViewModel.editorState.collectAsStateWithLifecycle()
    val autoEditorUiState by studioViewModel.autoEditorState.collectAsStateWithLifecycle()

    val socialAccountsState by socialViewModel.socialAccountsState.collectAsStateWithLifecycle()
    val scheduledPostsState by socialViewModel.scheduledPostsState.collectAsStateWithLifecycle()
    val socialComposerState by socialViewModel.composerState.collectAsStateWithLifecycle()

    val userProfile = (profileState as? DataState.Success)?.data
    val savedProjects = (projectsState as? DataState.Success)?.data.orEmpty()
    val readyVideoProjects = remember(savedProjects) {
        savedProjects.filter { it.projectType != "text_to_image" && it.localMediaPath.isNotBlank() }
    }
    val labels = remember(selectedLanguage) { StudioStrings.forLanguage(selectedLanguage) }

    var showPricingSheet by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val topLevelItems = remember(labels) {
        listOf(
            TopLevelNavItem(HomeRoute, labels.navHome, Icons.Default.Home, "nav_home"),
            TopLevelNavItem(ProjectsRoute, labels.navProjects, Icons.Default.FolderOpen, "nav_projects"),
            TopLevelNavItem(ScheduleRoute, labels.navSchedule, Icons.Default.ScheduleSend, "nav_schedule"),
            TopLevelNavItem(DownloadsRoute, labels.navDownloads, Icons.Default.Download, "nav_downloads"),
            TopLevelNavItem(SettingsRoute, labels.navSettings, Icons.Default.Settings, "nav_settings")
        )
    }

    val isTopLevelRoute = currentDestination?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<ProjectsRoute>() ||
            dest.hasRoute<ScheduleRoute>() ||
            dest.hasRoute<DownloadsRoute>() ||
            dest.hasRoute<SettingsRoute>()
    } ?: true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevelRoute && !useRail) {
                    NavigationBar(containerColor = StudioSurface) {
                        topLevelItems.forEach { item ->
                            val selected = when (item.route) {
                                HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                                ProjectsRoute -> currentDestination?.hasRoute<ProjectsRoute>() == true
                                ScheduleRoute -> currentDestination?.hasRoute<ScheduleRoute>() == true
                                DownloadsRoute -> currentDestination?.hasRoute<DownloadsRoute>() == true
                                SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = ElectricViolet.copy(alpha = 0.25f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        topLevelItems.forEach { item ->
                            val selected = when (item.route) {
                                HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                                ProjectsRoute -> currentDestination?.hasRoute<ProjectsRoute>() == true
                                ScheduleRoute -> currentDestination?.hasRoute<ScheduleRoute>() == true
                                DownloadsRoute -> currentDestination?.hasRoute<DownloadsRoute>() == true
                                SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = ElectricViolet.copy(alpha = 0.25f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable<HomeRoute> {
                        DashboardScreen(
                            labels = labels,
                            userProfile = userProfile,
                            projectsState = projectsState,
                            selectedLanguage = selectedLanguage,
                            onOpenTextToVideo = { navController.navigate(TextToVideoRoute) },
                            onOpenTextToImage = { navController.navigate(TextToImageRoute) },
                            onOpenVideoEditor = { navController.navigate(VideoEditorRoute) },
                            onOpenAutoEditor = { navController.navigate(AutoEditorRoute) },
                            onOpenProjects = { navigateTopLevel(ProjectsRoute) },
                            onOpenSchedule = { navigateTopLevel(ScheduleRoute) },
                            onOpenDownloads = { navigateTopLevel(DownloadsRoute) },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            onOpenPricing = { showPricingSheet = true },
                            onOpenProjectInEditor = { project ->
                                studioViewModel.openProjectInEditor(project)
                                navController.navigate(VideoEditorRoute)
                            }
                        )
                    }

                    composable<ProjectsRoute> {
                        ProjectsScreen(
                            projectsState = projectsState,
                            onOpenInEditor = { project ->
                                studioViewModel.openProjectInEditor(project)
                                navController.navigate(VideoEditorRoute)
                            },
                            onScheduleProject = { project ->
                                socialViewModel.prepareVideoFromProject(project)
                                navigateTopLevel(ScheduleRoute)
                            },
                            onDeleteProject = studioViewModel::deleteProject,
                            onGoCreateVideo = { navController.navigate(TextToVideoRoute) },
                            onGoCreateImage = { navController.navigate(TextToImageRoute) }
                        )
                    }

                    composable<ScheduleRoute> {
                        SocialSchedulerScreen(
                            composerState = socialComposerState,
                            accountsState = socialAccountsState,
                            postsState = scheduledPostsState,
                            readyVideoProjects = readyVideoProjects,
                            isPlatformConfigured = socialViewModel::isPlatformOAuthConfigured,
                            redirectUriFor = socialViewModel::redirectUriFor,
                            onConnectAccount = socialViewModel::connectSocialAccount,
                            onDisconnectAccount = socialViewModel::disconnectSocialAccount,
                            onSelectProjectVideo = socialViewModel::prepareVideoFromProject,
                            onPickDeviceVideo = socialViewModel::importVideoFromPicker,
                            onTogglePlatform = socialViewModel::togglePlatform,
                            onTitleChange = socialViewModel::updateVideoTitle,
                            onCaptionChange = socialViewModel::updateCaption,
                            onHashtagsChange = socialViewModel::updateHashtags,
                            onVisibilityChange = socialViewModel::updateVisibility,
                            onApplyOptimalSlot = socialViewModel::applyOptimalSlot,
                            onCustomTimeSelected = socialViewModel::updateCustomScheduleTime,
                            onGenerateAiCaptionsAndTimes = {
                                socialViewModel.generateAiCaptionsAndOptimalTimes(selectedLanguage)
                            },
                            onScheduleOrPublishNow = socialViewModel::schedulePost,
                            onCancelPost = socialViewModel::cancelScheduledPost,
                            onDeletePost = socialViewModel::deleteScheduledPost,
                            onDismissMessages = socialViewModel::clearMessages
                        )
                    }

                    composable<DownloadsRoute> {
                        DownloadsScreen(
                            downloadsState = downloadsState,
                            onShare = { path, mime -> studioViewModel.shareExistingFile(path, mime) },
                            onDeleteDownload = studioViewModel::deleteDownload
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            userProfile = userProfile,
                            selectedLanguage = selectedLanguage,
                            onLanguageChange = studioViewModel::setPreferredLanguage,
                            onUpdatePrivacy = studioViewModel::updatePrivacyAndProfile,
                            onOpenPricing = { showPricingSheet = true },
                            onSignOut = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            },
                            onDeleteAccount = { studioViewModel.deleteAccountAndData() }
                        )
                    }

                    composable<TextToVideoRoute> {
                        TextToVideoScreen(
                            uiState = videoUiState,
                            creditsRemaining = userProfile?.creditsRemaining ?: 50L,
                            isPro = userProfile?.isPro == true,
                            savedProjects = savedProjects,
                            onBack = { navController.popBackStack() },
                            onOpenPricing = { showPricingSheet = true },
                            onPromptChange = studioViewModel::updateVideoPrompt,
                            onCharacterChange = studioViewModel::updateVideoCharacter,
                            onStyleChange = studioViewModel::updateVideoStyle,
                            onDurationChange = studioViewModel::updateVideoDuration,
                            onAspectChange = studioViewModel::updateVideoAspect,
                            onQualityChange = studioViewModel::updateVideoQuality,
                            onVoiceoverToggle = studioViewModel::updateVideoVoiceoverEnabled,
                            onVoiceStyleChange = studioViewModel::updateVideoVoiceStyle,
                            onMusicMoodChange = studioViewModel::updateVideoMusicMood,
                            onGenerate = studioViewModel::generateTextToVideo,
                            onRegenerateScene = studioViewModel::regenerateSingleScene,
                            onExportToDevice = studioViewModel::exportGeneratedVideoToDevice,
                            onShare = studioViewModel::shareGeneratedVideo,
                            onOpenInEditor = { project ->
                                studioViewModel.openProjectInEditor(project)
                                navController.navigate(VideoEditorRoute)
                            },
                            onScheduleProject = { project ->
                                socialViewModel.prepareVideoFromProject(project)
                                navigateTopLevel(ScheduleRoute)
                            },
                            onDismissMessages = studioViewModel::clearVideoMessages
                        )
                    }

                    composable<TextToImageRoute> {
                        TextToImageScreen(
                            uiState = imageUiState,
                            creditsRemaining = userProfile?.creditsRemaining ?: 50L,
                            isPro = userProfile?.isPro == true,
                            savedProjects = savedProjects,
                            onBack = { navController.popBackStack() },
                            onOpenPricing = { showPricingSheet = true },
                            onPromptChange = studioViewModel::updateImagePrompt,
                            onStyleChange = studioViewModel::updateImageStyle,
                            onAspectChange = studioViewModel::updateImageAspect,
                            onResolutionChange = studioViewModel::updateImageResolution,
                            onEditInstructionChange = studioViewModel::updateImageEditInstruction,
                            onGenerate = studioViewModel::generateImage,
                            onEditImage = studioViewModel::editGeneratedImage,
                            onSaveToDevice = studioViewModel::exportGeneratedImageToDevice,
                            onShare = studioViewModel::shareGeneratedImage,
                            onOpenInEditor = { project ->
                                studioViewModel.openProjectInEditor(project)
                                navController.navigate(VideoEditorRoute)
                            },
                            onDismissMessages = studioViewModel::clearImageMessages
                        )
                    }

                    composable<VideoEditorRoute> {
                        VideoEditorScreen(
                            uiState = editorUiState,
                            isPro = userProfile?.isPro == true,
                            defaultLanguage = selectedLanguage,
                            onBack = { navController.popBackStack() },
                            onAddClip = studioViewModel::addMediaClipToEditor,
                            onSelectClip = studioViewModel::selectClip,
                            onUpdateTrim = studioViewModel::updateClipTrim,
                            onUpdateSpeed = studioViewModel::updateClipSpeed,
                            onSplitClip = studioViewModel::splitSelectedClipAtMidpoint,
                            onRemoveClip = studioViewModel::removeClip,
                            onFilterChange = studioViewModel::updateFilterPreset,
                            onColorAdjust = studioViewModel::updateColorCorrection,
                            onTransitionChange = studioViewModel::updateTransition,
                            onRotate90 = studioViewModel::rotateVideo90,
                            onAspectChange = studioViewModel::updateEditorAspect,
                            onToggleBgRemoval = studioViewModel::toggleBackgroundRemoval,
                            onAddTextOverlay = studioViewModel::addTextOverlay,
                            onRemoveTextOverlay = studioViewModel::removeTextOverlay,
                            onAddSticker = studioViewModel::addSticker,
                            onRemoveSticker = studioViewModel::removeSticker,
                            onGenerateVoiceover = studioViewModel::generateAiVoiceoverAndCaptions,
                            onAddOrUpdateCaption = studioViewModel::addOrUpdateCaption,
                            onRemoveCaption = studioViewModel::removeCaption,
                            onAudioUpdate = studioViewModel::updateAudioSettings,
                            onTitleChange = studioViewModel::updateEditorTitle,
                            onSaveCloud = studioViewModel::saveEditorProjectProgress,
                            onExportVideo = studioViewModel::exportEditorVideo,
                            onShareExported = { file ->
                                studioViewModel.shareExistingFile(file.absolutePath, "video/mp4")
                            },
                            onScheduleExported = { file ->
                                socialViewModel.prepareVideoFromFile(
                                    file = file,
                                    title = editorUiState.title,
                                    promptContext = editorUiState.editorState.voiceoverScript,
                                    projectId = editorUiState.projectId
                                )
                                navigateTopLevel(ScheduleRoute)
                            },
                            onDismissMessages = studioViewModel::clearEditorMessages
                        )
                    }

                    composable<AutoEditorRoute> {
                        AutoEditorScreen(
                            uiState = autoEditorUiState,
                            creditsRemaining = userProfile?.creditsRemaining ?: 50L,
                            isPro = userProfile?.isPro == true,
                            onBack = { navController.popBackStack() },
                            onOpenPricing = { showPricingSheet = true },
                            onVideoPicked = studioViewModel::setAutoEditorVideo,
                            onInstructionChange = studioViewModel::updateAutoEditorInstruction,
                            onRunAutoEdit = studioViewModel::runAiAutoEditor,
                            onFineTuneInEditor = {
                                studioViewModel.sendAutoEditToProEditor()
                                navController.navigate(VideoEditorRoute)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showPricingSheet) {
        PricingPlansSheet(
            userProfile = userProfile,
            onSwitchPlan = { toPro ->
                studioViewModel.switchPlanTier(toPro)
            },
            onDismiss = { showPricingSheet = false }
        )
    }
}
