package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.FreeImageEnginePreference
import com.example.core.MediaStorage
import com.example.core.SettingsStore
import com.example.core.StudioPreferences
import com.example.data.ai.FreeImageEngineService
import com.example.data.ai.GeminiRestStoryService
import com.example.data.ai.GeminiStoryService
import com.example.data.ai.NanoBananaImageService
import com.example.data.ai.StoryErrorFormatter
import com.example.data.ai.VeoVideoService
import com.example.data.model.AspectRatioOption
import com.example.data.model.CostEstimator
import com.example.data.model.FreeModelRegistry
import com.example.data.model.ImageAsset
import com.example.data.model.ImageEngineMode
import com.example.data.model.ImageModelOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.ImageStudioMode
import com.example.data.model.ProjectStatus
import com.example.data.model.StoryLimits
import com.example.data.model.StoryProject
import com.example.data.model.StoryScene
import com.example.data.model.UiState
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAsset
import com.example.data.model.VideoJobStatus
import com.example.data.model.VideoResolutionOption
import com.example.data.model.VideoStudioEngineTab
import com.example.data.model.VideoStudioMode
import com.example.data.repository.StudioRepository
import com.example.data.video.LocalStoryVideoRenderer
import com.example.data.video.MODEL_LOCAL_MEDIACODEC_FREE
import com.example.data.video.RenderSceneClip
import com.example.data.video.VideoRenderPlanner
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface StoryGenState {
    data object Idle : StoryGenState
    data class Generating(val phase: String, val streamedChars: Int = 0) : StoryGenState
    data class Success(val projectId: String, val project: StoryProject) : StoryGenState
    data class Error(val message: String) : StoryGenState
}

sealed interface AutoProdState {
    data object Idle : AutoProdState
    data class Running(val stepLabel: String, val progress: Float) : AutoProdState
    data class Completed(val projectId: String, val summary: String) : AutoProdState
    data class PartialOrError(val message: String) : AutoProdState
}

sealed interface ImageGenState {
    data object Idle : ImageGenState
    data class Loading(val label: String) : ImageGenState
    data class Success(val assetId: String, val bitmap: Bitmap, val localPath: String, val prompt: String) : ImageGenState
    data class Error(val message: String) : ImageGenState
}

sealed interface VideoGenState {
    data object Idle : VideoGenState
    data class Submitting(val label: String) : VideoGenState
    data class Polling(val videoId: String, val progress: Int, val operationName: String) : VideoGenState
    data class Completed(val videoId: String, val message: String) : VideoGenState
    data class SpecSaved(val videoId: String, val isDemoSpec: Boolean) : VideoGenState
    data class Error(val message: String) : VideoGenState
}

data class PendingPaidAction(
    val title: String,
    val description: String,
    val modelLabel: String,
    val estimatedCostUsd: Double,
    val onConfirm: () -> Unit
)

sealed interface LocalRenderState {
    data object Idle : LocalRenderState
    data class Rendering(val label: String, val progress: Float) : LocalRenderState
    data class Completed(val videoId: String, val localPath: String, val message: String) : LocalRenderState
    data class Error(val message: String) : LocalRenderState
}

data class StorageStats(
    val imagesBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val cacheBytes: Long = 0L
)

data class ImageStudioDraft(
    val prompt: String = "",
    val engineMode: ImageEngineMode = ImageEngineMode.GEMINI_FREE,
    val mode: ImageStudioMode = ImageStudioMode.TEXT_TO_IMAGE,
    val model: ImageModelOption = ImageModelOption.NANO_BANANA_2_1,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val resolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
    val projectId: String = "",
    val characterName: String = "",
    val sceneNumber: Int = 0,
    val title: String = "",
    val referenceBitmap: Bitmap? = null,
    val referenceLabel: String = "",
    val importedBitmap: Bitmap? = null,
    val importedLabel: String = "",
    val cropImportedToRatio: Boolean = true
)

data class VideoStudioDraft(
    val engineTab: VideoStudioEngineTab = VideoStudioEngineTab.FREE_LOCAL_MP4,
    val enableTts: Boolean = true,
    val selectedLocalProjectId: String = "",
    val prompt: String = "",
    val title: String = "",
    val mode: VideoStudioMode = VideoStudioMode.TEXT_TO_VIDEO,
    val model: VeoModelOption = VeoModelOption.VEO_2_0,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val resolution: VideoResolutionOption = VideoResolutionOption.RES_720P,
    val durationSeconds: Int = 8,
    val projectId: String = "",
    val sourceImagePath: String = "",
    val sourceBitmap: Bitmap? = null
)

class StudioViewModel(
    private val app: Application,
    private val repository: StudioRepository,
    private val settingsStore: SettingsStore,
    val currentUserId: String
) : ViewModel() {

    private val storyService = GeminiStoryService()
    private val restStoryService = GeminiRestStoryService()
    private val freeImageService = FreeImageEngineService()
    private val localVideoRenderer = LocalStoryVideoRenderer()
    private val imageService = NanoBananaImageService()
    val veoService = VeoVideoService()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    // --- Firestore Realtime Flows with Two-Tier Error Unwrapping ---
    val projectsState: StateFlow<UiState<List<StoryProject>>> = repository.observeProjects(currentUserId)
        .map<List<StoryProject>, UiState<List<StoryProject>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Gagal memuat proyek."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val imagesState: StateFlow<UiState<List<ImageAsset>>> = repository.observeImages(currentUserId)
        .map<List<ImageAsset>, UiState<List<ImageAsset>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Gagal memuat galeri gambar."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val videosState: StateFlow<UiState<List<VideoAsset>>> = repository.observeVideos(currentUserId)
        .map<List<VideoAsset>, UiState<List<VideoAsset>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Gagal memuat daftar video."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val preferences: StateFlow<StudioPreferences> = settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StudioPreferences())

    // --- Interactive Studio State ---
    private val _storyState = MutableStateFlow<StoryGenState>(StoryGenState.Idle)
    val storyState: StateFlow<StoryGenState> = _storyState.asStateFlow()

    private val _autoProdState = MutableStateFlow<AutoProdState>(AutoProdState.Idle)
    val autoProdState: StateFlow<AutoProdState> = _autoProdState.asStateFlow()

    private val _imageDraft = MutableStateFlow(ImageStudioDraft())
    val imageDraft: StateFlow<ImageStudioDraft> = _imageDraft.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenState>(ImageGenState.Idle)
    val imageGenState: StateFlow<ImageGenState> = _imageGenState.asStateFlow()

    private val _videoDraft = MutableStateFlow(VideoStudioDraft())
    val videoDraft: StateFlow<VideoStudioDraft> = _videoDraft.asStateFlow()

    private val _videoGenState = MutableStateFlow<VideoGenState>(VideoGenState.Idle)
    val videoGenState: StateFlow<VideoGenState> = _videoGenState.asStateFlow()

    private val _localRenderState = MutableStateFlow<LocalRenderState>(LocalRenderState.Idle)
    val localRenderState: StateFlow<LocalRenderState> = _localRenderState.asStateFlow()

    private val _geminiHealthMessage = MutableStateFlow<String?>(null)
    val geminiHealthMessage: StateFlow<String?> = _geminiHealthMessage.asStateFlow()

    private val _isTestingGemini = MutableStateFlow(false)
    val isTestingGemini: StateFlow<Boolean> = _isTestingGemini.asStateFlow()

    private val _veoHealthMessage = MutableStateFlow<String?>(null)
    val veoHealthMessage: StateFlow<String?> = _veoHealthMessage.asStateFlow()

    private val _isTestingVeo = MutableStateFlow(false)
    val isTestingVeo: StateFlow<Boolean> = _isTestingVeo.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _regeneratingSceneNumber = MutableStateFlow<Long?>(null)
    val regeneratingSceneNumber: StateFlow<Long?> = _regeneratingSceneNumber.asStateFlow()

    private val _pendingPaidAction = MutableStateFlow<PendingPaidAction?>(null)
    val pendingPaidAction: StateFlow<PendingPaidAction?> = _pendingPaidAction.asStateFlow()

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private var activePollJob: Job? = null

    init {
        refreshStorageStats()
    }

    fun selectProject(projectId: String?) {
        _selectedProjectId.value = projectId
    }

    fun dismissPaidDialog() {
        _pendingPaidAction.value = null
    }

    fun confirmPaidDialog() {
        val action = _pendingPaidAction.value
        _pendingPaidAction.value = null
        action?.onConfirm?.invoke()
    }

    private fun runWithCostGate(
        title: String,
        description: String,
        modelLabel: String,
        estimatedCostUsd: Double,
        block: () -> Unit
    ) {
        if (preferences.value.requirePaidConfirmation) {
            _pendingPaidAction.value = PendingPaidAction(
                title = title,
                description = description,
                modelLabel = modelLabel,
                estimatedCostUsd = estimatedCostUsd,
                onConfirm = block
            )
        } else {
            block()
        }
    }

    // --- Story Engine ---
    fun saveStoryConfig(
        sceneCount: Int,
        mainCharacterCount: Int,
        supportingCharacterCount: Int,
        enableSubtitles: Boolean? = null,
        sceneDurationSeconds: Int? = null
    ) {
        viewModelScope.launch {
            settingsStore.saveStoryConfig(
                sceneCount = sceneCount,
                mainCharacterCount = mainCharacterCount,
                supportingCharacterCount = supportingCharacterCount,
                enableSubtitles = enableSubtitles,
                sceneDurationSeconds = sceneDurationSeconds
            )
        }
    }

    fun generateStoryOnly(
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int = 0,
        sceneDurationSeconds: Int = 6,
        customCharacterName: String = "",
        customCharacterDescription: String = ""
    ) {
        val clampedScenes = sceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES)
        val clampedMain = characterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS)
        val clampedSupport = supportingCharacterCount.coerceIn(
            StoryLimits.MIN_SUPPORTING_CHARACTERS,
            StoryLimits.MAX_SUPPORTING_CHARACTERS
        )
        val normalizedDuration = VideoRenderPlanner.normalizeSceneDuration(sceneDurationSeconds)
        viewModelScope.launch {
            settingsStore.saveStoryConfig(
                sceneCount = clampedScenes,
                mainCharacterCount = clampedMain,
                supportingCharacterCount = clampedSupport,
                sceneDurationSeconds = normalizedDuration
            )
            val byoKey = preferences.value.geminiApiKey
            _storyState.value = StoryGenState.Generating(
                if (byoKey.isNotBlank()) {
                    "Menghubungi gemini-2.5-flash (API Key Anda) untuk $clampedScenes adegan (${normalizedDuration}s)..."
                } else {
                    "Menghubungi Gemini Free Engine untuk $clampedScenes adegan & $clampedMain karakter utama..."
                },
                0
            )
            try {
                val result = storyService.generateStory(
                    userInstruction = instruction,
                    autoPickTopic = autoPickTopic,
                    visualStyle = visualStyle,
                    aspectRatio = aspectRatio,
                    sceneCount = clampedScenes,
                    characterCount = clampedMain,
                    supportingCharacterCount = clampedSupport,
                    preferredSceneDurationSeconds = normalizedDuration,
                    customCharacterName = customCharacterName,
                    customCharacterDescription = customCharacterDescription,
                    byoApiKey = byoKey,
                    onStreamProgress = { chars ->
                        _storyState.value = StoryGenState.Generating(
                            "Menyusun $clampedScenes adegan, $clampedMain karakter utama" +
                                (if (clampedSupport > 0) " + $clampedSupport pendukung..." else "..."),
                            chars
                        )
                    }
                )
                val newProject = StoryProject(
                    userId = currentUserId,
                    title = result.title,
                    topic = result.topic,
                    premise = result.premise,
                    style = visualStyle,
                    aspectRatio = aspectRatio.name,
                    status = ProjectStatus.STORY_READY.name,
                    narration = result.fullNarration,
                    dialogueSummary = result.dialogueSummary,
                    environment = result.environment,
                    characters = result.characters,
                    supportingCharacters = result.supportingCharacters,
                    scenes = result.scenes,
                    imageCount = 0L,
                    videoCount = 0L,
                    estimatedCostUsd = 0.0
                )
                val saveRes = repository.createProject(newProject)
                saveRes.fold(
                    onSuccess = { projectId ->
                        settingsStore.recordStoryRun(0.0)
                        _storyState.value = StoryGenState.Success(
                            projectId = projectId,
                            project = newProject.copy(id = projectId)
                        )
                        _toastEvents.tryEmit(
                            "Cerita '${result.title}' tersimpan (${result.scenes.size} adegan, ${result.characters.size} utama, ${result.supportingCharacters.size} pendukung)!"
                        )
                    },
                    onFailure = { err ->
                        _storyState.value = StoryGenState.Error(
                            "Cerita selesai, tetapi gagal disimpan: ${err.localizedMessage}"
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                _storyState.value = StoryGenState.Error(
                    StoryErrorFormatter.format(e, "Timeout Pembuatan Cerita") +
                        "\nCoba lagi atau kurangi sedikit jumlah adegan."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Story generation failed", e)
                val stage = if (preferences.value.geminiApiKey.isNotBlank()) "Gemini REST BYO Key" else "Built-in Free Engine"
                _storyState.value = StoryGenState.Error(StoryErrorFormatter.format(e, stage))
            }
        }
    }

    /**
     * 100% FREE One-Click Automatic Cartoon Production (Rp 0):
     * 1) Gemini Story Engine writes story, locked character profiles & 1-10 scenes.
     * 2) Free Image Engine (Gemini Free Image w/ auto-fallback to Pollinations Free) generates every scene.
     * 3) LocalStoryVideoRenderer stitches all scene images + Ken Burns motion + Indonesian subtitle + TTS into MP4.
     */
    fun startFreeAutoProduction(
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        enableTts: Boolean = true,
        enableSubtitles: Boolean = true,
        sceneDurationSeconds: Int = 6,
        customCharacterName: String = "",
        customCharacterDescription: String = ""
    ) {
        val clampedScenes = sceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES)
        val clampedMain = characterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS)
        val clampedSupport = supportingCharacterCount.coerceIn(
            StoryLimits.MIN_SUPPORTING_CHARACTERS,
            StoryLimits.MAX_SUPPORTING_CHARACTERS
        )
        val normalizedDuration = VideoRenderPlanner.normalizeSceneDuration(sceneDurationSeconds)
        viewModelScope.launch {
            settingsStore.saveStoryConfig(
                sceneCount = clampedScenes,
                mainCharacterCount = clampedMain,
                supportingCharacterCount = clampedSupport,
                enableSubtitles = enableSubtitles,
                sceneDurationSeconds = normalizedDuration
            )
            val prefs = preferences.value
            try {
                _autoProdState.value = AutoProdState.Running(
                    "1/3 Menyusun cerita, karakter & $clampedScenes adegan (${normalizedDuration}s)...",
                    0.08f
                )
                val story = storyService.generateStory(
                    userInstruction = instruction,
                    autoPickTopic = autoPickTopic,
                    visualStyle = visualStyle,
                    aspectRatio = aspectRatio,
                    sceneCount = clampedScenes,
                    characterCount = clampedMain,
                    supportingCharacterCount = clampedSupport,
                    preferredSceneDurationSeconds = normalizedDuration,
                    customCharacterName = customCharacterName,
                    customCharacterDescription = customCharacterDescription,
                    byoApiKey = prefs.geminiApiKey
                )
                settingsStore.recordStoryRun(0.0)

                val baseProject = StoryProject(
                    userId = currentUserId,
                    title = story.title,
                    topic = story.topic,
                    premise = story.premise,
                    style = visualStyle,
                    aspectRatio = aspectRatio.name,
                    status = ProjectStatus.STORY_READY.name,
                    narration = story.fullNarration,
                    dialogueSummary = story.dialogueSummary,
                    environment = story.environment,
                    characters = story.characters,
                    supportingCharacters = story.supportingCharacters,
                    scenes = story.scenes,
                    estimatedCostUsd = 0.0
                )
                val projectId = repository.createProject(baseProject).getOrThrow()
                _storyState.value = StoryGenState.Success(projectId, baseProject.copy(id = projectId))

                // Step 2: Generate scene images sequentially with Free Image Engine
                val updatedScenes = story.scenes.toMutableList()
                val renderClips = mutableListOf<RenderSceneClip>()
                var coverPath = ""
                var generatedImages = 0L
                val leadCharName = story.characters.firstOrNull()?.name.orEmpty()
                var usedFallbackCount = 0

                for (index in updatedScenes.indices) {
                    val scene = updatedScenes[index]
                    val pct = 0.16f + (0.50f * (index.toFloat() / updatedScenes.size.coerceAtLeast(1)))
                    _autoProdState.value = AutoProdState.Running(
                        "2/3 Membuat gambar adegan ${index + 1}/${updatedScenes.size}...",
                        pct
                    )
                    val scenePrompt = "$visualStyle cartoon illustration, cinematic lighting, no text, no watermark. ${scene.imagePrompt}"
                    val imgRes = runCatching {
                        freeImageService.generateFreeImage(
                            prompt = scenePrompt,
                            aspectRatio = aspectRatio,
                            preferredEngine = prefs.preferredFreeImageEngine,
                            geminiApiKey = prefs.geminiApiKey,
                            seed = (scene.sceneNumber * 7919L + story.title.hashCode()).toInt()
                        )
                    }.getOrNull()

                    if (imgRes != null) {
                        if (imgRes.usedFallback) usedFallbackCount++
                        val scenePath = MediaStorage.saveBitmapLocally(app, imgRes.bitmap, "free_scene_${scene.sceneNumber}")
                        if (coverPath.isBlank()) coverPath = scenePath
                        val imgId = repository.saveImage(
                            ImageAsset(
                                userId = currentUserId,
                                projectId = projectId,
                                title = "Adegan ${scene.sceneNumber}: ${scene.title}",
                                prompt = scenePrompt,
                                mode = ImageStudioMode.TEXT_TO_IMAGE.name,
                                modelName = imgRes.modelUsed,
                                aspectRatio = aspectRatio.name,
                                resolution = ImageResolutionOption.SIZE_1K.name,
                                localFilePath = scenePath,
                                characterName = scene.charactersPresent.firstOrNull() ?: leadCharName,
                                sceneNumber = scene.sceneNumber,
                                estimatedCostUsd = 0.0
                            )
                        ).getOrDefault("")
                        settingsStore.recordImageRun(0.0)
                        generatedImages++
                        updatedScenes[index] = scene.copy(imageAssetId = imgId)
                        renderClips.add(
                            RenderSceneClip(
                                bitmap = imgRes.bitmap,
                                title = scene.title,
                                narration = scene.narration,
                                dialogue = scene.dialogue,
                                motionPrompt = scene.videoPrompt,
                                durationSeconds = normalizedDuration
                            )
                        )
                    } else {
                        Log.w(TAG, "Skipping failed free image for scene ${scene.sceneNumber}")
                    }
                }

                // Step 3: Render complete MP4 locally using MediaCodec + MediaMuxer + TTS
                var videoCount = 0L
                var videoStatusNote = "Tanpa video (gambar belum berhasil diunduh)."
                if (renderClips.isNotEmpty()) {
                    val outDir = File(app.filesDir, "animora_videos").apply { mkdirs() }
                    val safeName = story.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "animora_story" }
                    val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.mp4")
                    val totalDurSec = VideoRenderPlanner.estimateTotalDurationSeconds(renderClips.size, normalizedDuration)
                        .coerceIn(4, 300).toLong()

                    val renderRes = localVideoRenderer.renderStoryMp4(
                        context = app,
                        clips = renderClips,
                        aspectRatio = aspectRatio,
                        outputFile = outFile,
                        enableTts = enableTts,
                        enableSubtitles = enableSubtitles,
                        onProgress = { stage, p ->
                            val scaled = 0.68f + (p * 0.30f)
                            _autoProdState.value = AutoProdState.Running("3/3 $stage", scaled.coerceIn(0f, 0.99f))
                        }
                    )
                    renderRes.onSuccess { mp4File ->
                        repository.saveVideo(
                            VideoAsset(
                                userId = currentUserId,
                                projectId = projectId,
                                title = "${story.title} (MP4 Lokal)",
                                prompt = "Video storytelling otomatis ${renderClips.size} adegan (${normalizedDuration}s/adegan) dengan Ken Burns" +
                                    (if (enableSubtitles) ", subtitle" else "") +
                                    " & ${if (enableTts) "TTS Indonesia" else "visual"}.",
                                mode = VideoStudioMode.IMAGE_TO_VIDEO.name,
                                modelName = MODEL_LOCAL_MEDIACODEC_FREE,
                                aspectRatio = aspectRatio.name,
                                resolution = VideoResolutionOption.RES_720P.name,
                                durationSeconds = totalDurSec,
                                status = VideoJobStatus.SUCCEEDED.name,
                                progressPercent = 100L,
                                localFilePath = mp4File.absolutePath,
                                sourceImagePath = coverPath,
                                estimatedCostUsd = 0.0
                            )
                        )
                        settingsStore.recordVideoJob(0.0)
                        videoCount = 1L
                        videoStatusNote = "1 video MP4 lokal (${totalDurSec} dtk) siap diputar & di-export!"
                    }.onFailure { err ->
                        videoStatusNote = "Render MP4 lokal gagal: ${err.localizedMessage}. Anda bisa render ulang di tab Videos."
                    }
                }

                val projectUpdates = mutableMapOf<String, Any>(
                    "status" to if (videoCount > 0L) ProjectStatus.COMPLETED.name else ProjectStatus.ASSETS_READY.name,
                    "scenes" to updatedScenes.map { it.toMap() },
                    "imageCount" to generatedImages,
                    "videoCount" to videoCount,
                    "estimatedCostUsd" to 0.0
                )
                if (coverPath.isNotBlank()) projectUpdates["coverImagePath"] = coverPath
                repository.updateProjectFields(projectId, projectUpdates)
                refreshStorageStats()

                val fallbackNote = if (usedFallbackCount > 0) " (Pollinations fallback: $usedFallbackCount gambar)" else ""
                _autoProdState.value = AutoProdState.Completed(
                    projectId = projectId,
                    summary = "Selesai 100% GRATIS (Rp 0): ${story.scenes.size} adegan, $generatedImages gambar$fallbackNote & $videoStatusNote"
                )
                _storyState.value = StoryGenState.Success(
                    projectId = projectId,
                    project = baseProject.copy(
                        id = projectId,
                        status = if (videoCount > 0L) ProjectStatus.COMPLETED.name else ProjectStatus.ASSETS_READY.name,
                        scenes = updatedScenes,
                        coverImagePath = coverPath,
                        imageCount = generatedImages,
                        videoCount = videoCount
                    )
                )
                _toastEvents.tryEmit("Produksi kartun gratis selesai! Rp 0.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Free auto production failed", e)
                val stage = if (preferences.value.geminiApiKey.isNotBlank()) "Produksi Otomatis (BYO Key)" else "Produksi Otomatis (Built-in Free Engine)"
                _autoProdState.value = AutoProdState.PartialOrError(
                    StoryErrorFormatter.format(e, stage)
                )
            }
        }
    }

    /** Optional Pro/Paid automatic production: Gemini Story -> Nano Banana -> Veo Specs */
    fun requestAutoProduction(
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        imageModel: ImageModelOption
    ) {
        if (!preferences.value.paidIntegrationsEnabled) {
            _autoProdState.value = AutoProdState.PartialOrError(
                "Integrasi Pro/Paid (Nano Banana & Veo) sedang nonaktif. Gunakan 'Generate Kartun Otomatis (GRATIS)' atau aktifkan mode berbayar di Settings."
            )
            return
        }
        val clampedScenes = sceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES)
        val clampedMain = characterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS)
        val clampedSupport = supportingCharacterCount.coerceIn(
            StoryLimits.MIN_SUPPORTING_CHARACTERS,
            StoryLimits.MAX_SUPPORTING_CHARACTERS
        )
        val totalImages = 1 + clampedScenes // 1 main character sheet + scene frames
        val estimatedUsd = totalImages * CostEstimator.estimateImageUsd(imageModel, ImageResolutionOption.SIZE_1K)

        runWithCostGate(
            title = "Peringatan Biaya: Produksi Penuh",
            description = "Gemini (free tier) akan menulis cerita ($clampedScenes adegan, $clampedMain karakter utama, $clampedSupport pendukung), lalu Nano Banana (${imageModel.displayName}) menghasilkan $totalImages gambar berbayar, dan sistem menyiapkan spesifikasi klip Veo.",
            modelLabel = "Gemini + ${imageModel.displayName}",
            estimatedCostUsd = estimatedUsd
        ) {
            executeAutoProduction(
                instruction, autoPickTopic, visualStyle, aspectRatio, clampedScenes, clampedMain, clampedSupport, imageModel
            )
        }
    }

    private fun executeAutoProduction(
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        imageModel: ImageModelOption
    ) {
        viewModelScope.launch {
            try {
                _autoProdState.value = AutoProdState.Running("1/4 Gemini menyusun cerita & karakter...", 0.15f)
                val story = storyService.generateStory(
                    userInstruction = instruction,
                    autoPickTopic = autoPickTopic,
                    visualStyle = visualStyle,
                    aspectRatio = aspectRatio,
                    sceneCount = sceneCount,
                    characterCount = characterCount,
                    supportingCharacterCount = supportingCharacterCount
                )
                settingsStore.recordStoryRun(0.0)

                val baseProject = StoryProject(
                    userId = currentUserId,
                    title = story.title,
                    topic = story.topic,
                    premise = story.premise,
                    style = visualStyle,
                    aspectRatio = aspectRatio.name,
                    status = ProjectStatus.STORY_READY.name,
                    narration = story.fullNarration,
                    dialogueSummary = story.dialogueSummary,
                    environment = story.environment,
                    characters = story.characters,
                    supportingCharacters = story.supportingCharacters,
                    scenes = story.scenes,
                    estimatedCostUsd = 0.0
                )
                val projectId = repository.createProject(baseProject).getOrThrow()
                _storyState.value = StoryGenState.Success(projectId, baseProject.copy(id = projectId))

                var generatedImages = 0L
                var cumulativeCost = 0.0
                var characterBitmap: Bitmap? = null
                var coverPath = ""
                val updatedScenes = story.scenes.toMutableList()
                val imgCost = CostEstimator.estimateImageUsd(imageModel, ImageResolutionOption.SIZE_1K)

                // Step 2: Generate primary character reference via Nano Banana
                val leadChar = story.characters.firstOrNull()
                if (leadChar != null) {
                    _autoProdState.value = AutoProdState.Running(
                        "2/4 Nano Banana membuat referensi karakter ${leadChar.name}...",
                        0.38f
                    )
                    val charPrompt = "$visualStyle cartoon character sheet, centered portrait, clean lighting: ${leadChar.visualPrompt}"
                    characterBitmap = imageService.generateImage(
                        prompt = charPrompt,
                        mode = ImageStudioMode.TEXT_TO_IMAGE,
                        modelOption = imageModel,
                        aspectRatio = AspectRatioOption.RATIO_1_1,
                        resolution = ImageResolutionOption.SIZE_1K,
                        characterName = leadChar.name
                    )
                    val charPath = MediaStorage.saveBitmapLocally(app, characterBitmap, "char")
                    coverPath = charPath
                    repository.saveImage(
                        ImageAsset(
                            userId = currentUserId,
                            projectId = projectId,
                            title = "Karakter: ${leadChar.name}",
                            prompt = charPrompt,
                            mode = ImageStudioMode.CHARACTER_REF.name,
                            modelName = imageModel.modelId,
                            aspectRatio = AspectRatioOption.RATIO_1_1.name,
                            resolution = ImageResolutionOption.SIZE_1K.name,
                            localFilePath = charPath,
                            characterName = leadChar.name,
                            sceneNumber = 0L,
                            estimatedCostUsd = imgCost
                        )
                    )
                    settingsStore.recordImageRun(imgCost)
                    generatedImages++
                    cumulativeCost += imgCost
                }

                // Step 3: Generate scene visuals using character reference consistency
                var firstScenePath = coverPath
                for (index in updatedScenes.indices) {
                    val scene = updatedScenes[index]
                    val pct = 0.50f + (0.32f * (index + 1) / updatedScenes.size.coerceAtLeast(1))
                    _autoProdState.value = AutoProdState.Running(
                        "3/4 Membuat visual Adegan ${scene.sceneNumber} (${index + 1}/${updatedScenes.size})...",
                        pct
                    )
                    val sceneBitmap = imageService.generateImage(
                        prompt = "$visualStyle, ${scene.imagePrompt}",
                        mode = if (characterBitmap != null) ImageStudioMode.CHARACTER_REF else ImageStudioMode.TEXT_TO_IMAGE,
                        modelOption = imageModel,
                        aspectRatio = aspectRatio,
                        resolution = ImageResolutionOption.SIZE_1K,
                        referenceBitmap = characterBitmap,
                        characterName = leadChar?.name.orEmpty()
                    )
                    val scenePath = MediaStorage.saveBitmapLocally(app, sceneBitmap, "scene_${scene.sceneNumber}")
                    if (index == 0) firstScenePath = scenePath
                    val imgId = repository.saveImage(
                        ImageAsset(
                            userId = currentUserId,
                            projectId = projectId,
                            title = "Adegan ${scene.sceneNumber}: ${scene.title}",
                            prompt = scene.imagePrompt,
                            mode = if (characterBitmap != null) ImageStudioMode.CHARACTER_REF.name else ImageStudioMode.TEXT_TO_IMAGE.name,
                            modelName = imageModel.modelId,
                            aspectRatio = aspectRatio.name,
                            resolution = ImageResolutionOption.SIZE_1K.name,
                            localFilePath = scenePath,
                            characterName = leadChar?.name.orEmpty(),
                            sceneNumber = scene.sceneNumber,
                            estimatedCostUsd = imgCost
                        )
                    ).getOrDefault("")
                    settingsStore.recordImageRun(imgCost)
                    generatedImages++
                    cumulativeCost += imgCost
                    updatedScenes[index] = scene.copy(imageAssetId = imgId)
                }

                // Step 4: Prepare Veo video jobs (honest DEMO_SPEC / DRAFT_SPEC when proxy unconfigured)
                _autoProdState.value = AutoProdState.Running("4/4 Menyiapkan job Veo Video Studio...", 0.90f)
                val proxyConfigured = veoService.isValidHttpsUrl(preferences.value.veoProxyUrl)
                var videoJobCount = 0L
                for (i in updatedScenes.indices) {
                    val scene = updatedScenes[i]
                    val estVideoCost = CostEstimator.estimateVideoUsd(
                        VeoModelOption.VEO_3_1_FAST,
                        VideoResolutionOption.RES_720P,
                        scene.durationSeconds.toInt().coerceIn(4, 8)
                    )
                    val vidId = repository.saveVideo(
                        VideoAsset(
                            userId = currentUserId,
                            projectId = projectId,
                            title = "Klip ${scene.sceneNumber}: ${scene.title}",
                            prompt = scene.videoPrompt.ifBlank { scene.imagePrompt },
                            mode = VideoStudioMode.IMAGE_TO_VIDEO.name,
                            modelName = VeoModelOption.VEO_3_1_FAST.modelId,
                            aspectRatio = aspectRatio.name,
                            resolution = VideoResolutionOption.RES_720P.name,
                            durationSeconds = scene.durationSeconds.coerceIn(4L, 8L),
                            status = if (proxyConfigured) VideoJobStatus.DRAFT_SPEC.name else VideoJobStatus.DEMO_SPEC.name,
                            sourceImagePath = firstScenePath,
                            estimatedCostUsd = estVideoCost
                        )
                    ).getOrDefault("")
                    updatedScenes[i] = scene.copy(videoAssetId = vidId)
                    videoJobCount++
                }

                val updateMap = mutableMapOf<String, Any>(
                    "status" to ProjectStatus.ASSETS_READY.name,
                    "scenes" to updatedScenes.map { it.toMap() },
                    "imageCount" to generatedImages,
                    "videoCount" to videoJobCount,
                    "estimatedCostUsd" to cumulativeCost
                )
                if (firstScenePath.isNotBlank()) {
                    updateMap["coverImagePath"] = firstScenePath
                }
                repository.updateProjectFields(projectId, updateMap)

                val summary = if (proxyConfigured) {
                    "Proyek selesai dibuat: $generatedImages gambar Nano Banana & $videoJobCount job Veo siap dijalankan di tab Videos."
                } else {
                    "Proyek selesai: $generatedImages gambar Nano Banana tersimpan & $videoJobCount spesifikasi klip Veo disiapkan (Mode Spec Demo — hubungkan backend Veo di Settings untuk render MP4 asli)."
                }
                _autoProdState.value = AutoProdState.Completed(projectId, summary)
                _toastEvents.tryEmit("Produksi otomatis selesai!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto production failed", e)
                _autoProdState.value = AutoProdState.PartialOrError(
                    e.localizedMessage ?: "Produksi otomatis terhenti. Periksa status App Check, koneksi, atau kuota API Anda."
                )
            }
        }
    }

    // --- Image Studio Draft Helpers ---
    fun updateImageDraft(transform: (ImageStudioDraft) -> ImageStudioDraft) {
        _imageDraft.value = transform(_imageDraft.value)
    }

    fun attachReferenceUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = MediaStorage.loadScaledBitmapFromUri(app, uri)
            if (bitmap != null) {
                _imageDraft.value = _imageDraft.value.copy(
                    referenceBitmap = bitmap,
                    referenceLabel = "Referensi dari galeri (${bitmap.width}×${bitmap.height})"
                )
                _toastEvents.tryEmit("Gambar referensi berhasil dimuat.")
            } else {
                _toastEvents.tryEmit("Gagal membaca gambar yang dipilih.")
            }
        }
    }

    fun loadSavedImageAsReference(asset: ImageAsset, mode: ImageStudioMode = ImageStudioMode.CHARACTER_REF) {
        viewModelScope.launch {
            val bitmap = MediaStorage.loadBitmapFromPath(asset.localFilePath)
            if (bitmap != null) {
                _imageDraft.value = _imageDraft.value.copy(
                    mode = mode,
                    projectId = asset.projectId,
                    characterName = asset.characterName,
                    referenceBitmap = bitmap,
                    referenceLabel = "Ref: ${asset.title}"
                )
                _toastEvents.tryEmit("Gambar dimuat sebagai referensi.")
            } else {
                _toastEvents.tryEmit("File gambar lokal tidak ditemukan.")
            }
        }
    }

    fun importFreeImageUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = MediaStorage.loadScaledBitmapFromUri(app, uri)
            if (bitmap != null) {
                _imageDraft.value = _imageDraft.value.copy(
                    engineMode = ImageEngineMode.FREE_IMPORT,
                    mode = ImageStudioMode.FREE_IMPORT,
                    importedBitmap = bitmap,
                    importedLabel = "Impor lokal (${bitmap.width}×${bitmap.height})"
                )
                _imageGenState.value = ImageGenState.Idle
                _toastEvents.tryEmit("Gambar berhasil dipilih. Sesuaikan rasio/metadata lalu tekan Simpan ke Galeri.")
            } else {
                _toastEvents.tryEmit("Gagal membaca file gambar yang dipilih.")
            }
        }
    }

    fun clearImportedImage() {
        _imageDraft.value = _imageDraft.value.copy(importedBitmap = null, importedLabel = "")
    }

    fun saveImportedFreeImage() {
        val draft = _imageDraft.value
        val rawBitmap = draft.importedBitmap
        if (rawBitmap == null) {
            _imageGenState.value = ImageGenState.Error("Pilih gambar terlebih dahulu (upload atau impor hasil generator eksternal).")
            return
        }
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading("Memproses & menyimpan gambar impor gratis...")
            try {
                val processedBitmap = if (draft.cropImportedToRatio) {
                    MediaStorage.cropBitmapToAspectRatio(rawBitmap, draft.aspectRatio.floatRatio)
                } else {
                    rawBitmap
                }
                val localPath = MediaStorage.saveBitmapLocally(app, processedBitmap, "import_free")
                val assetTitle = draft.title.ifBlank {
                    if (draft.characterName.isNotBlank()) "Ref: ${draft.characterName}"
                    else if (draft.sceneNumber > 0) "Adegan ${draft.sceneNumber}"
                    else "Gambar Impor Gratis"
                }
                val promptText = draft.prompt.ifBlank { "Gambar diunggah pengguna (Free Mode)" }
                val saveRes = repository.saveImage(
                    ImageAsset(
                        userId = currentUserId,
                        projectId = draft.projectId,
                        title = assetTitle,
                        prompt = promptText,
                        mode = ImageStudioMode.FREE_IMPORT.name,
                        modelName = "local-import-free",
                        aspectRatio = draft.aspectRatio.name,
                        resolution = draft.resolution.name,
                        localFilePath = localPath,
                        characterName = draft.characterName,
                        sceneNumber = draft.sceneNumber.toLong(),
                        estimatedCostUsd = 0.0
                    )
                )
                saveRes.fold(
                    onSuccess = { assetId ->
                        if (draft.projectId.isNotBlank()) {
                            val currentProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                            val proj = currentProjects.firstOrNull { it.id == draft.projectId }
                            if (proj != null) {
                                val updates = mutableMapOf<String, Any>(
                                    "imageCount" to (proj.imageCount + 1L)
                                )
                                if (proj.coverImagePath.isBlank()) {
                                    updates["coverImagePath"] = localPath
                                }
                                repository.updateProjectFields(proj.id, updates)
                            }
                        }
                        _imageGenState.value = ImageGenState.Success(assetId, processedBitmap, localPath, promptText)
                        _imageDraft.value = _imageDraft.value.copy(importedBitmap = null, importedLabel = "")
                        _toastEvents.tryEmit("Gambar gratis disimpan ke galeri proyek & siap dipakai untuk Video Engine!")
                    },
                    onFailure = { err ->
                        _imageGenState.value = ImageGenState.Error("Gagal menyimpan gambar impor: ${err.localizedMessage}")
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageGenState.value = ImageGenState.Error(e.localizedMessage ?: "Gagal memproses gambar impor.")
            }
        }
    }

    fun prefillImageFromScene(project: StoryProject, scene: StoryScene) {
        val allCharacters = project.characters + project.supportingCharacters
        val matchingChars = if (scene.charactersPresent.isNotEmpty()) {
            allCharacters.filter { ch ->
                scene.charactersPresent.any { it.equals(ch.name, ignoreCase = true) }
            }
        } else {
            emptyList()
        }
        val consistencySuffix = if (matchingChars.isNotEmpty()) {
            "\nConsistent characters: " + matchingChars.joinToString("; ") {
                it.visualPrompt.ifBlank { it.toConsistencyLockLine() }
            }
        } else {
            ""
        }
        val preferredEngine = when {
            preferences.value.preferredFreeImageEngine == FreeImageEnginePreference.POLLINATIONS_FREE ->
                ImageEngineMode.POLLINATIONS_FREE
            else -> ImageEngineMode.GEMINI_FREE
        }
        _imageDraft.value = _imageDraft.value.copy(
            prompt = "${project.style}, ${scene.imagePrompt}$consistencySuffix",
            title = "Adegan ${scene.sceneNumber}: ${scene.title}",
            projectId = project.id,
            sceneNumber = scene.sceneNumber.toInt(),
            characterName = matchingChars.firstOrNull()?.name ?: scene.charactersPresent.firstOrNull().orEmpty(),
            aspectRatio = AspectRatioOption.fromRaw(project.aspectRatio),
            engineMode = preferredEngine,
            mode = if (_imageDraft.value.referenceBitmap != null) {
                ImageStudioMode.CHARACTER_REF
            } else {
                ImageStudioMode.TEXT_TO_IMAGE
            }
        )
    }

    fun requestGenerateImage() {
        val draft = _imageDraft.value
        when (draft.engineMode) {
            ImageEngineMode.FREE_IMPORT -> saveImportedFreeImage()
            ImageEngineMode.GEMINI_FREE, ImageEngineMode.POLLINATIONS_FREE -> {
                if (draft.prompt.isBlank()) {
                    _imageGenState.value = ImageGenState.Error("Tuliskan prompt visual terlebih dahulu.")
                    return
                }
                executeFreeImageGeneration(draft)
            }
            ImageEngineMode.PREMIUM_NANO_BANANA -> {
                if (!preferences.value.paidIntegrationsEnabled) {
                    _imageGenState.value = ImageGenState.Error(
                        "Engine Pro/Paid (Nano Banana / Imagen 3) terkunci. Gunakan Gemini Free Image / Pollinations Free (Rp 0) atau aktifkan mode berbayar di Settings."
                    )
                    return
                }
                if (draft.prompt.isBlank()) {
                    _imageGenState.value = ImageGenState.Error("Tuliskan prompt visual terlebih dahulu.")
                    return
                }
                val cost = CostEstimator.estimateImageUsd(draft.model, draft.resolution)
                runWithCostGate(
                    title = "Peringatan Biaya: Generasi Gambar Pro",
                    description = "Menghasilkan 1 gambar ${draft.aspectRatio.label} (${draft.resolution.label}) dengan mode ${draft.mode.label}. Fitur Pro/Paid ini membutuhkan billing.",
                    modelLabel = draft.model.displayName,
                    estimatedCostUsd = cost
                ) {
                    executeImageGeneration(draft, cost)
                }
            }
        }
    }

    private fun executeFreeImageGeneration(draft: ImageStudioDraft) {
        viewModelScope.launch {
            val enginePref = if (draft.engineMode == ImageEngineMode.POLLINATIONS_FREE) {
                FreeImageEnginePreference.POLLINATIONS_FREE
            } else {
                FreeImageEnginePreference.GEMINI_FREE
            }
            val label = if (enginePref == FreeImageEnginePreference.GEMINI_FREE) {
                "Membuat gambar gratis (Gemini Free Image + auto-fallback Pollinations)..."
            } else {
                "Membuat gambar gratis via Pollinations Free (Tanpa API Key)..."
            }
            _imageGenState.value = ImageGenState.Loading(label)
            try {
                val res = freeImageService.generateFreeImage(
                    prompt = draft.prompt,
                    aspectRatio = draft.aspectRatio,
                    preferredEngine = enginePref,
                    geminiApiKey = preferences.value.geminiApiKey,
                    referenceBitmap = draft.referenceBitmap
                )
                val localPath = MediaStorage.saveBitmapLocally(app, res.bitmap, "free_studio")
                val assetTitle = draft.title.ifBlank { draft.prompt.take(40) }
                val saveMode = if (draft.referenceBitmap != null && draft.mode == ImageStudioMode.CHARACTER_REF) {
                    ImageStudioMode.CHARACTER_REF.name
                } else {
                    ImageStudioMode.TEXT_TO_IMAGE.name
                }
                val saveRes = repository.saveImage(
                    ImageAsset(
                        userId = currentUserId,
                        projectId = draft.projectId,
                        title = assetTitle,
                        prompt = draft.prompt,
                        mode = saveMode,
                        modelName = res.modelUsed,
                        aspectRatio = draft.aspectRatio.name,
                        resolution = draft.resolution.name,
                        localFilePath = localPath,
                        characterName = draft.characterName,
                        sceneNumber = draft.sceneNumber.toLong(),
                        estimatedCostUsd = 0.0
                    )
                )
                val assetId = saveRes.getOrDefault("")
                settingsStore.recordImageRun(0.0)
                if (draft.projectId.isNotBlank()) {
                    val currentProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    val proj = currentProjects.firstOrNull { it.id == draft.projectId }
                    if (proj != null) {
                        val updates = mutableMapOf<String, Any>(
                            "imageCount" to (proj.imageCount + 1L)
                        )
                        if (proj.coverImagePath.isBlank()) updates["coverImagePath"] = localPath
                        repository.updateProjectFields(proj.id, updates)
                    }
                }
                refreshStorageStats()
                _imageGenState.value = ImageGenState.Success(assetId, res.bitmap, localPath, draft.prompt)
                _toastEvents.tryEmit(res.note)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Free image generation failed", e)
                _imageGenState.value = ImageGenState.Error(
                    e.localizedMessage ?: "Gagal membuat gambar gratis. Coba lagi beberapa saat."
                )
            }
        }
    }

    fun regenerateImageAsset(asset: ImageAsset) {
        val ratio = AspectRatioOption.fromRaw(asset.aspectRatio)
        val engine = if (asset.modelName == FreeModelRegistry.POLLINATIONS_FREE) {
            ImageEngineMode.POLLINATIONS_FREE
        } else {
            ImageEngineMode.GEMINI_FREE
        }
        val regenDraft = ImageStudioDraft(
            prompt = asset.prompt,
            engineMode = engine,
            mode = ImageStudioMode.TEXT_TO_IMAGE,
            aspectRatio = ratio,
            resolution = ImageResolutionOption.fromRaw(asset.resolution),
            projectId = asset.projectId,
            characterName = asset.characterName,
            sceneNumber = asset.sceneNumber.toInt(),
            title = asset.title
        )
        _imageDraft.value = regenDraft
        executeFreeImageGeneration(regenDraft)
    }

    fun regenerateSceneImage(project: StoryProject, scene: StoryScene) {
        viewModelScope.launch {
            _regeneratingSceneNumber.value = scene.sceneNumber
            try {
                val allChars = project.characters + project.supportingCharacters
                val matchingChars = allChars.filter { ch ->
                    scene.charactersPresent.any { it.equals(ch.name, ignoreCase = true) }
                }
                val lockSuffix = if (matchingChars.isNotEmpty()) {
                    ". Consistent characters: " + matchingChars.joinToString("; ") {
                        it.visualPrompt.ifBlank { it.toConsistencyLockLine() }
                    }
                } else ""
                val prompt = "${project.style} cartoon illustration, no text, no watermark. ${scene.imagePrompt}$lockSuffix"
                val ratio = AspectRatioOption.fromRaw(project.aspectRatio)
                val prefs = preferences.value
                val res = freeImageService.generateFreeImage(
                    prompt = prompt,
                    aspectRatio = ratio,
                    preferredEngine = prefs.preferredFreeImageEngine,
                    geminiApiKey = prefs.geminiApiKey,
                    seed = (System.currentTimeMillis() and 0xFFFFFF).toInt()
                )
                val localPath = MediaStorage.saveBitmapLocally(app, res.bitmap, "regen_scene_${scene.sceneNumber}")
                val imgId = repository.saveImage(
                    ImageAsset(
                        userId = currentUserId,
                        projectId = project.id,
                        title = "Adegan ${scene.sceneNumber}: ${scene.title}",
                        prompt = prompt,
                        mode = ImageStudioMode.TEXT_TO_IMAGE.name,
                        modelName = res.modelUsed,
                        aspectRatio = project.aspectRatio,
                        resolution = ImageResolutionOption.SIZE_1K.name,
                        localFilePath = localPath,
                        characterName = matchingChars.firstOrNull()?.name.orEmpty(),
                        sceneNumber = scene.sceneNumber,
                        estimatedCostUsd = 0.0
                    )
                ).getOrDefault("")
                val updatedScenes = project.scenes.map {
                    if (it.sceneNumber == scene.sceneNumber) it.copy(imageAssetId = imgId) else it
                }
                val updates = mutableMapOf<String, Any>(
                    "scenes" to updatedScenes.map { it.toMap() },
                    "imageCount" to (project.imageCount + 1L)
                )
                if (scene.sceneNumber == 1L || project.coverImagePath.isBlank()) {
                    updates["coverImagePath"] = localPath
                }
                repository.updateProjectFields(project.id, updates)
                settingsStore.recordImageRun(0.0)
                refreshStorageStats()
                _toastEvents.tryEmit("Gambar Adegan ${scene.sceneNumber} diperbarui! (${res.note})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastEvents.tryEmit("Gagal generate ulang adegan ${scene.sceneNumber}: ${e.localizedMessage}")
            } finally {
                _regeneratingSceneNumber.value = null
            }
        }
    }

    fun updateSceneInProject(project: StoryProject, updatedScene: StoryScene) {
        viewModelScope.launch {
            val updatedScenes = project.scenes.map {
                if (it.sceneNumber == updatedScene.sceneNumber) updatedScene else it
            }
            repository.updateProjectFields(
                project.id,
                mapOf("scenes" to updatedScenes.map { it.toMap() })
            ).fold(
                onSuccess = { _toastEvents.tryEmit("Adegan ${updatedScene.sceneNumber} disimpan!") },
                onFailure = { _toastEvents.tryEmit("Gagal menyimpan adegan: ${it.localizedMessage}") }
            )
        }
    }

    private fun executeImageGeneration(draft: ImageStudioDraft, costUsd: Double) {
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading("Menghasilkan gambar via ${draft.model.displayName} (30–60 dtk)...")
            try {
                val bitmap = imageService.generateImage(
                    prompt = draft.prompt,
                    mode = draft.mode,
                    modelOption = draft.model,
                    aspectRatio = draft.aspectRatio,
                    resolution = draft.resolution,
                    referenceBitmap = draft.referenceBitmap,
                    characterName = draft.characterName
                )
                val localPath = MediaStorage.saveBitmapLocally(app, bitmap, "studio")
                val assetTitle = draft.title.ifBlank { draft.prompt.take(40) }
                val saveRes = repository.saveImage(
                    ImageAsset(
                        userId = currentUserId,
                        projectId = draft.projectId,
                        title = assetTitle,
                        prompt = draft.prompt,
                        mode = draft.mode.name,
                        modelName = draft.model.modelId,
                        aspectRatio = draft.aspectRatio.name,
                        resolution = draft.resolution.name,
                        localFilePath = localPath,
                        characterName = draft.characterName,
                        sceneNumber = draft.sceneNumber.toLong(),
                        estimatedCostUsd = costUsd
                    )
                )
                val assetId = saveRes.getOrDefault("")
                settingsStore.recordImageRun(costUsd)

                if (draft.projectId.isNotBlank()) {
                    val currentProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    val proj = currentProjects.firstOrNull { it.id == draft.projectId }
                    if (proj != null) {
                        val updates = mutableMapOf<String, Any>(
                            "imageCount" to (proj.imageCount + 1L),
                            "estimatedCostUsd" to (proj.estimatedCostUsd + costUsd)
                        )
                        if (proj.coverImagePath.isBlank()) {
                            updates["coverImagePath"] = localPath
                        }
                        repository.updateProjectFields(proj.id, updates)
                    }
                }

                _imageGenState.value = ImageGenState.Success(assetId, bitmap, localPath, draft.prompt)
                _toastEvents.tryEmit("Gambar berhasil dibuat & disimpan!")
            } catch (e: TimeoutCancellationException) {
                _imageGenState.value = ImageGenState.Error("Pembuatan gambar timeout setelah 60 detik. Coba lagi.")
            } catch (e: QuotaExceededException) {
                _imageGenState.value = ImageGenState.Error("Kuota Nano Banana terlampaui atau belum tersedia untuk proyek ini. Coba lagi nanti atau gunakan Mode Free-First untuk membuat cerita & storyboard gratis.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenState.Error(
                    e.localizedMessage ?: "Generasi gambar gagal."
                )
            }
        }
    }

    fun exportImageToGallery(asset: ImageAsset) {
        viewModelScope.launch {
            MediaStorage.exportImageToGallery(app, asset.localFilePath, asset.title).fold(
                onSuccess = { _toastEvents.tryEmit("Gambar disimpan ke Galeri (Pictures/AnimoraAI)!") },
                onFailure = { _toastEvents.tryEmit("Gagal menyimpan ke galeri: ${it.localizedMessage}") }
            )
        }
    }

    fun deleteImageAsset(asset: ImageAsset) {
        viewModelScope.launch {
            repository.deleteImage(asset.id).fold(
                onSuccess = {
                    MediaStorage.deleteLocalFile(asset.localFilePath)
                    _toastEvents.tryEmit("Gambar dihapus.")
                },
                onFailure = { _toastEvents.tryEmit("Gagal menghapus: ${it.localizedMessage}") }
            )
        }
    }

    // --- Video Studio Draft & Real Veo Integration ---
    fun updateVideoDraft(transform: (VideoStudioDraft) -> VideoStudioDraft) {
        _videoDraft.value = transform(_videoDraft.value)
    }

    fun attachVideoSourceUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = MediaStorage.loadScaledBitmapFromUri(app, uri)
            if (bitmap != null) {
                val path = MediaStorage.saveBitmapLocally(app, bitmap, "veo_src")
                _videoDraft.value = _videoDraft.value.copy(
                    mode = VideoStudioMode.IMAGE_TO_VIDEO,
                    sourceBitmap = bitmap,
                    sourceImagePath = path
                )
                _toastEvents.tryEmit("Frame awal dipilih untuk Gambar ke Video.")
            } else {
                _toastEvents.tryEmit("Gagal memuat gambar frame awal.")
            }
        }
    }

    fun loadSavedImageForVideo(asset: ImageAsset) {
        viewModelScope.launch {
            val bitmap = MediaStorage.loadBitmapFromPath(asset.localFilePath)
            _videoDraft.value = _videoDraft.value.copy(
                mode = VideoStudioMode.IMAGE_TO_VIDEO,
                projectId = asset.projectId,
                title = asset.title,
                prompt = asset.prompt,
                sourceBitmap = bitmap,
                sourceImagePath = asset.localFilePath
            )
            _toastEvents.tryEmit("Frame '${asset.title}' dikirim ke Video Studio!")
        }
    }

    fun prefillVideoFromScene(project: StoryProject, scene: StoryScene, sourceImagePath: String = "") {
        viewModelScope.launch {
            val bmp = if (sourceImagePath.isNotBlank()) MediaStorage.loadBitmapFromPath(sourceImagePath) else null
            _videoDraft.value = _videoDraft.value.copy(
                prompt = scene.videoPrompt.ifBlank { scene.imagePrompt },
                title = "Klip ${scene.sceneNumber}: ${scene.title}",
                projectId = project.id,
                aspectRatio = AspectRatioOption.fromRaw(project.aspectRatio),
                durationSeconds = scene.durationSeconds.toInt().coerceIn(4, 8),
                mode = if (bmp != null) VideoStudioMode.IMAGE_TO_VIDEO else VideoStudioMode.TEXT_TO_VIDEO,
                sourceImagePath = sourceImagePath,
                sourceBitmap = bmp
            )
        }
    }

    fun requestVideoGeneration() {
        val draft = _videoDraft.value
        if (draft.prompt.isBlank()) {
            _videoGenState.value = VideoGenState.Error("Tuliskan prompt gerakan video terlebih dahulu.")
            return
        }
        val paidEnabled = preferences.value.paidIntegrationsEnabled
        val proxyUrl = preferences.value.veoProxyUrl
        val isBackendConfigured = veoService.isValidHttpsUrl(proxyUrl)
        val estimatedCost = CostEstimator.estimateVideoUsd(draft.model, draft.resolution, draft.durationSeconds)

        if (!paidEnabled || !isBackendConfigured) {
            // Honest spec-saving mode (never submits paid Veo jobs in Free-First Mode!)
            saveVeoDemoSpec(draft, estimatedCost)
            return
        }

        runWithCostGate(
            title = "Peringatan Biaya: Render Video Veo",
            description = "Mengirim job ${draft.mode.label} (${draft.durationSeconds} dtk, ${draft.resolution.label}, ${draft.aspectRatio.label}) ke backend Veo Anda. Render video Veo berpotensi menimbulkan biaya.",
            modelLabel = draft.model.displayName,
            estimatedCostUsd = estimatedCost
        ) {
            submitRealVeoJob(proxyUrl, draft, estimatedCost)
        }
    }

    private fun saveVeoDemoSpec(draft: VideoStudioDraft, estimatedCost: Double) {
        viewModelScope.launch {
            _videoGenState.value = VideoGenState.Submitting("Menyimpan spesifikasi job (Mode Spec Demo)...")
            val saveRes = repository.saveVideo(
                VideoAsset(
                    userId = currentUserId,
                    projectId = draft.projectId,
                    title = draft.title.ifBlank { draft.prompt.take(40) },
                    prompt = draft.prompt,
                    mode = draft.mode.name,
                    modelName = draft.model.modelId,
                    aspectRatio = draft.aspectRatio.name,
                    resolution = draft.resolution.name,
                    durationSeconds = draft.durationSeconds.toLong(),
                    status = VideoJobStatus.DEMO_SPEC.name,
                    progressPercent = 0L,
                    sourceImagePath = draft.sourceImagePath,
                    estimatedCostUsd = estimatedCost
                )
            )
            saveRes.fold(
                onSuccess = { vidId ->
                    _videoGenState.value = VideoGenState.SpecSaved(vidId, isDemoSpec = true)
                    _toastEvents.tryEmit("Spec demo Veo disimpan. Hubungkan backend HTTPS di Settings untuk render nyata.")
                },
                onFailure = {
                    _videoGenState.value = VideoGenState.Error("Gagal menyimpan spesifikasi: ${it.localizedMessage}")
                }
            )
        }
    }

    private fun submitRealVeoJob(proxyUrl: String, draft: VideoStudioDraft, estimatedCost: Double) {
        viewModelScope.launch {
            _videoGenState.value = VideoGenState.Submitting("Mengirim pekerjaan ke backend Veo...")
            val startRes = veoService.startGeneration(
                proxyBaseUrl = proxyUrl,
                prompt = draft.prompt,
                mode = draft.mode,
                model = draft.model,
                aspectRatio = draft.aspectRatio,
                resolution = draft.resolution,
                durationSeconds = draft.durationSeconds,
                sourceBitmap = draft.sourceBitmap
            )
            startRes.fold(
                onSuccess = { started ->
                    val saveRes = repository.saveVideo(
                        VideoAsset(
                            userId = currentUserId,
                            projectId = draft.projectId,
                            title = draft.title.ifBlank { draft.prompt.take(40) },
                            prompt = draft.prompt,
                            mode = draft.mode.name,
                            modelName = draft.model.modelId,
                            aspectRatio = draft.aspectRatio.name,
                            resolution = draft.resolution.name,
                            durationSeconds = draft.durationSeconds.toLong(),
                            status = VideoJobStatus.PROCESSING.name,
                            progressPercent = 10L,
                            operationName = started.operationName,
                            sourceImagePath = draft.sourceImagePath,
                            estimatedCostUsd = estimatedCost
                        )
                    )
                    val videoId = saveRes.getOrDefault("")
                    settingsStore.recordVideoJob(estimatedCost)
                    if (videoId.isNotBlank()) {
                        startPollingVeoJob(proxyUrl, videoId, started.operationName)
                    }
                },
                onFailure = { err ->
                    _videoGenState.value = VideoGenState.Error(
                        err.localizedMessage ?: "Gagal menghubungi backend Veo."
                    )
                }
            )
        }
    }

    fun startPollingVeoJob(proxyUrl: String, videoId: String, operationName: String) {
        activePollJob?.cancel()
        activePollJob = viewModelScope.launch {
            _videoGenState.value = VideoGenState.Polling(videoId, 15, operationName)
            repeat(40) { attempt ->
                delay(5_000L)
                val pollRes = veoService.pollOperation(proxyUrl, operationName)
                pollRes.onSuccess { poll ->
                    if (!poll.done) {
                        val pct = poll.progressPercent.coerceAtLeast(10 + attempt * 2).coerceAtMost(95)
                        _videoGenState.value = VideoGenState.Polling(videoId, pct, operationName)
                        repository.updateVideoFields(
                            videoId,
                            mapOf("progressPercent" to pct.toLong(), "status" to VideoJobStatus.PROCESSING.name)
                        )
                    } else if (poll.errorMessage.isNotBlank()) {
                        repository.updateVideoFields(
                            videoId,
                            mapOf("status" to VideoJobStatus.FAILED.name, "errorMessage" to poll.errorMessage.take(1000))
                        )
                        _videoGenState.value = VideoGenState.Error(poll.errorMessage)
                        return@launch
                    } else {
                        var localPath = ""
                        if (poll.inlineVideoBytes != null) {
                            localPath = MediaStorage.saveVideoBytesLocally(app, poll.inlineVideoBytes, "veo")
                        } else if (poll.videoUri.startsWith("https://")) {
                            veoService.downloadVideo(poll.videoUri).onSuccess { bytes ->
                                localPath = MediaStorage.saveVideoBytesLocally(app, bytes, "veo")
                            }
                        }
                        repository.updateVideoFields(
                            videoId,
                            mapOf(
                                "status" to VideoJobStatus.SUCCEEDED.name,
                                "progressPercent" to 100L,
                                "videoUri" to poll.videoUri.take(1000),
                                "localFilePath" to localPath.take(500)
                            )
                        )
                        _videoGenState.value = VideoGenState.Completed(videoId, "Video Veo selesai dirender!")
                        _toastEvents.tryEmit("Video Veo siap diputar!")
                        return@launch
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Poll attempt failed: ${err.message}")
                }
            }
            _videoGenState.value = VideoGenState.Error("Polling timeout. Periksa status job secara berkala.")
        }
    }

    // --- Free Local Storytelling MP4 Renderer ---
    fun renderProjectLocalMp4(project: StoryProject, enableTts: Boolean = true) {
        viewModelScope.launch {
            val allImages = (imagesState.value as? UiState.Success)?.data.orEmpty()
            val projectImages = allImages.filter { it.projectId == project.id }
            if (projectImages.isEmpty()) {
                _localRenderState.value = LocalRenderState.Error(
                    "Proyek '${project.title}' belum memiliki gambar adegan. Buat gambar gratis terlebih dahulu di Image Studio atau detail proyek."
                )
                return@launch
            }
            _localRenderState.value = LocalRenderState.Rendering("Menyiapkan adegan proyek...", 0.02f)
            val clips = mutableListOf<RenderSceneClip>()
            var coverPath = ""
            for (scene in project.scenes.sortedBy { it.sceneNumber }) {
                val imgAsset = projectImages.firstOrNull { it.id == scene.imageAssetId }
                    ?: projectImages.firstOrNull { it.sceneNumber == scene.sceneNumber }
                    ?: continue
                val bmp = MediaStorage.loadBitmapFromPath(imgAsset.localFilePath) ?: continue
                if (coverPath.isBlank()) coverPath = imgAsset.localFilePath
                clips.add(
                    RenderSceneClip(
                        bitmap = bmp,
                        title = scene.title,
                        narration = scene.narration,
                        dialogue = scene.dialogue,
                        motionPrompt = scene.videoPrompt,
                        durationSeconds = scene.durationSeconds.toInt().coerceIn(4, 10)
                    )
                )
            }
            if (clips.isEmpty()) {
                // Fall back to any project images in order
                for (img in projectImages.sortedBy { it.sceneNumber }) {
                    val bmp = MediaStorage.loadBitmapFromPath(img.localFilePath) ?: continue
                    if (coverPath.isBlank()) coverPath = img.localFilePath
                    clips.add(
                        RenderSceneClip(
                            bitmap = bmp,
                            title = img.title,
                            narration = img.prompt.take(180),
                            dialogue = "",
                            motionPrompt = "slow zoom in",
                            durationSeconds = 6
                        )
                    )
                }
            }
            if (clips.isEmpty()) {
                _localRenderState.value = LocalRenderState.Error("File gambar lokal tidak ditemukan di perangkat.")
                return@launch
            }

            val ratio = AspectRatioOption.fromRaw(project.aspectRatio)
            val outDir = File(app.filesDir, "animora_videos").apply { mkdirs() }
            val safeName = project.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "animora_story" }
            val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.mp4")
            val totalDurSec = clips.sumOf { it.durationSeconds }.coerceIn(4, 300).toLong()

            val useSubtitles = preferences.value.storyEnableSubtitles
            val renderRes = localVideoRenderer.renderStoryMp4(
                context = app,
                clips = clips,
                aspectRatio = ratio,
                outputFile = outFile,
                enableTts = enableTts,
                enableSubtitles = useSubtitles,
                onProgress = { label, pct ->
                    _localRenderState.value = LocalRenderState.Rendering(label, pct)
                }
            )
            renderRes.fold(
                onSuccess = { mp4File ->
                    val videoId = repository.saveVideo(
                        VideoAsset(
                            userId = currentUserId,
                            projectId = project.id,
                            title = "${project.title} (MP4 Lokal)",
                            prompt = "Render offline ${clips.size} adegan • Ken Burns" +
                                (if (useSubtitles) " + Subtitle" else "") +
                                " + ${if (enableTts) "TTS Indonesia" else "Tanpa Suara"}",
                            mode = VideoStudioMode.IMAGE_TO_VIDEO.name,
                            modelName = MODEL_LOCAL_MEDIACODEC_FREE,
                            aspectRatio = project.aspectRatio,
                            resolution = VideoResolutionOption.RES_720P.name,
                            durationSeconds = totalDurSec,
                            status = VideoJobStatus.SUCCEEDED.name,
                            progressPercent = 100L,
                            localFilePath = mp4File.absolutePath,
                            sourceImagePath = coverPath,
                            estimatedCostUsd = 0.0
                        )
                    ).getOrDefault("")
                    repository.updateProjectFields(
                        project.id,
                        mapOf(
                            "videoCount" to (project.videoCount + 1L),
                            "status" to ProjectStatus.COMPLETED.name
                        )
                    )
                    settingsStore.recordVideoJob(0.0)
                    refreshStorageStats()
                    _localRenderState.value = LocalRenderState.Completed(
                        videoId = videoId,
                        localPath = mp4File.absolutePath,
                        message = "Video MP4 lokal '${project.title}' (${totalDurSec} dtk) selesai & siap diputar/export!"
                    )
                    _toastEvents.tryEmit("Video MP4 lokal selesai! Siap diputar & disimpan ke Movies/AnimoraAI.")
                },
                onFailure = { err ->
                    _localRenderState.value = LocalRenderState.Error(
                        err.localizedMessage ?: "Gagal merender video MP4 lokal."
                    )
                }
            )
        }
    }

    fun renderLocalFromGalleryImages(
        title: String,
        aspectRatio: AspectRatioOption,
        selectedAssets: List<ImageAsset>,
        enableTts: Boolean
    ) {
        viewModelScope.launch {
            if (selectedAssets.isEmpty()) {
                _localRenderState.value = LocalRenderState.Error("Pilih minimal 1 gambar dari galeri untuk dirender ke MP4.")
                return@launch
            }
            _localRenderState.value = LocalRenderState.Rendering("Memuat gambar galeri...", 0.04f)
            val clips = selectedAssets.mapNotNull { asset ->
                val bmp = MediaStorage.loadBitmapFromPath(asset.localFilePath) ?: return@mapNotNull null
                RenderSceneClip(
                    bitmap = bmp,
                    title = asset.title,
                    narration = asset.title,
                    dialogue = "",
                    motionPrompt = "slow zoom in",
                    durationSeconds = 5
                )
            }
            if (clips.isEmpty()) {
                _localRenderState.value = LocalRenderState.Error("Gambar yang dipilih tidak tersedia di penyimpanan lokal.")
                return@launch
            }
            val outDir = File(app.filesDir, "animora_videos").apply { mkdirs() }
            val outFile = File(outDir, "galeri_${System.currentTimeMillis()}.mp4")
            val totalDurSec = clips.sumOf { it.durationSeconds }.coerceIn(4, 300).toLong()
            val cleanTitle = title.ifBlank { "Kompilasi Animora (${clips.size} Adegan)" }

            localVideoRenderer.renderStoryMp4(
                context = app,
                clips = clips,
                aspectRatio = aspectRatio,
                outputFile = outFile,
                enableTts = enableTts,
                onProgress = { label, pct ->
                    _localRenderState.value = LocalRenderState.Rendering(label, pct)
                }
            ).fold(
                onSuccess = { mp4File ->
                    val videoId = repository.saveVideo(
                        VideoAsset(
                            userId = currentUserId,
                            projectId = selectedAssets.firstOrNull()?.projectId.orEmpty(),
                            title = cleanTitle,
                            prompt = "Kompilasi lokal ${clips.size} gambar • Ken Burns + Subtitle",
                            mode = VideoStudioMode.IMAGE_TO_VIDEO.name,
                            modelName = MODEL_LOCAL_MEDIACODEC_FREE,
                            aspectRatio = aspectRatio.name,
                            resolution = VideoResolutionOption.RES_720P.name,
                            durationSeconds = totalDurSec,
                            status = VideoJobStatus.SUCCEEDED.name,
                            progressPercent = 100L,
                            localFilePath = mp4File.absolutePath,
                            sourceImagePath = selectedAssets.firstOrNull()?.localFilePath.orEmpty(),
                            estimatedCostUsd = 0.0
                        )
                    ).getOrDefault("")
                    settingsStore.recordVideoJob(0.0)
                    refreshStorageStats()
                    _localRenderState.value = LocalRenderState.Completed(
                        videoId = videoId,
                        localPath = mp4File.absolutePath,
                        message = "Kompilasi MP4 lokal selesai (${totalDurSec} dtk)!"
                    )
                    _toastEvents.tryEmit("Video MP4 lokal selesai!")
                },
                onFailure = { err ->
                    _localRenderState.value = LocalRenderState.Error(err.localizedMessage ?: "Gagal merender MP4.")
                }
            )
        }
    }

    fun exportVideoToGallery(asset: VideoAsset) {
        viewModelScope.launch {
            MediaStorage.exportVideoToGallery(app, asset.localFilePath, asset.title).fold(
                onSuccess = { _toastEvents.tryEmit("Video disimpan ke Movies/AnimoraAI!") },
                onFailure = { _toastEvents.tryEmit("Gagal menyimpan video: ${it.localizedMessage}") }
            )
        }
    }

    fun deleteVideoAsset(asset: VideoAsset) {
        viewModelScope.launch {
            repository.deleteVideo(asset.id).fold(
                onSuccess = {
                    MediaStorage.deleteLocalFile(asset.localFilePath)
                    refreshStorageStats()
                    _toastEvents.tryEmit("Job video dihapus.")
                },
                onFailure = { _toastEvents.tryEmit("Gagal menghapus video: ${it.localizedMessage}") }
            )
        }
    }

    fun deleteProject(project: StoryProject) {
        viewModelScope.launch {
            repository.deleteProject(project.id).fold(
                onSuccess = {
                    if (_selectedProjectId.value == project.id) {
                        _selectedProjectId.value = null
                    }
                    _toastEvents.tryEmit("Proyek '${project.title}' dihapus.")
                },
                onFailure = { _toastEvents.tryEmit("Gagal menghapus proyek: ${it.localizedMessage}") }
            )
        }
    }

    fun renameProject(projectId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.updateProjectFields(projectId, mapOf("title" to newTitle.trim().take(120))).fold(
                onSuccess = { _toastEvents.tryEmit("Judul proyek diperbarui.") },
                onFailure = { _toastEvents.tryEmit("Gagal memperbarui judul.") }
            )
        }
    }

    // --- Settings Actions ---
    fun saveGeminiApiKey(rawKey: String) {
        viewModelScope.launch {
            settingsStore.saveGeminiApiKey(rawKey)
            _geminiHealthMessage.value = null
            _toastEvents.tryEmit(
                if (rawKey.isBlank()) "API Key Google AI Studio dihapus (engine gratis tanpa key tetap aktif)."
                else "API Key Google AI Studio disimpan terenkripsi dengan Android Keystore!"
            )
        }
    }

    fun testGeminiApiKey(rawKey: String) {
        viewModelScope.launch {
            _isTestingGemini.value = true
            _geminiHealthMessage.value = null
            restStoryService.testConnection(rawKey).fold(
                onSuccess = { _geminiHealthMessage.value = "✓ $it" },
                onFailure = { _geminiHealthMessage.value = "✕ ${it.localizedMessage ?: "Gagal terhubung ke Gemini API"}" }
            )
            _isTestingGemini.value = false
        }
    }

    fun setPreferredFreeImageEngine(engine: FreeImageEnginePreference) {
        viewModelScope.launch {
            settingsStore.setPreferredFreeImageEngine(engine)
            _imageDraft.value = _imageDraft.value.copy(
                engineMode = if (engine == FreeImageEnginePreference.POLLINATIONS_FREE) {
                    ImageEngineMode.POLLINATIONS_FREE
                } else {
                    ImageEngineMode.GEMINI_FREE
                }
            )
            _toastEvents.tryEmit("Engine gambar gratis default: ${engine.label}")
        }
    }

    fun saveVeoProxyUrl(url: String) {
        viewModelScope.launch {
            settingsStore.saveVeoProxyUrl(url)
            _veoHealthMessage.value = null
            _toastEvents.tryEmit(
                if (url.isBlank()) "Backend Veo dinonaktifkan (Mode Spec JSON aktif)."
                else "URL backend Veo disimpan."
            )
        }
    }

    fun testVeoProxyConnection(url: String) {
        viewModelScope.launch {
            _isTestingVeo.value = true
            _veoHealthMessage.value = null
            veoService.testConnection(url).fold(
                onSuccess = { _veoHealthMessage.value = "✓ $it" },
                onFailure = { _veoHealthMessage.value = "✕ ${it.localizedMessage ?: "Tidak dapat terhubung"}" }
            )
            _isTestingVeo.value = false
        }
    }

    fun setRequirePaidConfirmation(required: Boolean) {
        viewModelScope.launch {
            settingsStore.setRequirePaidConfirmation(required)
        }
    }

    fun setPaidIntegrationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setPaidIntegrationsEnabled(enabled)
            _toastEvents.tryEmit(
                if (enabled) {
                    "Mode Pro/Paid (Imagen 3, Nano Banana & Veo) dibuka manual. Setiap generasi berbayar tetap meminta konfirmasi."
                } else {
                    "Mode 100% Gratis (Rp 0) aktif. Semua fitur berbayar dikunci."
                }
            )
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val (imgs, vids) = MediaStorage.getLocalStorageStats(app)
            val cache = MediaStorage.getCacheSizeBytes(app)
            _storageStats.value = StorageStats(imgs, vids, cache)
        }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            val freed = MediaStorage.clearAppCache(app)
            refreshStorageStats()
            val kb = freed / 1024L
            _toastEvents.tryEmit("Cache dibersihkan (${kb} KB dibebaskan).")
        }
    }

    companion object {
        fun provideFactory(userId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                StudioViewModel(
                    app = app,
                    repository = StudioRepository(db),
                    settingsStore = SettingsStore(app),
                    currentUserId = userId
                )
            }
        }
    }
}
