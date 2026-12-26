package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AspectRatioOption
import com.example.data.model.CostEstimator
import com.example.data.model.ImageAsset
import com.example.data.model.ProjectStatus
import com.example.data.model.StoryProject
import com.example.data.model.StoryScene
import com.example.data.model.VideoAsset
import com.example.data.model.VideoJobStatus
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AnimoraBorder
import com.example.ui.theme.AnimoraCyan
import com.example.ui.theme.AnimoraCyanContainer
import com.example.ui.theme.AnimoraError
import com.example.ui.theme.AnimoraGold
import com.example.ui.theme.AnimoraLavender
import com.example.ui.theme.AnimoraPrimaryDeep
import com.example.ui.theme.AnimoraSuccess
import com.example.ui.theme.AnimoraSuccessContainer
import com.example.ui.theme.AnimoraSurfaceHigh
import com.example.ui.theme.AnimoraSurfaceHighest
import com.example.ui.theme.AnimoraTextMuted
import com.example.ui.theme.AnimoraViolet
import com.example.ui.viewmodel.LocalRenderState
import java.io.File

@Composable
fun ProjectDetailScreen(
    project: StoryProject,
    images: List<ImageAsset>,
    videos: List<VideoAsset>,
    regeneratingSceneNumber: Long? = null,
    localRenderState: LocalRenderState = LocalRenderState.Idle,
    onBack: () -> Unit,
    onRenameProject: (String) -> Unit,
    onDeleteProject: () -> Unit,
    onUpdateScene: (StoryScene) -> Unit = {},
    onRegenerateSceneImage: (StoryScene) -> Unit = {},
    onRenderProjectMp4: (Boolean) -> Unit = {},
    onOpenSceneInImageStudio: (StoryScene) -> Unit,
    onOpenSceneInVideoStudio: (StoryScene, String) -> Unit,
    onExportImage: (ImageAsset) -> Unit,
    onDeleteImage: (ImageAsset) -> Unit,
    onDeleteVideo: (VideoAsset) -> Unit
) {
    BackHandler(onBack = onBack)

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var editingScene by remember { mutableStateOf<StoryScene?>(null) }
    var renameText by remember(project.title) { mutableStateOf(project.title) }

    val projectImages = remember(images, project.id) { images.filter { it.projectId == project.id } }
    val projectVideos = remember(videos, project.id) { videos.filter { it.projectId == project.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("project_detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali ke Home",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = project.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showRenameDialog = true },
                modifier = Modifier.testTag("project_rename_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Ubah judul proyek",
                    tint = AnimoraLavender
                )
            }
            IconButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.testTag("project_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus proyek",
                    tint = AnimoraError
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Overview Card
            item {
                StudioCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = ProjectStatus.fromRaw(project.status).label.uppercase(),
                            color = AnimoraSuccess,
                            containerColor = AnimoraSuccessContainer
                        )
                        StatusPill(
                            label = AspectRatioOption.fromRaw(project.aspectRatio).label,
                            color = AnimoraLavender,
                            containerColor = AnimoraPrimaryDeep
                        )
                        Text(
                            text = CostEstimator.formatUsd(project.estimatedCostUsd),
                            style = MaterialTheme.typography.labelMedium,
                            color = AnimoraGold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = project.topic.ifBlank { "Storytelling Kartun" },
                        style = MaterialTheme.typography.labelMedium,
                        color = AnimoraLavender
                    )
                    Text(
                        text = project.premise.ifBlank { project.title },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (project.environment.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Lingkungan: ${project.environment}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraTextMuted
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    GradientPrimaryButton(
                        text = if (projectVideos.isNotEmpty()) "Render Ulang Video MP4 Lokal (GRATIS)" else "Render Video MP4 Lokal (GRATIS)",
                        icon = Icons.Rounded.MovieCreation,
                        enabled = localRenderState !is LocalRenderState.Rendering,
                        loading = localRenderState is LocalRenderState.Rendering,
                        testTag = "project_render_mp4_button",
                        onClick = { onRenderProjectMp4(true) }
                    )
                    if (localRenderState is LocalRenderState.Rendering) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = localRenderState.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = AnimoraSuccess
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { localRenderState.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = AnimoraSuccess,
                            trackColor = AnimoraSurfaceHighest
                        )
                    }
                }
            }

            // Full Narration & Dialogue
            if (project.narration.isNotBlank() || project.dialogueSummary.isNotBlank()) {
                item {
                    StudioCard {
                        Text(
                            text = "Narasi Lengkap",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = project.narration,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AnimoraLavender
                        )
                        if (project.dialogueSummary.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Dialog Kunci",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = project.dialogueSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AnimoraTextMuted
                            )
                        }
                    }
                }
            }

            // Main Characters
            if (project.characters.isNotEmpty()) {
                item {
                    StudioSectionHeader(
                        title = "Karakter Utama (${project.characters.size})",
                        subtitle = "Profil terkunci di Story Memory untuk konsistensi"
                    )
                }
                items(project.characters) { ch ->
                    StudioCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = AnimoraGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${ch.name} • ${ch.role}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (ch.physicalDescription.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Fisik: ${ch.physicalDescription}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
                        }
                        if (ch.colorPalette.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Warna: ${ch.colorPalette}", style = MaterialTheme.typography.bodySmall, color = AnimoraGold)
                        }
                        if (ch.clothing.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Pakaian: ${ch.clothing}", style = MaterialTheme.typography.bodySmall, color = AnimoraLavender)
                        }
                        if (ch.personality.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Kepribadian: ${ch.personality}", style = MaterialTheme.typography.bodySmall, color = AnimoraTextMuted)
                        }
                        if (ch.visualPrompt.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Prompt Visual: ${ch.visualPrompt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraTextMuted
                            )
                        }
                        if (ch.voiceTone.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Suara: ${ch.voiceTone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraLavender
                            )
                        }
                    }
                }
            }

            // Supporting Characters
            if (project.supportingCharacters.isNotEmpty()) {
                item {
                    StudioSectionHeader(
                        title = "Karakter Pendukung (${project.supportingCharacters.size})",
                        subtitle = "Terpisah dari karakter utama — terkunci di Story Memory"
                    )
                }
                items(project.supportingCharacters) { ch ->
                    StudioCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = AnimoraCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${ch.name} • ${ch.role}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (ch.physicalDescription.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Fisik: ${ch.physicalDescription}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
                        }
                        if (ch.colorPalette.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Warna: ${ch.colorPalette}", style = MaterialTheme.typography.bodySmall, color = AnimoraCyan)
                        }
                        if (ch.clothing.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Pakaian: ${ch.clothing}", style = MaterialTheme.typography.bodySmall, color = AnimoraLavender)
                        }
                        if (ch.personality.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("Kepribadian: ${ch.personality}", style = MaterialTheme.typography.bodySmall, color = AnimoraTextMuted)
                        }
                        if (ch.voiceTone.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Suara: ${ch.voiceTone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraLavender
                            )
                        }
                    }
                }
            }

            // Storyboard Scenes
            if (project.scenes.isNotEmpty()) {
                item {
                    StudioSectionHeader(
                        title = "Storyboard Adegan (${project.scenes.size})",
                        subtitle = "Upload/buat visual atau kirim ke Veo per adegan"
                    )
                }
                items(project.scenes) { scene ->
                    val linkedImage = projectImages.firstOrNull { it.sceneNumber == scene.sceneNumber }
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Adegan ${scene.sceneNumber}: ${scene.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${scene.durationSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = AnimoraCyan
                            )
                        }
                        if (scene.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = scene.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (scene.charactersPresent.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Karakter hadir: ${scene.charactersPresent.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraGold
                            )
                        }
                        if (scene.narration.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = scene.narration,
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraLavender
                            )
                        }
                        if (scene.dialogue.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Dialog: ${scene.dialogue}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraGold
                            )
                        }
                        if (scene.imagePrompt.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Prompt Visual: ${scene.imagePrompt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraTextMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (scene.videoPrompt.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Prompt Video: ${scene.videoPrompt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AnimoraTextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val isRegenerating = regeneratingSceneNumber == scene.sceneNumber
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingScene = scene },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_scene_${scene.sceneNumber}_button"),
                                border = BorderStroke(1.dp, AnimoraBorder)
                            ) {
                                Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp), tint = AnimoraLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("Edit", color = AnimoraLavender)
                            }
                            OutlinedButton(
                                onClick = { onRegenerateSceneImage(scene) },
                                enabled = regeneratingSceneNumber == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("regen_scene_${scene.sceneNumber}_button"),
                                border = BorderStroke(1.dp, AnimoraSuccess.copy(alpha = 0.7f))
                            ) {
                                if (isRegenerating) {
                                    CircularProgressIndicator(Modifier.size(16.dp), color = AnimoraSuccess, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp), tint = AnimoraSuccess)
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(if (isRegenerating) "Proses" else "Ulang", color = AnimoraSuccess)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenSceneInImageStudio(scene) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, AnimoraViolet)
                            ) {
                                Icon(Icons.Rounded.Palette, null, Modifier.size(16.dp), tint = AnimoraLavender)
                                Spacer(Modifier.width(6.dp))
                                Text("Studio", color = AnimoraLavender)
                            }
                            OutlinedButton(
                                onClick = {
                                    onOpenSceneInVideoStudio(scene, linkedImage?.localFilePath.orEmpty())
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, AnimoraCyan)
                            ) {
                                Icon(Icons.Rounded.MovieCreation, null, Modifier.size(16.dp), tint = AnimoraCyan)
                                Spacer(Modifier.width(6.dp))
                                Text("Video", color = AnimoraCyan)
                            }
                        }
                    }
                }
            }

            // Saved Project Images
            if (projectImages.isNotEmpty()) {
                item {
                    StudioSectionHeader(
                        title = "Galeri Gambar (${projectImages.size})",
                        subtitle = "Tersimpan di proyek ini"
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(projectImages, key = { it.id }) { img ->
                            Surface(
                                modifier = Modifier.width(176.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = AnimoraSurfaceHigh,
                                border = BorderStroke(1.dp, AnimoraBorder)
                            ) {
                                Column {
                                    val file = File(img.localFilePath)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 10f)
                                            .background(AnimoraSurfaceHighest)
                                    ) {
                                        if (file.exists()) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = img.title,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                    Text(
                                        text = img.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        IconButton(onClick = { onExportImage(img) }) {
                                            Icon(Icons.Rounded.Download, "Unduh ke galeri", tint = AnimoraLavender)
                                        }
                                        IconButton(onClick = { onDeleteImage(img) }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Hapus gambar", tint = AnimoraError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Saved Project Videos
            if (projectVideos.isNotEmpty()) {
                item {
                    StudioSectionHeader(
                        title = "Klip & Job Veo (${projectVideos.size})",
                        subtitle = "Daftar produksi video proyek"
                    )
                }
                items(projectVideos, key = { it.id }) { vid ->
                    val status = VideoJobStatus.fromRaw(vid.status)
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(
                                    label = status.label.uppercase(),
                                    color = if (status == VideoJobStatus.SUCCEEDED) AnimoraSuccess else AnimoraCyan,
                                    containerColor = if (status == VideoJobStatus.SUCCEEDED) AnimoraSuccessContainer else AnimoraCyanContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = vid.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${vid.durationSeconds} dtk • ${vid.modelName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AnimoraTextMuted
                                )
                            }
                            IconButton(onClick = { onDeleteVideo(vid) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Hapus job video", tint = AnimoraError)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = AnimoraSurfaceHigh,
            title = { Text("Ubah Judul Proyek") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Judul Baru") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameProject(renameText)
                        showRenameDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRenameDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = AnimoraSurfaceHigh,
            title = { Text("Hapus Proyek?") },
            text = { Text("Proyek '${project.title}' akan dihapus dari pustaka Firestore Anda.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteProject()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AnimoraError, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    val sceneToEdit = editingScene
    if (sceneToEdit != null) {
        var titleDraft by remember(sceneToEdit) { mutableStateOf(sceneToEdit.title) }
        var narrationDraft by remember(sceneToEdit) { mutableStateOf(sceneToEdit.narration) }
        var dialogueDraft by remember(sceneToEdit) { mutableStateOf(sceneToEdit.dialogue) }
        var imagePromptDraft by remember(sceneToEdit) { mutableStateOf(sceneToEdit.imagePrompt) }
        AlertDialog(
            onDismissRequest = { editingScene = null },
            containerColor = AnimoraSurfaceHigh,
            title = { Text("Edit Adegan ${sceneToEdit.sceneNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Judul Adegan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = narrationDraft,
                        onValueChange = { narrationDraft = it },
                        label = { Text("Narasi (Bahasa Indonesia)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dialogueDraft,
                        onValueChange = { dialogueDraft = it },
                        label = { Text("Dialog") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = imagePromptDraft,
                        onValueChange = { imagePromptDraft = it },
                        label = { Text("Prompt Visual (Inggris)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateScene(
                            sceneToEdit.copy(
                                title = titleDraft.trim().ifBlank { sceneToEdit.title },
                                narration = narrationDraft.trim(),
                                dialogue = dialogueDraft.trim(),
                                imagePrompt = imagePromptDraft.trim()
                            )
                        )
                        editingScene = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingScene = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
