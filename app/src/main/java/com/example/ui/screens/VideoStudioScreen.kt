package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.ai.VeoVideoService
import com.example.data.model.AspectRatioOption
import com.example.data.model.CostEstimator
import com.example.data.model.FreeModelRegistry
import com.example.data.model.ImageAsset
import com.example.data.model.StoryProject
import com.example.data.model.UiState
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAsset
import com.example.data.model.VideoJobStatus
import com.example.data.model.VideoResolutionOption
import com.example.data.model.VideoStudioEngineTab
import com.example.data.model.VideoStudioMode
import com.example.ui.viewmodel.LocalRenderState
import com.example.ui.components.AspectRatioSelector
import com.example.ui.components.EmptyStudioState
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AnimoraBorder
import com.example.ui.theme.AnimoraCyan
import com.example.ui.theme.AnimoraCyanContainer
import com.example.ui.theme.AnimoraError
import com.example.ui.theme.AnimoraGold
import com.example.ui.theme.AnimoraGoldContainer
import com.example.ui.theme.AnimoraLavender
import com.example.ui.theme.AnimoraPrimaryDeep
import com.example.ui.theme.AnimoraSuccess
import com.example.ui.theme.AnimoraSuccessContainer
import com.example.ui.theme.AnimoraSurface
import com.example.ui.theme.AnimoraSurfaceHighest
import com.example.ui.theme.AnimoraTextMuted
import com.example.ui.viewmodel.VideoGenState
import com.example.ui.viewmodel.VideoStudioDraft
import java.io.File

@Composable
fun VideoStudioScreen(
    draft: VideoStudioDraft,
    genState: VideoGenState,
    localRenderState: LocalRenderState = LocalRenderState.Idle,
    proxyUrl: String,
    veoService: VeoVideoService,
    projects: List<StoryProject>,
    images: List<ImageAsset> = emptyList(),
    videosState: UiState<List<VideoAsset>>,
    paidIntegrationsEnabled: Boolean,
    onUpdateDraft: ((VideoStudioDraft) -> VideoStudioDraft) -> Unit,
    onAttachSourceUri: (Uri) -> Unit,
    onRenderProjectMp4: (StoryProject, Boolean) -> Unit = { _, _ -> },
    onRenderGalleryMp4: (String, AspectRatioOption, List<ImageAsset>, Boolean) -> Unit = { _, _, _, _ -> },
    onGenerateClick: () -> Unit,
    onPollJob: (VideoAsset) -> Unit,
    onExportVideo: (VideoAsset) -> Unit,
    onDeleteVideo: (VideoAsset) -> Unit,
    onCopyFeedback: (String) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val isBackendConfigured = veoService.isValidHttpsUrl(proxyUrl)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachSourceUri(uri)
    }

    var showPayloadDialog by remember { mutableStateOf(false) }
    var playingVideoAsset by remember { mutableStateOf<VideoAsset?>(null) }

    val videos = (videosState as? UiState.Success)?.data.orEmpty()
    val estCost = CostEstimator.estimateVideoUsd(draft.model, draft.resolution, draft.durationSeconds)
    val isLocalTab = draft.engineTab == VideoStudioEngineTab.FREE_LOCAL_MP4
    val selectedLocalProject = remember(projects, draft.selectedLocalProjectId, draft.projectId) {
        val targetId = draft.selectedLocalProjectId.ifBlank { draft.projectId }
        projects.firstOrNull { it.id == targetId } ?: projects.firstOrNull()
    }
    val selectedProjectImages = remember(images, selectedLocalProject) {
        if (selectedLocalProject == null) emptyList()
        else images.filter { it.projectId == selectedLocalProject.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    label = when {
                        isLocalTab -> "FREE LOCAL MP4 RENDERER • Rp 0 (OFFLINE)"
                        !paidIntegrationsEnabled -> "VEO PRO NONAKTIF • MODE SPEC JSON"
                        isBackendConfigured -> "VEO PRO BACKEND TERHUBUNG"
                        else -> "VEO PRO • BELUM TERHUBUNG"
                    },
                    color = if (isLocalTab || (paidIntegrationsEnabled && isBackendConfigured)) AnimoraSuccess else AnimoraGold,
                    containerColor = if (isLocalTab || (paidIntegrationsEnabled && isBackendConfigured)) AnimoraSuccessContainer else AnimoraGoldContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.video_studio_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.video_studio_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnimoraTextMuted
                )
            }
        }

        // Engine Tab Switcher: Free Local MP4 vs Veo Pro
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoStudioEngineTab.entries.forEach { tab ->
                    val selected = draft.engineTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateDraft { it.copy(engineTab = tab) } },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("video_tab_${tab.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (tab == VideoStudioEngineTab.FREE_LOCAL_MP4) AnimoraSuccessContainer else AnimoraGoldContainer,
                            selectedLabelColor = if (tab == VideoStudioEngineTab.FREE_LOCAL_MP4) AnimoraSuccess else AnimoraGold
                        )
                    )
                }
            }
        }

        if (isLocalTab) {
            item {
                StudioCard(highlighted = true) {
                    Text(
                        text = "Free Auto-Story Video Renderer (Offline MP4)",
                        style = MaterialTheme.typography.titleMedium,
                        color = AnimoraSuccess
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Menggabungkan semua gambar adegan memakai Android MediaCodec (H.264/AVC) + MediaMuxer, gerakan kamera Ken Burns halus, subtitle dialog/narasi, dan suara narasi TTS Bahasa Indonesia menjadi 1 file .mp4 gratis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AnimoraTextMuted
                    )
                    Spacer(Modifier.height(12.dp))

                    if (projects.isNotEmpty()) {
                        Text(
                            text = "Pilih Proyek Kartun:",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            projects.forEach { proj ->
                                val count = images.count { it.projectId == proj.id }
                                FilterChip(
                                    selected = selectedLocalProject?.id == proj.id,
                                    onClick = { onUpdateDraft { it.copy(selectedLocalProjectId = proj.id) } },
                                    label = { Text("${proj.title.take(18)} ($count img)") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AnimoraSuccessContainer,
                                        selectedLabelColor = AnimoraSuccess
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (selectedLocalProject != null) {
                            Text(
                                text = "Proyek terpilih: ${selectedLocalProject.title} • ${selectedProjectImages.size} gambar siap dirangkai • Rasio ${AspectRatioOption.fromRaw(selectedLocalProject.aspectRatio).label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraLavender
                            )
                        }
                    } else if (images.isNotEmpty()) {
                        Text(
                            text = "Belum ada proyek cerita. Sistem akan merangkai ${images.size.coerceAtMost(10)} gambar terbaru di galeri Anda menjadi MP4.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraLavender
                        )
                    } else {
                        Text(
                            text = "Belum ada gambar. Buat proyek di tab Create (Generate Kartun Otomatis) atau buat gambar di tab Images terlebih dahulu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraGold
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suara Narasi TTS Indonesia",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Otomatis membacakan narasi & dialog tiap adegan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraTextMuted
                            )
                        }
                        Switch(
                            checked = draft.enableTts,
                            onCheckedChange = { onUpdateDraft { d -> d.copy(enableTts = it) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AnimoraSuccess
                            )
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    GradientPrimaryButton(
                        text = "Render Video MP4 Lokal (GRATIS)",
                        icon = Icons.Rounded.MovieCreation,
                        enabled = localRenderState !is LocalRenderState.Rendering && (selectedProjectImages.isNotEmpty() || images.isNotEmpty()),
                        loading = localRenderState is LocalRenderState.Rendering,
                        testTag = "render_local_mp4_button",
                        onClick = {
                            if (selectedLocalProject != null && selectedProjectImages.isNotEmpty()) {
                                onRenderProjectMp4(selectedLocalProject, draft.enableTts)
                            } else {
                                onRenderGalleryMp4(
                                    draft.title.ifBlank { "Kompilasi Animora AI" },
                                    draft.aspectRatio,
                                    images.take(10),
                                    draft.enableTts
                                )
                            }
                        }
                    )
                }
            }

            item {
                when (localRenderState) {
                    is LocalRenderState.Rendering -> {
                        StudioCard(highlighted = true) {
                            Text(
                                text = localRenderState.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = AnimoraSuccess
                            )
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { localRenderState.progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = AnimoraSuccess,
                                trackColor = AnimoraSurfaceHighest
                            )
                        }
                    }
                    is LocalRenderState.Completed -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = AnimoraSuccessContainer,
                            border = BorderStroke(1.dp, AnimoraSuccess.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = localRenderState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraSuccess,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    is LocalRenderState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, AnimoraError.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = localRenderState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    LocalRenderState.Idle -> Unit
                }
            }
        } else {
        // Veo Pro Optional Tab
        if (!paidIntegrationsEnabled || !isBackendConfigured) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = AnimoraGoldContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, AnimoraGold.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, null, tint = AnimoraGold, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (!paidIntegrationsEnabled) {
                                    "Render Video Veo Dinonaktifkan (Mode Free-First)"
                                } else {
                                    "Backend Veo Belum Dikonfigurasi"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = AnimoraGold
                            )
                        }
                        Text(
                            text = if (!paidIntegrationsEnabled) {
                                "Render video Veo bukan fitur gratis — membutuhkan billing dan backend HTTPS resmi. Selama Mode Free-First aktif, Anda tetap dapat menyimpan spesifikasi job (non-render) ke proyek secara gratis tanpa mengirim permintaan berbayar."
                            } else {
                                "Firebase AI Logic Android SDK belum mendukung pemanggilan Veo langsung dari perangkat. Tanpa URL backend HTTPS resmi, aplikasi hanya menyimpan spesifikasi job (Spec Demo) dan tidak mengklaim video berhasil dirender."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_settings_for_veo_button"),
                            border = BorderStroke(1.dp, AnimoraGold)
                        ) {
                            Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp), tint = AnimoraGold)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (!paidIntegrationsEnabled) {
                                    "Atur Mode Produksi di Settings"
                                } else {
                                    "Atur URL Backend Veo di Settings"
                                },
                                color = AnimoraGold
                            )
                        }
                    }
                }
            }
        }

        // Mode Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoStudioMode.entries.forEach { mode ->
                    FilterChip(
                        selected = draft.mode == mode,
                        onClick = { onUpdateDraft { it.copy(mode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AnimoraCyanContainer,
                            selectedLabelColor = AnimoraCyan
                        )
                    )
                }
            }
        }

        // Prompt & Source Image Card
        item {
            StudioCard(highlighted = true) {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { v -> onUpdateDraft { it.copy(title = v) } },
                    label = { Text("Judul Klip") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraCyan,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.prompt,
                    onValueChange = { v -> onUpdateDraft { it.copy(prompt = v) } },
                    label = { Text("Prompt Gerakan Kamera & Aksi (Veo)") },
                    placeholder = { Text("Contoh: Slow cinematic dolly in following a young lantern explorer through a violet bamboo forest with floating fireflies...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_prompt_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraCyan,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )

                if (draft.mode == VideoStudioMode.IMAGE_TO_VIDEO) {
                    Spacer(Modifier.height(12.dp))
                    if (draft.sourceBitmap != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AnimoraSurface)
                                .border(1.dp, AnimoraCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = draft.sourceBitmap.asImageBitmap(),
                                contentDescription = "Frame awal Image-to-Video",
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "Frame awal siap untuk Image-to-Video",
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraCyan,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onUpdateDraft { it.copy(sourceBitmap = null, sourceImagePath = "") }
                                }
                            ) {
                                Icon(Icons.Rounded.Close, "Hapus frame awal", tint = AnimoraError)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, AnimoraCyan)
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp), tint = AnimoraCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Pilih Frame Awal dari Galeri", color = AnimoraCyan)
                        }
                    }
                }
            }
        }

        // Model / Resolution / Duration / Ratio
        item {
            StudioCard {
                Text(
                    text = "Model Veo",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VeoModelOption.entries.forEach { model ->
                        FilterChip(
                            selected = draft.model == model,
                            onClick = { onUpdateDraft { it.copy(model = model) } },
                            label = { Text("${model.displayName} (${model.badge})") },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AnimoraPrimaryDeep,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Rasio Video",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                AspectRatioSelector(
                    selected = draft.aspectRatio,
                    onSelect = { ratio -> onUpdateDraft { it.copy(aspectRatio = ratio) } }
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kualitas:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    VideoResolutionOption.entries.forEach { res ->
                        FilterChip(
                            selected = draft.resolution == res,
                            onClick = { onUpdateDraft { it.copy(resolution = res) } },
                            label = { Text(res.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Durasi:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    listOf(4, 6, 8).forEach { sec ->
                        FilterChip(
                            selected = draft.durationSeconds == sec,
                            onClick = { onUpdateDraft { it.copy(durationSeconds = sec) } },
                            label = { Text("${sec}s") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientPrimaryButton(
                    text = if (paidIntegrationsEnabled && isBackendConfigured) {
                        "Render Klip Veo (${CostEstimator.formatUsd(estCost)} • Berbayar)"
                    } else {
                        "Simpan Spec Job (Gratis • Non-Render)"
                    },
                    icon = Icons.Rounded.MovieCreation,
                    enabled = genState !is VideoGenState.Submitting && genState !is VideoGenState.Polling,
                    loading = genState is VideoGenState.Submitting || genState is VideoGenState.Polling,
                    testTag = "generate_video_button",
                    onClick = onGenerateClick
                )
                OutlinedButton(
                    onClick = { showPayloadDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, AnimoraBorder)
                ) {
                    Icon(Icons.Rounded.Code, null, Modifier.size(16.dp), tint = AnimoraLavender)
                    Spacer(Modifier.width(8.dp))
                    Text("Lihat Payload Resmi predictLongRunning JSON", color = AnimoraLavender)
                }
            }
        }

        // Live Job Progress
        item {
            when (genState) {
                is VideoGenState.Polling -> {
                    StudioCard(highlighted = true) {
                        Text(
                            text = "Merender video Veo... ${genState.progress}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = AnimoraCyan
                        )
                        Text(
                            text = genState.operationName,
                            style = MaterialTheme.typography.labelSmall,
                            color = AnimoraTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { genState.progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = AnimoraCyan,
                            trackColor = AnimoraSurfaceHighest
                        )
                    }
                }
                is VideoGenState.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, AnimoraError.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = genState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                else -> Unit
            }
        }
        } // end else (Veo Pro tab)

        // Video Jobs Library
        item {
            StudioSectionHeader(
                title = "Antrian & Klip Video (${videos.size})",
                subtitle = "Tersimpan di pustaka proyek Anda"
            )
        }

        if (videos.isEmpty()) {
            item {
                EmptyStudioState(
                    icon = Icons.Rounded.MovieCreation,
                    title = "Belum Ada Job Video",
                    description = "Buat prompt di atas atau kirim adegan dari Story Engine & Image Studio."
                )
            }
        } else {
            items(videos, key = { it.id }) { vid ->
                VideoAssetCard(
                    asset = vid,
                    projectName = projects.firstOrNull { it.id == vid.projectId }?.title.orEmpty(),
                    canPoll = isBackendConfigured && vid.operationName.isNotBlank() && vid.status == VideoJobStatus.PROCESSING.name,
                    onPlay = { playingVideoAsset = vid },
                    onRefreshStatus = { onPollJob(vid) },
                    onExport = { onExportVideo(vid) },
                    onDelete = { onDeleteVideo(vid) }
                )
            }
        }
    }

    if (showPayloadDialog) {
        val jsonPretty = remember(draft) {
            veoService.buildPayloadJson(
                prompt = draft.prompt.ifBlank { "Cinematic cartoon storytelling scene" },
                mode = draft.mode,
                model = draft.model,
                aspectRatio = draft.aspectRatio,
                resolution = draft.resolution,
                durationSeconds = draft.durationSeconds,
                hasSourceImage = draft.sourceBitmap != null
            ).toString(2)
        }
        AlertDialog(
            onDismissRequest = { showPayloadDialog = false },
            containerColor = AnimoraSurface,
            title = { Text("Payload predictLongRunning") },
            text = {
                Text(
                    text = jsonPretty,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AnimoraCyan
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showPayloadDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup", color = AnimoraLavender)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(jsonPretty))
                        onCopyFeedback("JSON spec Veo berhasil disalin!")
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = AnimoraCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Salin JSON", color = AnimoraCyan)
                }
            }
        )
    }

    val activePlayback = playingVideoAsset
    if (activePlayback != null) {
        AlertDialog(
            onDismissRequest = { playingVideoAsset = null },
            containerColor = AnimoraSurface,
            title = { Text(activePlayback.title) },
            text = {
                val targetUri = when {
                    activePlayback.localFilePath.isNotBlank() && File(activePlayback.localFilePath).exists() ->
                        Uri.fromFile(File(activePlayback.localFilePath))
                    activePlayback.videoUri.startsWith("https://") -> Uri.parse(activePlayback.videoUri)
                    else -> null
                }
                if (targetUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(targetUri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Text(
                        text = "File video belum tersedia. Pastikan render Veo berhasil selesai.",
                        color = AnimoraTextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { playingVideoAsset = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup", color = AnimoraLavender)
                }
            }
        )
    }
}

@Composable
private fun VideoAssetCard(
    asset: VideoAsset,
    projectName: String,
    canPoll: Boolean,
    onPlay: () -> Unit,
    onRefreshStatus: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val status = VideoJobStatus.fromRaw(asset.status)
    val hasPlayableFile = remember(asset.localFilePath, asset.videoUri) {
        (asset.localFilePath.isNotBlank() && File(asset.localFilePath).exists()) ||
            asset.videoUri.startsWith("https://")
    }
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPill(
                label = status.label.uppercase(),
                color = when (status) {
                    VideoJobStatus.SUCCEEDED -> AnimoraSuccess
                    VideoJobStatus.FAILED -> AnimoraError
                    VideoJobStatus.DEMO_SPEC -> AnimoraGold
                    else -> AnimoraCyan
                },
                containerColor = when (status) {
                    VideoJobStatus.SUCCEEDED -> AnimoraSuccessContainer
                    VideoJobStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                    VideoJobStatus.DEMO_SPEC -> AnimoraGoldContainer
                    else -> AnimoraCyanContainer
                }
            )
            val isFreeLocal = FreeModelRegistry.isFreeLocalVideo(asset.modelName)
            Text(
                text = if (isFreeLocal) "GRATIS • Rp 0" else CostEstimator.formatUsd(asset.estimatedCostUsd),
                style = MaterialTheme.typography.labelSmall,
                color = if (isFreeLocal) AnimoraSuccess else AnimoraGold
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = asset.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = asset.prompt,
            style = MaterialTheme.typography.bodySmall,
            color = AnimoraLavender,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = buildString {
                append("${asset.durationSeconds} dtk • ${AspectRatioOption.fromRaw(asset.aspectRatio).label} • ${asset.modelName}")
                if (projectName.isNotBlank()) append(" • $projectName")
            },
            style = MaterialTheme.typography.labelSmall,
            color = AnimoraTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (asset.errorMessage.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = asset.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = AnimoraError
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasPlayableFile) {
                    OutlinedButton(
                        onClick = onPlay,
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, AnimoraSuccess)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp), tint = AnimoraSuccess)
                        Spacer(Modifier.width(4.dp))
                        Text("Putar", color = AnimoraSuccess)
                    }
                }
                if (canPoll) {
                    OutlinedButton(
                        onClick = onRefreshStatus,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp), tint = AnimoraCyan)
                        Spacer(Modifier.width(4.dp))
                        Text("Cek Status", color = AnimoraCyan)
                    }
                }
            }
            Row {
                if (asset.localFilePath.isNotBlank() && File(asset.localFilePath).exists()) {
                    IconButton(onClick = onExport) {
                        Icon(Icons.Rounded.Download, "Unduh video ke galeri", tint = AnimoraGold)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, "Hapus job video", tint = AnimoraError)
                }
            }
        }
    }
}
