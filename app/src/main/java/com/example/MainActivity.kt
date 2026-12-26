package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.model.UiState
import com.example.ui.components.AuthScreen
import com.example.ui.components.PaidGenerationConfirmDialog
import com.example.ui.screens.CreateStoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.ProjectDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.theme.AnimoraBg
import com.example.ui.theme.AnimoraLavender
import com.example.ui.theme.AnimoraPrimaryDeep
import com.example.ui.theme.AnimoraSurface
import com.example.ui.theme.AnimoraTextMuted
import com.example.ui.theme.AnimoraTheme
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class StudioTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    CREATE("create", R.string.nav_create, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    IMAGES("images", R.string.nav_images, Icons.Rounded.Image, Icons.Outlined.Image),
    VIDEOS("videos", R.string.nav_videos, Icons.Rounded.MovieCreation, Icons.Outlined.MovieCreation),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // App Check MUST run with launch intent before Compose UI, ViewModels, or any Firebase call.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AnimoraTheme {
                AnimoraAppRoot()
            }
        }
    }
}

@Composable
private fun AnimoraAppRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates reactively */ })
    } else {
        key(user.uid) {
            val viewModel: StudioViewModel = viewModel(
                key = user.uid,
                factory = StudioViewModel.provideFactory(user.uid)
            )
            AnimoraStudioShell(
                userName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty(),
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun AnimoraStudioShell(
    userName: String,
    userEmail: String,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val imagesState by viewModel.imagesState.collectAsStateWithLifecycle()
    val videosState by viewModel.videosState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val storyState by viewModel.storyState.collectAsStateWithLifecycle()
    val autoProdState by viewModel.autoProdState.collectAsStateWithLifecycle()
    val imageDraft by viewModel.imageDraft.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val videoDraft by viewModel.videoDraft.collectAsStateWithLifecycle()
    val videoGenState by viewModel.videoGenState.collectAsStateWithLifecycle()
    val localRenderState by viewModel.localRenderState.collectAsStateWithLifecycle()
    val geminiHealthMessage by viewModel.geminiHealthMessage.collectAsStateWithLifecycle()
    val isTestingGemini by viewModel.isTestingGemini.collectAsStateWithLifecycle()
    val veoHealthMessage by viewModel.veoHealthMessage.collectAsStateWithLifecycle()
    val isTestingVeo by viewModel.isTestingVeo.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val regeneratingSceneNumber by viewModel.regeneratingSceneNumber.collectAsStateWithLifecycle()
    val pendingPaidAction by viewModel.pendingPaidAction.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(StudioTab.HOME) }
    var storySeedPrompt by remember { mutableStateOf("") }

    val projectsList = (projectsState as? UiState.Success)?.data.orEmpty()
    val imagesList = (imagesState as? UiState.Success)?.data.orEmpty()
    val videosList = (videosState as? UiState.Success)?.data.orEmpty()
    val selectedProject = projectsList.firstOrNull { it.id == selectedProjectId }
    val isVeoConnected = viewModel.veoService.isValidHttpsUrl(preferences.veoProxyUrl)

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF14092C), AnimoraBg, Color(0xFF07030F))
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (!useNavRail && selectedProject == null) {
                    NavigationBar(
                        containerColor = AnimoraSurface.copy(alpha = 0.96f),
                        contentColor = AnimoraLavender
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    viewModel.selectProject(null)
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = AnimoraLavender,
                                    indicatorColor = AnimoraPrimaryDeep,
                                    unselectedIconColor = AnimoraTextMuted,
                                    unselectedTextColor = AnimoraTextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = AnimoraSurface.copy(alpha = 0.96f),
                        contentColor = AnimoraLavender
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab && selectedProject == null
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    viewModel.selectProject(null)
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = AnimoraLavender,
                                    indicatorColor = AnimoraPrimaryDeep,
                                    unselectedIconColor = AnimoraTextMuted,
                                    unselectedTextColor = AnimoraTextMuted
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        if (selectedProject != null) {
                            ProjectDetailScreen(
                                project = selectedProject,
                                images = imagesList,
                                videos = videosList,
                                regeneratingSceneNumber = regeneratingSceneNumber,
                                localRenderState = localRenderState,
                                onBack = { viewModel.selectProject(null) },
                                onRenameProject = { viewModel.renameProject(selectedProject.id, it) },
                                onDeleteProject = { viewModel.deleteProject(selectedProject) },
                                onUpdateScene = { scene -> viewModel.updateSceneInProject(selectedProject, scene) },
                                onRegenerateSceneImage = { scene -> viewModel.regenerateSceneImage(selectedProject, scene) },
                                onRenderProjectMp4 = { tts -> viewModel.renderProjectLocalMp4(selectedProject, tts) },
                                onOpenSceneInImageStudio = { scene ->
                                    viewModel.prefillImageFromScene(selectedProject, scene)
                                    viewModel.selectProject(null)
                                    currentTab = StudioTab.IMAGES
                                },
                                onOpenSceneInVideoStudio = { scene, imgPath ->
                                    viewModel.prefillVideoFromScene(selectedProject, scene, imgPath)
                                    viewModel.selectProject(null)
                                    currentTab = StudioTab.VIDEOS
                                },
                                onExportImage = viewModel::exportImageToGallery,
                                onDeleteImage = viewModel::deleteImageAsset,
                                onDeleteVideo = viewModel::deleteVideoAsset
                            )
                        } else {
                            when (currentTab) {
                                StudioTab.HOME -> HomeScreen(
                                    userName = userName,
                                    projectsState = projectsState,
                                    imagesState = imagesState,
                                    videosState = videosState,
                                    veoConnected = isVeoConnected,
                                    paidIntegrationsEnabled = preferences.paidIntegrationsEnabled,
                                    onCreateNewProject = {
                                        storySeedPrompt = ""
                                        currentTab = StudioTab.CREATE
                                    },
                                    onOpenImages = { currentTab = StudioTab.IMAGES },
                                    onOpenVideos = { currentTab = StudioTab.VIDEOS },
                                    onOpenProject = { viewModel.selectProject(it.id) },
                                    onUseInspiration = { prompt ->
                                        storySeedPrompt = prompt
                                        currentTab = StudioTab.CREATE
                                    }
                                )

                                StudioTab.CREATE -> CreateStoryScreen(
                                    initialPrompt = storySeedPrompt,
                                    initialSceneCount = preferences.storySceneCount,
                                    initialMainCharacterCount = preferences.storyMainCharacterCount,
                                    initialSupportingCharacterCount = preferences.storySupportingCharacterCount,
                                    initialEnableSubtitles = preferences.storyEnableSubtitles,
                                    initialSceneDurationSeconds = preferences.storySceneDurationSeconds,
                                    storyState = storyState,
                                    autoProdState = autoProdState,
                                    paidIntegrationsEnabled = preferences.paidIntegrationsEnabled,
                                    hasByoGeminiKey = preferences.geminiApiKey.isNotBlank(),
                                    onSaveStoryConfig = viewModel::saveStoryConfig,
                                    onGenerateStoryOnly = viewModel::generateStoryOnly,
                                    onStartFreeAutoProduction = viewModel::startFreeAutoProduction,
                                    onStartAutoProduction = viewModel::requestAutoProduction,
                                    onOpenProject = { projId ->
                                        viewModel.selectProject(projId)
                                    },
                                    onSendSceneToImageStudio = { project, scene ->
                                        viewModel.prefillImageFromScene(project, scene)
                                        currentTab = StudioTab.IMAGES
                                    },
                                    onSendSceneToVideoStudio = { project, scene ->
                                        viewModel.prefillVideoFromScene(project, scene)
                                        currentTab = StudioTab.VIDEOS
                                    },
                                    onOpenSettings = { currentTab = StudioTab.SETTINGS }
                                )

                                StudioTab.IMAGES -> ImageStudioScreen(
                                    draft = imageDraft,
                                    genState = imageGenState,
                                    projects = projectsList,
                                    imagesState = imagesState,
                                    paidIntegrationsEnabled = preferences.paidIntegrationsEnabled,
                                    hasByoGeminiKey = preferences.geminiApiKey.isNotBlank(),
                                    onUpdateDraft = viewModel::updateImageDraft,
                                    onAttachReferenceUri = viewModel::attachReferenceUri,
                                    onImportFreeImageUri = viewModel::importFreeImageUri,
                                    onClearImportedImage = viewModel::clearImportedImage,
                                    onGenerateClick = viewModel::requestGenerateImage,
                                    onRegenerateImage = viewModel::regenerateImageAsset,
                                    onUseAsReference = { viewModel.loadSavedImageAsReference(it) },
                                    onSendToVideo = { asset ->
                                        viewModel.loadSavedImageForVideo(asset)
                                        currentTab = StudioTab.VIDEOS
                                    },
                                    onExportImage = viewModel::exportImageToGallery,
                                    onDeleteImage = viewModel::deleteImageAsset,
                                    onPromptCopied = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onOpenSettings = { currentTab = StudioTab.SETTINGS }
                                )

                                StudioTab.VIDEOS -> VideoStudioScreen(
                                    draft = videoDraft,
                                    genState = videoGenState,
                                    localRenderState = localRenderState,
                                    proxyUrl = preferences.veoProxyUrl,
                                    veoService = viewModel.veoService,
                                    projects = projectsList,
                                    images = imagesList,
                                    videosState = videosState,
                                    paidIntegrationsEnabled = preferences.paidIntegrationsEnabled,
                                    onUpdateDraft = viewModel::updateVideoDraft,
                                    onAttachSourceUri = viewModel::attachVideoSourceUri,
                                    onRenderProjectMp4 = viewModel::renderProjectLocalMp4,
                                    onRenderGalleryMp4 = viewModel::renderLocalFromGalleryImages,
                                    onGenerateClick = viewModel::requestVideoGeneration,
                                    onPollJob = { job ->
                                        viewModel.startPollingVeoJob(
                                            preferences.veoProxyUrl,
                                            job.id,
                                            job.operationName
                                        )
                                    },
                                    onExportVideo = viewModel::exportVideoToGallery,
                                    onDeleteVideo = viewModel::deleteVideoAsset,
                                    onCopyFeedback = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onOpenSettings = { currentTab = StudioTab.SETTINGS }
                                )

                                StudioTab.SETTINGS -> SettingsScreen(
                                    userEmail = userEmail,
                                    userName = userName,
                                    preferences = preferences,
                                    storageStats = storageStats,
                                    geminiHealthMessage = geminiHealthMessage,
                                    isTestingGemini = isTestingGemini,
                                    veoHealthMessage = veoHealthMessage,
                                    isTestingVeo = isTestingVeo,
                                    isVeoConfigured = isVeoConnected,
                                    onSaveGeminiApiKey = viewModel::saveGeminiApiKey,
                                    onTestGeminiApiKey = viewModel::testGeminiApiKey,
                                    onSelectFreeImageEngine = viewModel::setPreferredFreeImageEngine,
                                    onClearCache = viewModel::clearAppCache,
                                    onSaveVeoUrl = viewModel::saveVeoProxyUrl,
                                    onTestVeoUrl = viewModel::testVeoProxyConnection,
                                    onTogglePaidConfirm = viewModel::setRequirePaidConfirmation,
                                    onTogglePaidIntegrations = viewModel::setPaidIntegrationsEnabled,
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val confirmAction = pendingPaidAction
    if (confirmAction != null) {
        PaidGenerationConfirmDialog(
            action = confirmAction,
            onConfirm = viewModel::confirmPaidDialog,
            onDismiss = viewModel::dismissPaidDialog
        )
    }
}
